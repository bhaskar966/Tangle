package com.bhaskar.tangle.domain.search

import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.Space
import com.bhaskar.tangle.domain.model.caption
import com.bhaskar.tangle.domain.model.displayDescription

data class SearchMatchResult(
    val item: Item,
    val score: Int,
    val matchedFieldLabel: String,
    val matchedSnippet: String
) {
    /**
     * Formats the snippet description for UI result cards, prefixing the matching field label
     * during active queries or falling back to the item's natural summary when idle.
     */
    fun formatSnippet(query: String): String =
        if (query.isNotBlank() && matchedSnippet.isNotBlank()) {
            "$matchedFieldLabel: $matchedSnippet"
        } else {
            item.displayDescription
        }
}

/**
 * Executes high-precision lexical search over local items across 6 metadata and content dimensions.
 *
 * Implements a strict hard-relevance gate (token prefix >= 3 chars or exact substring) followed by a
 * 4-tier scoring hierarchy (Tier 1: metadata exact phrase = 100, Tier 2: content exact phrase = 80,
 * Tier 3: multi-token AND conjunctive = 60, Tier 4: partial token prefix = 30) to eliminate
 * false positives without requiring heavy external index dependencies.
 */
object FullDatabaseSearchMatcher {

    private val STOPWORDS = setOf(
        "the", "and", "for", "with", "from", "that", "this", "are", "was",
        "has", "have", "what", "where", "when", "how", "who", "which", "about",
        "does", "did", "into"
    )

