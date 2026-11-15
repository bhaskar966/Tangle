package com.bhaskar.tangle.domain.repository

import com.bhaskar.tangle.domain.model.Space
import com.bhaskar.tangle.domain.model.SpaceId
import kotlinx.coroutines.flow.Flow

interface SpaceRepository {
    suspend fun save(space: Space)
    suspend fun update(space: Space)
    fun observeAll(): Flow<List<Space>>
    suspend fun getById(id: SpaceId): Space?
    suspend fun delete(id: SpaceId)
    suspend fun getAll(): List<Space>
}
