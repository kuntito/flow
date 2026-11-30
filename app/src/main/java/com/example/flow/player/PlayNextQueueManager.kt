package com.example.flow.player


import com.example.flow.data.models.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.util.UUID


/**
 * a queue of songs you want to listen to next.
 *
 * it's separate from the main playback queue.
 *
 * you'd use [addNext] to play a song next
 *
 * then [include] to play a song later.
 * later means 'not next'.
 */
class PlayNextQueueManager(
    coroutineScope: CoroutineScope,
    val onSongAdded: (songId: Int) -> Unit,
) {
    private val _playNextQueue = MutableStateFlow<List<PnqItem>>(emptyList())
    val songQueue: StateFlow<List<PnqItem>> = _playNextQueue.asStateFlow()

    val hasNextSong: StateFlow<Boolean> = _playNextQueue
        .map { it.isNotEmpty() }
        .stateIn(
            coroutineScope,
            SharingStarted.Eagerly,
            _playNextQueue.value.isNotEmpty()
        )


    fun getNextSong(): Song? {
        _playNextQueue.value.let { queue ->
            if (queue.isEmpty()) return null

            val nextInQueue = queue.first()

            _playNextQueue.value = queue.drop(1)

            return nextInQueue.song
        }
    }

    /**
     * places song at the start of the queue
     */
    fun addNext(
        songToPlayNext: Song
    ) {
        _playNextQueue.value = listOf(
            PnqItem(songToPlayNext)
        ) + _playNextQueue.value
        onSongAdded(songToPlayNext.id)
    }

    /**
     * places a song anywhere in the queue,
     * anywhere but the first position.
     */
    fun include(
        song: Song
    ) {
        val snapshotQueue = _playNextQueue.value

        if (snapshotQueue.isEmpty()) {
            _playNextQueue.value = listOf(
                PnqItem(song)
            )
            return
        }

        val insertIndex = (1..snapshotQueue.size).random()

        _playNextQueue.value = snapshotQueue.toMutableList().apply {
            add(
                insertIndex,
                PnqItem(song)
            )
        }
    }

    /**
     * places each song anywhere in the queue,
     * anywhere but the first position.
     *
     * the queue is rebuilt once, so it updates in one go.
     */
    fun includeMany(
        songs: List<Song>
    ) {
        if (songs.isEmpty()) return

        val updatedQueue = _playNextQueue.value.toMutableList()

        for (song in songs) {
            val newItem = PnqItem(song)

            if (updatedQueue.isEmpty()) {
                updatedQueue.add(newItem)
            } else {
                val insertIndex = (1..updatedQueue.size).random()
                updatedQueue.add(
                    insertIndex,
                    newItem
                )
            }

        }

        _playNextQueue.value = updatedQueue
    }

    /**
     * adds songs to the front of the queue.
     */
    fun playTheseNext(songs: List<Song>) {
        val newEntries = songs.map { PnqItem(it) }
        _playNextQueue.value = newEntries + _playNextQueue.value
    }

    fun moveSong(fromIndex: Int, toIndex: Int) {
        _playNextQueue.value = _playNextQueue.value.toMutableList().apply {
            add(toIndex, removeAt(fromIndex))
        }
    }

    /**
     * it returns the [Song] at the given index,
     * and updates the play next queue to only items after the index.
     *
     * it picks and trims what comes before.
     *
     * if the index doesn't exist, it returns null.
     */
    fun cherryPickAndTrim(itemIndex: Int): Song? {
        val queue = _playNextQueue.value
        val maybeItem = queue.getOrNull(itemIndex)
        maybeItem?.let {
            _playNextQueue.value = queue.drop(itemIndex + 1)
        }
        return maybeItem?.song
    }

    fun clearPnq() {
        _playNextQueue.value = emptyList()
    }

    fun remove(key: String) {
        _playNextQueue.value = _playNextQueue.value
            .filter { it.key != key }
    }
}

/**
 * a song in the play-next queue.
 *1
 * [key] is unique per queue entry,
 * so the same song can appear twice
 * without conflicting keys in the UI.
 */
data class PnqItem(
    val song: Song,
    val key: String = UUID.randomUUID().toString(),
)
