package com.bhaskar.tangle.data.persistence

import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.repository.SimilarityResult
import com.bhaskar.tangle.domain.repository.VectorStoreRepository
import kotlin.math.sqrt

class InMemoryVectorStoreRepository(private val embeddingDao: EmbeddingDao) : VectorStoreRepository {
    override suspend fun storeEmbedding(itemId: ItemId, vector: FloatArray, spaceId: SpaceId?) {
        embeddingDao.insert(EmbeddingEntity(itemId.value, vector, spaceId?.value))
    }

    override suspend fun findSimilar(vector: FloatArray, topK: Int, threshold: Float): List<SimilarityResult> {
        val allEmbeddings = embeddingDao.findAll()
        return allEmbeddings
            .map { SimilarityResult(ItemId(it.itemId), cosineSimilarity(vector, it.vector), it.spaceId?.let { id -> SpaceId(id) }) }
            .filter { it.score >= threshold }
            .sortedByDescending { it.score }
            .take(topK)
    }

    override suspend fun findSimilarWithinSpace(
        vector: FloatArray,
        spaceId: SpaceId,
        topK: Int
    ): List<SimilarityResult> {
        val allEmbeddings = embeddingDao.findAll()
        return allEmbeddings
            .filter { it.spaceId == spaceId.value }
            .map { SimilarityResult(ItemId(it.itemId), cosineSimilarity(vector, it.vector), it.spaceId?.let { id -> SpaceId(id) }) }
            .sortedByDescending { it.score }
            .take(topK)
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
