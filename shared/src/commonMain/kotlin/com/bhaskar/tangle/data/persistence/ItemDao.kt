package com.bhaskar.tangle.data.persistence

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ItemDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: ItemEntity)

    @Query("SELECT * FROM items WHERE id = :id")
    suspend fun getById(id: String): ItemEntity?

    @Query("SELECT * FROM items")
    fun observeAll(): Flow<List<ItemEntity>>

    @Query("SELECT * FROM items")
    suspend fun getAll(): List<ItemEntity>

    @Query("SELECT * FROM items WHERE spaceId = :spaceId")
    suspend fun getBySpaceId(spaceId: String): List<ItemEntity>

    @Query("""
        SELECT * FROM items 
        WHERE (extractedText LIKE '%' || :query || '%' COLLATE NOCASE)
           OR (rawStoragePath LIKE '%' || :query || '%' COLLATE NOCASE)
           OR (matchedSignalsJson LIKE '%' || :query || '%' COLLATE NOCASE)
           OR (contentType LIKE '%' || :query || '%' COLLATE NOCASE)
        ORDER BY capturedAt DESC
    """)
    suspend fun searchDatabase(query: String): List<ItemEntity>

    @Query("DELETE FROM items WHERE id = :id")
    suspend fun deleteById(id: String)
}
