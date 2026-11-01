package com.bhaskar.tangle.data.persistence

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey val id: String,
    val spaceId: String,
    val text: String,
    val isUser: Boolean,
    val createdAt: Long
)
