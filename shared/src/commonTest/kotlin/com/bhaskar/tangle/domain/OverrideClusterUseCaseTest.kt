package com.bhaskar.tangle.domain

import com.bhaskar.tangle.domain.fakes.FakeItemRepository
import com.bhaskar.tangle.domain.model.ClusterExplanation
import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.model.DecisionMethod
import com.bhaskar.tangle.domain.model.ExtractionStatus
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.usecase.OverrideClusterUseCase
import com.bhaskar.tangle.domain.util.getCurrentInstant
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class OverrideClusterUseCaseTest {

    @Test
    fun `override updates spaceId and decision method to USER_MANUAL`() = runBlocking {
        val repo = FakeItemRepository()
        val useCase = OverrideClusterUseCase(repo)
        
        val item = Item(
            ItemId("item-1"), ContentType.TEXT, "", "Text", ExtractionStatus.SUCCESS, getCurrentInstant(), SpaceId("space-1"),
            ClusterExplanation(emptyList(), 0.9f, DecisionMethod.DETERMINISTIC_SIMILARITY)
        )
        repo.save(item)
        
        val newSpaceId = SpaceId("space-2")
        useCase.execute(item.id, newSpaceId)
        
        val updated = repo.getById(item.id)
        assertNotNull(updated)
        assertEquals(newSpaceId, updated.spaceId)
        assertEquals(DecisionMethod.USER_MANUAL, updated.clusterExplanation?.decisionMethod)
    }
}
