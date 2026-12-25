package com.example.flow.ui.screens.playlist_screen.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.flow.R
import com.example.flow.ui.components.general.AppIconButton
import com.example.flow.ui.components.util.PreviewColumn
import com.example.flow.ui.theme.colorIsco
import com.example.flow.ui.theme.colorMarcelo
import com.example.flow.ui.theme.colorRaze
import com.example.flow.ui.theme.colorTelli
import com.example.flow.ui.theme.tsOrion
import com.example.flow.ui.theme.tsTodd

@Composable
fun TopBarPlaylistScreen(
    modifier: Modifier = Modifier,
    navBack: () -> Unit,
    isViewingStash: Boolean,
    hasStash: Boolean,
    toggleStash: () -> Unit,
    onAddClick: () -> Unit,
) {
    val iconSize = 24
    val stashIconColor = if (isViewingStash) colorTelli else colorIsco
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .padding(horizontal = 8.dp)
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
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(
                0.dp
            )
        ) {
            Text(
                text = "playlists",
                style = tsOrion
                    .copy(
                        fontSize = 20.sp
                    ),
            )
            if (isViewingStash) {
                Text(
                    text = "stash",
                    style = tsTodd
                        .copy(
                            color = colorTelli
                                .copy(
                                    alpha = 0.5f
                                )
                        )
                )
            }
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
            AnimatedVisibility (
                visible = hasStash
            ) {
                AppIconButton(
                    iconRes = R.drawable.ic_archive,
                    onClick = toggleStash,
                    color = stashIconColor,
                    size = iconSize,
                    modifier = Modifier
                )
            }
            AppIconButton(
                iconRes = R.drawable.ic_add,
                color = colorTelli,
                size = iconSize,
                onClick = onAddClick,
            )
        }
    }
}