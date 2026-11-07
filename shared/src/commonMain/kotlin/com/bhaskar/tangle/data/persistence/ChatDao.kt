package com.bhaskar.tangle.data.persistence

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_messages WHERE spaceId = :spaceId ORDER BY createdAt ASC")
    fun getMessagesForSpace(spaceId: String): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages ORDER BY createdAt ASC")
    suspend fun getAllMessages(): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessageEntity)

    @Query("DELETE FROM chat_messages WHERE spaceId = :spaceId")
    suspend fun deleteMessagesForSpace(spaceId: String)

    @Query("DELETE FROM chat_messages")
    suspend fun clearAllMessages()
}
