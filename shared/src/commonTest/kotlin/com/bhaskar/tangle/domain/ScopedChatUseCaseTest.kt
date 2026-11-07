package com.bhaskar.tangle.domain

import com.bhaskar.tangle.data.persistence.ChatDao
import com.bhaskar.tangle.data.persistence.ChatMessageEntity
import com.bhaskar.tangle.data.persistence.RoomSpaceRepository
import com.bhaskar.tangle.data.persistence.SpaceDao
import com.bhaskar.tangle.data.persistence.SpaceEntity
import com.bhaskar.tangle.domain.fakes.FakeAnswerFromContextTool
import com.bhaskar.tangle.domain.fakes.FakeItemRepository
import com.bhaskar.tangle.domain.fakes.FakeVectorStoreRepository
import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.model.ExtractionStatus
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.Space
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.repository.SimilarityResult
import com.bhaskar.tangle.domain.usecase.ScopedChatUseCase
import com.bhaskar.tangle.domain.util.getCurrentInstant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ScopedChatUseCaseTest {

    @Test
    fun scoped_chat_returns_tool_output_verbatim() = runBlocking {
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
    fun answer_tool_deduplicates_repeated_paragraphs_and_truncated_trailing_repetition() = runBlocking {
        val singleAnswer = "Based on your notes, you have a flight ticket to Tokyo Narita arriving on Dec 15, 2026, and a hotel booking at Shibuya Stream Hotel Tokyo from Dec 15, 2026, to Dec 2026. Your itinerary includes a JR Rail Pass for your Japan Trip."
        val repeatedRaw = buildString {
            repeat(11) {
                append(singleAnswer).append("\n\n")
            }
            append("Based on your notes, you have a flight ticket to Tokyo Narita arriving")
        }
        val fakeClient = object : com.bhaskar.tangle.domain.inference.OnDeviceInferenceClient {
            override val isAvailable: Boolean = true
            override suspend fun runTask(
                prompt: String,
                availableTools: List<com.bhaskar.tangle.domain.model.AgentToolSpec>
            ) = com.bhaskar.tangle.domain.inference.InferenceResult.Success(repeatedRaw, null)
        }
        val realTool = com.bhaskar.tangle.data.tools.AnswerFromContextToolImpl(fakeClient)
        val out = realTool.execute(
            com.bhaskar.tangle.domain.tools.AnswerFromContextInput(
                question = "where im going",
                relevantItemTexts = listOf("Japan Trip Flight Ticket: Tokyo Narita")
            )
        )
        assertEquals(singleAnswer, out.answer)
    }

    @Test
    fun roomSpaceRepository_persists_isUserCreated_and_deletes_associated_ChatMessages_on_space_delete() = runBlocking {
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
}
