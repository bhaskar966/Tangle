package com.bhaskar.tangle.domain.repository

import kotlinx.coroutines.flow.Flow

data class StoredChatMessage(
    val id: String,
    val spaceId: String,
    val text: String,
    val isUser: Boolean,
    val createdAt: Long
)

interface ChatRepository {
    fun observeMessagesForSpace(spaceId: String): Flow<List<StoredChatMessage>>
    suspend fun getAllMessages(): List<StoredChatMessage>
    suspend fun insertMessage(message: StoredChatMessage)
    suspend fun deleteMessagesForSpace(spaceId: String)
    suspend fun clearAllMessages()
}
