package com.bhaskar.tangle.domain

import com.bhaskar.tangle.domain.fakes.FakeAnswerFromContextTool
import com.bhaskar.tangle.domain.fakes.FakeItemRepository
import com.bhaskar.tangle.domain.fakes.FakeVectorStoreRepository
import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.model.ExtractionStatus
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.repository.SimilarityResult
import com.bhaskar.tangle.domain.usecase.ScopedChatUseCase
import com.bhaskar.tangle.domain.util.getCurrentInstant
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

class ScopedChatUseCaseTest {

    @Test
    fun `scoped chat returns tool output verbatim`() = runBlocking {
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
    fun `answer tool deduplicates repeated paragraphs and truncated trailing repetition`() = runBlocking {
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
}
