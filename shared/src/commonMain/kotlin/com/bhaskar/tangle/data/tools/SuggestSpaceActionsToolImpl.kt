package com.bhaskar.tangle.data.tools

import com.bhaskar.tangle.domain.inference.InferenceClient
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

        val joinedSnippets = snippets.take(8).mapIndexed { index, text ->
            "[${index + 1}] ${text.take(240)}"
        }.joinToString("\n")

        val prompt = """
            Task: Suggest up to 3 actionable mobile shortcuts for the space "${input.spaceName}" based on its notes.
            Allowed TYPE values: COPY_VALUE, SUM_EXPENSES, REMINDER, OPEN_LINK, SUMMARY_NOTE
            Output format (1 action per line, maximum 3 lines, no extra text):
            TYPE | LABEL | PAYLOAD

            Notes:
            $joinedSnippets

            Actions (TYPE | LABEL | PAYLOAD):
        """.trimIndent()

        val rawResponse = runCatching {
            inferenceClient.generateResponse(prompt, role = ModelRole.ACTION)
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
            val cleaned = rawLine
                .trim()
                .removePrefix("- ")
                .removePrefix("* ")
                .replace(LEADING_NUMBER_REGEX, "")
                .trim('`', '"', '\'', ' ')
            if (cleaned.isBlank() || !cleaned.contains('|')) continue

            val parts = cleaned.split('|').map { it.trim() }
            if (parts.size < 3) continue

            val type = parseActionType(parts[0]) ?: continue
            val label = parts[1].trim('*', '"', '\'', '`', ' ').takeIf { it.isNotBlank() } ?: continue
            val payload = parts.drop(2).joinToString(" | ").trim('`', '"', '\'', ' ').takeIf { it.isNotBlank() } ?: continue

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

        // 2. Extract URLs
        val firstUrl = URL_REGEX.find(combined)?.value?.trimEnd('.', ',', ';', ')')
        if (!firstUrl.isNullOrBlank() && actions.size < 3) {
            actions.add(
                SpaceAction(
                    label = "Open Link",
                    actionType = SpaceActionType.OPEN_LINK,
                    payload = firstUrl,
                    reasoning = "Deterministic fallback: detected URL in space items"
                )
            )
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
        private val LEADING_NUMBER_REGEX = Regex("""^\d+[.)]\s*""")
        private val CURRENCY_REGEX = Regex(
            """(?:([₹$€£¥]|USD|INR|EUR|GBP|JPY|Rs\.?)\s*(\d[\d,]*(?:\.\d{1,2})?))|(?:(\d[\d,]*(?:\.\d{1,2})?)\s*(USD|INR|EUR|GBP|JPY))""",
            RegexOption.IGNORE_CASE
        )
        private val URL_REGEX = Regex("""https?://[^\s)\]"'>]+""", RegexOption.IGNORE_CASE)
        private val DATE_REGEX = Regex(
            """\b(\d{4}-\d{2}-\d{2}|\d{1,2}/\d{1,2}/\d{2,4}|(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\s+\d{1,2}(?:,\s*\d{4})?|\d{1,2}\s+(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*(?:\s+\d{4})?)\b""",
            RegexOption.IGNORE_CASE
        )
        private val REFERENCE_CODE_REGEX = Regex("""\b([A-Z]{2,4}-?\d{2,6}[A-Z0-9]*)\b""")
    }
}
