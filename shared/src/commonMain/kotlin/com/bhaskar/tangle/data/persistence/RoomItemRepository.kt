package com.bhaskar.tangle.data.persistence

import com.bhaskar.tangle.domain.model.ClusterExplanation
import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.model.DecisionMethod
import com.bhaskar.tangle.domain.model.ExtractionStatus
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.MatchedSignal
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.repository.ItemRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlin.time.Instant

class RoomItemRepository(private val itemDao: ItemDao) : ItemRepository {
    override suspend fun save(item: Item) = withContext(Dispatchers.IO) {
        itemDao.insert(item.toEntity())
    }

    override suspend fun update(item: Item) = withContext(Dispatchers.IO) {
        itemDao.insert(item.toEntity())
    }

    override fun observeAll(): Flow<List<Item>> {
        return itemDao.observeAll()
            .map { list -> list.map { it.toDomain() } }
            .flowOn(Dispatchers.IO)
    }

    override suspend fun getAll(): List<Item> = withContext(Dispatchers.IO) {
        itemDao.getAll().map { it.toDomain() }
    }

    override suspend fun getById(id: ItemId): Item? = withContext(Dispatchers.IO) {
        itemDao.getById(id.value)?.toDomain()
    }

    override suspend fun getBySpaceId(spaceId: SpaceId): List<Item> = withContext(Dispatchers.IO) {
        itemDao.getBySpaceId(spaceId.value).map { it.toDomain() }
    }

    override suspend fun delete(id: ItemId) = withContext(Dispatchers.IO) {
        itemDao.deleteById(id.value)
    }

    override suspend fun searchDatabase(query: String): List<Item> = withContext(Dispatchers.IO) {
        itemDao.searchDatabase(query).map { it.toDomain() }
    }

    private fun Item.toEntity(): ItemEntity {
        val signalsString = clusterExplanation?.matchedSignals?.joinToString(";;") { "${it.label}|${it.detail}" }
        return ItemEntity(
            id = id.value,
            contentType = contentType.name,
            rawStoragePath = rawStoragePath,
            extractedText = extractedText,
            extractionStatus = extractionStatus.name,
            capturedAt = capturedAt.toEpochMilliseconds(),
            spaceId = spaceId?.value,
            decisionMethod = clusterExplanation?.decisionMethod?.name,
            similarityScore = clusterExplanation?.similarityScore,
            matchedSignalsJson = signalsString
        )
    }

    private fun ItemEntity.toDomain(): Item {
        val explanation = if (decisionMethod != null) {
            val delimiter = if (matchedSignalsJson?.contains(";;") == true) ";;" else ","
            val signals = matchedSignalsJson?.split(delimiter)?.filter { it.isNotEmpty() }?.mapNotNull {
                val parts = it.split("|", limit = 2)
                if (parts.size == 2) MatchedSignal(parts[0], parts[1]) else null
            } ?: emptyList()

            ClusterExplanation(
                matchedSignals = signals,
                similarityScore = similarityScore,
                decisionMethod = DecisionMethod.valueOf(decisionMethod)
            )
        } else null

        return Item(
            id = ItemId(id),
            contentType = ContentType.valueOf(contentType),
            rawStoragePath = rawStoragePath,
            extractedText = extractedText,
            extractionStatus = ExtractionStatus.valueOf(extractionStatus),
            capturedAt = Instant.fromEpochMilliseconds(capturedAt),
            spaceId = spaceId?.let { SpaceId(it) },
            clusterExplanation = explanation
        ).also { item ->
            // Precompute derived presentation fields on Dispatchers.IO before emitting to UI flows.
            item.presentation
        }
    }
}
