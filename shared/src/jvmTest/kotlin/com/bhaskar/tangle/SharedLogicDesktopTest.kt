package com.bhaskar.tangle

import com.bhaskar.tangle.data.parsing.JvmPdfExtractor
import com.bhaskar.tangle.data.tools.AnswerFromContextToolImpl
import com.bhaskar.tangle.domain.inference.BaseOnDeviceInferenceClient
import com.bhaskar.tangle.domain.inference.CompositeInferenceClient
import com.bhaskar.tangle.domain.inference.DesktopInferenceClient
import com.bhaskar.tangle.domain.inference.InferenceBackend
import com.bhaskar.tangle.domain.model.ClusterExplanation
import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.model.DecisionMethod
import com.bhaskar.tangle.domain.model.ExtractionStatus
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.MatchedSignal
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.model.hasScannedShortcutsForCurrentContent
import com.bhaskar.tangle.domain.model.persistedShortcuts
import com.bhaskar.tangle.domain.model.visibleProvenanceSignals
import com.bhaskar.tangle.domain.model.withPersistedShortcuts
import com.bhaskar.tangle.domain.tools.AnswerFromContextInput
import com.bhaskar.tangle.domain.tools.SpaceAction
import com.bhaskar.tangle.domain.tools.SpaceActionType
import kotlin.time.Instant
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SharedLogicDesktopTest {

    @Test
    fun testPdfExtractionOnExistingFile() = runBlocking {
        val dir = File(System.getProperty("user.home"), ".tangle/items")
        val pdfFile = dir.listFiles()?.firstOrNull { it.extension == "pdf" }
        if (pdfFile != null) {
            val res = JvmPdfExtractor().extract(pdfFile.absolutePath, ContentType.PDF)
            println("EXTRACTED_PDF_TEXT=[${res.text?.take(300)}]")
            println("EXTRACTED_SIGNALS=${res.detectedEntities}")
            assertTrue(!res.text.isNullOrBlank(), "PDF text should not be blank")
        }
    }

    @Test
    fun testDesktopStreamStopDetectionPreventsRepetitionLoops() {
        val client = DesktopInferenceClient()
        // Short incomplete text should keep generating
        assertFalse(client.shouldStopGeneration("Based on your notes, you"))
        // Single complete sentence without paragraph break should keep generating until paragraph break
        assertFalse(client.shouldStopGeneration("Based on your notes, you are flying to Tokyo Narita."))
        // First paragraph break (\n\n) stops immediately before repeating paragraph 2
        assertTrue(
            client.shouldStopGeneration(
                "Based on your notes, you are flying to Tokyo Narita.\n\nBased on your notes"
            )
        )
        // Roleplay continuation markers stop immediately
        assertTrue(client.shouldStopGeneration("ANA Flight NH105.\nQuestion: where am I going"))
        // Prefix repetition within same block stops immediately
        val phrase = "Based on your notes, you have a flight ticket to Tokyo Narita. "
        assertTrue(client.shouldStopGeneration(phrase + phrase))
    }

    @Test
    fun testInferenceBackendPreferencePersistenceAndEviction() = runBlocking {
        val tempDir = Files.createTempDirectory("tangle-backend-pref-test").toFile()
        try {
            val client = DesktopInferenceClient(modelsDir = tempDir)
            assertEquals(InferenceBackend.GPU, client.preferredBackend)

            client.setPreferredBackend(InferenceBackend.CPU)
            assertEquals(InferenceBackend.CPU, client.preferredBackend)

            // Reloading from the same models directory should restore the user's saved backend choice
            val reloadedClient = DesktopInferenceClient(modelsDir = tempDir)
            assertEquals(InferenceBackend.CPU, reloadedClient.preferredBackend)

            // Verify CompositeInferenceClient forwards backend selection and evicts active model on change
            var evictCount = 0
            val fakeClient = object : BaseOnDeviceInferenceClient() {
                override val isAvailable: Boolean = true
                override suspend fun evictActiveModel() {
                    evictCount++
                }
            }
            val composite = CompositeInferenceClient(localClient = fakeClient)
            assertEquals(InferenceBackend.GPU, composite.preferredBackend)
            assertEquals("On-Device LiteRT-LM (GPU)", composite.telemetry.value.activeBackend)

            composite.setPreferredBackend(InferenceBackend.CPU)
            assertEquals(InferenceBackend.CPU, composite.preferredBackend)
            assertEquals(1, evictCount)
            assertEquals("On-Device LiteRT-LM (CPU)", composite.telemetry.value.activeBackend)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testMultiTurnChatRecoveryAfterUnanswerableAndGreetingTurns() = runBlocking {
        var lastCapturedPrompt = ""
        val fakeClient = object : BaseOnDeviceInferenceClient() {
            override val isAvailable: Boolean = true
            override suspend fun runTask(
                prompt: String,
                availableTools: List<com.bhaskar.tangle.domain.model.AgentToolSpec>,
                role: com.bhaskar.tangle.domain.inference.ModelRole
            ): com.bhaskar.tangle.domain.inference.InferenceResult {
                lastCapturedPrompt = prompt
                return com.bhaskar.tangle.domain.inference.InferenceResult.Success(
                    rawText = "Your flight number is LO3923 on LOT Polish Airlines.",
                    toolInvocation = null
                )
            }
        }
        val tool = AnswerFromContextToolImpl(fakeClient)
        val notes = listOf(
            "Flight Confirmation: LOT Polish Airlines LO3923 to Kraków (KRK) on 2027-05-19. Booking PNR: KC2027X. Seat 14A."
        )

        // 1. Greeting ("hi") returns immediate friendly greeting without poisoning history
        val greetingOut = tool.execute(
            AnswerFromContextInput(
                question = "hi",
                relevantItemTexts = notes,
                conversationHistory = emptyList()
            )
        )
        assertTrue(greetingOut.answer.startsWith("Hi!"), "Greeting should return friendly response: ${greetingOut.answer}")

        // 2. Follow-up after a greeting ("what's it about") should NOT be poisoned by "hi"
        tool.execute(
            AnswerFromContextInput(
                question = "what's it about",
                relevantItemTexts = notes,
                conversationHistory = listOf(
                    "User: hi",
                    "Assistant: Hi! I can help you with information from your saved notes. What would you like to know?"
                )
            )
        )
        assertTrue(
            lastCapturedPrompt.contains("Question: Summarize what these saved notes are about"),
            "Broad summary question should expand cleanly without greeting contamination: $lastCapturedPrompt"
        )
        assertFalse(
            lastCapturedPrompt.contains("Assistant: Hi!"),
            "Sanitized history must strip greeting turns so model does not echo greeting: $lastCapturedPrompt"
        )

        // 3. Self-contained query ("flight number?") after an unanswerable turn ("can you give me the link to airline website")
        // must NOT be rewritten to "can you give me the link to airline website (flight number?)" and must strip the abstention from history!
        tool.execute(
            AnswerFromContextInput(
                question = "flight number?",
                relevantItemTexts = notes,
                conversationHistory = listOf(
                    "User: what is it about?",
                    "Assistant: This appears to be a set of notes related to a trip to Kraków with LOT Polish Airlines flight LO3923.",
                    "User: can you give me the link to airline website",
                    "Assistant: I couldn't find that in your saved notes."
                )
            )
        )
        assertTrue(
            lastCapturedPrompt.contains("Question: flight number?"),
            "Self-contained query 'flight number?' must not be corrupted by previous failed question: $lastCapturedPrompt"
        )
        assertFalse(
            lastCapturedPrompt.contains("I couldn't find that in your saved notes.\n\nQuestion:"),
            "Abstention turn must be stripped from Recent ChatContext so model does not get stuck repeating abstention: $lastCapturedPrompt"
        )
    }

    @Test
    fun testItemLevelShortcutPersistenceAndContentChangeInvalidation() {
        val baseItem = Item(
            id = ItemId("item-shortcut-1"),
            contentType = ContentType.TEXT,
            rawStoragePath = "/tmp/flight.txt",
            extractedText = "LOT Polish Airlines Flight LO3923 to Krakow. PNR: KC2027X.",
            extractionStatus = ExtractionStatus.SUCCESS,
            capturedAt = Instant.fromEpochMilliseconds(1700000000000L),
            spaceId = SpaceId("space-1"),
            clusterExplanation = ClusterExplanation(
                matchedSignals = listOf(MatchedSignal("Entity", "Krakow")),
                similarityScore = 0.91f,
                decisionMethod = DecisionMethod.DETERMINISTIC_SIMILARITY
            )
        )

        assertFalse(baseItem.hasScannedShortcutsForCurrentContent())
        assertTrue(baseItem.persistedShortcuts().isEmpty())

        val actions = listOf(
            SpaceAction(
                label = "Copy PNR KC2027X",
                actionType = SpaceActionType.COPY_VALUE,
                payload = "KC2027X",
                reasoning = "Flight booking code"
            ),
            SpaceAction(
                label = "Open LOT Airlines",
                actionType = SpaceActionType.OPEN_LINK,
                payload = "https://www.lot.com/my-booking",
                reasoning = "Airline check-in"
            )
        )

        val scannedItem = baseItem.withPersistedShortcuts(actions)
        assertTrue(scannedItem.hasScannedShortcutsForCurrentContent())
        assertEquals(2, scannedItem.persistedShortcuts().size)
        assertEquals("KC2027X", scannedItem.persistedShortcuts()[0].payload)
        assertEquals("https://www.lot.com/my-booking", scannedItem.persistedShortcuts()[1].payload)

        // Visible provenance signals for ClusterExplainSheet must not leak internal shortcut tags
        val visibleSignals = scannedItem.clusterExplanation?.visibleProvenanceSignals().orEmpty()
        assertEquals(1, visibleSignals.size)
        assertEquals("Entity", visibleSignals.first().label)

        // If the item's extractedText is edited/updated, hasScannedShortcutsForCurrentContent() becomes false so it rescans once
        val editedItem = scannedItem.copy(
            extractedText = "LOT Polish Airlines Flight LO3923 to Krakow. Updated PNR: NEW999."
        )
        assertFalse(editedItem.hasScannedShortcutsForCurrentContent())
    }

    @Test
    fun testSanitizeForNativeJsonUtf8StripsEmojisAndUnpairedSurrogates() {
        val client = DesktopInferenceClient()
        // YouTube description containing emojis (surrogate pairs) and a truncated unpaired high surrogate at the end
        val rawWithEmojiAndHalfSurrogate =
            "Opus 5.5 Is a Pro Designer — YouTube\nSummary: Get 20% off: https://parley.griffinwooldridge.com/\uD83D\uDE80Launch \uD83D"
        val sanitized = client.sanitizeForNativeJsonUtf8(rawWithEmojiAndHalfSurrogate)

        assertTrue(sanitized.contains("https://parley.griffinwooldridge.com/Launch"))
        assertFalse(sanitized.any { it.isSurrogate() }, "Sanitized string must not contain any UTF-16 surrogates")
    }

    @Test
    fun testDesktopInferenceClientLiveEndToEndWhenModelPresent() = runBlocking {
        val client = DesktopInferenceClient()
        if (!client.isAvailable) return@runBlocking

        val tool = AnswerFromContextToolImpl(client)
        val notes = listOf(
            "ANA Flight NH105 from SFO to Tokyo Narita (NRT) on Oct 24, 2026. Seat 14A, Confirmation #XY9821.",
            "Hotel Booking: Shinjuku Granbell Hotel, Tokyo. Check-in Oct 25, 2026 for 5 nights. Reservation #HTL-5520, Total: \$1,100 (\$220/night)."
        )

        val r1 = tool.execute(
            AnswerFromContextInput(
                question = "where this flight will take me",
                relevantItemTexts = notes
            )
        )
        println("LIVE_Q1=[${r1.answer}]")
        assertTrue(r1.answer.contains("Tokyo", ignoreCase = true), "Q1 should mention Tokyo: ${r1.answer}")

        val historyAfterQ2 = listOf(
            "User: where this flight will take me",
            "Assistant: ${r1.answer}",
            "User: what is the flight number",
            "Assistant: The flight number is NH105."
        )
        val r3 = tool.execute(
            AnswerFromContextInput(
                question = "what is the price",
                relevantItemTexts = notes,
                conversationHistory = historyAfterQ2
            )
        )
        println("LIVE_Q3_PRICE=[${r3.answer}]")
        assertTrue(!r3.answer.equals("The flight number is NH105.", ignoreCase = true), "Q3 must not repeat flight number: ${r3.answer}")

        val r4 = tool.execute(
            AnswerFromContextInput(
                question = "is mount fuji is there where im going",
                relevantItemTexts = notes,
                conversationHistory = historyAfterQ2
            )
        )
        println("LIVE_Q4_FUJI=[${r4.answer}]")
        assertTrue(
            !r4.answer.contains("do not mention Mount Fuji", ignoreCase = true),
            "Q4 should use general world knowledge combined with Tokyo destination: ${r4.answer}"
        )
    }

    @Test
    fun testDesktopConversationApiLiveSmoke() = runBlocking {
        val client = DesktopInferenceClient(useConversationApi = true)
        if (!client.isAvailable) return@runBlocking
        try {
            val res = client.runTask(
                "Generate a 2-4 word category title for: LOT Polish Airlines Flight LO3923 Krakow PNR KC2027X. Return ONLY the title.",
                emptyList()
            )
            println("CONVERSATION_SMOKE=[$res]")
            assertTrue(
                res is com.bhaskar.tangle.domain.inference.InferenceResult.Success,
                "Conversation API should succeed: $res"
            )
            val text = res.rawText
            assertTrue(text.isNotBlank(), "Conversation API output must not be blank")
        } finally {
            client.evictActiveModel()
        }
    }
}