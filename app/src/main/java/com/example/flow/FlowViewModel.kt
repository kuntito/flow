package com.example.flow

import android.app.Application
import androidx.annotation.OptIn
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import com.example.flow.data.models.AppEvent
import com.example.flow.data.models.PlaylistItem
import com.example.flow.data.models.PlaylistSongSet
import com.example.flow.data.models.Song
import com.example.flow.data.repo.FlowRepository
import com.example.flow.helper_classes.AlbumArtLoader
import com.example.flow.helper_classes.NextSongManager
import com.example.flow.helper_classes.SongSearchManager
import com.example.flow.player.EarwormsSchedule
import com.example.flow.player.NotificationPlayerVmBridge
import com.example.flow.player.OfflinePlayManager
import com.example.flow.player.PlayNextQueueManager
import com.example.flow.player.PlaybackActions
import com.example.flow.player.PlaybackCache
import com.example.flow.player.PlaybackCacheItem
import com.example.flow.player.PlaybackUiState
import com.example.flow.player.RepeatSongManager
import com.example.flow.player.SongPlayer
import com.example.flow.ui.screens.home_screen.models.FlowPlaybackState
import com.example.flow.ui.screens.home_screen.models.SavePlaylistState
import com.example.flow.ui.screens.home_screen.models.SleepTimerDuration
import com.example.flow.ui.screens.home_screen.models.SleepTimerEvent
import com.example.flow.ui.screens.home_screen.models.SleepTimerState
import com.example.flow.ui.screens.home_screen.models.SongPlayingEvent
import com.example.flow.ui.screens.playlist_screen.models.PlaylistEvent
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.Int
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

