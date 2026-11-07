package com.bhaskar.tangle.domain.repository

import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.SpaceId

interface VectorStoreRepository {
    suspend fun storeEmbedding(itemId: ItemId, vector: FloatArray, spaceId: SpaceId?)
    suspend fun upsertVector(itemId: ItemId, vector: FloatArray, spaceId: SpaceId? = null) {
        storeEmbedding(itemId, vector, spaceId)
    }
    suspend fun getEmbedding(itemId: ItemId): FloatArray? = null
    suspend fun removeVector(itemId: ItemId) {}
    suspend fun clearAll() {}
    suspend fun findSimilar(vector: FloatArray, topK: Int, threshold: Float): List<SimilarityResult>
    suspend fun findSimilarWithinSpace(vector: FloatArray, spaceId: SpaceId, topK: Int): List<SimilarityResult>
}
