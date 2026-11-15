package com.bhaskar.tangle.data.persistence

import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.repository.SimilarityResult
import com.bhaskar.tangle.domain.repository.VectorStoreRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.sqrt

class InMemoryVectorStoreRepository(private val embeddingDao: EmbeddingDao) : VectorStoreRepository {
    private val mutex = Mutex()
    private val cache = mutableMapOf<String, EmbeddingEntity>()
    private var isHydrated = false

    private suspend fun ensureHydratedUnlocked() {
        if (!isHydrated) {
            val persisted = embeddingDao.findAll()
            cache.clear()
            for (entity in persisted) {
                cache[entity.itemId] = entity
            }
            isHydrated = true
        }
    }

    override suspend fun storeEmbedding(itemId: ItemId, vector: FloatArray, spaceId: SpaceId?) = withContext(Dispatchers.IO) {
        mutex.withLock {
            ensureHydratedUnlocked()
            val entity = EmbeddingEntity(
                itemId = itemId.value,
                vector = vector.copyOf(),
                spaceId = spaceId?.value
            )
            cache[itemId.value] = entity
            embeddingDao.insert(entity)
        }
    }

    override suspend fun upsertVector(itemId: ItemId, vector: FloatArray, spaceId: SpaceId?) {
        storeEmbedding(itemId, vector, spaceId)
    }

    override suspend fun getEmbedding(itemId: ItemId): FloatArray? = withContext(Dispatchers.IO) {
        mutex.withLock {
            ensureHydratedUnlocked()
            cache[itemId.value]?.vector?.copyOf()
        }
    }

    override suspend fun removeVector(itemId: ItemId) = withContext(Dispatchers.IO) {
        mutex.withLock {
            ensureHydratedUnlocked()
            cache.remove(itemId.value)
            embeddingDao.deleteByItemId(itemId.value)
        }
    }

    override suspend fun clearAll() = withContext(Dispatchers.IO) {
        mutex.withLock {
            cache.clear()
            isHydrated = true
            embeddingDao.deleteAll()
        }
    }

    override suspend fun findSimilar(vector: FloatArray, topK: Int, threshold: Float): List<SimilarityResult> {
        val allEmbeddings = withContext(Dispatchers.IO) {
            mutex.withLock {
                ensureHydratedUnlocked()
                cache.values.toList()
            }
        }
        return withContext(Dispatchers.Default) {
            allEmbeddings
                .map { SimilarityResult(ItemId(it.itemId), cosineSimilarity(vector, it.vector), it.spaceId?.let { id -> SpaceId(id) }) }
                .filter { it.score >= threshold }
                .sortedByDescending { it.score }
                .take(topK)
        }
    }

    override suspend fun findSimilarWithinSpace(
        vector: FloatArray,
        spaceId: SpaceId,
        topK: Int
    ): List<SimilarityResult> {
        val allEmbeddings = withContext(Dispatchers.IO) {
            mutex.withLock {
                ensureHydratedUnlocked()
                cache.values.toList()
            }
        }
        return withContext(Dispatchers.Default) {
            allEmbeddings
                .filter { it.spaceId == spaceId.value }
                .map { SimilarityResult(ItemId(it.itemId), cosineSimilarity(vector, it.vector), it.spaceId?.let { id -> SpaceId(id) }) }
                .sortedByDescending { it.score }
                .take(topK)
        }
    }

    private fun cosineSimilarity(v1: FloatArray, v2: FloatArray): Float {
        if (v1.size != v2.size) return 0f
        var dotProduct = 0f
        var norm1 = 0f
        var norm2 = 0f
        for (i in v1.indices) {
            dotProduct += v1[i] * v2[i]
            norm1 += v1[i] * v1[i]
            norm2 += v2[i] * v2[i]
        }
        return if (norm1 == 0f || norm2 == 0f) 0f else (dotProduct / (sqrt(norm1) * sqrt(norm2)))
    }
}
