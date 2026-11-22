package com.bhaskar.tangle.data.tools

import com.bhaskar.tangle.data.parsing.WebLinkParser
import com.bhaskar.tangle.domain.inference.InferenceClient
import com.bhaskar.tangle.domain.inference.InferenceConstants
import com.bhaskar.tangle.domain.inference.ModelRole
import com.bhaskar.tangle.domain.tools.AgentTool
import com.bhaskar.tangle.domain.tools.SpaceAction
import com.bhaskar.tangle.domain.tools.SpaceActionType
import com.bhaskar.tangle.domain.tools.SuggestSpaceActionsInput
import com.bhaskar.tangle.domain.tools.SuggestSpaceActionsOutput
import kotlin.math.roundToLong

class SuggestSpaceActionsToolImpl(
    private val inferenceClient: InferenceClient
) : AgentTool<SuggestSpaceActionsInput, SuggestSpaceActionsOutput> {

    override suspend fun execute(input: SuggestSpaceActionsInput): SuggestSpaceActionsOutput {
        val snippets = input.itemSnippets.map { it.trim() }.filter { it.isNotBlank() }
        if (snippets.isEmpty()) {
            return SuggestSpaceActionsOutput(emptyList())
        }

        val joinedSnippets = snippets.take(InferenceConstants.MAX_ACTION_SNIPPETS).mapIndexed { index, text ->
            "[${index + 1}] ${text.take(InferenceConstants.MAX_ACTION_SNIPPET_LENGTH)}"
        }.joinToString("\n")

        val prompt = """
            Task: Suggest up to 3 actionable mobile shortcuts for the space "${input.spaceName}" based on its notes.
            Allowed TYPE values:
            - OPEN_LINK: If notes contain domain links or web references (e.g. Amazon order history, airline check-in like lot.com/ana.co.jp, hotel reservations, or invoices). Format PAYLOAD as a valid URL starting with https://.
            - REMINDER: If notes mention specific dates, flight times, or appointments. Format PAYLOAD with event title and date.
            - COPY_VALUE: If notes contain confirmation codes, flight PNRs, booking IDs, or passwords. Format PAYLOAD with the exact code.
            - SUM_EXPENSES: If notes contain itemized receipts or costs. Format PAYLOAD with total sum.
            - SUMMARY_NOTE: If a quick overview note is useful.
            Output format (1 action per line, maximum 3 lines, no extra text):
            TYPE | LABEL | PAYLOAD

            Example:
            COPY_VALUE | Copy Flight PNR | KC2027X
            REMINDER | Flight to Krakow | 2027-05-19 10:30
            SUM_EXPENSES | Total Trip Cost | ${'$'}880.50

            Notes:
            $joinedSnippets

            Actions (TYPE | LABEL | PAYLOAD):
        """.trimIndent()

        val rawResponse = runCatching {
            inferenceClient.generateResponse(prompt, role = ModelRole.REASONING)
        }.getOrNull()

        val parsedActions = if (!rawResponse.isNullOrBlank()) {
            parseActionLines(rawResponse)
        } else {
            emptyList()
        }

        if (parsedActions.isNotEmpty()) {
            return SuggestSpaceActionsOutput(parsedActions.take(3))
        }

        return SuggestSpaceActionsOutput(extractDeterministicFallbackActions(input.spaceName, snippets))
    }

    internal fun parseActionLines(rawText: String): List<SpaceAction> {
        val results = mutableListOf<SpaceAction>()
        for (rawLine in rawText.lineSequence()) {
            if (results.size >= 3) break
            val cleaned = stripLeadingListPrefix(
                rawLine
                    .trim()
                    .removePrefix("- ")
                    .removePrefix("* ")
            ).trim('`', '"', '\'', ' ')
            if (cleaned.isBlank() || !cleaned.contains('|')) continue
            if (cleaned.equals("TYPE | LABEL | PAYLOAD", ignoreCase = true)) continue

            val parts = cleaned.split('|').map { it.trim() }
            if (parts.size < 3) continue

            val type = parseActionType(parts[0]) ?: continue
            val label = parts[1].trim('*', '"', '\'', '`', ' ').takeIf { it.isNotBlank() } ?: continue
            val rawPayload = parts.drop(2).joinToString(" | ").trim('`', '"', '\'', ' ').takeIf { it.isNotBlank() } ?: continue
            val payload = if (type == SpaceActionType.OPEN_LINK) {
                if (!rawPayload.startsWith("http://", ignoreCase = true) && !rawPayload.startsWith("https://", ignoreCase = true)) {
                    "https://$rawPayload"
                } else rawPayload
            } else rawPayload

            results.add(
                SpaceAction(
                    label = label,
                    actionType = type,
                    payload = payload,
                    reasoning = "Suggested by Action LLM (ModelRole.ACTION)"
                )
            )
        }
        return results
    }

    private fun parseActionType(token: String): SpaceActionType? {
        val normalized = token.trim().uppercase().replace(' ', '_').replace('-', '_')
        SpaceActionType.entries.firstOrNull { it.name == normalized }?.let { return it }
        return when {
            normalized.contains("COPY") -> SpaceActionType.COPY_VALUE
            normalized.contains("SUM") && normalized.contains("EXPENSE") -> SpaceActionType.SUM_EXPENSES
            normalized == "SUM" || normalized == "EXPENSE" || normalized == "EXPENSES" -> SpaceActionType.SUM_EXPENSES
            normalized.contains("REMIND") -> SpaceActionType.REMINDER
            normalized.contains("LINK") || normalized.contains("URL") -> SpaceActionType.OPEN_LINK
            normalized.contains("SUMMARY") || normalized.contains("NOTE") -> SpaceActionType.SUMMARY_NOTE
            else -> null
        }
    }

    internal fun extractDeterministicFallbackActions(
        spaceName: String,
        snippets: List<String>
    ): List<SpaceAction> {
        val combined = snippets.joinToString("\n")
        val actions = mutableListOf<SpaceAction>()

        // 1. Sum currency expenses ($, ₹, €, £, ¥, USD, INR, EUR)
        val currencyMatches = CURRENCY_REGEX.findAll(combined).mapNotNull { match ->
            val symbolRaw = match.groupValues[1].ifBlank { match.groupValues[3] }.uppercase()
            val numberRaw = match.groupValues[2].ifBlank { match.groupValues[4] }.replace(",", "")
            val amount = numberRaw.toDoubleOrNull() ?: return@mapNotNull null
            if (amount <= 0.0) return@mapNotNull null
            val symbol = when (symbolRaw) {
                "USD", "$" -> "$"
                "INR", "₹", "RS", "RS." -> "₹"
                "EUR", "€" -> "€"
                "GBP", "£" -> "£"
                "JPY", "¥" -> "¥"
                else -> "$"
            }
            symbol to amount
        }.toList()

        if (currencyMatches.isNotEmpty()) {
            val dominantSymbol = currencyMatches.groupBy { it.first }
                .maxByOrNull { it.value.size }?.key ?: "$"
            val matchingAmounts = currencyMatches.filter { it.first == dominantSymbol }.map { it.second }
            val total = matchingAmounts.sum()
            val formattedTotal = formatAmount(dominantSymbol, total)
            val breakdown = matchingAmounts.joinToString(" + ") { formatAmount(dominantSymbol, it) }
            actions.add(
                SpaceAction(
                    label = "Sum Expenses ($formattedTotal)",
                    actionType = SpaceActionType.SUM_EXPENSES,
                    payload = if (matchingAmounts.size > 1) "$breakdown = $formattedTotal" else formattedTotal,
                    reasoning = "Deterministic fallback: summed ${matchingAmounts.size} currency value(s)"
                )
            )
        }

        // 2. Extract URLs and domain deep-links (Amazon, airlines, hotel bookings, receipts)
        val domainMatch = DOMAIN_OR_URL_REGEX.find(combined)?.value?.trimEnd('.', ',', ';', ')')
        if (!domainMatch.isNullOrBlank() && actions.size < 3) {
            actions.add(classifyUrlAction(domainMatch))
        } else if (actions.size < 3) {
            if (combined.contains("amazon", ignoreCase = true)) {
                actions.add(
                    SpaceAction(
                        label = "Open Amazon Order",
                        actionType = SpaceActionType.OPEN_LINK,
                        payload = "https://www.amazon.com/gp/css/order-history",
                        reasoning = "Official Amazon order history link"
                    )
                )
            } else if (combined.contains("lot", ignoreCase = true) && (combined.contains("flight", ignoreCase = true) || combined.contains("pnr", ignoreCase = true))) {
                actions.add(
                    SpaceAction(
                        label = "Open LOT Airlines",
                        actionType = SpaceActionType.OPEN_LINK,
                        payload = "https://www.lot.com/my-booking",
                        reasoning = "Official LOT flight management portal"
                    )
                )
            }
        }

        // 3. Extract Dates for Reminders
        val firstDate = DATE_REGEX.find(combined)?.value
        if (!firstDate.isNullOrBlank() && actions.size < 3) {
            actions.add(
                SpaceAction(
                    label = "Reminder: $firstDate",
                    actionType = SpaceActionType.REMINDER,
                    payload = "${spaceName.ifBlank { "Space" }} event on $firstDate",
                    reasoning = "Deterministic fallback: detected date in space items"
                )
            )
        }

        // 4. Extract Booking / Flight / PNR / Reference codes
        val codeMatch = REFERENCE_CODE_REGEX.find(combined)?.value
        if (!codeMatch.isNullOrBlank() && actions.size < 3) {
            actions.add(
                SpaceAction(
                    label = "Copy $codeMatch",
                    actionType = SpaceActionType.COPY_VALUE,
                    payload = codeMatch,
                    reasoning = "Deterministic fallback: detected reference or flight/booking code"
                )
            )
        }

        // 5. Guarantee at least one useful summary action if no pattern matched
        if (actions.isEmpty()) {
            val summaryPayload = snippets.take(3).joinToString(" • ") { it.take(90) }
            actions.add(
                SpaceAction(
                    label = "Summarize ${spaceName.ifBlank { "Space" }}",
                    actionType = SpaceActionType.SUMMARY_NOTE,
                    payload = summaryPayload,
                    reasoning = "Deterministic fallback: condensed top space items"
                )
            )
        }

        return actions.take(3)
    }

    internal fun classifyUrlAction(rawUrl: String): SpaceAction {
        val cleanUrl = rawUrl.trim().trimEnd('.', ',', ';', ')')
        val effectiveUrl = if (cleanUrl.startsWith("http://", ignoreCase = true) || cleanUrl.startsWith("https://", ignoreCase = true)) {
            cleanUrl
        } else {
            "https://$cleanUrl"
        }
        val lower = cleanUrl.lowercase()
        val (label, reasoning) = when {
            lower.contains("amazon.") -> "Open Amazon Order" to "Direct link to Amazon order / tracking"
            lower.contains("lot.com") || lower.contains("airline") || lower.contains("flight") || lower.contains("ana.co") || lower.contains("delta.com") || lower.contains("lufthansa") -> "Open Flight Manager" to "Official airline check-in & flight status"
            lower.contains("booking.com") || lower.contains("airbnb.") || lower.contains("hotels.com") || lower.contains("hotel") -> "Open Reservation" to "Official stay & booking confirmation"
            lower.contains("uber.") || lower.contains("lyft.") -> "Open Ride Details" to "Transportation receipt & route"
            lower.contains("stripe.") || lower.contains("invoice") || lower.contains("receipt") -> "View Receipt" to "Official payment & invoice page"
            else -> {
                val domain = WebLinkParser.extractDomain(effectiveUrl)
                val actionLabel = if (domain.isNotBlank()) "Open on $domain" else "Open Official Page"
                actionLabel to "Official web link extracted from memory"
            }
        }
        return SpaceAction(
            label = label,
            actionType = SpaceActionType.OPEN_LINK,
            payload = effectiveUrl,
            reasoning = reasoning
        )
    }

    private fun stripLeadingListPrefix(text: String): String {
        var idx = 0
        while (idx < text.length && text[idx].isDigit()) idx++
        if (idx > 0 && idx < text.length && (text[idx] == '.' || text[idx] == ')')) {
            return text.substring(idx + 1).trimStart()
        }
        return text
    }

    private fun formatAmount(symbol: String, value: Double): String {
        val roundedCents = (value * 100.0).roundToLong()
        return if (roundedCents % 100L == 0L) {
            "$symbol${roundedCents / 100L}"
        } else {
            val whole = roundedCents / 100L
            val cents = (roundedCents % 100L).toString().padStart(2, '0')
            "$symbol$whole.$cents"
        }
    }

    companion object {
        private val CURRENCY_REGEX = Regex(
            """(?:([₹$€£¥]|USD|INR|EUR|GBP|JPY|Rs\.?)\s*(\d[\d,]*(?:\.\d{1,2})?))|(?:(\d[\d,]*(?:\.\d{1,2})?)\s*(USD|INR|EUR|GBP|JPY))""",
            RegexOption.IGNORE_CASE
        )
        val DOMAIN_OR_URL_REGEX = Regex(
            """(?i)\b(?:https?://[^\s)\]"'>]+|(?:www\.)?(?:[a-zA-Z0-9-]+\.)+(?:com|org|net|io|in|de|pl|jp|co|uk|ai|app|dev|edu|gov)(?:/[^\s)\]"'>]*)?)"""
        )
        private val DATE_REGEX = Regex(
            """\b(\d{4}-\d{2}-\d{2}|\d{1,2}/\d{1,2}/\d{2,4}|(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\s+\d{1,2}(?:,\s*\d{4})?|\d{1,2}\s+(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*(?:\s+\d{4})?)\b""",
            RegexOption.IGNORE_CASE
        )
        private val REFERENCE_CODE_REGEX = Regex("""\b([A-Z]{2,4}-?\d{2,6}[A-Z0-9]*)\b""")
    }
}
