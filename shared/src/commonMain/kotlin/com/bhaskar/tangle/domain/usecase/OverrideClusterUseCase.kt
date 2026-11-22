package com.bhaskar.tangle.domain.usecase

import com.bhaskar.tangle.domain.inference.VectorEmbeddingClient
import com.bhaskar.tangle.domain.inference.computeFallbackEmbedding
import com.bhaskar.tangle.domain.model.ClusterExplanation
import com.bhaskar.tangle.domain.model.DecisionMethod
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.MatchedSignal
import com.bhaskar.tangle.domain.model.SHORTCUT_ACTION_SIGNAL_LABEL
import com.bhaskar.tangle.domain.model.SHORTCUT_SCANNED_SIGNAL_LABEL
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.repository.ItemRepository
import com.bhaskar.tangle.domain.repository.SpaceRepository
import com.bhaskar.tangle.domain.repository.VectorStoreRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

class OverrideClusterUseCase(
    private val itemRepo: ItemRepository,
    private val spaceRepo: SpaceRepository? = null,
    private val vectorStore: VectorStoreRepository? = null,
    private val vectorEmbeddingClient: VectorEmbeddingClient? = null
) {
    suspend fun execute(itemId: ItemId, targetSpaceId: SpaceId?) = withContext(Dispatchers.IO) {
        val item = itemRepo.getById(itemId) ?: return@withContext
        val oldSpaceId = item.spaceId
        val targetName = targetSpaceId?.let { spaceRepo?.getById(it)?.name } ?: "Unsorted"
        val preservedShortcuts = item.clusterExplanation?.matchedSignals.orEmpty().filter {
            it.label == SHORTCUT_SCANNED_SIGNAL_LABEL || it.label == SHORTCUT_ACTION_SIGNAL_LABEL
        }
        val explanation = (item.clusterExplanation ?: ClusterExplanation(emptyList(), null, DecisionMethod.USER_MANUAL)).copy(
            matchedSignals = listOf(MatchedSignal("Manual Override", "Assigned to $targetName")) + preservedShortcuts,
            decisionMethod = DecisionMethod.USER_MANUAL
        )
        val updatedItem = item.copy(
            spaceId = targetSpaceId,
            clusterExplanation = explanation
        )
        itemRepo.update(updatedItem)
        item.extractedText?.let { text ->
            val embedding = try {
                vectorEmbeddingClient?.getEmbedding(text) ?: withContext(Dispatchers.Default) { computeFallbackEmbedding(text) }
            } catch (_: Throwable) {
                withContext(Dispatchers.Default) { computeFallbackEmbedding(text) }
            }
            vectorStore?.storeEmbedding(itemId, embedding, targetSpaceId)
        }
        syncSpaceCount(oldSpaceId, markUserCreated = false)
        syncSpaceCount(targetSpaceId, markUserCreated = true)
    }

    private suspend fun syncSpaceCount(spaceId: SpaceId?, markUserCreated: Boolean) {
        if (spaceId == null || spaceRepo == null) return
        val space = spaceRepo.getById(spaceId) ?: return
        val count = itemRepo.getBySpaceId(spaceId).size
        spaceRepo.update(
            space.copy(
                itemCount = count,
                isUserCreated = space.isUserCreated || markUserCreated
            )
        )
    }
}
