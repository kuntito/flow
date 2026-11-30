package com.example.flow.ui.screens.home_screen.components.audio_control

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.flow.data.models.DropdownMenuOption
import com.example.flow.ui.components.general.AppDropdownMenuItem
import com.example.flow.ui.theme.colorAguero
import com.example.flow.ui.theme.colorKDB
import com.example.flow.ui.theme.colorTelli
import kotlinx.coroutines.launch

@Composable
fun AlbumArtSP(
    modifier: Modifier = Modifier,
    size: Float,
    albumArtBitmap: Bitmap?,
    showSleepTimerDialog: () -> Unit,
    playFromStart: () -> Unit,
    onAddToPlaylist: () -> Unit,
) {
    val boxShape = RoundedCornerShape(8.dp)

    var isDropdownMenuVisible by remember { mutableStateOf(false) }
    val hideDropdownMenu: () -> Unit = {
        isDropdownMenuVisible = false
    }

    val dropdowns = listOf(
        DropdownMenuOption(
            label = "add to playlist",
            onClick = onAddToPlaylist,
        )
    )

    val shakeOffset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    val shakeComponent: () -> Unit = {
        scope.launch {
            shakeOffset.animateTo(
                targetValue = 0f,
                animationSpec = keyframes {
                    durationMillis = 300
                    -8f at 50
                    8f at 100
                    -6f at 150
                    6f at 200
                    -3f at 250
                },
            )
        }
    }

    Box(
        modifier = modifier
            .offset {
                IntOffset(
                    x = shakeOffset.value.dp.roundToPx(),
                    y = 0,
                )
            }
            .border(
                width = 0.1.dp,
                color = colorTelli
                    .copy(
                        alpha = 0.3f
                    ),
                shape = boxShape,
            )
            .size(size.dp)
            .clip(boxShape)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(
                    color = colorKDB,
                ),
                onClick = {
                    isDropdownMenuVisible = true
                },
                onDoubleClick = {
                    shakeComponent()
                    playFromStart()
                },
                onLongClick = showSleepTimerDialog,
            )
    ) {
        albumArtBitmap?.let {
            Image(
                bitmap = it.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
            )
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
}