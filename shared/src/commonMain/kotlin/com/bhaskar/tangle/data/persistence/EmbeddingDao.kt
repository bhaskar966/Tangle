package com.bhaskar.tangle.data.persistence

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface EmbeddingDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(embedding: EmbeddingEntity)

    @Query("SELECT * FROM embeddings")
    suspend fun findAll(): List<EmbeddingEntity>

    @Query("DELETE FROM embeddings WHERE itemId = :itemId")
    suspend fun deleteByItemId(itemId: String)

    @Query("DELETE FROM embeddings")
    suspend fun deleteAll()
}
