package com.example.flow.ui.screens.view_playlist_screen.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.flow.data.models.Song
import com.example.flow.formatRemainingTime
import com.example.flow.ui.components.util.AppCenter
import com.example.flow.ui.theme.colorKDB
import com.example.flow.ui.theme.colorTelli
import com.example.flow.ui.theme.colorTelliAlpha
import com.example.flow.ui.theme.tsHush
import com.example.flow.ui.theme.tsOrion


@Composable
fun ListPlaylistSongs(
    modifier: Modifier = Modifier,
    songs: List<Song>,
    playSong: (Song) -> Unit,
    playSongNext: (Song) -> Unit,
    playSongLater: (Song) -> Unit,
    addSongToPlaylist: (Song) -> Unit,
    excludeSongFromPlaylist: (Song) -> Unit,
) {
   if (songs.isEmpty()) {
       AppCenter {
           Text(
               text = "no tracks.",
               color = colorTelliAlpha,
               style = tsOrion,
           )
       }
       return
   }

    val totalDurationMs = songs.sumOf { it.durationMillis.toLong() }
    val durationText = formatRemainingTime(totalDurationMs)

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(
            bottom = 16.dp
        ),
        modifier = modifier
            .fillMaxSize()
        ,
    ) {
        stickyHeader {
            if (totalDurationMs > 0) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(
                        space = 32.dp,
                        alignment = Alignment.CenterHorizontally,
                    ),
                    modifier = Modifier
                        .background(colorKDB)
                        .padding(vertical = 4.dp)
                        .fillMaxWidth()
                    ,
                ) {
                    Text(
                        text = "${songs.size} tracks.",
                        style = tsHush
                            .copy(
                                fontFamily = FontFamily.Monospace,
                            ),
                        color = colorTelli
                            .copy(
                                alpha = 0.5f
                            ),
                    )

                    Text(
                        text = durationText,
                        style = tsHush
                            .copy(
                                fontFamily = FontFamily.Monospace,
                            ),
                        color = colorTelli
                            .copy(
                                alpha = 0.5f
                            ),
                    )
                }
            }
        }
        items(
            items = songs,
            key = { it.id }
        ) {
            PlaylistSongLi(
                song = it,
                onPlaySong = { playSong(it) },
                playSongNext = {
                    playSongNext(it)
                },
                playSongLater = {
                    playSongLater(it)
                },
                addToPlaylist = {
                    addSongToPlaylist(it)
                },
                excludeFromPlaylist = {
                    excludeSongFromPlaylist(it)
                }
            )
        }
    }
}

