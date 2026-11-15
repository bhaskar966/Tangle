package com.bhaskar.tangle.domain.usecase

import com.bhaskar.tangle.domain.model.ClusterExplanation
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.repository.ItemRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

class ExplainClusteringUseCase(private val itemRepo: ItemRepository) {
    suspend fun execute(itemId: ItemId): ClusterExplanation? = withContext(Dispatchers.IO) {
        val item = itemRepo.getById(itemId)
        item?.clusterExplanation
    }
}
