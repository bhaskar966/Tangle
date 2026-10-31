package com.bhaskar.tangle.domain

import com.bhaskar.tangle.data.parsing.ContentExtractor
import com.bhaskar.tangle.data.parsing.ContentExtractorFactory
import com.bhaskar.tangle.data.parsing.ExtractedContent
import com.bhaskar.tangle.domain.fakes.FakeItemRepository
import com.bhaskar.tangle.domain.fakes.FakeSpaceRepository
import com.bhaskar.tangle.domain.fakes.FakeSuggestSpaceTool
import com.bhaskar.tangle.domain.fakes.FakeVectorStoreRepository
import com.bhaskar.tangle.domain.inference.VectorEmbeddingClient
import com.bhaskar.tangle.domain.inference.computeFallbackEmbedding
import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.model.ExtractionStatus
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.tools.AgentTool
import com.bhaskar.tangle.domain.tools.SuggestSpaceInput
import com.bhaskar.tangle.domain.tools.SuggestSpaceOutput
import com.bhaskar.tangle.domain.usecase.ClusterItemUseCase
import com.bhaskar.tangle.domain.usecase.ProcessItemUseCase
import com.bhaskar.tangle.domain.util.getCurrentInstant
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

class ProcessItemPipelineTest {

    @Test
    fun executeAndDrainPending_terminates_and_does_not_infinite_loop_if_clustering_throws() = runBlocking {
        val vectorStore = FakeVectorStoreRepository()
        val itemRepo = FakeItemRepository()
        val spaceRepo = FakeSpaceRepository()

        // Pre-populate a space so suggestSpaceTool is called and throws
        spaceRepo.save(
            com.bhaskar.tangle.domain.model.Space(
                id = com.bhaskar.tangle.domain.model.SpaceId("sp-1"),
                name = "Japan Trip",
                createdAt = getCurrentInstant(),
                itemCount = 0
            )
        )

        var toolAttempts = 0
        val throwingTool = object : AgentTool<SuggestSpaceInput, SuggestSpaceOutput> {
            override suspend fun execute(input: SuggestSpaceInput): SuggestSpaceOutput {
                toolAttempts++
                throw IllegalStateException("Simulated tool runtime failure")
            }
        }

        val clusterUseCase = ClusterItemUseCase(vectorStore, itemRepo, spaceRepo, throwingTool)
        val extractorFactory = object : ContentExtractorFactory {
            override fun getExtractor(contentType: ContentType) = object : ContentExtractor {
                override suspend fun extract(rawPath: String, contentType: ContentType) =
                    ExtractedContent("Japan Trip hotel note", emptyList(), null)
            }
        }
        val embeddingClient = object : VectorEmbeddingClient {
            override suspend fun getEmbedding(text: String) = computeFallbackEmbedding(text)
        }

        val processUseCase = ProcessItemUseCase(itemRepo, extractorFactory, embeddingClient, clusterUseCase)
        val itemId = ItemId("failing-item-1")
        itemRepo.save(
            Item(itemId, ContentType.TEXT, "note.txt", null, ExtractionStatus.PENDING, getCurrentInstant(), null, null)
        )

        // Must complete without hanging in an infinite retry loop
        withTimeout(3_000L.milliseconds) {
            processUseCase.executeAndDrainPending(itemId)
        }

        assertEquals(1, toolAttempts, "Failed item must only be attempted once per session, not retried infinitely")
        assertFalse(processUseCase.clusteringProgress.value.isClustering)
        assertTrue(itemId in processUseCase.clusteringProgress.value.completedItemIds)
    }

    @Test
    fun blank_extraction_flags_item_FAILED_without_clustering_and_manual_caption_recovers_it(): Unit = runBlocking {
        val vectorStore = FakeVectorStoreRepository()
        val itemRepo = FakeItemRepository()
        val spaceRepo = FakeSpaceRepository()
        val suggestTool = FakeSuggestSpaceTool(response = "none")
        val clusterUseCase = ClusterItemUseCase(vectorStore, itemRepo, spaceRepo, suggestTool)

        val blankExtractorFactory = object : ContentExtractorFactory {
            override fun getExtractor(contentType: ContentType) = object : ContentExtractor {
                override suspend fun extract(rawPath: String, contentType: ContentType) =
                    ExtractedContent(text = "   ", detectedEntities = emptyList(), detectedTimestamp = null)
            }
        }
        val embeddingClient = object : VectorEmbeddingClient {
            override suspend fun getEmbedding(text: String) = computeFallbackEmbedding(text)
        }

        val processUseCase = ProcessItemUseCase(itemRepo, blankExtractorFactory, embeddingClient, clusterUseCase)
        val itemId = ItemId("blank-image-1")
        itemRepo.save(
            Item(itemId, ContentType.IMAGE, "receipt.png", null, ExtractionStatus.PENDING, getCurrentInstant(), null, null)
        )

        processUseCase.execute(itemId)

        val failedItem = itemRepo.getById(itemId)!!
        assertEquals(ExtractionStatus.FAILED, failedItem.extractionStatus)
        assertNull(failedItem.spaceId)

        // Now user adds a manual caption -> item recovers to SUCCESS and gets clustered
        processUseCase.captionAndCluster(itemId, "AWS Cloud Server Billing Receipt Oct 12, 2026")

        val recoveredItem = itemRepo.getById(itemId)!!
        assertEquals(ExtractionStatus.SUCCESS, recoveredItem.extractionStatus)
        assertNotNull(recoveredItem.spaceId)
        assertNotNull(recoveredItem.clusterExplanation)
    }

    @Test
    fun resetClusterState_allows_orphaned_item_to_be_re_clustered_after_space_deletion() = runBlocking {
        val vectorStore = FakeVectorStoreRepository()
        val itemRepo = FakeItemRepository()
        val spaceRepo = FakeSpaceRepository()
        val suggestTool = FakeSuggestSpaceTool(response = "none")
        val clusterUseCase = ClusterItemUseCase(vectorStore, itemRepo, spaceRepo, suggestTool)

        val extractorFactory = object : ContentExtractorFactory {
            override fun getExtractor(contentType: ContentType) = object : ContentExtractor {
                override suspend fun extract(rawPath: String, contentType: ContentType) =
                    ExtractedContent("Tokyo Flight NH105 Dec 15, 2026", emptyList(), null)
            }
        }
        val embeddingClient = object : VectorEmbeddingClient {
            override suspend fun getEmbedding(text: String) = computeFallbackEmbedding(text)
        }

        val processUseCase = ProcessItemUseCase(itemRepo, extractorFactory, embeddingClient, clusterUseCase)
        val itemId = ItemId("recluster-1")
        itemRepo.save(
            Item(itemId, ContentType.TEXT, "flight.txt", null, ExtractionStatus.PENDING, getCurrentInstant(), null, null)
        )

        processUseCase.execute(itemId)
        val firstClustered = itemRepo.getById(itemId)!!
        val firstSpaceId = firstClustered.spaceId
        assertNotNull(firstSpaceId)

        // Simulate space deletion + resetClusterState
        spaceRepo.delete(firstSpaceId)
        processUseCase.resetClusterState(itemId)
        itemRepo.update(firstClustered.copy(spaceId = null, clusterExplanation = null))

        val resetItem = itemRepo.getById(itemId)!!
        assertFalse(processUseCase.isItemAlreadyClustered(resetItem))

        processUseCase.execute(itemId)
        val reclustered = itemRepo.getById(itemId)!!
        assertNotNull(reclustered.spaceId)
        kotlin.test.assertNotEquals(firstSpaceId, reclustered.spaceId)
    }
}
