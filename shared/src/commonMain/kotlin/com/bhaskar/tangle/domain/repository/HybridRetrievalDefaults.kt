package com.bhaskar.tangle.domain.repository

import kotlin.math.ln

/**
 * Defines retrieval blend constants and scoring mathematics for hybrid memory retrieval:
 * - Okapi BM25 lexical scoring (k1 = 1.5, b = 0.75) with whole-token matching and entity weighting
 * - Reciprocal Rank Fusion (RRF, k = 60) + weighted linear combination (0.6 Vector + 0.4 Keyword)
 *
 * Blends dense semantic vector embeddings with sparse keyword and entity token recognition
 * to ensure exact identifiers (PNRs, dates, currency amounts) rank reliably above pure semantic proximity.
 */
object HybridRetrievalDefaults {
    const val VECTOR_WEIGHT = 0.6f
    const val KEYWORD_WEIGHT = 0.4f
    const val BM25_K1 = 1.5f
    const val BM25_B = 0.75f
    const val RRF_K = 60f

    private val STOPWORDS = setOf(
        "the", "and", "for", "with", "from", "that", "this", "are", "was", "has", "have",
        "what", "where", "when", "how", "who", "which", "about", "does", "did", "your",
        "my", "in", "on", "to", "of", "is", "it", "at", "by", "or", "an", "as", "be",
        "can", "will", "into", "according", "notes", "saved", "note"
    )

    /**
     * Combines Vector Cosine Similarity (weight 0.6) with Fuzzy Keyword / Entity Token Score (weight 0.4).
     */
    fun computeHybridScore(vectorSimilarity: Float, keywordScore: Float): Float {
        val v = vectorSimilarity.coerceIn(0f, 1f)
        val k = keywordScore.coerceIn(0f, 1f)
        return (v * VECTOR_WEIGHT) + (k * KEYWORD_WEIGHT)
    }

    /**
     * Zero-regex alphanumeric tokenizer returning lowercase tokens of length >= [minLen].
     */
    fun tokenize(text: String, minLen: Int = 2): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        for (ch in text) {
            if (ch.isLetterOrDigit()) {
                sb.append(ch.lowercaseChar())
            } else if (sb.isNotEmpty()) {
                if (sb.length >= minLen) {
                    out.add(sb.toString())
                }
                sb.setLength(0)
            }
        }
        if (sb.length >= minLen) {
            out.add(sb.toString())
        }
        return out
    }

    /**
     * Computes a keyword and entity token match score in [0.0, 1.0] using whole-token and stem matching
     * (so short tokens like "in" never false-match inside "invoice").
     */
    fun computeKeywordScore(query: String, targetText: String): Float {
        val qClean = query.trim().lowercase()
        val tClean = targetText.trim().lowercase()
        if (qClean.isEmpty() || tClean.isEmpty()) return 0f

        var score = 0f

        // 1. Exact phrase match: strong signal (+0.50)
        if (qClean.length >= 4 && tClean.contains(qClean)) {
            score += 0.50f
        }

        // 2. Tokenize query & target into meaningful whole words (length >= 2, skipping stopwords)
        val queryTokens = tokenize(qClean, minLen = 2).filter { it !in STOPWORDS }.distinct()
        if (queryTokens.isEmpty()) {
            return score.coerceIn(0f, 1f)
        }

        val targetTokens = tokenize(tClean, minLen = 2)
        if (targetTokens.isEmpty()) {
            return score.coerceIn(0f, 1f)
        }
        val targetTokenSet = targetTokens.toSet()

        var weightedHits = 0f
        var totalWeight = 0f
        var entityBonus = 0f

        for (token in queryTokens) {
            val hasDigit = token.any { it.isDigit() }
            val tokenWeight = when {
                hasDigit -> 2.0f
                token.length >= 7 -> 1.5f
                token.length >= 5 -> 1.2f
                else -> 1.0f
            }
            totalWeight += tokenWeight

            if (token in targetTokenSet) {
                weightedHits += tokenWeight
                if (hasDigit || token.length >= 6) {
                    entityBonus += 0.18f
                }
            } else if (token.length >= 4 && targetTokens.any {
                    it.length >= 4 && (it.startsWith(token) || token.startsWith(it))
                }
            ) {
                weightedHits += tokenWeight * 0.85f
                score += 0.05f
            } else if (hasDigit && token.length >= 3 && tClean.contains(token)) {
                weightedHits += tokenWeight * 0.90f
                entityBonus += 0.15f
            }
        }

        val tokenCoverage = if (totalWeight > 0f) (weightedHits / totalWeight) * 0.45f else 0f
        score += tokenCoverage + entityBonus.coerceAtMost(0.35f)

        return score.coerceIn(0f, 1f)
    }

    /**
     * Computes normalized Okapi BM25 scores in [0.0, 1.0] across a list of documents.
     */
    fun computeBm25Scores(query: String, documents: List<String>): List<Float> {
        if (documents.isEmpty()) return emptyList()
        val queryTokens = tokenize(query, minLen = 2).filter { it !in STOPWORDS }.distinct()
        if (queryTokens.isEmpty()) return List(documents.size) { 0f }

        val docTokenLists = documents.map { tokenize(it, minLen = 2) }
        val avgDocLen = docTokenLists.sumOf { it.size }.toFloat().div(documents.size.coerceAtLeast(1)).coerceAtLeast(1f)
        val nDocs = documents.size.toFloat()

        val docFreq = mutableMapOf<String, Int>()
        for (qTok in queryTokens) {
            var df = 0
            for (dTokens in docTokenLists) {
                if (dTokens.any { it == qTok || (qTok.length >= 4 && it.length >= 4 && (it.startsWith(qTok) || qTok.startsWith(it))) }) {
                    df++
                }
            }
            docFreq[qTok] = df
        }

        val rawScores = FloatArray(documents.size)
        var maxRaw = 0f
        for (i in documents.indices) {
            val dTokens = docTokenLists[i]
            if (dTokens.isEmpty()) continue
            val docLen = dTokens.size.toFloat()
            var s = 0f
            for (qTok in queryTokens) {
                val tf = dTokens.count {
                    it == qTok || (qTok.length >= 4 && it.length >= 4 && (it.startsWith(qTok) || qTok.startsWith(it)))
                }.toFloat()
                if (tf <= 0f) continue
                val df = (docFreq[qTok] ?: 0).toFloat()
                val idf = ln(1f + (nDocs - df + 0.5f) / (df + 0.5f))
                val denom = tf + BM25_K1 * (1f - BM25_B + BM25_B * (docLen / avgDocLen))
                val hasDigit = qTok.any { it.isDigit() }
                val boost = if (hasDigit) 1.35f else 1.0f
                s += idf * ((tf * (BM25_K1 + 1f)) / denom) * boost
            }
            rawScores[i] = s
            if (s > maxRaw) maxRaw = s
        }

        if (maxRaw <= 0f) return List(documents.size) { 0f }
        return rawScores.map { (it / maxRaw).coerceIn(0f, 1f) }
    }
}
