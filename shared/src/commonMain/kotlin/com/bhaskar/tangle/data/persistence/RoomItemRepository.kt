package com.bhaskar.tangle.data.persistence

import com.bhaskar.tangle.domain.model.*
import com.bhaskar.tangle.domain.repository.ItemRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.Instant

class RoomItemRepository(private val itemDao: ItemDao) : ItemRepository {
    override suspend fun save(item: Item) {
        itemDao.insert(item.toEntity())
    }

    override suspend fun update(item: Item) {
        itemDao.insert(item.toEntity())
    }

    override fun observeAll(): Flow<List<Item>> {
        return itemDao.observeAll().map { list -> list.map { it.toDomain() } }
    }

    override suspend fun getById(id: ItemId): Item? {
        return itemDao.getById(id.value)?.toDomain()
    }

    override suspend fun getBySpaceId(spaceId: SpaceId): List<Item> {
        return itemDao.getBySpaceId(spaceId.value).map { it.toDomain() }
    }

    override suspend fun delete(id: ItemId) {
        itemDao.deleteById(id.value)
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
        )
    }
}
