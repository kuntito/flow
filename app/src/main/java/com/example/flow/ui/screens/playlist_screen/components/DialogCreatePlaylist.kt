package com.example.flow.ui.screens.playlist_screen.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.flow.ui.components.general.AppTextButton
import com.example.flow.ui.theme.colorAguero
import com.example.flow.ui.theme.colorDebit
import com.example.flow.ui.theme.colorIsco
import com.example.flow.ui.theme.colorSeaf
import com.example.flow.ui.theme.colorTelli
import com.example.flow.ui.theme.tsHush
import com.example.flow.ui.theme.tsOrion
import com.example.flow.ui.theme.tsTodd

@Composable
fun DialogCreatePlaylist(
    onDismiss: () -> Unit,
    onCreatePlaylist: (playlistName: String) -> Unit,
    allPlaylistNames: Set<String>,
) {
    var playlistName by remember { mutableStateOf("") }
    val shape = RoundedCornerShape(16.dp)
    val focusRequester = remember { FocusRequester() }

    val alreadyExists = playlistName.trim() in allPlaylistNames
    val canCreate = playlistName.isNotBlank() && !alreadyExists

    val alreadyExistsAlpha by animateFloatAsState(
        targetValue = if (alreadyExists) 1f else 0f,
        label = "alreadyExistsAlpha",
    )

    val handleCreatePlaylist = {
        playlistName.let {
            if (canCreate) {
                onCreatePlaylist(it)
                onDismiss()
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
    ) {
        val keyboard = LocalSoftwareKeyboardController.current

        LaunchedEffect(Unit) {
            focusRequester.requestFocus()
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .clip(shape = shape)
                .background(color = colorAguero)
                .padding(16.dp)
            ,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "already exists",
                    color = colorSeaf,
                    style = tsHush,
                    modifier = Modifier
                        .alpha(alreadyExistsAlpha),
                )
                TextField(
                    value = playlistName,
                    onValueChange = {
                        playlistName = it
                    },
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = colorTelli,
                        unfocusedIndicatorColor = colorTelli,
                    ),
                    placeholder = {
                        Text(
                            text = "name this joint..",
                            color = colorIsco,
                            style = tsOrion,
                        )
                    },
                    textStyle = tsOrion,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth(fraction = 0.75f)
                        .focusRequester(focusRequester)
                        .onFocusChanged {
                            if (it.isFocused) keyboard?.show()
                        }
                    ,
                )
            }
            Row(
                modifier = Modifier
                ,
            ) {
                AppTextButton(
                    text = "cancel",
                    color = colorDebit,
                    onClick = onDismiss
                )
                AppTextButton(
                    text = "create playlist",
                    color = colorTelli,
                    onClick = handleCreatePlaylist,
                    isClickable = canCreate,
                )
            }
        }
    }
}