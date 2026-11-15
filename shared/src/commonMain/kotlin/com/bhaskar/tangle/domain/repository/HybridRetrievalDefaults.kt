package com.bhaskar.tangle.domain.repository

/**
 * Defines retrieval blend constants and scoring mathematics for hybrid memory retrieval:
 * Score = (0.6 * S_vector) + (0.4 * S_keyword)
 *
 * Blends dense semantic vector embeddings with sparse keyword and entity token recognition
 * to ensure exact identifiers (PNRs, dates, currency amounts) rank reliably above pure semantic proximity.
 */
object HybridRetrievalDefaults {
    const val VECTOR_WEIGHT = 0.6f
    const val KEYWORD_WEIGHT = 0.4f

    /**
     * Combines Vector Cosine Similarity (weight 0.6) with Fuzzy Keyword / Entity Token Score (weight 0.4).
     */
    fun computeHybridScore(vectorSimilarity: Float, keywordScore: Float): Float {
        val v = vectorSimilarity.coerceIn(0f, 1f)
        val k = keywordScore.coerceIn(0f, 1f)
        return (v * VECTOR_WEIGHT) + (k * KEYWORD_WEIGHT)
    }

    /**
     * Computes a fuzzy keyword and entity token match score in [0.0, 1.0].
     * Evaluates exact phrase matches, entity tokens (dates, currencies, codes),
     * and partial token overlaps against the target text.
     */
    fun computeKeywordScore(query: String, targetText: String): Float {
        val qClean = query.trim().lowercase()
        val tClean = targetText.trim().lowercase()
        if (qClean.isEmpty() || tClean.isEmpty()) return 0f

        var score = 0f

        // 1. Exact phrase match: strong signal (+0.50)
        if (tClean.contains(qClean)) {
            score += 0.50f
        }

        // 2. Tokenize query into meaningful tokens (length >= 2, skipping trivial stopwords)
        val stopwords = setOf("the", "and", "for", "with", "from", "that", "this", "are", "was", "has", "have", "what", "where", "when", "how", "who", "which", "about", "does", "did")
        val tokens = qClean.split(Regex("[^a-zA-Z0-9]+"))
            .filter { it.length >= 2 && it !in stopwords }

        if (tokens.isEmpty()) {
            return score.coerceIn(0f, 1f)
        }

        var matchedTokenCount = 0
        var entityBonus = 0f

        for (token in tokens) {
            val isEntity = token.any { it.isDigit() } || token.length >= 6
            if (tClean.contains(token)) {
                matchedTokenCount++
                if (isEntity) {
                    entityBonus += 0.20f
                }
            } else {
                // Prefix or fuzzy match (e.g. "hetzn" matches "hetzner")
                if (token.length >= 4 && tClean.split(Regex("[^a-zA-Z0-9]+")).any { it.startsWith(token) || token.startsWith(it) }) {
                    matchedTokenCount++
                    score += 0.05f
                }
            }
        }

        val tokenCoverage = (matchedTokenCount.toFloat() / tokens.size.toFloat()) * 0.40f
        score += tokenCoverage + entityBonus.coerceAtMost(0.30f)

        return score.coerceIn(0f, 1f)
    }
}
