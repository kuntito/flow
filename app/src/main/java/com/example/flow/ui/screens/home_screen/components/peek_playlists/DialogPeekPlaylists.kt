package com.example.flow.ui.screens.home_screen.components.peek_playlists

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import com.example.flow.R
import com.example.flow.data.models.PlaylistItem
import com.example.flow.ui.components.general.AppIconButton
import com.example.flow.ui.components.util.AppDialog
import com.example.flow.ui.theme.colorAguero
import com.example.flow.ui.theme.colorKDB
import com.example.flow.ui.theme.colorMarcelo
import com.example.flow.ui.theme.colorRaze
import com.example.flow.ui.theme.colorTelli
import com.example.flow.ui.theme.colorTelliAlpha
import com.example.flow.ui.theme.tsHush
import com.example.flow.ui.theme.tsOrion

@Composable
fun DialogPeekPlaylists(
    onDismiss: () -> Unit,
    playlists: List<PlaylistItem>,
    stashedPlaylists: List<PlaylistItem>,
    activatePlaylist: (PlaylistItem) -> Unit,
    startPlaylist: (PlaylistItem) -> Unit,
) {

    var isViewingStash by remember { mutableStateOf(false) }
    val visiblePlaylists = if (isViewingStash) stashedPlaylists else playlists
    val stashIconColor = if (isViewingStash) colorTelli else colorMarcelo

    val bgColor = colorAguero

    AppDialog(
        onDismiss = onDismiss,
        bgColor = bgColor,
        modifier = Modifier
            .height(300.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
            ,
        ) {
            Text(
                text = "select playlist",
                style = tsOrion,
                modifier = Modifier
                    .alpha(0.8f)
            )
            AppIconButton(
                iconRes = R.drawable.ic_archive,
                onClick = {
                    isViewingStash = !isViewingStash
                },
                color = stashIconColor,
                size = 24,
                modifier = Modifier
            )
        }
        Spacer(Modifier.height(2.dp))
        LazyColumn(
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(
                bottom = 32.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxSize(),
        ) {
            stickyHeader {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(color = bgColor)
                        .padding(
                            vertical = 4.dp,
                        )
                    ,
                ) {
                    Text(
                        text = visiblePlaylists.size.let {
                            "$it ${if (it == 1) "playlist" else "playlists"}."
                        },
                        color = colorTelliAlpha,
                        style = tsHush,
                    )
                }
            }
            items(
                items = visiblePlaylists,
            ) { playlist ->
                LiPlaylistDisplay(
                    playlist = playlist,
                    activate = {
                        activatePlaylist(playlist)
                    },
                    start = {
                        startPlaylist(playlist)
                    }
                )
            }
        }
    }
}