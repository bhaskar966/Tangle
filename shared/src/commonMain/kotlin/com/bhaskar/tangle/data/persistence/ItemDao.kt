package com.bhaskar.tangle.data.persistence

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface ItemDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: ItemEntity)

    @Query("SELECT * FROM items WHERE id = :id")
    suspend fun getById(id: String): ItemEntity?

    @Query("SELECT * FROM items")
    fun observeAll(): kotlinx.coroutines.flow.Flow<List<ItemEntity>>

    @Query("SELECT * FROM items WHERE spaceId = :spaceId")
    suspend fun getBySpaceId(spaceId: String): List<ItemEntity>

    @Query("DELETE FROM items WHERE id = :id")
    suspend fun deleteById(id: String)
}
