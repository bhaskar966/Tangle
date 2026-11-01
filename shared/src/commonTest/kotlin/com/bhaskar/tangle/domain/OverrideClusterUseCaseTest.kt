package com.bhaskar.tangle.domain

import com.bhaskar.tangle.domain.fakes.FakeItemRepository
import com.bhaskar.tangle.domain.fakes.FakeSpaceRepository
import com.bhaskar.tangle.domain.fakes.FakeVectorStoreRepository
import com.bhaskar.tangle.domain.inference.VectorEmbeddingClient
import com.bhaskar.tangle.domain.model.ClusterExplanation
import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.model.DecisionMethod
import com.bhaskar.tangle.domain.model.ExtractionStatus
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.Space
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.usecase.OverrideClusterUseCase
import com.bhaskar.tangle.domain.util.getCurrentInstant
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class OverrideClusterUseCaseTest {

    @Test
    fun override_updates_spaceId_and_decision_method_to_USER_MANUAL() = runBlocking {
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

    @Test
    fun override_invokes_injected_VectorEmbeddingClient_and_persists_vector() = runBlocking {
        val itemRepo = FakeItemRepository()
        val spaceRepo = FakeSpaceRepository()
        val vectorStore = FakeVectorStoreRepository()
        var embeddingCalls = 0
        val expectedVector = floatArrayOf(0.25f, 0.5f, 0.75f, 1.0f)
        val fakeEmbeddingClient = object : VectorEmbeddingClient {
            override suspend fun getEmbedding(text: String): FloatArray {
                embeddingCalls++
                return expectedVector
            }
        }

        val useCase = OverrideClusterUseCase(
            itemRepo = itemRepo,
            spaceRepo = spaceRepo,
            vectorStore = vectorStore,
            vectorEmbeddingClient = fakeEmbeddingClient
        )

        val item = Item(
            ItemId("item-emb-1"),
            ContentType.TEXT,
            "",
            "Flight to Tokyo Narita",
            ExtractionStatus.SUCCESS,
            getCurrentInstant(),
            SpaceId("space-1"),
            ClusterExplanation(emptyList(), 0.9f, DecisionMethod.DETERMINISTIC_SIMILARITY)
        )
        itemRepo.save(item)

        val newSpaceId = SpaceId("space-2")
        useCase.execute(item.id, newSpaceId)

        assertEquals(1, embeddingCalls)
        val stored = vectorStore.embeddings[item.id]
        assertNotNull(stored)
        assertContentEquals(expectedVector, stored.first)
        assertEquals(newSpaceId, stored.second)
    }

    @Test
    fun override_marks_target_Space_as_isUserCreated() = runBlocking {
        val itemRepo = FakeItemRepository()
        val spaceRepo = FakeSpaceRepository()
        val vectorStore = FakeVectorStoreRepository()

        val autoSpace = Space(
            id = SpaceId("space-auto"),
            name = "Auto Space",
            createdAt = getCurrentInstant(),
            itemCount = 0,
            isUserCreated = false
        )
        spaceRepo.save(autoSpace)

        val item = Item(
            id = ItemId("item-1"),
            contentType = ContentType.TEXT,
            rawStoragePath = "test.txt",
            extractedText = "Krakow flight LO3923",
            extractionStatus = ExtractionStatus.SUCCESS,
            capturedAt = getCurrentInstant(),
            spaceId = null,
            clusterExplanation = null
        )
        itemRepo.save(item)

        val useCase = OverrideClusterUseCase(itemRepo, spaceRepo, vectorStore)
        useCase.execute(item.id, autoSpace.id)

        val updatedSpace = spaceRepo.getById(autoSpace.id)!!
        assertTrue(updatedSpace.isUserCreated)
        assertEquals(1, updatedSpace.itemCount)

        val updatedItem = itemRepo.getById(item.id)!!
        assertEquals(DecisionMethod.USER_MANUAL, updatedItem.clusterExplanation?.decisionMethod)
    }
}
