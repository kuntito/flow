package com.example.flow.data.remote.response_models

data class GetEarwormsResponse(
    val success: Boolean,
    val itemCount: Int?,
    val songs: List<SongWithUrl>?,
)