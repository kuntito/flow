package com.example.flow.ui.screens.edit_playlist_screen.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.flow.data.models.PlaylistItem
import com.example.flow.data.models.Song
import com.example.flow.ui.components.general.AppSongSearchBar
import com.example.flow.ui.components.util.ShrinkableList
import com.example.flow.ui.screens.song_search_screen.components.OngoingSongSearchIndicator
import com.example.flow.ui.screens.song_search_screen.components.SearchFinishedNoResultIndicator
import com.example.flow.ui.screens.song_search_screen.models.SongSearchState
import com.example.flow.ui.theme.colorKDB
import com.example.flow.ui.theme.colorRaze
import com.example.flow.ui.theme.colorTelliAlpha
import com.example.flow.ui.theme.tsHush
import kotlinx.coroutines.launch

@Composable
fun SearchSongForPlaylist(
    modifier: Modifier = Modifier,
    songSearchState: SongSearchState,
    onSongSearch: (String) -> Unit,
    addToPlaylist: (Song) -> Unit,
    excludeSongFromPlaylist: (Int) -> Unit,
    addAndExcludeAbove: (Song, List<Int>) -> Unit,
    excludeAbove: (List<Int>) -> Unit,
    onPlaySong: (Song) -> Unit,
    onPlayNext: (Song) -> Unit,
    onPlayLater: (Song) -> Unit,
    onAddToAnotherPlaylist: (Song) -> Unit,
) {
    Column(
        modifier = modifier
            .padding(
                top = 16.dp,
            )
            .fillMaxSize()
        ,
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxWidth()
            ,
        ) {
            AppSongSearchBar(
                onSongSearch = onSongSearch,
                modifier = Modifier
                    .width(250.dp)
            )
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
                    val songsFound = songSearchState.songSearchResults

                    val listState = rememberLazyListState()
                    val scope = rememberCoroutineScope()

                    val getSongIdsAbove: (Song) -> List<Int> = { song ->
                        val songsAbove = songsFound.takeWhile { it.id != song.id }

                        songsAbove.map { it.id }
                    }

                    ShrinkableList(
                        items = songsFound,
                        listState = listState,
                        getKey = { it.id },
                        stickyHeaderContent = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(color = colorKDB)
                                    .padding(
                                        vertical = 4.dp,
                                        horizontal = 16.dp
                                    )
                                ,
                            ) {
                                Text(
                                    text = songsFound.size.let {
                                        "$it ${if (it == 1) "song" else "tracks"}."
                                    },
                                    color = colorTelliAlpha,
                                    style = tsHush,
                                )
                            }
                        },
                        modifier = Modifier
                            .padding(
                                top = 16.dp,
                            )
                        ,
                    ) { song, removeFromList ->
                        LiSongToAddPlaylist(
                            song = song,
                            onAddToPlaylist = {
                                removeFromList()
                                addToPlaylist(song)
                            },
                            onExcludeFromPlaylist = {
                                removeFromList()
                                excludeSongFromPlaylist(song.id)
                            },
                            onAddAndExcludeAbove = {
                                val songIdsAbove = getSongIdsAbove(song)

                                removeFromList()
                                addAndExcludeAbove(song, songIdsAbove)

                                scope.launch {
                                    listState.animateScrollToItem(0)
                                }
                            },
                            onExcludeAbove = {
                                val songIdsAbove = getSongIdsAbove(song) + song.id

                                removeFromList()
                                excludeAbove(songIdsAbove)

                                scope.launch {
                                    listState.animateScrollToItem(0)
                                }
                            },
                            onPlaySong = {
                                onPlaySong(song)
                            },
                            onPlaySongNext = {
                                onPlayNext(song)
                            },
                            onPlaySongLater = {
                                onPlayLater(song)
                            },
                            addToAnotherPlaylist = {
                                onAddToAnotherPlaylist(song)
                            }
                        )
                    }
                }
                SongSearchState.FinishedNoResult -> {
                    // do nothing..
                }
                SongSearchState.Error -> {
                    // TODO search is local, not sure what an error looks like
                    //  the state was written when search was a network call.
                }
            }
        }
    }
}