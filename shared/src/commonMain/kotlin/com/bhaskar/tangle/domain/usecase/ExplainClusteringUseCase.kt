package com.bhaskar.tangle.domain.usecase

import com.bhaskar.tangle.domain.model.ClusterExplanation
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.repository.ItemRepository

class ExplainClusteringUseCase(private val itemRepo: ItemRepository) {
    suspend fun execute(itemId: ItemId): ClusterExplanation? {
        val item = itemRepo.getById(itemId)
        return item?.clusterExplanation
    }
}