@UnstableApi
class FlowViewModel(
    private val appContext: Application,
    private val flowRepo: FlowRepository,
): AndroidViewModel(appContext) {
    private val eventChannel = Channel<AppEvent>()
    val appEventsFlow = eventChannel.receiveAsFlow()

    private val _activePlaylist = MutableStateFlow<PlaylistItem?>(null)
    val activePlaylist: StateFlow<PlaylistItem?> = _activePlaylist.asStateFlow()

    private val _previousSong = MutableStateFlow<Song?>(null)

    private val offlinePlayManager = OfflinePlayManager(
        appContext = appContext,
        coroutineScope = viewModelScope,
    )
    val isOfflinePlay = offlinePlayManager.isOfflinePlay
    fun toggleOfflinePlay() = offlinePlayManager.toggle()

    private val _playlists = MutableStateFlow<List<PlaylistItem>>(emptyList())
    val playlists = _playlists.asStateFlow()
    fun loadPlaylists() {
        viewModelScope.launch {
            _playlists.value = flowRepo.getPlaylists()
        }
    }

    private val _stashedPlaylists = MutableStateFlow<List<PlaylistItem>>(emptyList())
    val stashedPlaylists = _stashedPlaylists.asStateFlow()

    fun loadStashedPlaylists() {
        viewModelScope.launch {
            _stashedPlaylists.value = flowRepo.getStashedPlaylists()
        }
    }

    /**
     * loads stashed and unstashed playlists
     */
    fun loadAllPlaylists() {
        loadPlaylists()
        loadStashedPlaylists()
    }

    private val _playlistSongSet = MutableStateFlow(PlaylistSongSet())
    val playlistSongSet = _playlistSongSet.asStateFlow()

    private var stopBecauseSleepTimer = false
    fun setStopBecauseSleepTimer(flag: Boolean) {
        stopBecauseSleepTimer = flag
    }

    fun resetStopBecauseSleepTimer() {
        setStopBecauseSleepTimer(false)
    }
    private val _sleepTimerState = MutableStateFlow<SleepTimerState>(
        SleepTimerState.Inactive
    )
    val sleepTimerState = _sleepTimerState.asStateFlow()
    val sleepDurations = listOf(
        SleepTimerDuration.Fifteen,
        SleepTimerDuration.Thirty,
    )

    private var sleepTimerJob: Job? = null
    private suspend fun runSleepTimer(
        sleepTimerDuration: SleepTimerDuration,
    ) {
        val durationMs = sleepTimerDuration.minutes * 60 * 1000L

        _sleepTimerState.value = SleepTimerState.Active(
            initDuration = sleepTimerDuration,
            remainingMs = durationMs
        )

        while (true) {
            delay(1000.milliseconds)

            val activeState = _sleepTimerState.value as? SleepTimerState.Active
                ?: return

            val remainingMs = activeState.remainingMs - 1000

            if (remainingMs <= 0) {
                // TODO this shouldn't be called here..
                //  it should observe sleep timer state and be called accordingly0
                setStopBecauseSleepTimer(true)

                resetSleepTimerState()
                return
            }

            _sleepTimerState.value = activeState
                .copy(
                    remainingMs = remainingMs,
                )
        }
    }

    fun startSleepTimer(
        sleepTimerDuration: SleepTimerDuration,
    ) {
        sleepTimerJob?.cancel()
        sleepTimerJob = viewModelScope.launch {
            eventChannel.send(
                SleepTimerEvent.OnStartSleepTimer(
                    sleepTimerDuration.minutes
                )
            )
            runSleepTimer(sleepTimerDuration)
        }
    }


    fun restartSleepTimer() {
        val currentState = _sleepTimerState.value
        if (currentState !is SleepTimerState.Active) return

        sleepTimerJob?.cancel()
        sleepTimerJob = viewModelScope.launch {
            val duration = currentState.initDuration
            eventChannel.send(SleepTimerEvent.OnRestartSleepTimer(
                duration.minutes
            ))
            runSleepTimer(duration)
        }
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        resetSleepTimerState()

        viewModelScope.launch {
            eventChannel.send(SleepTimerEvent.OnCancelSleepTimer)
        }

        // TODO this shouldn't be called here,
        //  it should observe the sleep timer state
        //  and reset when sleep timer is idle.
        resetStopBecauseSleepTimer()
    }

    fun resetSleepTimerState() {
        _sleepTimerState.value = SleepTimerState.Inactive
    }

    private val songPlayer = SongPlayer(
        coroutineScope = viewModelScope,
        appContext = appContext,
        onSongListened = ::onSongListened
    )
    private val playerState = songPlayer.playerState

    fun onSongListened(songId: Int) {
        viewModelScope.launch {
            flowRepo.logListen(songId)
        }
    }

    private val repeatSongManager = RepeatSongManager(
        coroutineScope = viewModelScope,
        onAttemptExceedMaxRepeats = {
            eventChannel.send(SongPlayingEvent.OnExceedMaxRepeats)
        },
        onRepeatForAMinute = {
            eventChannel.send(SongPlayingEvent.OnRepeatForAMinute)
        }
    )
    val playbackRepeatMode = repeatSongManager.playbackRepeatMode

    private val albumArtLoader = AlbumArtLoader(
        appContext = appContext,
        coroutineScope = viewModelScope,
    )
    val albumArtBitmap = albumArtLoader.albumArtBitmap

    private val songSearchManager = SongSearchManager(
        searchSong = flowRepo::searchSong,
        coroutineScope = viewModelScope,
    )
    val songSearchState = songSearchManager.songSearchState
    val onSongSearchErrorAcknowledged = songSearchManager::onSongSearchErrorAcknowledged
    val searchForSong = songSearchManager::searchForSong
    fun resetSongSearchState() {
        songSearchManager.resetSongSearchState()
    }

    private val pnqManager = PlayNextQueueManager(
        coroutineScope = viewModelScope,
        onSongAdded = ::onSongAddPnq,
    )

    val playNextSongQueue = pnqManager.songQueue
    val pnqTop: StateFlow<Song?> = playNextSongQueue
        .map{ it.firstOrNull()?.song }
        .stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            null,
        )

    fun playSongNext(
        searchedSong: Song
    ) = pnqManager.addNext(searchedSong)
    fun playSongLater(
        searchedSong: Song
    ) = pnqManager.include(searchedSong)
    fun swapSongPlayNextQueue(
        fromIndex: Int,
        toIndex: Int
    ) = pnqManager.moveSong(fromIndex, toIndex)


    fun onSongAddPnq(songId: Int) {
        viewModelScope.launch {
            flowRepo.logSongAddPnq(songId)
        }
    }

    fun onClearPnq() = pnqManager.clearPnq()

    fun onRemoveFromPnq(key: String) = pnqManager.remove(key)

    private val nextSongManager = NextSongManager(
        pnqTop = pnqTop,
        popPnqTop = {
            pnqManager.getNextSong()
        },
        updateCache = ::updateCache,
        fetchSpecificSong = flowRepo::fetchSongById,
        fetchNextSong = { flowRepo.fetchNextSong(isOfflinePlay = true) },
        coroutineScope = viewModelScope,
        isOfflinePlay = isOfflinePlay,
        activePlaylist = activePlaylist,
        fetchFromPlaylist = { playlist ->
            flowRepo.getSongFromPlaylist(
                playlistId = playlist.id,
            )
        },
        updateRecency = flowRepo::updateRecency
    )

    /*
    * plays song from the beginning.
    * */
    fun onPlayFromStart(
        song: Song,
    ) {
        songPlayer.playFromStart(
            song = song,
            onSongLoadComplete = {
                _flowPlaybackState.value = FlowPlaybackState.FlowStarted.LoadComplete(
                    playbackUiState = setupPlaybackUiState(song),
                )
            },
        )
    }

    /*
    * playing, after song pause.
    * */
    fun onContinuePlay() {
        songPlayer.continuePlayback()
    }

    private val _pendingSongAddToPlaylist = MutableStateFlow<Song?>(null)
    val pendingSongAddToPlaylist = _pendingSongAddToPlaylist.asStateFlow()

    fun openAddToPlaylist(song: Song) {
        _pendingSongAddToPlaylist.value = song
    }

    fun closeAddToPlaylist() {
        _pendingSongAddToPlaylist.value = null
    }

    // TODO should probably put in a config.

    // TODO, it might be bad UX if you played the same 5 songs on repeat.
    private val playlistDuration = 90.minutes
    private var playlistExpiryJob: Job? = null

    /**
     * makes the playlist the source for upcoming songs.
     *
     * it doesn't play anything itself,
     * it just tells the next song manager where to pull from.
     *
     * after `playlistDuration`, it deactivates on its own,
     * and playback falls back to the default flow.
     */
    fun activatePlaylist(
        playlist: PlaylistItem,
    ) {
        _activePlaylist.value = playlist

        playlistExpiryJob?.cancel()
        playlistExpiryJob = viewModelScope.launch {
            delay(playlistDuration)
            _activePlaylist.value = null
        }
    }

    fun deactivatePlaylist() {
        _activePlaylist.value = null
        playlistExpiryJob?.cancel()
    }

    private var playPlaylistJob: Job? = null
    /**
     * makes the playlist active, then plays a song from it.
     *
     * from there, the next song manager keeps pulling
     * from the playlist until it's cleared.
     */
    fun onPlayPlaylist(playlist: PlaylistItem) {
        val isAlreadyActive = activePlaylist.value?.id == playlist.id
        if (isAlreadyActive) return

        playPlaylistJob?.cancel()
        playPlaylistJob = viewModelScope.launch {
            activatePlaylist(playlist)

            val firstSong = flowRepo.getSongFromPlaylist(
                playlistId = playlist.id,
            )

            if (firstSong == null) return@launch

            handleNextSongPlay(firstSong.id)
        }
    }

    private var loadPlaylistSongSetJob: Job? = null
    fun loadPlaylistSongSet(playlist: PlaylistItem) {
        loadPlaylistSongSetJob?.cancel()
        _playlistSongSet.value = PlaylistSongSet()

        loadPlaylistSongSetJob = viewModelScope.launch {
            launch {
                val songsFlow = flowRepo.getPlaylistSongs(playlist.id)
                songsFlow.collect { songs ->
                    _playlistSongSet.update {
                        it.copy(songs = songs)
                    }
                }
            }

            launch {
                val exclusionsFlow = flowRepo.getPlaylistExclusions(playlist.id)
                exclusionsFlow.collect { excludedSongs ->
                    _playlistSongSet.update {
                        it.copy(
                            exclusions = excludedSongs
                        )
                    }
                }
            }
        }
    }

    fun onDismissPlaylistSongsInView() {
        _playlistSongSet.value = PlaylistSongSet()
    }

    private val notificationBridge = NotificationPlayerVmBridge(
        appContext = appContext,
        playerState = playerState,
        onPause = ::onPause,
        onContinuePlay = ::onContinuePlay,
        onNextSong = ::handleNextSongPlay,
        onPrevSong = ::onPrevClick,
        onSeekTo = ::onSeekTo,
        coroutineScope = viewModelScope,
        albumArtBitmap = albumArtLoader.albumArtBitmap
    )

    private val earwormsSchedule = EarwormsSchedule(appContext)

    private suspend fun refreshEarwormsIfDue() {
        if (earwormsSchedule.hasRunToday()) return

        val isFetched = flowRepo.getEarworms()
        if (isFetched) {
            earwormsSchedule.markRunToday()
        }
    }


    init {
        // TODO, start here, search plays never leave the device.
        //  so a reinstall or new phone resets that data
        viewModelScope.launch {
            songPlayer.onPlaybackComplete.collect { lastPlayedSong ->
                if (repeatSongManager.consumeRepeatIfActive()) {
                    onPlayFromStart(
                        song = lastPlayedSong,
                    )
                } else {
                    handleNextSongPlay()
                }
            }
        }

        viewModelScope.launch {
            flowRepo.syncSongSearchCache()
        }

        viewModelScope.launch {
            flowRepo.syncListenHistory()
            refreshEarwormsIfDue()
        }

        viewModelScope.launch {
            loadAllPlaylists()

            flowRepo.refreshAutoPlaylists()
            flowRepo.syncPlaylists()

            // `refreshAutoPlaylists` could've created new playlists
            loadAllPlaylists()
        }

        notificationBridge.start()
    }

    private var nextSongJob: Job? = null

    /**
     * this decides what song gets played next.
     * it uses [NextSongManager] to decide what song.
     *
     * user can specify a song with [prioritySongId]
     *
     * it caches the previously loaded song by default.
     */
    private fun handleNextSongPlay(
        prioritySongId: Int? = null,
        savePreviousSong: Boolean = true,
    ) {
        if (stopBecauseSleepTimer) {
            resetStopBecauseSleepTimer()
            resetPlayback()
            return
        }

        if (nextSongJob?.isActive == true) return
        repeatSongManager.reset()

        nextSongJob = viewModelScope.launch {
            _flowPlaybackState.value = if (
                _flowPlaybackState.value == FlowPlaybackState.Idle
            ) {
                FlowPlaybackState.LoadingInitialFlow
            } else {
                FlowPlaybackState.FlowStarted.LoadingNextSong
            }

            onPause()
            val maybeSong = nextSongManager.getNextSong(
                prioritySongId = prioritySongId,
            )

            if (maybeSong == null) {
                _flowPlaybackState.value = FlowPlaybackState.Error
            } else {
                val nextSong = maybeSong

                albumArtLoader.loadAlbumArt(
                    songFilePath = nextSong.cachedFilePath,
                    aaUrl = nextSong.albumArtUrl
                )

                if (savePreviousSong) {
                    _previousSong.value = songPlayer.playerState.value.loadedSong
                }

                onPlayFromStart(
                    song = nextSong,
                )
            }
        }
    }

    fun onPrevClick() {
        val snapshotPrevSong = _previousSong.value ?: return
        _previousSong.value = null

        handleNextSongPlay(
            prioritySongId = snapshotPrevSong.id,
            savePreviousSong = false,
        )
    }

    fun onPause() {
        songPlayer.pause()
    }

    fun onSeekTo(progress: Float) {
        songPlayer.seekTo(progress)
    }

    fun resetPlayback() {
        repeatSongManager.reset()
    }


    val playbackActions = PlaybackActions(
        continuePlay = ::onContinuePlay,
        pause = ::onPause,
        seekTo = ::onSeekTo,
        nextSong = ::handleNextSongPlay,
        prevSong = ::onPrevClick,
        toggleRepeatMode = repeatSongManager::toggleRepeatMode,
        repeatForAMinute = repeatSongManager::repeatForAMinute,
        resetRepeat = repeatSongManager::reset,
    )

    private val _flowPlaybackState = MutableStateFlow<FlowPlaybackState>(
        FlowPlaybackState.Idle
    )

    // updating playback UI state when underlying state changes
    val flowPlaybackState: StateFlow<FlowPlaybackState> = combine(
        _flowPlaybackState,
        playerState,
    ) { fpbState, playerState ->
        if (fpbState is FlowPlaybackState.FlowStarted.LoadComplete) {
            fpbState.copy(
                playbackUiState = fpbState.playbackUiState
                    .copy(
                        isPlaying = playerState.isPlaying,
                        playProgress = playerState.playProgress,
                    )
            )
        } else {
            fpbState
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        FlowPlaybackState.Idle,
    )
    val onFlowPlaybackErrorAcknowledged: () -> Unit = {
        _flowPlaybackState.value = FlowPlaybackState.Idle
    }


    fun setupPlaybackUiState(currentSong: Song): PlaybackUiState {
        return PlaybackUiState(
            currentSong = currentSong,
            isPlaying = playerState.value.isPlaying,
            playProgress = playerState.value.playProgress,
            playbackActions = playbackActions,
            previousSong = _previousSong.value
        )
    }


    private var startFlowJob: Job? = null
    /**
     * flow triggers a stream of songs based on recency.
     *
     * this stream is handled by the API.
     * however, user can start the flow with a specific song by passing [prioritySongId]
     */
    fun onStartPlaybackFlow(
        prioritySongId: Int? = null
    ) {
        if (startFlowJob?.isActive == true) return

        startFlowJob = viewModelScope.launch {
            handleNextSongPlay(
                prioritySongId = prioritySongId,
            )
        }
    }


    fun onPlaySongFromSearch(
        songId: Int,
        searchQuery: String,
    ) {
        handleNextSongPlay(songId)
        viewModelScope.launch {
            flowRepo.logPlayFromSearch(
                songId=songId,
                searchQuery=searchQuery,
            )
        }
    }

    fun onPlaySong(
        song: Song,
    ) {
        handleNextSongPlay(song.id)
    }


    /**
     * play song from play next queue.
     */
    fun onPlaySongPNQ(songIndexPNQ: Int) {
        val maybeNextSongId = pnqManager.cherryPickAndTrim(
            itemIndex = songIndexPNQ
        )?.id
        if (maybeNextSongId == null) {
            // ideally this should never be `null`,
            // the song index, `songIndexPNQ`, is passed from the play next queue.
            // the play next queue is a reference from the `playNextQueueManager`.
            // and this manager is what handles the cherry picking.

            // unless something changes,
            // `maybeNextSongId` should always have a value.
            return
        }
        handleNextSongPlay(
            prioritySongId = maybeNextSongId
        )
    }

    fun playSong(song: Song) {
        handleNextSongPlay(prioritySongId = song.id)
    }

    fun playSongNextFromPlaylist(
        song: Song
    ) {
        pnqManager.addNext(song)
        viewModelScope.launch {
            eventChannel.send(
                PlaylistEvent.OnAddPlayNext(
                    song
                )
            )
        }
    }

    fun playSongLaterFromPlaylist(
        song: Song
    ) {
        pnqManager.include(song)
        viewModelScope.launch {
            eventChannel.send(
                PlaylistEvent.OnAddPlayLater(
                    song
                )
            )
        }
    }

    fun queueSongsFromPlaylist(playlist: PlaylistItem) {
        // just picking a handful from the playlist
        //  since some playlists have up to 100 songs.
        val limit = 20

        viewModelScope.launch {
            val songs = flowRepo.getRandomPlaylistSongs(
                playlistId = playlist.id,
                limit = limit,
            )

            pnqManager.includeMany(songs)
        }
    }

    private val _savePlaylistState = MutableStateFlow<SavePlaylistState>(SavePlaylistState.Idle)
    val savePlaylistState = _savePlaylistState.asStateFlow()
    fun onSavePlaylist(
        playlistName: String,
        songs: List<Song>
    ) {
        viewModelScope.launch {
            _savePlaylistState.value = SavePlaylistState.Saving
            val success = flowRepo.savePlaylist(
                playlistName,
                songs
            )
            _savePlaylistState.value = if (success)
                SavePlaylistState.Saved
            else SavePlaylistState.Failed

            if (success) {
                loadPlaylists()
                viewModelScope.launch {
                    flowRepo.syncPlaylists()
                }
            }

            delay(1000)

            _savePlaylistState.value = SavePlaylistState.Idle
        }
    }

    fun addSongToPlaylist(
        playlist: PlaylistItem,
        song: Song,
        sendEvent: Boolean,
    ) {
        addManyToPlaylist(
            playlist = playlist,
            songs = listOf(song),
        )

        if (sendEvent) {
            viewModelScope.launch {
                eventChannel.send(
                    PlaylistEvent.OnAddToPlaylist(
                        song = song,
                        playlistName = playlist.name,
                    )
                )
            }
        }
    }


    fun addManyToPlaylist(
        playlist: PlaylistItem,
        songs: List<Song>,
    ) {
        viewModelScope.launch {
            flowRepo.addManyToPlaylist(
                playlistId = playlist.id,
                songIds = songs.map { it.id },
            )
            flowRepo.syncPlaylists()
        }
    }

    fun excludeSongFromPlaylist(
        playlist: PlaylistItem,
        songId: Int,
    ) {
        excludeManyFromPlaylist(
            playlist = playlist,
            songIds = listOf(songId),
        )
    }

    fun excludeManyFromPlaylist(
        playlist: PlaylistItem,
        songIds: List<Int>,
    ) {
        viewModelScope.launch {
            flowRepo.excludeManyFromPlaylist(
                playlistId = playlist.id,
                songIds = songIds,
            )
        }
    }

    fun addAndExcludeAbove(
        playlist: PlaylistItem,
        song: Song,
        songIdsAbove: List<Int>,
    ) {
        addSongToPlaylist(
            playlist = playlist,
            song = song,
            sendEvent = false,
        )

        excludeManyFromPlaylist(
            playlist = playlist,
            songIds = songIdsAbove,
        )

        viewModelScope.launch {
            eventChannel.send(
                PlaylistEvent.OnAddAndExcludeAbove(
                    song = song,
                    noOfExcluded = songIdsAbove.size,
                )
            )
        }
    }

    fun removeSongFromPlaylist(
        song: Song,
        playlist: PlaylistItem,
    ) {
        viewModelScope.launch {
            flowRepo.removeSongFromPlaylist(
                playlistId = playlist.id,
                songId = song.id,
            )
            flowRepo.syncPlaylists()
        }
    }

    fun deletePlaylist(playlist: PlaylistItem) {
        viewModelScope.launch {
            flowRepo.deletePlaylist(
                playlistId = playlist.id,
            )

            loadAllPlaylists()
        }
    }

    fun createPlaylist(playlistName: String) {
        viewModelScope.launch {
            flowRepo.createPlaylist(
                playlistName = playlistName
            )

            loadAllPlaylists()
        }
    }

    fun refreshAutoPlaylist(playlist: PlaylistItem) {
        viewModelScope.launch {
            flowRepo.refreshAutoPlaylist(
                playlistId = playlist.id,
            )
        }
    }

    fun stashPlaylist(playlist: PlaylistItem) {
        viewModelScope.launch {
            flowRepo.stashPlaylist(
                playlistId = playlist.id,
            )

            loadAllPlaylists()
        }
    }

    fun unstashPlaylist(playlist: PlaylistItem) {
        viewModelScope.launch {
            flowRepo.unstashPlaylist(
                playlistId = playlist.id,
            )

            loadAllPlaylists()
        }
    }

    @OptIn(UnstableApi::class)
    fun updateCache(
        cacheItem: PlaybackCacheItem,
    ) {
        viewModelScope.launch {
            PlaybackCache.prefetch(
                context = appContext,
                cacheItem = cacheItem,
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        songPlayer.release()
        notificationBridge.stop()
    }
}