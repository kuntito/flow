package com.example.flow.ui.screens.song_search_screen

import androidx.annotation.OptIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.media3.common.util.UnstableApi
import com.example.flow.FlowViewModel
import com.example.flow.data.models.AppEvent
import com.example.flow.data.models.Song
import com.example.flow.ui.components.util.AppSnackBar
import com.example.flow.ui.components.util.AppSnackBarVisuals
import com.example.flow.ui.screens.home_screen.models.ObserveAsEvents
import com.example.flow.ui.screens.playlist_screen.models.PlaylistEvent
import com.example.flow.ui.screens.song_search_screen.components.OngoingSongSearchIndicator
import com.example.flow.ui.screens.song_search_screen.components.SearchFinishedNoResultIndicator
import com.example.flow.ui.screens.song_search_screen.components.SearchScreenTopAppBar
import com.example.flow.ui.screens.song_search_screen.components.SongSearchResultList
import com.example.flow.ui.screens.song_search_screen.models.SongSearchState
import com.example.flow.ui.theme.colorPower
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch


@OptIn(UnstableApi::class)
@Composable
fun SongSearchScreenRoot(
    flowViewModel: FlowViewModel,
    goToPreviousScreen: () -> Unit,
) {
    val songSearchState by flowViewModel.songSearchState.collectAsState()
    val onSongSearchErrorAcknowledged = flowViewModel.onSongSearchErrorAcknowledged
    val onSongSearch = flowViewModel.searchForSong
    val resetSongSearchState = flowViewModel::resetSongSearchState
    val onBackButtonClick = {
        resetSongSearchState()
        goToPreviousScreen()
    }
    val onPlaySongSearchItem: (
        songId: Int,
        searchQuery: String
    ) -> Unit = { songId, searchQuery ->
        flowViewModel.onPlaySongFromSearch(songId, searchQuery)
        onBackButtonClick()
    }

    val onPlaySongNext: (Song) -> Unit = flowViewModel::playSongNext
    val onPlaySongLater: (Song) -> Unit = flowViewModel::playSongLater
    val openAddToPlaylist = flowViewModel::openAddToPlaylist

    val playNextQueue by flowViewModel.playNextSongQueue.collectAsState()
    val queuedCount = playNextQueue.size
    val queuedDurationMs = playNextQueue.sumOf { it.song.durationMillis.toLong() }

    val appEventsFlow = flowViewModel.appEventsFlow

    SongSearchScreen(
        songSearchState = songSearchState,
        onSongSearch = onSongSearch,
        onSongSearchErrorAcknowledged = onSongSearchErrorAcknowledged,
        onBackButtonClick = onBackButtonClick,
        onPlaySongSearchItem = onPlaySongSearchItem,
        onPlaySongNext = onPlaySongNext, // TODO, consume event and snackbar?
        onPlaySongLater = onPlaySongLater, // TODO, consume event and snackbar?
        onAddSongToPlaylist = openAddToPlaylist,  // TODO, consume event and snackbar?
        queuedCount = queuedCount,
        queuedDurationMs = queuedDurationMs,
        appEventsFlow = appEventsFlow,
    )
}

@Composable
fun SongSearchScreen(
    modifier: Modifier = Modifier,
    songSearchState: SongSearchState,
    onSongSearch: (String) -> Unit,
    onSongSearchErrorAcknowledged: () -> Unit,
    onBackButtonClick: () -> Unit,
    onPlaySongSearchItem: (Int, String) -> Unit,
    onPlaySongNext: (Song) -> Unit,
    onPlaySongLater: (Song) -> Unit,
    onAddSongToPlaylist: (Song) -> Unit,
    queuedCount: Int,
    queuedDurationMs: Long,
    appEventsFlow: Flow<AppEvent>,
) {
    Scaffold(
        topBar = {
            SearchScreenTopAppBar(
                onSongSearch = onSongSearch,
                onBackButtonClick = onBackButtonClick,
            )
        },
    ) { innerPadding ->
        Box(
            contentAlignment = Alignment.TopCenter, // for error snackbar
            modifier = modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            val snackBarHostState = remember { SnackbarHostState() }

            val scope = rememberCoroutineScope()

            ObserveAsEvents<AppEvent>(
                flow = appEventsFlow
            ) { event ->
                when (event) {
                    is PlaylistEvent.OnAddToPlaylist -> {
                        val message = "added to ${event.playlistName}"

                        scope.launch {
                            snackBarHostState.currentSnackbarData?.dismiss()
                            snackBarHostState.showSnackbar(
                                AppSnackBarVisuals(
                                    message = message,
                                    bgColor = colorPower,
                                )
                            )
                        }
                    }
                    else -> {}
                }
            }

            val displayErrorSnackBar = {
                scope.launch {
                    snackBarHostState.showSnackbar(
                        message = "something went wrong",
                        duration = SnackbarDuration.Short,
                    )
                }
                onSongSearchErrorAcknowledged()
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
            ) {
                when(songSearchState) {
                    SongSearchState.Idle -> {}
                    SongSearchState.Searching -> {
                        OngoingSongSearchIndicator()
                    }
                    is SongSearchState.FinishedWithResults -> {
                        SongSearchResultList(
                            songSearchItems = songSearchState.songSearchResults,
                            onPlaySongSearchItem = { songId ->
                                onPlaySongSearchItem(
                                    songId,
                                    songSearchState.searchQuery,
                                )
                            },
                            onPlaySongNext = onPlaySongNext,
                            onPlaySongLater = onPlaySongLater,
                            addToPlaylist = onAddSongToPlaylist,
                            queuedCount = queuedCount,
                            queuedDurationMs = queuedDurationMs,
                        )
                    }
                    SongSearchState.FinishedNoResult -> {
                        SearchFinishedNoResultIndicator()
                    }
                    SongSearchState.Error -> {
                        displayErrorSnackBar()
                        onSongSearchErrorAcknowledged()
                    }
                }
            }
            SnackbarHost(
                hostState = snackBarHostState,
                snackbar = { data ->
                    val visuals = data.visuals as? AppSnackBarVisuals
                    AppSnackBar(
                        text = data.visuals.message,
                        bgColor = visuals?.bgColor,
                    )
                }
            )
        }
    }
}

//@Preview
//@Composable
//private fun SearchScreenPreview() {
//    PreviewColumn {
//        var songSearchState by remember{
//            mutableStateOf<SongSearchState>(
//                SongSearchState.Idle
//            )
//        }
//        AppTextButton(
//            text = "toggle search screen states"
//        ) {
//            when (songSearchState) {
//                SongSearchState.Idle -> {
//                    songSearchState = SongSearchState.Searching
//                }
//                SongSearchState.Searching -> {
//                    songSearchState = SongSearchState.FinishedWithResults(
//                        songSearchResults = dummySearchResults,
//                        searchQuery = "..."
//                    )
//                }
//                is SongSearchState.FinishedWithResults -> {
//                    songSearchState = SongSearchState.FinishedNoResult
//                }
//                SongSearchState.FinishedNoResult -> {
//                    songSearchState = SongSearchState.Error
//                }
//                SongSearchState.Error -> {
//
//                }
//            }
//        }
//        val playNextSongExists = true
//
//        SongSearchScreen(
//            songSearchState = songSearchState,
//            onSongSearch = {},
//            onSongSearchErrorAcknowledged = {
//                songSearchState = SongSearchState.Idle
//            },
//            onBackButtonClick = {},
//            onPlaySongSearchItem = { _, _ -> },
//            onPlaySongNext = {},
//            onPlaySongLater = {},
//            playNextSongExists = playNextSongExists,
//        )
//    }
//}