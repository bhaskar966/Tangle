package com.bhaskar.tangle.data.persistence

import com.bhaskar.tangle.domain.repository.ChatRepository
import com.bhaskar.tangle.domain.repository.StoredChatMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class RoomChatRepository(
    private val chatDao: ChatDao
) : ChatRepository {

    override fun observeMessagesForSpace(spaceId: String): Flow<List<StoredChatMessage>> {
        return chatDao.getMessagesForSpace(spaceId)
            .map { entities ->
                entities.map { entity ->
                    StoredChatMessage(
                        id = entity.id,
                        spaceId = entity.spaceId,
                        text = entity.text,
                        isUser = entity.isUser,
                        createdAt = entity.createdAt
                    )
                }
            }
            .flowOn(Dispatchers.IO)
    }

    override suspend fun getAllMessages(): List<StoredChatMessage> = withContext(Dispatchers.IO) {
        chatDao.getAllMessages().map { entity ->
            StoredChatMessage(
                id = entity.id,
                spaceId = entity.spaceId,
                text = entity.text,
                isUser = entity.isUser,
                createdAt = entity.createdAt
            )
        }
    }

    override suspend fun insertMessage(message: StoredChatMessage) = withContext(Dispatchers.IO) {
        chatDao.insertMessage(
            ChatMessageEntity(
                id = message.id,
                spaceId = message.spaceId,
                text = message.text,
                isUser = message.isUser,
                createdAt = message.createdAt
            )
        )
    }

    override suspend fun deleteMessagesForSpace(spaceId: String) = withContext(Dispatchers.IO) {
        chatDao.deleteMessagesForSpace(spaceId)
    }

    override suspend fun clearAllMessages() = withContext(Dispatchers.IO) {
        chatDao.clearAllMessages()
    }
}
