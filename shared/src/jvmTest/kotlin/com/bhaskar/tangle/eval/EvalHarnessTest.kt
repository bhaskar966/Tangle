package com.bhaskar.tangle.eval

import com.bhaskar.tangle.data.parsing.WebLinkParser
import com.bhaskar.tangle.data.parsing.normalizeExtractedDocumentText
import com.bhaskar.tangle.data.tools.AnswerFromContextToolImpl
import com.bhaskar.tangle.domain.inference.DesktopInferenceClient
import com.bhaskar.tangle.domain.inference.EmbeddingTask
import com.bhaskar.tangle.domain.inference.formatForEmbeddingGemma2
import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.model.ExtractionStatus
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.displayTitle
import com.bhaskar.tangle.domain.model.toCleanEmbeddingView
import com.bhaskar.tangle.domain.model.toCleanSpaceNamingView
import com.bhaskar.tangle.domain.repository.HybridRetrievalDefaults
import com.bhaskar.tangle.domain.util.getCurrentInstant
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EvalHarnessTest {

    @Test
    fun crossPlatformOptimizationsAndNormalizersWorkCorrectly() {
        // 1. EmbeddingGemma 2 task prefixes
        assertEquals(
            "task: search result | text: Kotlin Multiplatform memory guide",
            formatForEmbeddingGemma2("  Kotlin Multiplatform memory guide  ", EmbeddingTask.DOCUMENT)
        )
        assertEquals(
            "task: search query | text: What is my flight PNR?",
            formatForEmbeddingGemma2("What is my flight PNR?", EmbeddingTask.SEARCH_QUERY)
        )
        assertEquals(
            "task: clustering | text: Hotel Stary Krakow receipt",
            formatForEmbeddingGemma2("Hotel Stary Krakow receipt", EmbeddingTask.CLUSTERING)
        )

        // 2. Task-aware stop rules (H3): two-line TITLE/SUMMARY must not cancel on blank line before SUMMARY
        val client = DesktopInferenceClient()
        val twoLinePrompt = "Respond in EXACTLY two lines:\nTITLE: <title>\nSUMMARY: <summary>"
        assertFalse(
            client.shouldStopGeneration("TITLE: Kotlin 2.1 Memory Guide\n\n", twoLinePrompt),
            "Should not cancel on \\n\\n before SUMMARY: is emitted"
        )
        assertTrue(
            client.shouldStopGeneration(
                "TITLE: Kotlin 2.1 Memory Guide\n\nSUMMARY: Reduces iOS GC pauses by 40%.\n\nExtra trailing paragraph",
                twoLinePrompt
            ),
            "Should stop once SUMMARY line is complete and followed by \\n\\n"
        )

        // 3. PDF & OCR structural normalization (H11): de-hyphenation + header promotion + watermark stripping
        val rawPdf = """
            ACME CLOUD INC. | BILLING STATEMENT
            Confidential Document | Page 1
            Acme Cloud Services Invoice #ACM-9042
            Group-wise INT4 KV-cache quantiza-
            tion shrinks footprint by 68%.
            Confidential Document | Page 2
            Total Due: ${'$'}396.00
        """.trimIndent()
        val normPdf = normalizeExtractedDocumentText(rawPdf)
        assertTrue(normPdf.lines().first() == "Acme Cloud Services Invoice #ACM-9042")
        assertTrue(normPdf.contains("quantization shrinks footprint by 68%."))
        assertFalse(normPdf.contains("Confidential Document | Page"))

        // 4. Clean views (H6) & valid displayTitle on synthetic spreadsheet/web items
        val sheetItem = Item(
            id = ItemId("sht-001"),
            contentType = ContentType.TEXT,
            rawStoragePath = "/tmp/sht-001.csv",
            extractedText = "Category | Amount | Date\nFlights | 450 | 2026-10-01\nHotel | 320 | 2026-10-02",
            extractionStatus = ExtractionStatus.SUCCESS,
            capturedAt = getCurrentInstant(),
            spaceId = null,
            clusterExplanation = null
        )
        assertTrue(EvalMetrics.isValidTitle(sheetItem.displayTitle), "Sheet title must be valid: ${sheetItem.displayTitle}")
        assertFalse(sheetItem.toCleanEmbeddingView().contains("Thumbnail Path:"))
        assertTrue(sheetItem.toCleanSpaceNamingView().contains("Title:"))

        // 5. Reddit HTML Readability extraction includes both post body and top comments (H9)
        val redditHtml = """
            <html><body><main>
              <article class="post"><h1>Zigbee sensors dropping on 2.4GHz Wi-Fi</h1><p>Hue sensors drop offline.</p></article>
              <section class="comments"><div class="comment"><p>Move Zigbee coordinator to channel 25 and Wi-Fi to channel 1 or 6.</p></div></section>
            </main></body></html>
        """.trimIndent()
        val parsedReddit = WebLinkParser.parseHtml("https://www.reddit.com/r/homeautomation/comments/1/zigbee/", redditHtml)
        assertTrue(parsedReddit.readableText.contains("channel 25"), "Expected comments in readableText: ${parsedReddit.readableText}")

        // 6. Salient chunk selection (H7/H8) picks matching tail paragraph beyond 280 chars
        val answerTool = AnswerFromContextToolImpl(client)
        val longDoc = buildString {
            appendLine("Allianz Travel Insurance Policy #AZ-33019")
            repeat(8) { appendLine("General policy terms and standard coverage exclusions section $it.") }
            appendLine("24/7 Emergency Assistance Hotline: +1-800-555-0144.")
        }
        val chunk = answerTool.selectSalientChunkForItem(longDoc, "What is the emergency hotline number?", maxChars = 320)
        assertTrue(chunk.contains("+1-800-555-0144"), "Salient chunk must include matching hotline line: $chunk")

        // 7. Whole-word keyword & BM25 scoring (H19)
        val bm25 = HybridRetrievalDefaults.computeBm25Scores(
            "What is the WireGuard MTU for PPPoE?",
            listOf(
                "Country Sourdough Bread Recipe 75% hydration",
                "Lower WireGuard interface MTU to 1380 on 1492-byte PPPoE fiber links"
            )
        )
        assertTrue(bm25[1] > bm25[0], "BM25 must rank matching document higher: $bm25")
    }

    @Test
    fun evalMetricsDeterministicChecksWorkCorrectly() {
        assertEquals(
            1.0,
            EvalMetrics.computeBodyRecall(
                "LOT Polish Airlines LO3923 Warsaw to Krakow PNR KC2027X Seat 14A Total \$240.50",
                listOf("LO3923", "PNR KC2027X", "Seat 14A", "\$240.50")
            )
        )
        assertTrue(EvalMetrics.isValidTitle("Kotlin Multiplatform 2.1 Guide"))
        assertFalse(EvalMetrics.isValidTitle("https://www.reddit.com/r/kotlin"))
        assertFalse(EvalMetrics.isValidTitle("Home"))
        assertFalse(EvalMetrics.isValidTitle("invoice_123.pdf"))

        assertTrue(EvalMetrics.isSummaryFormatCompliant("Kotlin 2.1 reduces iOS pause times by 40% with generational GC."))
        assertFalse(EvalMetrics.isSummaryFormatCompliant("TITLE: Foo\nSUMMARY: Bar"))

        assertEquals(1.0, EvalMetrics.computeRecallAtK(listOf("a", "b", "c"), listOf("b"), 3))
        assertEquals(0.5, EvalMetrics.computeMrr(listOf("a", "b", "c"), listOf("b")))

        val clustering = EvalMetrics.computePairwiseClusteringMetrics(
            predictedByItem = mapOf("1" to "s1", "2" to "s1", "3" to "s2"),
            goldByItem = mapOf("1" to "A", "2" to "A", "3" to "B"),
            spaceNames = listOf("Travel & Trips", "Finance")
        )
        assertEquals(1.0, clustering.pairwiseF1)
        assertEquals(1.0, clustering.validSpaceNameRate)
    }

    @Test
    fun runEvalHarness() = runBlocking {
        val config = EvalVariantConfig.fromSystemProperties()
        if (!config.runEnabled) {
            println("EvalHarness skipped (pass -Deval.variant=baseline or -Deval.run=true to execute)")
            return@runBlocking
        }
        val runner = EvalHarnessRunner(config)
        val runDir = runner.run()
        assertTrue(runDir.exists())
        assertTrue(runDir.resolve("outputs.jsonl").exists())
        assertTrue(runDir.resolve("stages.jsonl").exists())
        assertTrue(runDir.resolve("summary.json").exists())
    }
}
