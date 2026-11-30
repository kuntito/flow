package com.example.flow.ui.screens.edit_playlist_screen.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenu
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.flow.R
import com.example.flow.data.models.DropdownMenuOption
import com.example.flow.data.models.Song
import com.example.flow.ui.components.general.AppDropdownMenuItem
import com.example.flow.ui.components.general.AppIconButton
import com.example.flow.ui.components.util.ClickableSurface
import com.example.flow.ui.screens.song_search_screen.components.AlbumArtSongListItem
import com.example.flow.ui.screens.song_search_screen.components.SongTitleAndArtistSLI
import com.example.flow.ui.theme.colorAguero
import com.example.flow.ui.theme.colorInfo


@Composable
fun LiSongToAddPlaylist(
    modifier: Modifier = Modifier,
    song: Song,
    onPlaySong: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onExcludeFromPlaylist: (() -> Unit)?,
    onAddAndExcludeAbove: (() -> Unit)?,
    onExcludeAbove: (() -> Unit)?,
    onPlaySongNext: () -> Unit,
    onPlaySongLater: () -> Unit,
    addToAnotherPlaylist: () -> Unit,
) {
    var isDropdownMenuVisible by remember { mutableStateOf(false) }
    val hideDropdownMenu: () -> Unit = {
        isDropdownMenuVisible = false
    }


    val dropdowns = listOf(
        DropdownMenuOption(
            label = "play next",
            onClick = onPlaySongNext,
        ),
        DropdownMenuOption(
            label = "play later",
            onClick = onPlaySongLater,
        ),
        DropdownMenuOption(
            label = "add to playlist",
            onClick = addToAnotherPlaylist,
        ),
    )


    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .padding(vertical = 4.dp)
        ,
    ) {
        Spacer(modifier = Modifier.width(16.dp))
        Box(
            modifier = Modifier
                .weight(1f)
            ,
        ) {
            ClickableSurface(
                onClick = {
                    isDropdownMenuVisible = true
                },
                onDoubleClick = onPlaySong,
                isRippleBounded = true,
            ) {
                Row(
                    modifier = Modifier
                ) {
                    AlbumArtSongListItem(
                        albumArtUrl = song.albumArtUrl,
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    SongTitleAndArtistSLI(
                        songTitle = song.title,
                        artistStr = song.artistStr,
                        modifier = Modifier
                            .fillMaxWidth()
                    )
                }
            }
            DropdownMenu(
                expanded = isDropdownMenuVisible,
                containerColor = colorAguero,
                onDismissRequest = hideDropdownMenu,
            ) {
                dropdowns.forEach { option ->
                    AppDropdownMenuItem(
                        text = option.label,
                        onClick = {
                            option.onClick()
                            isDropdownMenuVisible = false
                        },
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(16.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            onExcludeFromPlaylist?.let { fn ->
                AppIconButton(
                    iconRes = R.drawable.ic_minus,
                    onClick = fn,
                    onLongClick = onExcludeAbove,
                )
            }
            AppIconButton(
                iconRes = R.drawable.ic_add,
                onClick = onAddToPlaylist,
                onLongClick = onAddAndExcludeAbove,
            )
        }
        Spacer(modifier = Modifier.width(16.dp))
    }
}