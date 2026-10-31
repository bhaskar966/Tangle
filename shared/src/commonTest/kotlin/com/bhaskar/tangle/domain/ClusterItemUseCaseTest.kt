package com.bhaskar.tangle.domain

import com.bhaskar.tangle.domain.fakes.FakeItemRepository
import com.bhaskar.tangle.domain.fakes.FakeSpaceRepository
import com.bhaskar.tangle.domain.fakes.FakeSuggestSpaceTool
import com.bhaskar.tangle.domain.fakes.FakeVectorStoreRepository
import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.model.DecisionMethod
import com.bhaskar.tangle.domain.model.ExtractionStatus
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.repository.SimilarityResult
import com.bhaskar.tangle.domain.usecase.ClusterItemUseCase
import com.bhaskar.tangle.domain.util.getCurrentInstant
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class ClusterItemUseCaseTest {

    @Test
    fun `high similarity match skips agent and auto-assigns space`() = runBlocking {
        val vectorStore = FakeVectorStoreRepository()
        val itemRepo = FakeItemRepository()
        val spaceRepo = FakeSpaceRepository()
        val suggestTool = FakeSuggestSpaceTool()
        
        val useCase = ClusterItemUseCase(vectorStore, itemRepo, spaceRepo, suggestTool)
        
        val spaceId = SpaceId("space-1")
        vectorStore.similarResultsToReturn = listOf(SimilarityResult(ItemId("old-item"), 0.9f, spaceId))
        
        val item = Item(ItemId("item-1"), ContentType.TEXT, "", "test", ExtractionStatus.SUCCESS, getCurrentInstant(), null, null)
        itemRepo.save(item)
        
        useCase.execute(item, FloatArray(0))
        
        val updated = itemRepo.getById(item.id)
        assertNotNull(updated)
        assertEquals(spaceId, updated.spaceId)
        assertEquals(DecisionMethod.DETERMINISTIC_SIMILARITY, updated.clusterExplanation?.decisionMethod)
    }

    @Test
    fun `ambiguous match calls agent`() = runBlocking {
        val vectorStore = FakeVectorStoreRepository()
        val itemRepo = FakeItemRepository()
        val spaceRepo = FakeSpaceRepository()
        val suggestTool = FakeSuggestSpaceTool(response = "none") // creates new space
        
        val useCase = ClusterItemUseCase(vectorStore, itemRepo, spaceRepo, suggestTool)
        
        vectorStore.similarResultsToReturn = listOf(SimilarityResult(ItemId("old-item"), 0.5f, SpaceId("space-1")))
        
        val item = Item(ItemId("item-1"), ContentType.TEXT, "", "test", ExtractionStatus.SUCCESS, getCurrentInstant(), null, null)
        itemRepo.save(item)
        
        useCase.execute(item, FloatArray(0))
        
        val updated = itemRepo.getById(item.id)
        assertNotNull(updated)
        assertNotNull(updated.spaceId)
        assertEquals(DecisionMethod.AGENT_JUDGMENT, updated.clusterExplanation?.decisionMethod)
    }

    @Test
    fun `signal extraction populates matchedSignals and derives space name`() = runBlocking {
        val vectorStore = FakeVectorStoreRepository()
        val itemRepo = FakeItemRepository()
        val spaceRepo = FakeSpaceRepository()
        val suggestTool = FakeSuggestSpaceTool(response = "none")
        val useCase = ClusterItemUseCase(vectorStore, itemRepo, spaceRepo, suggestTool)

        val item = Item(
            ItemId("item-sig"),
            ContentType.TEXT,
            "",
            "Flight to Tokyo on Dec 15, 2026 for Japan Trip",
            ExtractionStatus.SUCCESS,
            getCurrentInstant(),
            null,
            null
        )
        itemRepo.save(item)
        useCase.execute(item, FloatArray(0))

        val updated = itemRepo.getById(item.id)
        assertNotNull(updated?.clusterExplanation)
        kotlin.test.assertTrue(updated.clusterExplanation!!.matchedSignals.isNotEmpty())
        val createdSpace = spaceRepo.getById(updated.spaceId!!)
        assertNotNull(createdSpace)
        assertEquals(1, createdSpace.itemCount)
    }

    @Test
    fun `four sample items automatically cluster into two distinct spaces`() = runBlocking {
        val vectorStore = FakeVectorStoreRepository()
        val itemRepo = FakeItemRepository()
        val spaceRepo = FakeSpaceRepository()
        val suggestTool = FakeSuggestSpaceTool(response = "none")
        val useCase = ClusterItemUseCase(vectorStore, itemRepo, spaceRepo, suggestTool)

        val samples = listOf(
            "Japan Trip Flight Ticket: Tokyo Narita arrival on Dec 15, 2026. Airline: ANA Flight NH105. Confirmation #TK902.",
            "Shibuya Stream Hotel Tokyo booking confirmed for Dec 15, 2026 to Dec 20, 2026. Japan Trip itinerary & JR Rail Pass.",
            "AWS Cloud Infrastructure Invoice for Oct 12, 2026: EC2 and RDS database cluster hosting total $240.00.",
            "Cloud Server Billing Receipt Oct 12, 2026: Production Kubernetes & RDS database backup storage $85.00."
        )

        samples.forEachIndexed { idx, text ->
            val item = Item(
                ItemId("sample-$idx"),
                ContentType.TEXT,
                "",
                text,
                ExtractionStatus.SUCCESS,
                getCurrentInstant(),
                null,
                null
            )
            itemRepo.save(item)
            val emb = com.bhaskar.tangle.domain.inference.computeFallbackEmbedding(text)
            useCase.execute(item, emb)
        }

        val item0 = itemRepo.getById(ItemId("sample-0"))!!
        val item1 = itemRepo.getById(ItemId("sample-1"))!!
        val item2 = itemRepo.getById(ItemId("sample-2"))!!
        val item3 = itemRepo.getById(ItemId("sample-3"))!!

        assertNotNull(item0.spaceId)
        assertEquals(item0.spaceId, item1.spaceId)
        assertNotNull(item2.spaceId)
        assertEquals(item2.spaceId, item3.spaceId)
        kotlin.test.assertNotEquals(item0.spaceId, item2.spaceId)
    }

    @Test
    fun `already clustered items are not enqueued or processed repeatedly`() = runBlocking {
        val vectorStore = FakeVectorStoreRepository()
        val itemRepo = FakeItemRepository()
        val spaceRepo = FakeSpaceRepository()
        val suggestTool = FakeSuggestSpaceTool(response = "none")
        val clusterUseCase = ClusterItemUseCase(vectorStore, itemRepo, spaceRepo, suggestTool)

        val extractorFactory = object : com.bhaskar.tangle.data.parsing.ContentExtractorFactory {
            override fun getExtractor(contentType: ContentType) = object : com.bhaskar.tangle.data.parsing.ContentExtractor {
                override suspend fun extract(rawPath: String, contentType: ContentType) =
                    com.bhaskar.tangle.data.parsing.ExtractedContent("Tokyo Flight Dec 15, 2026", emptyList(), null)
            }
        }
        val embeddingClient = object : com.bhaskar.tangle.domain.inference.VectorEmbeddingClient {
            override suspend fun getEmbedding(text: String) =
                com.bhaskar.tangle.domain.inference.computeFallbackEmbedding(text)
        }

        val processUseCase = com.bhaskar.tangle.domain.usecase.ProcessItemUseCase(
            itemRepo, extractorFactory, embeddingClient, clusterUseCase
        )

        val itemId = ItemId("dedup-1")
        val pendingItem = Item(itemId, ContentType.TEXT, "dummy.txt", null, ExtractionStatus.PENDING, getCurrentInstant(), null, null)
        itemRepo.save(pendingItem)

        // First enqueue succeeds
        kotlin.test.assertTrue(processUseCase.tryEnqueue(itemId))
        // Duplicate enqueue while queued is rejected
        kotlin.test.assertFalse(processUseCase.tryEnqueue(itemId))

        processUseCase.execute(itemId)

        val clusteredItem = itemRepo.getById(itemId)!!
        kotlin.test.assertTrue(processUseCase.isItemAlreadyClustered(clusteredItem))
        // Enqueue after completion is rejected
        kotlin.test.assertFalse(processUseCase.tryEnqueue(itemId))
    }

    @Test
    fun `gibberish space like wedfwedf is ignored and unrelated neural embeddings are not merged`() = runBlocking {
        val vectorStore = FakeVectorStoreRepository()
        val itemRepo = FakeItemRepository()
        val spaceRepo = FakeSpaceRepository()
        // Even if suggestTool tries to return "wedfwedf", validSpaces filters it out
        val suggestTool = FakeSuggestSpaceTool(response = "wedfwedf")
        val useCase = ClusterItemUseCase(vectorStore, itemRepo, spaceRepo, suggestTool)

        val gibberishSpace = com.bhaskar.tangle.domain.model.Space(
            id = SpaceId("gibberish-id"),
            name = "wedfwedf",
            createdAt = getCurrentInstant(),
            itemCount = 0
        )
        spaceRepo.save(gibberishSpace)

        val tokyoItem = Item(
            ItemId("tokyo-1"),
            ContentType.TEXT,
            "",
            "Shibuya Stream Hotel Tokyo booking confirmed for Dec 15, 2026.",
            ExtractionStatus.SUCCESS,
            getCurrentInstant(),
            null,
            null
        )
        itemRepo.save(tokyoItem)
        val neuralEmb1 = FloatArray(768) { 0.03f }
        useCase.execute(tokyoItem, neuralEmb1)

        val clusteredTokyo = itemRepo.getById(tokyoItem.id)!!
        assertNotNull(clusteredTokyo.spaceId)
        kotlin.test.assertNotEquals(gibberishSpace.id, clusteredTokyo.spaceId)

        // Now add an unrelated Cloud Billing item whose neural cosine similarity is 0.65f (< 0.72f minCandidateSimilarity)
        vectorStore.similarResultsToReturn = listOf(
            SimilarityResult(tokyoItem.id, 0.65f, clusteredTokyo.spaceId)
        )
        val cloudItem = Item(
            ItemId("cloud-1"),
            ContentType.TEXT,
            "",
            "Cloud Server Billing Receipt Oct 12, 2026: Kubernetes backup storage $85.00.",
            ExtractionStatus.SUCCESS,
            getCurrentInstant(),
            null,
            null
        )
        itemRepo.save(cloudItem)
        val neuralEmb2 = FloatArray(768) { -0.03f }
        useCase.execute(cloudItem, neuralEmb2)

        val clusteredCloud = itemRepo.getById(cloudItem.id)!!
        assertNotNull(clusteredCloud.spaceId)
        kotlin.test.assertNotEquals(gibberishSpace.id, clusteredCloud.spaceId)
        kotlin.test.assertNotEquals(clusteredTokyo.spaceId, clusteredCloud.spaceId)
    }

    @Test
    fun `isMeaningfulCategoryName distinguishes valid category names from gibberish`() {
        val useCase = ClusterItemUseCase(
            FakeVectorStoreRepository(),
            FakeItemRepository(),
            FakeSpaceRepository(),
            FakeSuggestSpaceTool()
        )
        // Valid category names
        kotlin.test.assertTrue(useCase.isMeaningfulCategoryName("Japan Trip"))
        kotlin.test.assertTrue(useCase.isMeaningfulCategoryName("AWS Cloud Billing"))
        kotlin.test.assertTrue(useCase.isMeaningfulCategoryName("Finance"))
        kotlin.test.assertTrue(useCase.isMeaningfulCategoryName("AI"))
        kotlin.test.assertTrue(useCase.isMeaningfulCategoryName("Q4 Tax Receipts"))

        // Gibberish or reserved invalid names
        kotlin.test.assertFalse(useCase.isMeaningfulCategoryName("wedfwedf"))
        kotlin.test.assertFalse(useCase.isMeaningfulCategoryName("asdfgh"))
        kotlin.test.assertFalse(useCase.isMeaningfulCategoryName("qwerty"))
        kotlin.test.assertFalse(useCase.isMeaningfulCategoryName("ababab"))
        kotlin.test.assertFalse(useCase.isMeaningfulCategoryName("none"))
        kotlin.test.assertFalse(useCase.isMeaningfulCategoryName("unsorted"))
        kotlin.test.assertFalse(useCase.isMeaningfulCategoryName("   "))
        kotlin.test.assertFalse(useCase.isMeaningfulCategoryName("12345"))
    }
}
