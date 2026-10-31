package com.bhaskar.tangle

import com.bhaskar.tangle.data.parsing.JvmPdfExtractor
import com.bhaskar.tangle.domain.model.ContentType
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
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
        val client = com.bhaskar.tangle.domain.inference.DesktopInferenceClient()
        // Short incomplete text should keep generating
        kotlin.test.assertFalse(client.shouldStopGeneration("Based on your notes, you"))
        // Single complete sentence without paragraph break should keep generating until paragraph break
        kotlin.test.assertFalse(client.shouldStopGeneration("Based on your notes, you are flying to Tokyo Narita."))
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
    fun testDesktopInferenceClientLiveEndToEndWhenModelPresent() = runBlocking {
        val client = com.bhaskar.tangle.domain.inference.DesktopInferenceClient()
        if (!client.isAvailable) return@runBlocking

        val tool = com.bhaskar.tangle.data.tools.AnswerFromContextToolImpl(client)
        val notes = listOf(
            "ANA Flight NH105 from SFO to Tokyo Narita (NRT) on Oct 24, 2026. Seat 14A, Confirmation #XY9821.",
            "Hotel Booking: Shinjuku Granbell Hotel, Tokyo. Check-in Oct 25, 2026 for 5 nights. Reservation #HTL-5520, Total: \$1,100 (\$220/night)."
        )

        val r1 = tool.execute(
            com.bhaskar.tangle.domain.tools.AnswerFromContextInput(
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
            com.bhaskar.tangle.domain.tools.AnswerFromContextInput(
                question = "what is the price",
                relevantItemTexts = notes,
                conversationHistory = historyAfterQ2
            )
        )
        println("LIVE_Q3_PRICE=[${r3.answer}]")
        assertTrue(!r3.answer.equals("The flight number is NH105.", ignoreCase = true), "Q3 must not repeat flight number: ${r3.answer}")

        val r4 = tool.execute(
            com.bhaskar.tangle.domain.tools.AnswerFromContextInput(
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
}