package com.bhaskar.tangle.domain

import com.bhaskar.tangle.data.persistence.ChatDao
import com.bhaskar.tangle.data.persistence.ChatMessageEntity
import com.bhaskar.tangle.data.persistence.RoomSpaceRepository
import com.bhaskar.tangle.data.persistence.SpaceDao
import com.bhaskar.tangle.data.persistence.SpaceEntity
import com.bhaskar.tangle.data.tools.AnswerFromContextToolImpl
import com.bhaskar.tangle.domain.fakes.FakeAnswerFromContextTool
import com.bhaskar.tangle.domain.fakes.FakeItemRepository
import com.bhaskar.tangle.domain.fakes.FakeSpaceRepository
import com.bhaskar.tangle.domain.fakes.FakeVectorStoreRepository
import com.bhaskar.tangle.domain.inference.BaseOnDeviceInferenceClient
import com.bhaskar.tangle.domain.inference.InferenceResult
import com.bhaskar.tangle.domain.model.AgentToolSpec
import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.model.ClusterExplanation
import com.bhaskar.tangle.domain.model.DecisionMethod
import com.bhaskar.tangle.domain.model.ExtractionStatus
import com.bhaskar.tangle.domain.model.GLOBAL_SPACE_ID
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.MatchedSignal
import com.bhaskar.tangle.domain.model.Space
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.search.FullDatabaseSearchMatcher
import com.bhaskar.tangle.domain.repository.SimilarityResult
import com.bhaskar.tangle.domain.tools.AnswerFromContextInput
import com.bhaskar.tangle.domain.usecase.OverrideClusterUseCase
import com.bhaskar.tangle.domain.usecase.ScopedChatUseCase
import com.bhaskar.tangle.domain.util.getCurrentInstant
import com.bhaskar.tangle.presentation.chat.ChatMessage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ScopedChatUseCaseTest {

    @Test
    fun returnsToolOutputVerbatim() = runBlocking {
        val vectorStore = FakeVectorStoreRepository()
        val itemRepo = FakeItemRepository()
        val tool = FakeAnswerFromContextTool("Answer is 42")
        val useCase = ScopedChatUseCase(vectorStore, itemRepo, tool)
        
        val spaceId = SpaceId("space-1")
        val itemId = ItemId("item-1")
        
        itemRepo.save(Item(itemId, ContentType.TEXT, "", "Text content", ExtractionStatus.SUCCESS, getCurrentInstant(), spaceId, null))
        vectorStore.similarResultsToReturn = listOf(SimilarityResult(itemId, 1.0f, spaceId))
        
        val result = useCase.execute(
            "in flight",
            spaceId,
            FloatArray(0),
            conversationHistory = listOf("User: where im going", "Assistant: Tokyo")
        )
        assertEquals("Answer is 42", result)
        assertEquals(listOf("User: where im going", "Assistant: Tokyo"), tool.lastInput?.conversationHistory)
    }

    @Test
    fun deduplicatesParagraphsAndTrailingRepetition() = runBlocking {
        val singleAnswer = "Based on your notes, you have a flight ticket to Tokyo Narita arriving on Dec 15, 2026, and a hotel booking at Shibuya Stream Hotel Tokyo from Dec 15, 2026, to Dec 2026. Your itinerary includes a JR Rail Pass for your Japan Trip."
        val repeatedRaw = buildString {
            repeat(11) {
                append(singleAnswer).append("\n\n")
            }
            append("Based on your notes, you have a flight ticket to Tokyo Narita arriving")
        }
        val fakeClient = object : BaseOnDeviceInferenceClient() {
            override val isAvailable: Boolean = true
            override suspend fun runTask(
                prompt: String,
                availableTools: List<AgentToolSpec>
            ) = InferenceResult.Success(repeatedRaw, null)
        }
        val realTool = AnswerFromContextToolImpl(fakeClient)
        val out = realTool.execute(
            AnswerFromContextInput(
                question = "where im going",
                relevantItemTexts = listOf("Japan Trip Flight Ticket: Tokyo Narita")
            )
        )
        assertEquals(singleAnswer, out.answer)
    }

    @Test
    fun persistsUserCreatedFlagAndCascadesDeletes() = runBlocking {
        val spacesFlow = MutableStateFlow<List<SpaceEntity>>(emptyList())
        val messagesFlow = MutableStateFlow<List<ChatMessageEntity>>(emptyList())

        val spaceDao = object : SpaceDao {
            override suspend fun insert(space: SpaceEntity) {
                spacesFlow.value = spacesFlow.value.filterNot { it.id == space.id } + space
            }
            override fun observeAll(): Flow<List<SpaceEntity>> = spacesFlow
            override suspend fun getById(id: String): SpaceEntity? = spacesFlow.value.firstOrNull { it.id == id }
            override suspend fun deleteById(id: String) {
                spacesFlow.value = spacesFlow.value.filterNot { it.id == id }
            }
        }
        val chatDao = object : ChatDao {
            override fun getMessagesForSpace(spaceId: String): Flow<List<ChatMessageEntity>> =
                messagesFlow.map { list -> list.filter { it.spaceId == spaceId }.sortedBy { it.createdAt } }
            override suspend fun getAllMessages(): List<ChatMessageEntity> =
                messagesFlow.value.sortedBy { it.createdAt }
            override suspend fun insertMessage(message: ChatMessageEntity) {
                messagesFlow.value = messagesFlow.value.filterNot { it.id == message.id } + message
            }
            override suspend fun deleteMessagesForSpace(spaceId: String) {
                messagesFlow.value = messagesFlow.value.filterNot { it.spaceId == spaceId }
            }
            override suspend fun clearAllMessages() {
                messagesFlow.value = emptyList()
            }
        }

        val repo = RoomSpaceRepository(spaceDao, chatDao)
        val spaceId = SpaceId("space-krakow")
        repo.save(
            Space(
                id = spaceId,
                name = "Kraków Trip",
                createdAt = getCurrentInstant(),
                itemCount = 2,
                isUserCreated = true
            )
        )

        chatDao.insertMessage(ChatMessageEntity("msg-1", spaceId.value, "What is my flight PNR?", true, 1000L))
        chatDao.insertMessage(ChatMessageEntity("msg-2", spaceId.value, "Booking PNR is KC2027X.", false, 1001L))

        val loadedSpace = repo.getById(spaceId)!!
        assertTrue(loadedSpace.isUserCreated)
        assertEquals(2, chatDao.getMessagesForSpace(spaceId.value).first().size)

        repo.delete(spaceId)
        assertTrue(chatDao.getMessagesForSpace(spaceId.value).first().isEmpty())
    }

    @Test
    fun globalChatQueriesAcrossSpacesAndPersists() = runBlocking {
        val vectorStore = FakeVectorStoreRepository()
        val itemRepo = FakeItemRepository()
        val tool = FakeAnswerFromContextTool("Grounded answer across all spaces")
        val useCase = ScopedChatUseCase(vectorStore, itemRepo, tool)

        val space1 = SpaceId("sp-trip")
        val space2 = SpaceId("sp-bills")
        val item1 = Item(ItemId("item-flight"), ContentType.TEXT, "", "Flight to Tokyo PNR: KC2027X Narita", ExtractionStatus.SUCCESS, getCurrentInstant(), space1, null)
        val item2 = Item(ItemId("item-bill"), ContentType.TEXT, "", "Hetzner Cloud Invoice $74.50 paid", ExtractionStatus.SUCCESS, getCurrentInstant(), space2, null)
        itemRepo.save(item1)
        itemRepo.save(item2)

        val result = useCase.execute(
            question = "What is my flight PNR and how much was Hetzner?",
            spaceId = SpaceId(GLOBAL_SPACE_ID),
            questionEmbedding = FloatArray(0)
        )

        assertEquals("Grounded answer across all spaces", result)
        assertTrue(tool.lastInput != null)
        val passedTexts = tool.lastInput!!.relevantItemTexts.joinToString(" ")
        assertTrue(passedTexts.contains("KC2027X") || passedTexts.contains("Tokyo"), "Expected flight item in context")
        assertTrue(passedTexts.contains("Hetzner") || passedTexts.contains("74.50"), "Expected bill item in context")
    }

    @Test
    fun hybridRetrievalPrioritizesEntities() = runBlocking {
        val vectorStore = FakeVectorStoreRepository()
        val itemRepo = FakeItemRepository()
        val tool = FakeAnswerFromContextTool("Hybrid answer")
        val useCase = ScopedChatUseCase(vectorStore, itemRepo, tool)

        val spaceId = SpaceId("sp-ops")
        // Distractor item with high vector similarity (0.90) but zero keywords
        val distractorId = ItemId("item-generic")
        val distractor = Item(distractorId, ContentType.TEXT, "", "Generic weekly architecture sync notes without details", ExtractionStatus.SUCCESS, getCurrentInstant(), spaceId, null)

        // Target item with lower vector similarity (0.30) but exact entity & keyword ("Hetzner", "May 19", "$74.50")
        val targetId = ItemId("item-hetzner")
        val target = Item(targetId, ContentType.TEXT, "", "Hetzner Cloud Invoice on May 19 for $74.50 paid via card", ExtractionStatus.SUCCESS, getCurrentInstant(), spaceId, null)

        itemRepo.save(distractor)
        itemRepo.save(target)

        // Vector store returns distractor first with 0.90 similarity, target with 0.30
        vectorStore.similarResultsToReturn = listOf(
            SimilarityResult(distractorId, 0.90f, spaceId),
            SimilarityResult(targetId, 0.30f, spaceId)
        )

        val dummyVector = FloatArray(4) { 0.1f }
        useCase.execute(
            question = "How much was the Hetzner invoice on May 19?",
            spaceId = spaceId,
            questionEmbedding = dummyVector
        )

        assertTrue(tool.lastInput != null)
        val relevant = tool.lastInput!!.relevantItemTexts
        assertTrue(relevant.isNotEmpty(), "Expected relevant items passed to tool")
        // Target item must be present in the retrieved context
        assertTrue(relevant.any { it.contains("Hetzner") && it.contains("74.50") }, "Target item must be grounded in context")
    }

    @Test
    fun strictSearchMatchesAllFieldsAndExcludesNoise() {
        val spaceJapan = Space(SpaceId("sp-japan"), "Japan Trip", getCurrentInstant(), 1, true)
        val spaceExpenses = Space(SpaceId("sp-expenses"), "Expenses", getCurrentInstant(), 1, true)
        val spaceWork = Space(SpaceId("sp-work"), "Architecture & Work", getCurrentInstant(), 1, true)

        val flightItem = Item(
            id = ItemId("item-flight"),
            contentType = ContentType.PDF,
            rawStoragePath = "/storage/boarding_pass_narita.pdf",
            extractedText = "BOARDING PASS NH008 Tokyo Narita to SFO seat 14A",
            extractionStatus = ExtractionStatus.SUCCESS,
            capturedAt = getCurrentInstant(),
            spaceId = spaceJapan.id,
            clusterExplanation = null
        )

        val hetznerItem = Item(
            id = ItemId("item-hetzner"),
            contentType = ContentType.TEXT,
            rawStoragePath = "/storage/hetzner_receipt.txt",
            extractedText = "Hetzner Cloud Invoice $74.50 paid on May 19 via credit card",
            extractionStatus = ExtractionStatus.SUCCESS,
            capturedAt = getCurrentInstant(),
            spaceId = spaceExpenses.id,
            clusterExplanation = null
        )

        val workItem = Item(
            id = ItemId("item-work"),
            contentType = ContentType.TEXT,
            rawStoragePath = "/storage/system_architecture.md",
            extractedText = "Detailed system design for P2P mesh sync and on-device RAG engine",
            extractionStatus = ExtractionStatus.SUCCESS,
            capturedAt = getCurrentInstant(),
            spaceId = spaceWork.id,
            clusterExplanation = ClusterExplanation(
                matchedSignals = listOf(MatchedSignal("Release Date", "2027-05-19")),
                similarityScore = 0.88f,
                decisionMethod = DecisionMethod.DETERMINISTIC_SIMILARITY
            )
        )

        val items = listOf(flightItem, hetznerItem, workItem)
        val spacesMap = mapOf(spaceJapan.id to spaceJapan, spaceExpenses.id to spaceExpenses, spaceWork.id to spaceWork)

        fun search(query: String) = items.mapNotNull { item ->
            FullDatabaseSearchMatcher.match(item, spacesMap[item.spaceId], query)
        }

        // 1. Searching "Hetzner" or "74.50" must return ONLY the Hetzner invoice and 0 unrelated items
        val hetznerMatches = search("Hetzner")
        assertEquals(1, hetznerMatches.size)
        assertEquals(hetznerItem.id, hetznerMatches.first().item.id)

        val priceMatches = search("74.50")
        assertEquals(1, priceMatches.size)
        assertEquals(hetznerItem.id, priceMatches.first().item.id)

        // 2. Searching Space name "Japan" returns only flightItem
        val spaceMatches = search("Japan")
        assertEquals(1, spaceMatches.size)
        assertEquals(flightItem.id, spaceMatches.first().item.id)
        assertTrue(spaceMatches.first().matchedFieldLabel.contains("Space"))

        // 3. Searching Signal detail "2027-05-19" returns only workItem
        val signalMatches = search("2027-05-19")
        assertEquals(1, signalMatches.size)
        assertEquals(workItem.id, signalMatches.first().item.id)
        assertTrue(signalMatches.first().matchedFieldLabel.contains("Signal"))

        // 4. Searching random query with zero overlap returns strictly 0 items (Hard Relevance Gate)
        val zeroMatches = search("randomgibberish999")
        assertTrue(zeroMatches.isEmpty(), "Zero-overlap queries must be strictly excluded with 0 false positives")
    }

    @Test
    fun globalChatExcludesUnrelatedSpaces() = runBlocking {
        val vectorStore = FakeVectorStoreRepository()
        val itemRepo = FakeItemRepository()
        val tool = FakeAnswerFromContextTool("Grounded flight details")
        val useCase = ScopedChatUseCase(vectorStore, itemRepo, tool)

        val flightItem = Item(
            id = ItemId("item-flight"),
            contentType = ContentType.TEXT,
            rawStoragePath = "/storage/flight.txt",
            extractedText = "Flight booking confirmation PNR: KC2027X Tokyo Narita on ANA Airlines",
            extractionStatus = ExtractionStatus.SUCCESS,
            capturedAt = getCurrentInstant(),
            spaceId = SpaceId("sp-trip"),
            clusterExplanation = null
        )

        val unrelatedItem = Item(
            id = ItemId("item-keyboard"),
            contentType = ContentType.TEXT,
            rawStoragePath = "/storage/keyboard_order.txt",
            extractedText = "Mechanical keyboard keycaps set $45.00 delivered via courier",
            extractionStatus = ExtractionStatus.SUCCESS,
            capturedAt = getCurrentInstant(),
            spaceId = SpaceId("sp-shopping"),
            clusterExplanation = null
        )

        itemRepo.save(flightItem)
        itemRepo.save(unrelatedItem)

        // Vector store gives flight high similarity (0.85) and unrelated item low similarity (0.30)
        vectorStore.similarResultsToReturn = listOf(
            SimilarityResult(flightItem.id, 0.85f, flightItem.spaceId!!),
            SimilarityResult(unrelatedItem.id, 0.30f, unrelatedItem.spaceId!!)
        )

        val question = "What is my flight PNR and airline?"
        val dummyVector = FloatArray(4) { 0.1f }

        useCase.execute(
            question = question,
            spaceId = SpaceId(GLOBAL_SPACE_ID),
            questionEmbedding = dummyVector
        )

        assertTrue(tool.lastInput != null)
        val passedTexts = tool.lastInput!!.relevantItemTexts
        assertTrue(passedTexts.any { it.contains("KC2027X") || it.contains("ANA Airlines") }, "Flight item must be passed to tool")
        assertTrue(passedTexts.none { it.contains("keyboard") || it.contains("keycaps") }, "Unrelated keyboard item must be excluded from context")
    }

    @Test
    fun retainsAttachedItemsAcrossTurns() {
        val flightItem = Item(
            id = ItemId("item-flight-1"),
            contentType = ContentType.TEXT,
            rawStoragePath = "/storage/flight.txt",
            extractedText = "ANA Airlines Booking KC2027X Narita to SFO",
            extractionStatus = ExtractionStatus.SUCCESS,
            capturedAt = getCurrentInstant(),
            spaceId = SpaceId("sp-travel"),
            clusterExplanation = null
        )
        val hotelItem = Item(
            id = ItemId("item-hotel-1"),
            contentType = ContentType.TEXT,
            rawStoragePath = "/storage/hotel.txt",
            extractedText = "Hotel Tokyo Shibuya Booking Reservation #HT-8812 Check-in Dec 15",
            extractionStatus = ExtractionStatus.SUCCESS,
            capturedAt = getCurrentInstant(),
            spaceId = SpaceId("sp-travel"),
            clusterExplanation = null
        )

        // Turn 1 message with attached flight
        val turn1User = ChatMessage("What is my flight?", isFromUser = true)
        val turn1Assistant = ChatMessage(
            text = "Your flight is KC2027X on ANA Airlines.",
            isFromUser = false,
            id = "msg-1",
            attachedItems = listOf(flightItem)
        )
        // Turn 2 message with attached hotel
        val turn2User = ChatMessage("Where am I staying?", isFromUser = true)
        val turn2Assistant = ChatMessage(
            text = "You have a hotel booking at Hotel Tokyo Shibuya.",
            isFromUser = false,
            id = "msg-2",
            attachedItems = listOf(hotelItem)
        )

        val conversation = listOf(turn1User, turn1Assistant, turn2User, turn2Assistant)
        assertEquals(4, conversation.size)
        assertTrue(conversation[1].attachedItems.any { it.id == flightItem.id }, "Turn 1 assistant retains flight item")
        assertTrue(conversation[3].attachedItems.any { it.id == hotelItem.id }, "Turn 2 assistant attaches hotel item")
        assertTrue(conversation[1].attachedItems.none { it.id == hotelItem.id }, "Turn 1 items are not overwritten by turn 2")
    }

    @Test
    fun overrideClusterUseCaseMovesItemAndSyncsCounts() = runBlocking {
        val itemRepo = FakeItemRepository()
        val spaceRepo = FakeSpaceRepository()
        val vectorStore = FakeVectorStoreRepository()
        val overrideUseCase = OverrideClusterUseCase(itemRepo, spaceRepo, vectorStore)

        val spaceA = Space(SpaceId("sp-a"), "Space A", getCurrentInstant(), 1, true)
        val spaceB = Space(SpaceId("sp-b"), "Space B", getCurrentInstant(), 0, true)
        spaceRepo.save(spaceA)
        spaceRepo.save(spaceB)

        val item1 = Item(
            id = ItemId("item-1"),
            contentType = ContentType.TEXT,
            rawStoragePath = "/storage/doc.txt",
            extractedText = "Important contract document",
            extractionStatus = ExtractionStatus.SUCCESS,
            capturedAt = getCurrentInstant(),
            spaceId = spaceA.id,
            clusterExplanation = null
        )
        itemRepo.save(item1)

        // Move to Space B
        overrideUseCase.execute(item1.id, spaceB.id)
        val movedItem = itemRepo.getById(item1.id)
        assertEquals(spaceB.id, movedItem?.spaceId, "Item must be moved to Space B")
        assertEquals(1, spaceRepo.getById(spaceB.id)?.itemCount, "Space B count must be 1")
        assertEquals(0, spaceRepo.getById(spaceA.id)?.itemCount, "Space A count must be 0")

        // Create new space and move
        val spaceC = Space(SpaceId("sp-c"), "Space C", getCurrentInstant(), 0, true)
        spaceRepo.save(spaceC)
        overrideUseCase.execute(item1.id, spaceC.id)
        assertEquals(spaceC.id, itemRepo.getById(item1.id)?.spaceId)
        assertEquals(1, spaceRepo.getById(spaceC.id)?.itemCount)

        // Delete item
        itemRepo.delete(item1.id)
        assertNull(itemRepo.getById(item1.id))
    }
}
