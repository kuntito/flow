package com.example.flow.data.repo

import android.util.Log
import com.example.flow.data.local_db.entities.listen_history.ListenHistoryDao
import com.example.flow.data.local_db.entities.listen_history.ListenHistoryEntity
import com.example.flow.data.local_db.entities.listen_history.toListenEventApi
import com.example.flow.data.local_db.entities.playFromSearch.PlayFromSearchDao
import com.example.flow.data.local_db.entities.playFromSearch.PlayFromSearchEntity
import com.example.flow.data.local_db.entities.playlist.AutoPlaylistType
import com.example.flow.data.local_db.entities.playlist.PlaylistDao
import com.example.flow.data.local_db.entities.playlist.PlaylistEntity
import com.example.flow.data.local_db.entities.playlist.PlaylistMatchEntity
import com.example.flow.data.local_db.entities.queue_history.PnqHistoryDao
import com.example.flow.data.local_db.entities.queue_history.PnqHistoryEntity
import com.example.flow.data.local_db.entities.song_search_cache.SongSearchCacheDao
import com.example.flow.data.local_db.entities.song_search_cache.normalizeForSongSearch
import com.example.flow.data.local_db.entities.song_search_cache.toSong
import com.example.flow.data.models.PlaylistItem
import com.example.flow.data.models.Song
import com.example.flow.data.models.SongPeak
import com.example.flow.data.models.toSong
import com.example.flow.data.remote.FlowApiDataSource
import com.example.flow.data.remote.response_models.ListenEventApi
import com.example.flow.data.remote.response_models.SongWithUrl
import com.example.flow.data.remote.response_models.SyncPlaylistItemApi
import com.example.flow.data.remote.response_models.SyncRecencyItemApi
import com.example.flow.data.remote.response_models.toListenHistoryEntity
import com.example.flow.data.remote.response_models.toSongSearchCacheEntity
import com.example.flow.flowDebugTag
import com.example.flow.player.LruSongCache
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class FlowRepository(
    private val flowDs: FlowApiDataSource,
    private val listenHistoryDao: ListenHistoryDao,
    private val pnPnqHistoryDao: PnqHistoryDao,
    private val songSearchCacheDao: SongSearchCacheDao,
    private val playFromSearchDao: PlayFromSearchDao,
    private val playlistDao: PlaylistDao,
    private val lruSongCache: LruSongCache,
) {
    suspend fun logListen(
        songId: Int
    ) {
        listenHistoryDao.insert(
            ListenHistoryEntity(
                songId = songId,
                listenedAtMillis = System.currentTimeMillis(),
                eventId = UUID.randomUUID().toString(),
            )
        )
    }

    suspend fun logSongAddPnq(
        songId: Int
    ) {
        pnPnqHistoryDao.insert(
            PnqHistoryEntity(
                songId = songId,
                addedAtMillis = System.currentTimeMillis()
            )
        )
    }

    // TODO check if the query is trimmed upstream.
    //  if not, trim once here and use it for both search and state,
    //  so "* " works as a shortcut and the logged query stays clean.
    suspend fun searchSong(
        query: String
    ): List<Song>? {
        val shortcut = SearchShortcut.fromQuery(query)

        val searchResults = when (shortcut) {
            SearchShortcut.RANDOM -> {
                songSearchCacheDao.getAll().shuffled()
            }
            SearchShortcut.LEAST_RECENT -> {
                songSearchCacheDao.getAllByLeastRecent()
            }
            SearchShortcut.MOST_LISTENED -> {
                songSearchCacheDao.getAll()
                    .sortedByDescending { it.listenCount }
            }
            SearchShortcut.HOT -> {
                val days = 3
                val since = System.currentTimeMillis() - (days * 24 * 60 * 60 * 1000L)
                val hotSongIds = listenHistoryDao
                    .getHottestSongs(since)
                    .map { it.songId }
                songSearchCacheDao.getSongsByIds(hotSongIds)
            }
            null -> {
                val normalizedQuery = normalizeForSongSearch(query)
                if (normalizedQuery.isNotBlank()) {
                    songSearchCacheDao.search(normalizedQuery)
                        .sortedByDescending { it.listenCount ?: 0 }
                } else {
                    emptyList()
                }
            }
        }

        return searchResults
            .mapNotNull { it.toSong() }
    }

    /**
     * attaches the cached file path to the song if available.
     *
     * triggers a background download on cache miss.
     */
    private suspend fun enrichSongWithCache(
        song: SongWithUrl
    ): Song {
        val cachedFp = lruSongCache.getFilePathOrDownload(
            song.id,
            song.songUrl,
        )

        return song
            .toSong()
            .copy(
                cachedFilePath = cachedFp
            )
    }

    /**
     * fetches the next song.
     *
     * if useCache is true, plays from local cache.
     *
     * else fetches from API.
     * falls back to cache if API fails.
     *
     * returns null if all fails.
     */
    suspend fun fetchNextSong(
        isOfflinePlay: Boolean = false
    ): Song? {
        if (isOfflinePlay) {
            return fetchNextSongFromCache()
        }

        val songFromApi = flowDs
            .safeFetchNextSong()
            ?.songWithUrl
            ?.let { enrichSongWithCache(it) }

        if (songFromApi == null) {
            return fetchNextSongFromCache()
        }

        return songFromApi
    }

    // TODO offline play should pick by song recency, not cache recency.
    //  right now it plays the song with the oldest lru_cache recency,
    //  which is really the eviction clock, bumped on lookups and downloads.
    //  .
    //  instead, take every cached song whose file exists,
    //  look up each one's recency in song_search_cache,
    //  and play the oldest. never-played songs count as oldest.
    //  .
    //  song recency is synced across devices and updated when a song is served,
    //  so the next pick still moves on by itself.
    suspend fun fetchNextSongFromCache(): Song? {
        val itemSongFileCache = lruSongCache.getLeastRecentCached() ?: return null
        val itemSongSearchCache = songSearchCacheDao.getSongById(
            itemSongFileCache.songId
        ) ?: return null

        return itemSongSearchCache.toSong(
            cachedFilePath = itemSongFileCache.filePath
        )
    }

    /**
     * returns a specific song.
     *
     * checks the cache first, if miss, then API fetch.
     */
    suspend fun fetchSongById(songId: Int): Song? {
        Log.d(flowDebugTag, "fetch song by id called")
        // song search maintains all song ids locally.
        val cachedSong = songSearchCacheDao.getSongById(songId)
        if (cachedSong != null) {
            val cachedFp = lruSongCache.getCachedPath(songId)
            if (cachedFp != null) {
                val song = cachedSong.toSong(
                    cachedFilePath = cachedFp
                )
                if (song != null) {
                    return song
                }
            }
        }

        Log.d(flowDebugTag, " get song by id cache miss, api fetch")
        return flowDs
            .safeGetSongById(
                songId
            )
            ?.songWithUrl
            ?.let { enrichSongWithCache(it) }
    }

    suspend fun syncSongSearchCache() {
        val localRecencies = songSearchCacheDao.getAllRecencies()

        val recencyItems = localRecencies.map {
            SyncRecencyItemApi(
                songId = it.songId,
                recency = it.recency,
            )
        }

        val response = flowDs.safeSyncCacheItemsSongSearch(recencyItems)
        Log.d(flowDebugTag, "cache sync: ${response?.cacheItems?.firstOrNull()}")

        response?.cacheItems?.let { cacheItems ->
            val entities = cacheItems.map{
                it.toSongSearchCacheEntity()
            }
            songSearchCacheDao.replaceAll(
                entities
            )
        }
    }

    suspend fun logPlayFromSearch(
        songId: Int,
        searchQuery: String,
    ) {
        playFromSearchDao.insert(
            PlayFromSearchEntity(
                songId = songId,
                searchQuery = searchQuery,
                playedAtMillis = System.currentTimeMillis(),
            )
        )
    }

    private data class SplitListens(
        val idsExistingListens: List<String>,
        val newListens: List<ListenEventApi>,
    )
    private fun splitReturnedListens(
        returnedListens: List<ListenEventApi>,
        eventIdsUnsyncedListens: Set<String>,
    ): SplitListens {
        val idsExistingListens = mutableListOf<String>()
        val newListens = mutableListOf<ListenEventApi>()

        for (listen in returnedListens) {
            if (listen.eventId in eventIdsUnsyncedListens) {
                idsExistingListens.add(listen.eventId)
            } else {
                newListens.add(listen)
            }
        }

        return SplitListens(
            idsExistingListens = idsExistingListens,
            newListens = newListens,
        )
    }


    private suspend fun syncListenHistoryBatch(
        batch: List<ListenHistoryEntity>,
        eventIdsUnsyncedListens: Set<String>,
    ): Boolean {

        val eventsUnsyncedListens = batch.map {
            it.toListenEventApi()
        }
        val curSeq = listenHistoryDao.getCurSeq() ?: 0

        val response = flowDs.safeSyncListenHistory(
            events = eventsUnsyncedListens,
            afterSeq = curSeq,
        ) ?: return false

        val latestSeq = response.latestSeq ?: return false
        val returnedListens = response.events ?: return false

        val (idsExistingListens, newListens) = splitReturnedListens(
            returnedListens = returnedListens,
            eventIdsUnsyncedListens = eventIdsUnsyncedListens,
        )

        val entitiesNewListens = newListens.map {
            it.toListenHistoryEntity(
                isSynced = true
            )
        }

        listenHistoryDao.applySync(
            idsExistingListens = idsExistingListens,
            newListens = entitiesNewListens,
            curSeq = latestSeq,
        )

        return true
    }

    private val syncListenHistoryMutex = Mutex()

    /**
     * syncs listen history in batches.
     *
     * tells server about local listens it doesn't know about,
     * and asks for listens since client's last sync.
     *
     * the returned listens include the local ones just sent,
     * which get marked synced, and new ones, which get added.
     *
     * it stops the moment one batch fails.
     */
    suspend fun syncListenHistory() {
        val batchSize = 500
        if (!syncListenHistoryMutex.tryLock()) return

        try {
            val entitiesUnsyncedListens = listenHistoryDao.getUnsynced()
            val eventIdsUnsyncedListens = entitiesUnsyncedListens
                .map { it.eventId }
                .toSet()

            val batches = entitiesUnsyncedListens.chunked(batchSize)
            var batchIndex = 0
            do {
                val batch = batches.getOrElse(batchIndex) {
                    emptyList()
                }

                val isBatchSynced = syncListenHistoryBatch(
                    batch,
                    eventIdsUnsyncedListens,
                )
                if (!isBatchSynced) break

                batchIndex++
            } while (batchIndex < batches.size)

        } finally {
            syncListenHistoryMutex.unlock()
        }
    }

    suspend fun savePlaylist(
        playlistName: String?,
        songs: List<Song>,
    ): Boolean {
        if (songs.size < 2) return false

        return try {
            // TODO implement playlist naming feature
            val nowDatestr = SimpleDateFormat(
                // e.g. "Aug 15, 3:42 PM"
                "MMM d, h:mm a", Locale.getDefault()
            ).format(Date())

            playlistDao.createPlaylist(
                name = (playlistName ?: nowDatestr).trim(),
                songIds = songs.map { it.id },
            )
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    suspend fun createPlaylist(
        playlistName: String,
    ) {
        val trimmedName = playlistName.trim()
        if (trimmedName.isBlank()) return
        playlistDao.createPlaylist(
            name = trimmedName,
            songIds = emptyList(),
        )
    }

    /**
     * auto playlists are shown first.
     *
     * with `isSortedByName`, each group is also sorted a to z.
     */
    private fun orderPlaylistItems(
        entities: List<PlaylistEntity>,
        isSortedByName: Boolean = false,
    ): List<PlaylistItem> {
        val playlists = entities.map {
            PlaylistItem(
                id = it.playlistId,
                name = it.name,
                isAuto = it.autoType != null
            )
        }

        val (autoPlaylists, regularPlaylists) = playlists.partition {
            it.isAuto
        }

        if (isSortedByName) {
            val sortedAutoPlaylists = autoPlaylists.sortedBy { it.name.lowercase() }
            val sortedRegularPlaylists = regularPlaylists.sortedBy { it.name.lowercase() }

            return sortedAutoPlaylists + sortedRegularPlaylists
        } else {
            return autoPlaylists + regularPlaylists
        }
    }

    suspend fun getPlaylists(): List<PlaylistItem> {
        val playlistEntities = playlistDao.getUnstashedPlaylists()

        return orderPlaylistItems(playlistEntities)
    }

    suspend fun getStashedPlaylists(): List<PlaylistItem> {
        val entities = playlistDao.getStashedPlaylists()

        return orderPlaylistItems(
            entities,
            isSortedByName = true,
        )
    }

    suspend fun stashPlaylist(playlistId: Int) {
        playlistDao.stashPlaylist(
            playlistId = playlistId,
        )
    }

    suspend fun unstashPlaylist(playlistId: Int) {
        playlistDao.unstashPlaylist(
            playlistId = playlistId,
        )
    }

    suspend fun getPlaylistSongs(
        playlistId: Int
    ): Flow<List<Song>> {
        val songIdsFlow = playlistDao.getPlaylistSongIds(playlistId)

        val songsFlow = songIdsFlow.map { songIds ->
            val cachedSongs = songSearchCacheDao.getSongsByIds(songIds)

            cachedSongs.mapNotNull {
                it.toSong()
            }
        }

        return songsFlow
    }

    suspend fun getRandomPlaylistSongs(
        playlistId: Int,
        limit: Int,
    ): List<Song> {
        val songIds = playlistDao
            .getPlaylistSongIds(playlistId)
            .first()

        val sampledSongIds = songIds
            .shuffled()
            .take(limit)

        val cachedSongs = songSearchCacheDao.getSongsByIds(sampledSongIds)

        val songs = cachedSongs.mapNotNull {
            it.toSong()
        }

        return songs
    }

    suspend fun getPlaylistExclusions(
        playlistId: Int
    ): Flow<List<Song>> {
        val songIdsFlow = playlistDao.getPlaylistExclusions(playlistId)

        val songsFlow = songIdsFlow.map { songIds ->
            val cachedSongs = songSearchCacheDao.getSongsByIds(songIds)

            cachedSongs.mapNotNull {
                it.toSong()
            }
        }

        return songsFlow
    }

    suspend fun addManyToPlaylist(
        playlistId: Int,
        songIds: List<Int>,
    ) {
        playlistDao.addSongs(
            playlistId = playlistId,
            songIds = songIds,
        )
    }

    suspend fun excludeManyFromPlaylist(
        playlistId: Int,
        songIds: List<Int>,
    ) {
        playlistDao.excludeSongs(
            playlistId = playlistId,
            songIds = songIds,
        )
    }

    suspend fun removeSongFromPlaylist(
        playlistId: Int,
        songId: Int,
    ) {
        playlistDao.removeSong(
            playlistId = playlistId,
            songId = songId,
        )
    }

    suspend fun deletePlaylist(playlistId: Int) {
        playlistDao.deletePlaylist(playlistId)
    }

    suspend fun getSongFromPlaylist(
        playlistId: Int,
    ): Song? {
        val songId = playlistDao
            .getLeastRecentPlaylistSongId(playlistId)
            ?: return null

        val song = fetchSongById(songId)

        return song
    }

    suspend fun updateRecency(songId: Int) {
        songSearchCacheDao.updateRecency(songId)
    }

    /**
     * creates auto playlist if missing.
     */
    private suspend fun ensureAutoPlaylists() {
        for (autoType in AutoPlaylistType.entries) {
            val autoPlaylist = PlaylistEntity(
                name = autoType.nickname,
                autoType = autoType,
            )

            playlistDao.insertPlaylistIfMissing(autoPlaylist)
        }
    }

    private suspend fun getCocktailSongIds(
        poolSize: Int,
    ): List<Int> {
        val regularPlaylists = playlistDao.getRegularPlaylists()
        val minPlaylistSize = 100

        val pooledSongIds = mutableSetOf<Int>()

        for (playlist in regularPlaylists) {
            val songIdsFlow = playlistDao.getPlaylistSongIds(playlist.playlistId)
            val songIds = songIdsFlow.first()

            val isBigEnough = songIds.size >= minPlaylistSize
            if (!isBigEnough) continue

            val sampledSongIds = songIds
                .shuffled()
                .take(poolSize)

            pooledSongIds.addAll(sampledSongIds)
        }

        val cocktailSongIds = pooledSongIds
            .shuffled()
            .take(poolSize)

        return cocktailSongIds
    }

    /**
     * the top peaks for one window, counted back from now.
     *
     * 0 is the recent window, 1 is the one before it, and so on.
     */
    private suspend fun getTopPeakSongIdsInWindow(
        windowsAgo: Int,
        windowDays: Int,
        limit: Int,
    ): List<Int> {
        val dayMillis = 24 * 60 * 60 * 1000L
        val windowMillis = windowDays * dayMillis

        val now = System.currentTimeMillis()
        val untilMillis = now - (windowsAgo * windowMillis)
        val fromMillis = untilMillis - windowMillis

        val topPeaks = getTopPeaks(
            fromMillis = fromMillis,
            untilMillis = untilMillis,
            limit = limit,
        )

        val songIds = topPeaks.map {
            it.songId
        }

        return songIds
    }

    private suspend fun getTopPeaks(
        fromMillis: Long,
        untilMillis: Long,
        limit: Int,
    ): List<SongPeak> {
        // TODO put these guys in a config.
        val PEAK_WEIGHT_LISTEN = 1.0
        val PEAK_WEIGHT_SEARCH_PLAY = 2.0

        // TODO heat, how concentrated my listens are.
        //  peak counts reaches, but not how close together they are.
        //  heat is likely just a peak over a short window, say a day.
        //  see if it's worth its own playlist, or a factor in recent peak.
        val topPeaks = listenHistoryDao.getTopPeaks(
            fromMillis = fromMillis,
            untilMillis = untilMillis,
            weightListen = PEAK_WEIGHT_LISTEN,
            weightSearchPlay = PEAK_WEIGHT_SEARCH_PLAY,
            wildcards = SearchShortcut.symbols,
            limit = limit,
        )

        return topPeaks
    }

    private suspend fun getAutoPlaylistSongIds(
        autoType: AutoPlaylistType,
    ): List<Int> {
        val poolSize = 50
        val dayMillis = 24 * 60 * 60 * 1000L
        val daysRecentWindow = 14
        val daysGraveyardWindow = 28
        return when (autoType) {
            AutoPlaylistType.TOP_LISTENS -> {
                songSearchCacheDao.getTopListenedSongIds(
                    limit = poolSize,
                )
            }
            AutoPlaylistType.TOP_RECENTS -> {
                getTopPeakSongIdsInWindow(
                    windowsAgo = 0,
                    windowDays = daysRecentWindow,
                    limit = poolSize,
                )
            }
            AutoPlaylistType.EXES -> {
                getTopPeakSongIdsInWindow(
                    windowsAgo = 1,
                    windowDays = daysRecentWindow,
                    limit = poolSize,
                )
            }
            AutoPlaylistType.SOUGHT_OUT -> {
                playFromSearchDao.getMostSoughtSongIds(
                    excludedQueries = SearchShortcut.symbols,
                    limit = poolSize,
                )
            }
            AutoPlaylistType.COCKTAIL -> {
                getCocktailSongIds(
                    poolSize = poolSize,
                )
            }
            AutoPlaylistType.GRAVEYARD -> {
                val now = System.currentTimeMillis()
                val cutoffMillis = now - (daysGraveyardWindow * dayMillis)

                songSearchCacheDao.getRandomSongIdsBefore(
                    cutoffMillis = cutoffMillis,
                    limit = poolSize,
                )
            }
        }
    }

    /**
     * sends every playlist and it's songs to server for syncing.
     *
     * doubles as restore too.
     *
     * if the request is sent with an empty list.
     * server sends back every playlist and playlist song it has.
     *
     * this is useful on fresh devices,
     * where they can fetch every playlist.
     *
     * mobile then filters, and only saves the non-auto playlists.
     *
     * auto playlists go up as snapshots, so desktop can play them,
     * but they're never restored, since on mobile, they're rebuilt on launch.
     */
    suspend fun syncPlaylists() {
        val (allPlaylists, allPlaylistSongs) = coroutineScope {
            val playlistsDeferred = async {
                playlistDao.getAllPlaylists()
            }

            val playlistSongsDeferred = async {
                playlistDao.getAllPlaylistSongs()
            }

            Pair(
                playlistsDeferred.await(),
                playlistSongsDeferred.await(),
            )
        }

        // maps each playlist id to its list of song ids.
        val songIdsByPlaylistId = allPlaylistSongs.groupBy(
            keySelector = { it.playlistId },
            valueTransform = { it.songId },
        )

        val hasRegularPlaylists = allPlaylists.any { playlist ->
            playlist.autoType == null
        }

        val items = if (hasRegularPlaylists) {
            allPlaylists.map { playlist ->
                SyncPlaylistItemApi(
                    playlistId = playlist.playlistId,
                    name = playlist.name,
                    songIds = songIdsByPlaylistId[playlist.playlistId] ?: emptyList(),
                    isAuto = playlist.autoType != null,
                )
            }
        } else {
            // if no regular playlists exist,
            // you send an empty list,
            // so the server returns all the playlists it has.
            emptyList()
        }

        val response = flowDs.safeSyncPlaylists(items)
        if (response?.success != true) return

        val isRestoringPlaylists = items.isEmpty()
        if (isRestoringPlaylists) {
            val returnedPlaylists = response.playlists ?: return

            val playlistsToSave = returnedPlaylists.filter { playlist ->
                !playlist.isAuto
            }

            val playlistsToRestore = playlistsToSave.map {
                PlaylistEntity(
                    playlistId = it.playlistId,
                    name = it.name,
                )
            }

            val playlistSongsToSave = playlistsToSave.flatMap { playlist ->
                playlist.songIds.map { songId ->
                    PlaylistMatchEntity(
                        playlistId = playlist.playlistId,
                        songId = songId,
                        isMatch = true,
                    )
                }
            }

            playlistDao.insertPlaylistsAndSongs(
                playlists = playlistsToRestore,
                playlistSongs = playlistSongsToSave,
            )

            Log.d(flowDebugTag, "restored ${playlistsToRestore.size} playlists")
        }
    }

    private suspend fun rebuildAutoPlaylist(
        playlist: PlaylistEntity,
    ) {
        val autoType = playlist.autoType ?: return

        val songIds = getAutoPlaylistSongIds(autoType)

        playlistDao.replacePlaylistSongs(
            playlistId = playlist.playlistId,
            songIds = songIds,
        )
    }
    suspend fun refreshAutoPlaylists() {
        ensureAutoPlaylists()

        val autoPlaylists = playlistDao.getAutoPlaylists()

        for (playlist in autoPlaylists) {
            rebuildAutoPlaylist(playlist)
        }
    }

    suspend fun refreshAutoPlaylist(
        playlistId: Int,
    ) {
        val autoPlaylists = playlistDao.getAutoPlaylists()
        val playlist = autoPlaylists.find { it.playlistId == playlistId } ?: return

        rebuildAutoPlaylist(playlist)
    }

    suspend fun getEarworms(): Boolean {
        val response = flowDs.safeGetEarworms() ?: return false
        val songs = response.songs ?: return false

        val cachedSongIds = lruSongCache.getCachedSongIds(
            songs.map { it.id }
        )

        val songsToDownload = songs.filter { song ->
            song.id !in cachedSongIds
        }

        lruSongCache.downloadAndScatter(songsToDownload)

        return true
    }
}

enum class SearchShortcut(
    val symbol: String,
) {
    RANDOM(
        symbol = "*",
    ),
    LEAST_RECENT(
        symbol = "÷",
    ),
    MOST_LISTENED(
        symbol = "%",
    ),
    HOT(
        symbol = "@",
    );

    companion object {
        fun fromQuery(query: String): SearchShortcut? {
            return entries.find {
                it.symbol == query
            }
        }

        val symbols = entries.map {
            it.symbol
        }
    }
}
