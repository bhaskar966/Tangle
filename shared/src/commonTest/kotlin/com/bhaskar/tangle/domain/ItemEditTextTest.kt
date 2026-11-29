package com.bhaskar.tangle.domain

import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.model.ExtractionStatus
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.composeUpdatedExtractedText
import com.bhaskar.tangle.domain.model.displayDescription
import com.bhaskar.tangle.domain.model.displayTitle
import com.bhaskar.tangle.domain.model.extractEditableTitleAndDescription
import com.bhaskar.tangle.domain.model.structuredWebContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class ItemEditTextTest {

    private fun sampleItem(
        contentType: ContentType = ContentType.TEXT,
        extractedText: String? = null,
        rawStoragePath: String = "note.txt",
        status: ExtractionStatus = ExtractionStatus.SUCCESS
    ) = Item(
        id = ItemId("item-1"),
        contentType = contentType,
        rawStoragePath = rawStoragePath,
        extractedText = extractedText,
        extractionStatus = status,
        capturedAt = Instant.fromEpochMilliseconds(1700000000000L),
        spaceId = null,
        clusterExplanation = null
    )

    @Test
    fun extractsAndRoundTripsMultiLineNote() {
        val item = sampleItem(
            extractedText = "Japan Flight\nANA NH105 arriving Tokyo Narita on Dec 15."
        )
        val (title, description) = item.extractEditableTitleAndDescription()
        assertEquals("Japan Flight", title)
        assertEquals("ANA NH105 arriving Tokyo Narita on Dec 15.", description)

        val composed = item.composeUpdatedExtractedText(
            title = "Updated Japan Flight",
            description = "Terminal 1, Confirmation #TK902"
        )
        assertEquals("Updated Japan Flight\nTerminal 1, Confirmation #TK902", composed)
    }

    @Test
    fun extractsShortSingleLineAndAllowsAddingDescription() {
        val item = sampleItem(extractedText = "Quick grocery list")
        val (title, description) = item.extractEditableTitleAndDescription()
        assertEquals("Quick grocery list", title)
        assertEquals("", description)

        val composed = item.composeUpdatedExtractedText(title, "Milk, eggs, matcha")
        assertEquals("Quick grocery list\nMilk, eggs, matcha", composed)
    }

    @Test
    fun splitsLongColonPrefixedSingleLineIntoTitleAndDescription() {
        val longLine =
            "AWS Production Outage Postmortem: Root cause was connection pool exhaustion during deployment rollout across eu-west-1."
        val item = sampleItem(extractedText = longLine)

        val (title, description) = item.extractEditableTitleAndDescription()
        assertEquals("AWS Production Outage Postmortem", title)
        assertEquals(
            "Root cause was connection pool exhaustion during deployment rollout across eu-west-1.",
            description
        )
    }

    @Test
    fun failedOrEmptyItemStartsWithBlankDraftsAndComposesCleanly() {
        val failed = sampleItem(
            contentType = ContentType.IMAGE,
            extractedText = null,
            rawStoragePath = "scan_01.png",
            status = ExtractionStatus.FAILED
        )
        val (title, description) = failed.extractEditableTitleAndDescription()
        assertEquals("", title)
        assertEquals("", description)

        val composed = failed.composeUpdatedExtractedText(
            title = "Receipt Scan",
            description = "Coffee shop reimbursement ¥1,200"
        )
        assertEquals("Receipt Scan\nCoffee shop reimbursement ¥1,200", composed)
    }

    @Test
    fun editingWebItemPreservesMetadataAndUpdatesDisplayTitleAndDescription() {
        val enrichedWebText = """
            Original Article Headline
            [Example Blog] Original Article Headline
            Note: Useful architecture reference
            Summary: Original summary about multiplatform caching.
            Thumbnail Path: /cache/thumb_123.jpg
            Thumbnail URL: https://example.com/thumb.jpg
            Detailed body paragraph that explains the system.
            Source URL: https://example.com/posts/caching
        """.trimIndent()

        val item = sampleItem(
            contentType = ContentType.TEXT,
            extractedText = enrichedWebText,
            rawStoragePath = "clip_1.txt"
        )

        val (title, description) = item.extractEditableTitleAndDescription()
        assertEquals("Original Article Headline", title)
        assertEquals("Original summary about multiplatform caching.", description)

        val composed = item.composeUpdatedExtractedText(
            title = "Caching Deep Dive",
            description = "Edited summary covering SQLite WAL & LRU caches."
        )
        assertTrue(composed.contains("Thumbnail Path: /cache/thumb_123.jpg"))
        assertTrue(composed.contains("Thumbnail URL: https://example.com/thumb.jpg"))
        assertTrue(composed.contains("\nSource URL: https://example.com/posts/caching"))

        val updatedItem = item.copy(extractedText = composed)
        val parsed = updatedItem.structuredWebContent
        assertNotNull(parsed)
        assertEquals("Example Blog", parsed.siteName)
        assertEquals("Caching Deep Dive", updatedItem.displayTitle)
        assertEquals("Edited summary covering SQLite WAL & LRU caches.", updatedItem.displayDescription)
    }
}
