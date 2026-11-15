package com.bhaskar.tangle.domain.fakes

import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.repository.SimilarityResult
import com.bhaskar.tangle.domain.repository.VectorStoreRepository

class FakeVectorStoreRepository : VectorStoreRepository {
    val embeddings = mutableMapOf<ItemId, Pair<FloatArray, SpaceId?>>()
    var similarResultsToReturn = listOf<SimilarityResult>()

    override suspend fun storeEmbedding(itemId: ItemId, vector: FloatArray, spaceId: SpaceId?) {
        embeddings[itemId] = vector to spaceId
    }

    override suspend fun upsertVector(itemId: ItemId, vector: FloatArray, spaceId: SpaceId?) {
        storeEmbedding(itemId, vector, spaceId)
    }

    override suspend fun getEmbedding(itemId: ItemId): FloatArray? {
        return embeddings[itemId]?.first?.copyOf()
    }

    override suspend fun removeVector(itemId: ItemId) {
        embeddings.remove(itemId)
    }

    override suspend fun clearAll() {
        embeddings.clear()
    }

    override suspend fun findSimilar(vector: FloatArray, topK: Int, threshold: Float): List<SimilarityResult> {
        return similarResultsToReturn
    }

    override suspend fun findSimilarWithinSpace(vector: FloatArray, spaceId: SpaceId, topK: Int): List<SimilarityResult> {
        return similarResultsToReturn.filter { it.spaceId == spaceId }
    }
}
