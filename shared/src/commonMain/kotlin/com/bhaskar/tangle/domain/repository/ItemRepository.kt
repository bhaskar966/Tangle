package com.bhaskar.tangle.domain.repository

import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.SpaceId
import kotlinx.coroutines.flow.Flow

interface ItemRepository {
    suspend fun save(item: Item)
    suspend fun update(item: Item)
    fun observeAll(): Flow<List<Item>>
    suspend fun getById(id: ItemId): Item?
    suspend fun getBySpaceId(spaceId: SpaceId): List<Item>
    suspend fun delete(id: ItemId)
    suspend fun getAll(): List<Item>
    suspend fun searchDatabase(query: String): List<Item>
}
