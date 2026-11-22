package com.bhaskar.tangle.domain

import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.model.ExtractionStatus
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.Space
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.search.PrioritySpotlightRanker
import com.bhaskar.tangle.domain.util.getCurrentInstant
import com.bhaskar.tangle.presentation.util.CapturedClipboardFile
import com.bhaskar.tangle.presentation.util.ClipboardPayload
import com.bhaskar.tangle.presentation.util.ClipboardPasteRouter
import com.bhaskar.tangle.presentation.util.PasteRoutingResult
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PrioritySpotlightAndClipboardTest {

    @Test
    fun priority_spotlight_ranks_items_with_pnrs_dates_and_amounts_above_plain_notes_and_caps_at_4() {
        val now = getCurrentInstant()
        val spaceTravel = Space(SpaceId("sp-travel"), "Kraków Trip", now, 2, true)
        val spaceExpenses = Space(SpaceId("sp-expenses"), "Expenses", now, 2, true)
        val spacesMap = mapOf(spaceTravel.id to spaceTravel, spaceExpenses.id to spaceExpenses)

        val itemFlight = Item(
            id = ItemId("item-flight"),
            contentType = ContentType.TEXT,
            rawStoragePath = "/storage/flight.txt",
            extractedText = "LOT Polish Airlines LO3923 to Kraków. Booking PNR: KC2027X. Seat 14A.",
            extractionStatus = ExtractionStatus.SUCCESS,
            capturedAt = now,
            spaceId = spaceTravel.id,
            clusterExplanation = null
        )

        val itemInvoice = Item(
            id = ItemId("item-invoice"),
            contentType = ContentType.TEXT,
            rawStoragePath = "/storage/hetzner.txt",
            extractedText = "Hetzner Cloud Services on 2026-10-28. Dedicated GPU Runner. Total: $74.50 paid via card.",
            extractionStatus = ExtractionStatus.SUCCESS,
            capturedAt = now,
            spaceId = spaceExpenses.id,
            clusterExplanation = null
        )

        val itemKeyboard = Item(
            id = ItemId("item-keyboard"),
            contentType = ContentType.TEXT,
            rawStoragePath = "/storage/keychron.txt",
            extractedText = "Keychron Q1 Pro Mechanical Keyboard Order #KC-4410. Total: $199.00. Link: https://www.keychron.com",
            extractionStatus = ExtractionStatus.SUCCESS,
            capturedAt = now,
            spaceId = spaceExpenses.id,
            clusterExplanation = null
        )

        val itemHotel = Item(
            id = ItemId("item-hotel"),
            contentType = ContentType.TEXT,
            rawStoragePath = "/storage/hotel.txt",
            extractedText = "Hotel Stary Kraków. Check-in: 2027-05-19. Total Paid: $640.00.",
            extractionStatus = ExtractionStatus.SUCCESS,
            capturedAt = now,
            spaceId = spaceTravel.id,
            clusterExplanation = null
        )

        val itemPlain1 = Item(
            id = ItemId("item-plain-1"),
            contentType = ContentType.TEXT,
            rawStoragePath = "/storage/arch.txt",
            extractedText = "Architecture note: Tangle uses a 3-model LiteRT-LM cascade with Gemma Reasoning.",
            extractionStatus = ExtractionStatus.SUCCESS,
            capturedAt = now,
            spaceId = null,
            clusterExplanation = null
        )

        val itemPlain2 = Item(
            id = ItemId("item-plain-2"),
            contentType = ContentType.TEXT,
            rawStoragePath = "/storage/bench.txt",
            extractedText = "Benchmarking note: plain text with deterministic Kotlin validation achieves 100% reliability.",
            extractionStatus = ExtractionStatus.SUCCESS,
            capturedAt = now,
            spaceId = null,
            clusterExplanation = null
        )

        val items = listOf(itemPlain1, itemFlight, itemPlain2, itemInvoice, itemKeyboard, itemHotel)
        val ranked = PrioritySpotlightRanker.rank(items, spacesMap)

        // Must be capped at exactly 4 items
        assertEquals(4, ranked.size)

        // All 4 ranked items must be actionable items with scores > 10
        val rankedIds = ranked.map { it.item.id }
        assertTrue(rankedIds.contains(itemFlight.id), "Flight PNR item must be in top 4")
        assertTrue(rankedIds.contains(itemInvoice.id), "Invoice with amount & date must be in top 4")
        assertTrue(rankedIds.contains(itemKeyboard.id), "Keyboard receipt with url must be in top 4")
        assertTrue(rankedIds.contains(itemHotel.id), "Hotel booking with date & amount must be in top 4")

        // Plain notes with zero actionable signals must NOT be included in priority spotlight
        assertTrue(!rankedIds.contains(itemPlain1.id), "Plain note 1 must not be in priority spotlight")
        assertTrue(!rankedIds.contains(itemPlain2.id), "Plain note 2 must not be in priority spotlight")

        // Verify primary actions were generated
        for (priorityItem in ranked) {
            assertTrue(priorityItem.primaryAction != null, "Each priority item must have an action ticket")
            assertTrue(priorityItem.reasonLabel.isNotBlank(), "Each priority item must have a reason label")
        }
    }

    @Test
    fun clipboard_paste_router_auto_captures_media_files_and_stages_plain_text_into_draft_without_auto_submitting() = runBlocking {
        val capturedFiles = mutableListOf<CapturedClipboardFile>()
        var stagedText: String? = null

        // 1. Media / Screenshot / Copied files -> Automatically captured as new items
        val mediaPayload = ClipboardPayload.MediaOrFiles(
            listOf(
                CapturedClipboardFile("/tmp/clipboard_screenshot.png", ContentType.IMAGE, "clipboard_screenshot.png"),
                CapturedClipboardFile("/tmp/flight_ticket.pdf", ContentType.PDF, "flight_ticket.pdf")
            )
        )

        val mediaResult = ClipboardPasteRouter.route(
            payload = mediaPayload,
            isTextFieldFocused = false,
            onCaptureMedia = { capturedFiles.add(it) },
            onStageText = { stagedText = it }
        )

        assertTrue(mediaResult is PasteRoutingResult.Captured)
        assertEquals(2, mediaResult.count)
        assertEquals("clipboard_screenshot.png", mediaResult.firstFileName)
        assertEquals(2, capturedFiles.size)
        assertNull(stagedText, "Media payload must not populate plain text draft")

        // 2. Plain Text when NO text field is focused -> Stages into draft, does NOT auto-submit as item
        capturedFiles.clear()
        stagedText = null
        val textPayload = ClipboardPayload.Text("Ask Sanjib about LOT booking KC2027X")

        val textUnfocusedResult = ClipboardPasteRouter.route(
            payload = textPayload,
            isTextFieldFocused = false,
            onCaptureMedia = { capturedFiles.add(it) },
            onStageText = { stagedText = it }
        )

        assertTrue(textUnfocusedResult is PasteRoutingResult.StagedText)
        assertEquals("Ask Sanjib about LOT booking KC2027X", textUnfocusedResult.text)
        assertEquals("Ask Sanjib about LOT booking KC2027X", stagedText)
        assertEquals(0, capturedFiles.size, "Plain text must NOT be automatically saved as an item without user review")

        // 3. Plain Text when text field IS focused -> Ignored by router so default Compose cursor paste occurs
        stagedText = null
        val textFocusedResult = ClipboardPasteRouter.route(
            payload = textPayload,
            isTextFieldFocused = true,
            onCaptureMedia = { capturedFiles.add(it) },
            onStageText = { stagedText = it }
        )

        assertTrue(textFocusedResult is PasteRoutingResult.IgnoredFocusedText)
        assertNull(stagedText, "Focused text field handles cursor paste directly")
        assertEquals(0, capturedFiles.size)
    }
}
