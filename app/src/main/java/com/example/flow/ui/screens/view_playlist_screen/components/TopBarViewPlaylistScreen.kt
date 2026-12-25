package com.example.flow.ui.screens.view_playlist_screen.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.flow.R
import com.example.flow.ui.components.general.AppIconButton
import com.example.flow.ui.components.util.AppPlaylistIcon
import com.example.flow.ui.components.util.AppSoundBars
import com.example.flow.ui.theme.colorTelli
import com.example.flow.ui.theme.tsOrion

@Composable
fun TopBarViewPlaylistScreen(
    modifier: Modifier = Modifier,
    navBack: () -> Unit,
    playlistName: String,
    onPlay: () -> Unit,
    onEdit: () -> Unit,
    isActive: Boolean,
    onDeactivate: () -> Unit,
    isPlaylistAuto: Boolean,
) {
    val iconSize = 24
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .padding(horizontal = 16.dp)
            .height(64.dp)
            .fillMaxWidth()
        ,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(
                space = 16.dp,
                alignment = Alignment.Start,
            ),
            modifier = Modifier
                .weight(1f),
        ) {
            AppIconButton(
                iconRes = R.drawable.ic_left_chevron,
                onClick = navBack,
                size = iconSize
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(
                space = 6.dp,
                alignment = Alignment.CenterHorizontally,
            ),
            modifier = Modifier
            ,
        ) {
            AppPlaylistIcon(
                iconSize = 24,
                isAuto = isPlaylistAuto,
            )
            Text(
                text = playlistName,
                style = tsOrion
                    .copy(
                        fontSize = 20.sp
                    ),
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(
                space = 16.dp,
                alignment = Alignment.End,
            ),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
            ,
        ) {
            if (isActive) {
                AppSoundBars(
                    barColor = colorTelli,
                    modifier = Modifier
                        .clickable(
                            onClick = onDeactivate,
                        )
                        .size(16.dp)
                    ,
                )
            } else {
                AppIconButton(
                    iconRes = R.drawable.ic_play,
                    onClick = onPlay,
                    size = 16,
                )
            }
            if (isPlaylistAuto) {
                // show nothing
            } else {
                AppIconButton(
                    iconRes = R.drawable.ic_settings,
                    onClick = onEdit,
                    size = iconSize,
                )
            }
        }
    }
}