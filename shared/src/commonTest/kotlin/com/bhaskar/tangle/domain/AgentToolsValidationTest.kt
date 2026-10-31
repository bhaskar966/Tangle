package com.bhaskar.tangle.domain

import com.bhaskar.tangle.data.tools.AnswerFromContextToolImpl
import com.bhaskar.tangle.data.tools.SuggestSpaceActionsToolImpl
import com.bhaskar.tangle.data.tools.SuggestSpaceToolImpl
import com.bhaskar.tangle.data.tools.SummarizeSpaceToolImpl
import com.bhaskar.tangle.domain.inference.InferenceResult
import com.bhaskar.tangle.domain.inference.ModelRole
import com.bhaskar.tangle.domain.inference.OnDeviceInferenceClient
import com.bhaskar.tangle.domain.model.AgentToolSpec
import com.bhaskar.tangle.domain.tools.AnswerFromContextInput
import com.bhaskar.tangle.domain.tools.SpaceActionType
import com.bhaskar.tangle.domain.tools.SuggestSpaceActionsInput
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
        var lastRole: ModelRole? = null

        override suspend fun runTask(
            prompt: String,
            availableTools: List<AgentToolSpec>
        ): InferenceResult {
            callCount++
            lastPrompt = prompt
            lastRole = ModelRole.REASONING
            return resultToReturn
        }

        override suspend fun runTask(
            prompt: String,
            availableTools: List<AgentToolSpec>,
            role: ModelRole
        ): InferenceResult {
            callCount++
            lastPrompt = prompt
            lastRole = role
            return resultToReturn
        }
    }

    @Test
    fun SuggestSpaceTool_trims_and_matches_candidate_case_insensitively() = runBlocking {
        val client = RecordingInferenceClient(InferenceResult.Success("  japan trip  ", null))
        val tool = SuggestSpaceToolImpl(client)

        val out = tool.execute(SuggestSpaceInput("Tokyo flight", listOf("Finance", "Japan Trip")))
        assertEquals("Japan Trip", out.suggestedName)
    }

    @Test
    fun SuggestSpaceTool_strips_markdown_prefixes_and_quotes() = runBlocking {
        val client = RecordingInferenceClient(InferenceResult.Success("Answer: **\"Cloud Billing\"**.", null))
        val tool = SuggestSpaceToolImpl(client)

        val out = tool.execute(SuggestSpaceInput("AWS EC2 invoice", listOf("Japan Trip", "Cloud Billing")))
        assertEquals("Cloud Billing", out.suggestedName)
    }

    @Test
    fun SuggestSpaceTool_rejects_hallucinated_or_chatty_responses_not_in_candidate_list() = runBlocking {
        val client = RecordingInferenceClient(
            InferenceResult.Success("I think this note belongs in Japan Trip because of Tokyo", null)
        )
        val tool = SuggestSpaceToolImpl(client)

        val out = tool.execute(SuggestSpaceInput("Tokyo flight", listOf("Japan Trip", "Work")))
        assertNull(out.suggestedName)
    }

    @Test
    fun SuggestSpaceTool_skips_LLM_call_when_candidate_list_is_empty() = runBlocking {
        val client = RecordingInferenceClient(InferenceResult.Success("Japan Trip", null))
        val tool = SuggestSpaceToolImpl(client)

        val out = tool.execute(SuggestSpaceInput("Tokyo flight", emptyList()))
        assertNull(out.suggestedName)
        assertEquals(0, client.callCount)
    }

    @Test
    fun SuggestSpaceTool_handles_Unavailable_and_Error_gracefully() = runBlocking {
        val client = RecordingInferenceClient(InferenceResult.Unavailable("Model not downloaded"))
        val tool = SuggestSpaceToolImpl(client)
        assertNull(tool.execute(SuggestSpaceInput("Note", listOf("Work"))).suggestedName)

        client.resultToReturn = InferenceResult.Error(RuntimeException("JNI failure"))
        assertNull(tool.execute(SuggestSpaceInput("Note", listOf("Work"))).suggestedName)
    }

    @Test
    fun SummarizeSpaceTool_cleans_markdown_prefixes_and_caps_word_length() = runBlocking {
        val client = RecordingInferenceClient(
            InferenceResult.Success("Title: **Japan Trip Flight Itinerary Extra Words**\nSecond line ignored", null)
        )
        val tool = SummarizeSpaceToolImpl(client)

        val out = tool.execute(SummarizeSpaceInput(listOf("Flight to Tokyo Narita on Dec 15")))
        assertEquals("Japan Trip Flight Itinerary", out.description)
    }

    @Test
    fun SummarizeSpaceTool_returns_empty_string_on_none_or_Unavailable_so_fallback_naming_activates() = runBlocking {
        val client = RecordingInferenceClient(InferenceResult.Success("none", null))
        val tool = SummarizeSpaceToolImpl(client)
        assertEquals("", tool.execute(SummarizeSpaceInput(listOf("Sample note"))).description)

        client.resultToReturn = InferenceResult.Unavailable("No model")
        assertEquals("", tool.execute(SummarizeSpaceInput(listOf("Sample note"))).description)
    }

    @Test
    fun AnswerFromContextTool_expands_short_follow_up_question_using_last_User_turn() = runBlocking {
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
    fun AnswerFromContextTool_strips_roleplay_continuation_markers() = runBlocking {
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
    fun AnswerFromContextTool_returns_graceful_snippet_fallback_when_model_is_unavailable() = runBlocking {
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

    @Test
    fun SuggestSpaceActionsTool_invokes_InferenceClient_with_ModelRole_ACTION_and_parses_pipe_lines() = runBlocking {
        val client = RecordingInferenceClient(
            InferenceResult.Success(
                """
                - COPY_VALUE | Copy Flight NH105 | NH105
                2. SUM_EXPENSES | Total Trip Cost | ${'$'}630.00
                * OPEN_LINK | Check-In Portal | https://ana.co.jp/checkin
                """.trimIndent(),
                null
            )
        )
        val tool = SuggestSpaceActionsToolImpl(client)

        val out = tool.execute(
            SuggestSpaceActionsInput(
                spaceName = "Japan Trip",
                itemSnippets = listOf("ANA Flight NH105 to Tokyo Narita, cost $450.00, https://ana.co.jp/checkin")
            )
        )

        assertEquals(ModelRole.ACTION, client.lastRole)
        assertEquals(3, out.actions.size)
        assertEquals(SpaceActionType.COPY_VALUE, out.actions[0].actionType)
        assertEquals("Copy Flight NH105", out.actions[0].label)
        assertEquals("NH105", out.actions[0].payload)

        assertEquals(SpaceActionType.SUM_EXPENSES, out.actions[1].actionType)
        assertEquals("${'$'}630.00", out.actions[1].payload)

        assertEquals(SpaceActionType.OPEN_LINK, out.actions[2].actionType)
        assertEquals("https://ana.co.jp/checkin", out.actions[2].payload)
    }

    @Test
    fun SuggestSpaceActionsTool_falls_back_to_deterministic_regex_actions_when_model_unavailable_or_malformed() = runBlocking {
        val client = RecordingInferenceClient(InferenceResult.Unavailable("No model"))
        val tool = SuggestSpaceActionsToolImpl(client)

        val out = tool.execute(
            SuggestSpaceActionsInput(
                spaceName = "Japan Trip",
                itemSnippets = listOf(
                    "ANA Flight NH105 arriving 2026-12-15, ticket $450.00",
                    "Shibuya Stream Hotel booking $180.50, details at https://shibuyastream.jp/booking"
                )
            )
        )

        assertEquals(ModelRole.ACTION, client.lastRole)
        assertTrue(out.actions.isNotEmpty())
        val types = out.actions.map { it.actionType }.toSet()
        assertTrue(SpaceActionType.SUM_EXPENSES in types)
        assertTrue(SpaceActionType.OPEN_LINK in types)
        assertTrue(SpaceActionType.REMINDER in types)

        val sumAction = out.actions.first { it.actionType == SpaceActionType.SUM_EXPENSES }
        assertTrue(sumAction.payload.contains("$630.50"))
    }
}
