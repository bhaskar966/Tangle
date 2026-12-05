package com.bhaskar.tangle.domain.search

import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.Space
import com.bhaskar.tangle.domain.model.caption
import com.bhaskar.tangle.domain.model.displayDescription
import com.bhaskar.tangle.domain.model.displayTitle

data class SpaceSearchMatchResult(
    val space: Space,
    val score: Int
)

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
        val displayTitleLower = item.displayTitle.trim().lowercase()
        val displayDescLower = item.displayDescription.trim().lowercase()
        val text = (item.extractedText ?: "").lowercase()
        val caption = (item.caption ?: "").lowercase()
        val spaceName = (space?.name ?: "").lowercase()
        val contentType = item.contentType.name.lowercase()
        val signalsList = item.clusterExplanation?.matchedSignals ?: emptyList()
        val signalsText = signalsList.joinToString(" ") { "${it.label} ${it.detail}" }.lowercase()

        val tokens = tokenizeQuery(qClean)
        if (tokens.isEmpty()) return null

        val itemDirectText = "$fileName $displayTitleLower $caption $displayDescLower $text $contentType $signalsText"
        val allSearchableText = "$itemDirectText $spaceName"
        val allWords = allSearchableText.split(NON_ALNUM_REGEX)

        // --- HARD RELEVANCE GATE ---
        val matchesAnyToken = tokens.any { token ->
            allSearchableText.contains(token) ||
                (token.length >= 3 && allWords.any { word -> word.startsWith(token) })
        }
        if (!matchesAnyToken && !allSearchableText.contains(qClean)) {
            return null
        }

        // --- MULTI-TIER SCORING (Direct item fields rank strictly above space-only matches) ---
        var score: Int
        var matchedFieldLabel: String
        var matchedSnippet: String

        val isExactPhraseInTitleOrFile = displayTitleLower.contains(qClean) || caption.contains(qClean) || fileName.contains(qClean)
        val isExactPhraseInItemBody = text.contains(qClean) || displayDescLower.contains(qClean) ||
            signalsText.contains(qClean) || contentType.contains(qClean)
        val isExactPhraseInSpace = spaceName.contains(qClean)

        if (isExactPhraseInTitleOrFile) {
            // Tier 1 (110 pts): Exact phrase in item title, caption, or filename
            score = 110
            if (fileName.contains(qClean)) {
                matchedFieldLabel = "File"
                matchedSnippet = item.rawStoragePath.substringAfterLast('/').substringAfterLast('\\')
            } else {
                matchedFieldLabel = "Title"
                matchedSnippet = (item.caption ?: item.displayTitle).take(60)
            }
        } else if (isExactPhraseInItemBody) {
            // Tier 2 (90 pts): Exact phrase in extracted content, description, or matched signals
            score = 90
            val matchingSignal = signalsList.firstOrNull { "${it.label} ${it.detail}".contains(qClean, ignoreCase = true) }
            if (matchingSignal != null) {
                matchedFieldLabel = "Signal: ${matchingSignal.label}"
                matchedSnippet = "${matchingSignal.label} · ${matchingSignal.detail}"
            } else if (text.contains(qClean)) {
                matchedFieldLabel = "Content"
                matchedSnippet = extractSnippetFromText(item.extractedText.orEmpty(), qClean)
            } else if (displayDescLower.contains(qClean)) {
                matchedFieldLabel = "Description"
                matchedSnippet = item.displayDescription.take(75)
            } else {
                matchedFieldLabel = "Type"
                matchedSnippet = item.contentType.name
            }
        } else if (isExactPhraseInSpace) {
            // Tier 3 (70 pts): Exact phrase matched only via assigned Space name
            score = 70
            matchedFieldLabel = "Space: ${space?.name}"
            matchedSnippet = "Matched Space \"${space?.name}\""
        } else {
            // Check if ALL query tokens are present (AND match)
            val allTokensInItemDirect = tokens.all { token -> itemDirectText.contains(token) }
            val allTokensPresent = allTokensInItemDirect || tokens.all { token -> allSearchableText.contains(token) }

            if (allTokensPresent) {
                // Tier 4 (60 pts): All query tokens present across fields
                score = 60
                val matchingSignal = signalsList.firstOrNull { sig ->
                    tokens.any { t -> "${sig.label} ${sig.detail}".contains(t, ignoreCase = true) }
                }
                if (allTokensInItemDirect && text.isNotBlank() && tokens.any { text.contains(it) }) {
                    matchedFieldLabel = "Content"
                    val hitToken = tokens.firstOrNull { text.contains(it) } ?: tokens.first()
                    matchedSnippet = extractSnippetFromText(item.extractedText.orEmpty(), hitToken)
                } else if (matchingSignal != null) {
                    matchedFieldLabel = "Signal: ${matchingSignal.label}"
                    matchedSnippet = "${matchingSignal.label} · ${matchingSignal.detail}"
                } else {
                    matchedFieldLabel = "Content"
                    matchedSnippet = extractSnippetFromText(item.extractedText.orEmpty(), tokens.first())
                }
            } else {
                // Check if all tokens prefix match (>= 3 chars)
                val allTokensPrefix = tokens.all { token ->
                    token.length >= 3 && allWords.any { word -> word.startsWith(token) }
                }

                if (allTokensPrefix) {
                    // Tier 5 (30 pts): Prefix match on words in the item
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

    fun matchSpace(space: Space, query: String): SpaceSearchMatchResult? {
        val qClean = query.trim().lowercase()
        if (qClean.isEmpty()) return null

        val nameLower = space.name.trim().lowercase()
        if (nameLower.isEmpty()) return null

        val tokens = tokenizeQuery(qClean)
        if (tokens.isEmpty()) return null

        val nameWords = nameLower.split(NON_ALNUM_REGEX).filter { it.isNotBlank() }
        val score = when {
            nameLower == qClean -> 120
            nameLower.startsWith(qClean) -> 100
            nameLower.contains(qClean) -> 80
            tokens.all { token -> nameLower.contains(token) } -> 60
            tokens.all { token -> token.length >= 3 && nameWords.any { it.startsWith(token) } } -> 30
            else -> return null
        }

        return SpaceSearchMatchResult(space = space, score = score)
    }

    private fun tokenizeQuery(qClean: String): List<String> {
        val allTokens = qClean.split(NON_ALNUM_REGEX)
            .filter { it.isNotBlank() && it !in STOPWORDS }
        return allTokens.ifEmpty {
            qClean.split(NON_ALNUM_REGEX).filter { it.isNotBlank() }
        }
    }

    private val NON_ALNUM_REGEX = Regex("[^a-zA-Z0-9]+")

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
