package com.bhaskar.tangle.domain.search

import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.Space
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.model.caption
import com.bhaskar.tangle.domain.tools.SpaceAction
import com.bhaskar.tangle.domain.tools.SpaceActionType

data class PriorityItem(
    val item: Item,
    val score: Int,
    val reasonLabel: String,
    val primaryAction: SpaceAction?
)

object PrioritySpotlightRanker {

    private val PNR_REGEX = Regex("""\b(?:PNR|Booking|Confirmation|Ticket|Order|Flight)[:\s#]*([A-Z0-9]{5,10})\b""", RegexOption.IGNORE_CASE)
    private val CURRENCY_REGEX = Regex("""([$€¥£₹]|USD|EUR|GBP|INR)\s?([0-9]+(?:[.,][0-9]{2})?)|\b([0-9]+(?:[.,][0-9]{2})?)\s?([$€¥£₹]|USD|EUR|GBP|INR)\b""", RegexOption.IGNORE_CASE)
    private val DATE_REGEX = Regex("""\b\d{4}-\d{2}-\d{2}\b|\b(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]* \d{1,2}(?:st|nd|rd|th)?,? \d{4}\b""", RegexOption.IGNORE_CASE)
    private val URL_REGEX = Regex("""https?://[^\s]+""", RegexOption.IGNORE_CASE)

    fun rank(
        items: List<Item>,
        spacesById: Map<SpaceId, Space> = emptyMap()
    ): List<PriorityItem> {
        return items.mapNotNull { item ->
            evaluateItem(item, item.spaceId?.let { spacesById[it] })
        }
        .sortedByDescending { it.score }
        .take(4)
    }

    fun evaluateItem(item: Item, space: Space?): PriorityItem? {
        val text = item.extractedText.orEmpty()
        val caption = item.caption.orEmpty()
        val path = item.rawStoragePath
        val combined = "$text $caption $path"
        if (combined.isBlank()) return null

        var score = 0
        var reason = ""
        var action: SpaceAction? = null

        // 1. PNR / Booking Code (50 pts)
        val pnrMatch = PNR_REGEX.find(combined)?.groupValues?.getOrNull(1)
            ?: (if (combined.contains("PNR", ignoreCase = true) || combined.contains("Confirmation", ignoreCase = true)) {
                Regex("""\b[A-Z0-9]{6,8}\b""").findAll(combined).map { it.value }
                    .firstOrNull { it != "CONFIRMATION" && it != "TICKET" && it != "AIRLINES" }
            } else null)

        if (!pnrMatch.isNullOrBlank()) {
            score += 50
            reason = "Flight / Booking: $pnrMatch"
            action = SpaceAction(
                label = "Copy $pnrMatch",
                actionType = SpaceActionType.COPY_VALUE,
                payload = pnrMatch,
                reasoning = "Detected PNR / Booking reference code"
            )
        }

        // 2. Currency / Invoices / Costs (40 pts)
        val currencyMatch = CURRENCY_REGEX.find(combined)?.value
        if (!currencyMatch.isNullOrBlank()) {
            score += 40
            if (reason.isEmpty()) reason = "Invoice / Receipt: $currencyMatch"
            if (action == null) {
                action = SpaceAction(
                    label = "Receipt: $currencyMatch",
                    actionType = SpaceActionType.SUM_EXPENSES,
                    payload = currencyMatch,
                    reasoning = "Detected currency amount"
                )
            }
        }

        // 3. Dates / Deadlines / Calendar (30 pts)
        val signalDate = item.clusterExplanation?.matchedSignals?.firstOrNull {
            it.label.contains("Date", ignoreCase = true) || it.detail.contains("202", ignoreCase = true)
        }
        val textDate = DATE_REGEX.find(combined)?.value
        val dateValue = signalDate?.detail ?: textDate

        if (!dateValue.isNullOrBlank()) {
            score += 30
            if (reason.isEmpty()) reason = "Upcoming: $dateValue"
            if (action == null) {
                val eventTitle = space?.name ?: item.caption ?: "Reminder"
                action = SpaceAction(
                    label = "Reminder: $dateValue",
                    actionType = SpaceActionType.REMINDER,
                    payload = "$eventTitle on $dateValue",
                    reasoning = "Detected date signal"
                )
            }
        }

        // 4. URLs / Deep Links (25 pts)
        val urlMatch = URL_REGEX.find(combined)?.value
        if (!urlMatch.isNullOrBlank() || combined.contains("amazon.com", ignoreCase = true) || combined.contains("lot.com", ignoreCase = true)) {
            score += 25
            val targetUrl = urlMatch ?: if (combined.contains("amazon", ignoreCase = true)) {
                "https://www.amazon.com/gp/css/order-history"
            } else {
                "https://www.lot.com"
            }
            if (action == null) {
                action = SpaceAction(
                    label = "Open Link",
                    actionType = SpaceActionType.OPEN_LINK,
                    payload = targetUrl,
                    reasoning = "Detected link/domain"
                )
            }
        }

        if (score <= 10) return null

        return PriorityItem(
            item = item,
            score = score,
            reasonLabel = reason.ifBlank { "Actionable Note" },
            primaryAction = action
        )
    }
}
