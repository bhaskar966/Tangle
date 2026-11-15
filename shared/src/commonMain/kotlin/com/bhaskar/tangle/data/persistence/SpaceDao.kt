package com.bhaskar.tangle.data.persistence

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SpaceDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(space: SpaceEntity)

    @Query("SELECT * FROM spaces WHERE id = :id")
    suspend fun getById(id: String): SpaceEntity?

    @Query("SELECT * FROM spaces")
    fun observeAll(): Flow<List<SpaceEntity>>

    @Query("DELETE FROM spaces WHERE id = :id")
    suspend fun deleteById(id: String)
}