    /**
     * Matches an item against a search query across all 6 database fields:
     * 1. Display filename / title
     * 2. item.caption
     * 3. item.extractedText
     * 4. Assigned Space name
     * 5. item.contentType.name
     * 6. item.clusterExplanation?.matchedSignals
     *
     * Hard Relevance Gate:
     * If the item matches ZERO query tokens (neither exact phrase, nor word boundary, nor prefix >= 3 chars),
     * returns null so unrelated items are strictly excluded.
     */
    fun match(item: Item, space: Space?, query: String): SearchMatchResult? {
        val qClean = query.trim().lowercase()
        if (qClean.isEmpty()) return null

        val fileName = item.rawStoragePath
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .trim()
            .lowercase()
        val text = (item.extractedText ?: "").lowercase()
        val caption = (item.caption ?: "").lowercase()
        val spaceName = (space?.name ?: "").lowercase()
        val contentType = item.contentType.name.lowercase()
        val signalsList = item.clusterExplanation?.matchedSignals ?: emptyList()
        val signalsText = signalsList.joinToString(" ") { "${it.label} ${it.detail}" }.lowercase()

        val allTokens = qClean.split(Regex("[^a-zA-Z0-9]+"))
            .filter { it.isNotBlank() && it !in STOPWORDS }
        val tokens = allTokens.ifEmpty {
            qClean.split(Regex("[^a-zA-Z0-9]+")).filter { it.isNotBlank() }
        }
        if (tokens.isEmpty()) return null

        val allSearchableText = "$fileName $caption $text $spaceName $contentType $signalsText"

        // --- HARD RELEVANCE GATE ---
        val matchesAnyToken = tokens.any { token ->
            allSearchableText.contains(token) ||
                (token.length >= 3 && allSearchableText.split(Regex("[^a-zA-Z0-9]+")).any { word -> word.startsWith(token) })
        }
        if (!matchesAnyToken && !allSearchableText.contains(qClean)) {
            return null
        }

        // --- MULTI-TIER SCORING ---
        var score: Int
        var matchedFieldLabel: String
        var matchedSnippet: String

        val isExactPhraseInMeta = fileName.contains(qClean) || caption.contains(qClean) || spaceName.contains(qClean)
        val isExactPhraseInBody = text.contains(qClean) || signalsText.contains(qClean) || contentType.contains(qClean)

        if (isExactPhraseInMeta) {
            // Tier 1 (100 pts): Exact phrase in filename, caption, or Space.name
            score = 100
            if (spaceName.contains(qClean)) {
                matchedFieldLabel = "Space: ${space?.name}"
                matchedSnippet = "Matched Space \"${space?.name}\""
            } else if (fileName.contains(qClean)) {
                matchedFieldLabel = "File"
                matchedSnippet = item.rawStoragePath.substringAfterLast('/').substringAfterLast('\\')
            } else {
                matchedFieldLabel = "Title"
                matchedSnippet = item.caption?.take(60) ?: ""
            }
        } else if (isExactPhraseInBody) {
            // Tier 2 (80 pts): Exact phrase in extractedText or matchedSignals
            score = 80
            val matchingSignal = signalsList.firstOrNull { "${it.label} ${it.detail}".contains(qClean, ignoreCase = true) }
            if (matchingSignal != null) {
                matchedFieldLabel = "Signal: ${matchingSignal.label}"
                matchedSnippet = "${matchingSignal.label} · ${matchingSignal.detail}"
            } else if (text.contains(qClean)) {
                matchedFieldLabel = "Content"
                matchedSnippet = extractSnippetFromText(item.extractedText.orEmpty(), qClean)
            } else {
                matchedFieldLabel = "Type"
                matchedSnippet = item.contentType.name
            }
        } else {
            // Check if ALL query tokens are present (AND match)
            val allTokensPresent = tokens.all { token -> allSearchableText.contains(token) }

            if (allTokensPresent) {
                // Tier 3 (60 pts): All query tokens present across fields
                score = 60
                val matchingSignal = signalsList.firstOrNull { sig ->
                    tokens.any { t -> "${sig.label} ${sig.detail}".contains(t, ignoreCase = true) }
                }
                if (matchingSignal != null) {
                    matchedFieldLabel = "Signal: ${matchingSignal.label}"
                    matchedSnippet = "${matchingSignal.label} · ${matchingSignal.detail}"
                } else {
                    matchedFieldLabel = "Content"
                    matchedSnippet = extractSnippetFromText(item.extractedText.orEmpty(), tokens.first())
                }
            } else {
                // Check if all tokens prefix match (>= 3 chars)
                val allTokensPrefix = tokens.all { token ->
                    token.length >= 3 && allSearchableText.split(Regex("[^a-zA-Z0-9]+")).any { word -> word.startsWith(token) }
                }

                if (allTokensPrefix) {
                    // Tier 4 (30 pts): Prefix match on words in the item
                    score = 30
                    matchedFieldLabel = "Partial"
                    matchedSnippet = extractSnippetFromText(item.extractedText.orEmpty(), tokens.first())
                } else {
                    // Strictly exclude items that do not meet any tier
                    return null
                }
            }
        }

        if (matchedSnippet.isBlank()) {
            val matchingSignal = signalsList.firstOrNull { sig ->
                tokens.any { t -> "${sig.label} ${sig.detail}".contains(t, ignoreCase = true) }
            }
            if (matchingSignal != null) {
                matchedFieldLabel = "Signal: ${matchingSignal.label}"
                matchedSnippet = "${matchingSignal.label} · ${matchingSignal.detail}"
            } else if (space != null && tokens.any { spaceName.contains(it) }) {
                matchedFieldLabel = "Space: ${space.name}"
                matchedSnippet = space.name
            } else {
                matchedSnippet = item.extractedText?.lines()?.firstOrNull { it.isNotBlank() }?.take(70)
                    ?: item.rawStoragePath.substringAfterLast('/').substringAfterLast('\\')
            }
        }

        return SearchMatchResult(
            item = item,
            score = score,
            matchedFieldLabel = matchedFieldLabel,
            matchedSnippet = matchedSnippet
        )
    }

    private fun extractSnippetFromText(fullText: String, target: String): String {
        if (fullText.isBlank() || target.isBlank()) return ""
        val line = fullText.lines().firstOrNull { it.contains(target, ignoreCase = true) }
        if (!line.isNullOrBlank()) {
            val trimmed = line.trim()
            return if (trimmed.length > 75) trimmed.take(75) + "…" else trimmed
        }
        return fullText.trim().replace(Regex("\\s+"), " ").take(75)
    }
}
