package com.bhaskar.tangle.domain

import com.bhaskar.tangle.data.tools.AnswerFromContextToolImpl
import com.bhaskar.tangle.data.tools.SuggestSpaceToolImpl
import com.bhaskar.tangle.data.tools.SummarizeSpaceToolImpl
import com.bhaskar.tangle.domain.inference.InferenceResult
import com.bhaskar.tangle.domain.inference.OnDeviceInferenceClient
import com.bhaskar.tangle.domain.model.AgentToolSpec
import com.bhaskar.tangle.domain.tools.AnswerFromContextInput
import com.bhaskar.tangle.domain.tools.SuggestSpaceInput
import com.bhaskar.tangle.domain.tools.SummarizeSpaceInput
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AgentToolsValidationTest {

    private class RecordingInferenceClient(
        var resultToReturn: InferenceResult = InferenceResult.Success("none", null)
    ) : OnDeviceInferenceClient {
        override val isAvailable: Boolean = true
        var callCount: Int = 0
        var lastPrompt: String? = null

        override suspend fun runTask(
            prompt: String,
            availableTools: List<AgentToolSpec>
        ): InferenceResult {
            callCount++
            lastPrompt = prompt
            return resultToReturn
        }
    }

    @Test
    fun `SuggestSpaceTool trims and matches candidate case-insensitively`() = runBlocking {
        val client = RecordingInferenceClient(InferenceResult.Success("  japan trip  ", null))
        val tool = SuggestSpaceToolImpl(client)

        val out = tool.execute(SuggestSpaceInput("Tokyo flight", listOf("Finance", "Japan Trip")))
        assertEquals("Japan Trip", out.suggestedName)
    }

    @Test
    fun `SuggestSpaceTool strips markdown prefixes and quotes`() = runBlocking {
        val client = RecordingInferenceClient(InferenceResult.Success("Answer: **\"Cloud Billing\"**.", null))
        val tool = SuggestSpaceToolImpl(client)

        val out = tool.execute(SuggestSpaceInput("AWS EC2 invoice", listOf("Japan Trip", "Cloud Billing")))
        assertEquals("Cloud Billing", out.suggestedName)
    }

    @Test
    fun `SuggestSpaceTool rejects hallucinated or chatty responses not in candidate list`() = runBlocking {
        val client = RecordingInferenceClient(
            InferenceResult.Success("I think this note belongs in Japan Trip because of Tokyo", null)
        )
        val tool = SuggestSpaceToolImpl(client)

        val out = tool.execute(SuggestSpaceInput("Tokyo flight", listOf("Japan Trip", "Work")))
        assertNull(out.suggestedName)
    }

    @Test
    fun `SuggestSpaceTool skips LLM call when candidate list is empty`() = runBlocking {
        val client = RecordingInferenceClient(InferenceResult.Success("Japan Trip", null))
        val tool = SuggestSpaceToolImpl(client)

        val out = tool.execute(SuggestSpaceInput("Tokyo flight", emptyList()))
        assertNull(out.suggestedName)
        assertEquals(0, client.callCount)
    }

    @Test
    fun `SuggestSpaceTool handles Unavailable and Error gracefully`() = runBlocking {
        val client = RecordingInferenceClient(InferenceResult.Unavailable("Model not downloaded"))
        val tool = SuggestSpaceToolImpl(client)
        assertNull(tool.execute(SuggestSpaceInput("Note", listOf("Work"))).suggestedName)

        client.resultToReturn = InferenceResult.Error(RuntimeException("JNI failure"))
        assertNull(tool.execute(SuggestSpaceInput("Note", listOf("Work"))).suggestedName)
    }

    @Test
    fun `SummarizeSpaceTool cleans markdown prefixes and caps word length`() = runBlocking {
        val client = RecordingInferenceClient(
            InferenceResult.Success("Title: **Japan Trip Flight Itinerary Extra Words**\nSecond line ignored", null)
        )
        val tool = SummarizeSpaceToolImpl(client)

        val out = tool.execute(SummarizeSpaceInput(listOf("Flight to Tokyo Narita on Dec 15")))
        assertEquals("Japan Trip Flight Itinerary", out.description)
    }

    @Test
    fun `SummarizeSpaceTool returns empty string on none or Unavailable so fallback naming activates`() = runBlocking {
        val client = RecordingInferenceClient(InferenceResult.Success("none", null))
        val tool = SummarizeSpaceToolImpl(client)
        assertEquals("", tool.execute(SummarizeSpaceInput(listOf("Sample note"))).description)

        client.resultToReturn = InferenceResult.Unavailable("No model")
        assertEquals("", tool.execute(SummarizeSpaceInput(listOf("Sample note"))).description)
    }

    @Test
    fun `AnswerFromContextTool expands short follow-up question using last User turn`() = runBlocking {
        val client = RecordingInferenceClient(InferenceResult.Success("You are flying to Tokyo Narita.", null))
        val tool = AnswerFromContextToolImpl(client)

        val out = tool.execute(
            AnswerFromContextInput(
                question = "in flight",
                relevantItemTexts = listOf("Japan Trip Flight Ticket: Tokyo Narita arrival on Dec 15, 2026."),
                conversationHistory = listOf(
                    "User: what is my flight number",
                    "Assistant: ANA Flight NH105",
                    "User: where im going",
                    "Assistant: I don't know"
                )
            )
        )

        assertEquals("You are flying to Tokyo Narita.", out.answer)
        assertTrue(client.lastPrompt!!.contains("Question: where im going (in flight)"))
    }

    @Test
    fun `AnswerFromContextTool strips roleplay continuation markers`() = runBlocking {
        val client = RecordingInferenceClient(
            InferenceResult.Success(
                "You are staying at Shibuya Stream Hotel Tokyo.\nQuestion: What is the price?\nAnswer: $200",
                null
            )
        )
        val tool = AnswerFromContextToolImpl(client)

        val out = tool.execute(
            AnswerFromContextInput(
                question = "which hotel am I booked at?",
                relevantItemTexts = listOf("Shibuya Stream Hotel Tokyo booking confirmed")
            )
        )
        assertEquals("You are staying at Shibuya Stream Hotel Tokyo.", out.answer)
    }

    @Test
    fun `AnswerFromContextTool returns graceful snippet fallback when model is unavailable`() = runBlocking {
        val client = RecordingInferenceClient(InferenceResult.Unavailable("Model missing"))
        val tool = AnswerFromContextToolImpl(client)

        val out = tool.execute(
            AnswerFromContextInput(
                question = "where am I going?",
                relevantItemTexts = listOf("Japan Trip Flight Ticket: Tokyo Narita")
            )
        )
        assertTrue(out.answer.contains("Tokyo Narita"))
        assertTrue(out.answer.contains("Model missing"))
    }
}
