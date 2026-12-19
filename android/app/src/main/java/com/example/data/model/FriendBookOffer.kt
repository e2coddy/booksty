package com.example.data.model

/** A book shown in a consented friend's shelf. Never accepts media object paths from UI. */
data class FriendBookOffer(
    val friendId: String,
    val sourceBookId: String,
    val title: String,
    val author: String,
    val isbn: String,
    val pages: Int,
    val from: String
)
