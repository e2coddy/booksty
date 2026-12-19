package com.example.data.model

import java.util.UUID

/** Pure, testable validation for independent copies of friends' saved spine files. */
object FriendMediaPaths {
    private val id = Regex("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")
    private val photo = Regex("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}\\.jpg")
    fun sourceBelongsTo(path: String, friendId: String, sourceBookId: String): Boolean {
        if(!id.matches(friendId) || !id.matches(sourceBookId)) return false
        val parts=path.split('/')
        return parts.size==3 && parts[0]==friendId && parts[1]==sourceBookId && photo.matches(parts[2])
    }
    fun copyDestination(account: String, targetBookId: String, sourcePath: String): String {
        require(id.matches(account) && id.matches(targetBookId))
        require(sourcePath.split('/').size==3 && photo.matches(sourcePath.substringAfterLast('/')))
        val copiedId=UUID.nameUUIDFromBytes("booksty-copy:$account:$targetBookId:$sourcePath".toByteArray(Charsets.UTF_8))
        return "$account/$targetBookId/$copiedId.jpg"
    }
}
