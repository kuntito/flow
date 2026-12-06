package com.example.flow.player

import android.util.Log
import com.example.flow.data.local_db.entities.lru_cache.LruCacheDao
import com.example.flow.data.local_db.entities.lru_cache.LruCacheEntity
import com.example.flow.data.remote.response_models.SongWithUrl
import com.example.flow.flowDebugTag
import com.example.flow.helper_classes.FileDownloader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import kotlin.coroutines.cancellation.CancellationException

/**
 *  TODO this should be called song file cache
 *   it caches song files.
 */
class LruSongCache(
    private val lruCacheDao: LruCacheDao,
    private val coroutineScope: CoroutineScope,
    private val cacheDir: File,
) {

    companion object {
        private const val CACHE_SIZE_MB = 1024
    }

    init {
        cacheDir.mkdirs()

        // TODO it's possible the cache dir grows larger than `CACHE_SIZE_MB`
        //  say, the file's row is deleted from db, but the actual file failed to delete.
        //  one fix, would be to delete every file in cache dir without a db entry.
    }


    // TODO can i evict based on peak.
    //  take out the song with the lowest peak?
    //  the idea is the songs you care about the least should be evicted.
    //  perhaps, i shouldn't even store them.
    //  i started the cache, so i had a copy of what i'd just played.
    private val evictMutex = Mutex()
    private suspend fun maintainCacheSize() {
        evictMutex.withLock {
            val maxSizeBytes = CACHE_SIZE_MB.toLong() * 1024 * 1024
            while (lruCacheDao.totalSize() > maxSizeBytes) {
                val entityLruSong = lruCacheDao.leastRecent() ?: break

                val fileLruSong = File(entityLruSong.filePath)
                val isDeleted = fileLruSong.delete()
                // `isDeleted` returns false, if the file doesn't exist.
                if (isDeleted || !fileLruSong.exists()) {
                    lruCacheDao.delete(
                        entityLruSong.songId
                    )
                } else {
                    // TODO add persistent logs,
                    //  i want to know why a file wasn't deleted.
                    break
                }
            }
        }
    }

    // TODO getCachedPath updates recency on every lookup,
    //  including prefetches from fetchSongById and enrichSongWithCache.
    //  so a song that's prepped but never played still counts as accessed,
    //  and survives eviction a bit longer.
    suspend fun getCachedPath(songId: Int): String? {
        val path = lruCacheDao.getBySongId(songId) ?: return null
        lruCacheDao.setRecency(
            songId = songId,
            recency = System.currentTimeMillis(),
        )
        return path
    }

    private val claimMutex = Mutex()
    private val ongoingDownloads = mutableSetOf<Int>()
    private suspend fun downloadSong(
        songId: Int,
        songUrl: String,
        shouldScatter: Boolean,
    ): Boolean {
        val claimed = claimMutex.withLock {
            if (songId in ongoingDownloads) false
            else {
                ongoingDownloads += songId
                true
            }
        }
        if (!claimed) return false

        try {
            val destFile = File(
                cacheDir,
                // FIXME, at time of writing, all cloud songs are mp3s
                //  if that changes, cache might contain non-mp3s saved as mp3s.
                "${songId}.mp3"
            )

            val downloadedFile = FileDownloader.downloadFile(
                songUrl, destFile
            )

            if (downloadedFile != null) {
                val lruEntity = LruCacheEntity(
                    songId = songId,
                    filePath = downloadedFile.absolutePath,
                    recency = System.currentTimeMillis(),
                    fileSizeBytes = downloadedFile.length()
                )
                lruCacheDao.upsert(
                    lruEntity
                )

                if (shouldScatter) {
                    lruCacheDao.swapRecencyWithRandom(songId)
                }

                maintainCacheSize()
                return true
            } else {
                return false
            }
        } finally {
            claimMutex.withLock {
                ongoingDownloads -= songId
            }
        }
    }

    private fun triggerDownload(
        songId: Int,
        songUrl: String,
    ) {
        coroutineScope.launch {
            downloadSong(
                songId = songId,
                songUrl = songUrl,
                shouldScatter = false,
            )
        }
    }

    /**
     * downloads each song, one after another.
     *
     * once a song is saved, it swaps recency with a random cached song,
     * so new songs land somewhere random in offline play, not at the back.
     */
    fun downloadAndScatter(songs: List<SongWithUrl>) {
        coroutineScope.launch {
            val total = songs.size

            songs.forEachIndexed { index, song ->
                val position = index + 1
                Log.d(flowDebugTag, "downloading $position of $total, ${song.title}")

                val isDownloaded = try {
                    downloadSong(
                        songId = song.id,
                        songUrl = song.songUrl,
                        shouldScatter = true,
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.d(flowDebugTag, "download error, ${song.title}: ${e.message}")
                    false
                }

                val outcome = if (isDownloaded) "done" else "failed"
                Log.d(flowDebugTag, "$outcome, $position of $total")
            }

            Log.d(flowDebugTag, "all downloads finished")
        }
    }


    suspend fun getFilePathOrDownload(
        songId: Int,
        songUrl: String,
    ): String? {
        val cachedFp = getCachedPath(songId)?.takeIf {
            File(it).exists()
        }

        if (cachedFp == null) {
            triggerDownload(songId, songUrl)
        }

        return cachedFp
    }

    suspend fun getLeastRecentCached(): LruCacheEntity? {
        val item = lruCacheDao.leastRecent() ?: return null

        lruCacheDao.setRecency(
            songId = item.songId,
            recency = System.currentTimeMillis(),
        )

        return item
    }

    suspend fun getCachedSongIds(songIds: List<Int>): Set<Int> {
        val cachedEntities = lruCacheDao.getExisting(songIds)

        val cachedSongIds = cachedEntities
            .filter { File(it.filePath).exists() }
            .map { it.songId }
            .toSet()

        return cachedSongIds
    }
}