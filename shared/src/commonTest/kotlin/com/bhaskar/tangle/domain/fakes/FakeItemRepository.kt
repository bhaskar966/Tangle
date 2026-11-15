package com.bhaskar.tangle.domain.fakes

import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.repository.ItemRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

class FakeItemRepository : ItemRepository {
    private val items = mutableMapOf<ItemId, Item>()
    private val flow = MutableStateFlow<List<Item>>(emptyList())

    override suspend fun save(item: Item) {
        items[item.id] = item
        flow.value = items.values.toList()
    }

    override suspend fun update(item: Item) {
        items[item.id] = item
        flow.value = items.values.toList()
    }

    override fun observeAll(): Flow<List<Item>> = flow

    override suspend fun getAll(): List<Item> = items.values.toList()

    override suspend fun getById(id: ItemId): Item? = items[id]

    override suspend fun getBySpaceId(spaceId: SpaceId): List<Item> =
        items.values.filter { it.spaceId == spaceId }

    override suspend fun delete(id: ItemId) {
        items.remove(id)
        flow.value = items.values.toList()
    }

    override suspend fun searchDatabase(query: String): List<Item> = items.values.filter { item ->
        item.extractedText?.contains(query, ignoreCase = true) == true ||
        item.rawStoragePath.contains(query, ignoreCase = true) ||
        item.contentType.name.contains(query, ignoreCase = true) ||
        item.clusterExplanation?.matchedSignals?.any { "${it.label} ${it.detail}".contains(query, ignoreCase = true) } == true
    }
}
