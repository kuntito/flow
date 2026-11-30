package com.example.flow.ui.screens.playlist_screen.models

import com.example.flow.data.models.AppEvent
import com.example.flow.data.models.Song

sealed interface PlaylistEvent: AppEvent {
    data class OnAddPlayNext(
        val song: Song,
    ): PlaylistEvent

    data class OnAddPlayLater(
        val song: Song
    ): PlaylistEvent

    // TODO make the add-to-playlist snackbar global.
    //  add to playlist can be called anywhere a song is shown,
    //  and it sends an event that shows a snackbar.
    //  .
    //  right now, only specific screens consume that event.
    //  it should be handled once, globally,
    //  so the snackbar shows whenever a playlist gets a song, whatever the screen.
    //  .
    //  not trivial, attempt if there's time.`
    data class OnAddToPlaylist(
        val song: Song,
        val playlistName: String,
    ): PlaylistEvent

    data class OnAddAndExcludeAbove(
        val song: Song,
        val noOfExcluded: Int,
    ): PlaylistEvent
}