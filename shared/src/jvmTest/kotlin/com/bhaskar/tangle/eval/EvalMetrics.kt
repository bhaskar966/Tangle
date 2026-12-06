package com.bhaskar.tangle.eval

import kotlin.math.ceil

data class ClusteringMetrics(
    val pairwisePrecision: Double,
    val pairwiseRecall: Double,
    val pairwiseF1: Double,
    val predictedClusterCount: Int,
    val goldClusterCount: Int,
    val validSpaceNameRate: Double
)

object EvalMetrics {

    private val GENERIC_TITLES = setOf(
        "home",
        "reddit",
        "welcome to reddit",
        "reddit - dive into anything",
        "untitled",
        "new space",
        "clipboard image",
        "captured image",
        "none",
        "null",
        "n/a",
        "unknown"
    )

    private val FILE_EXTENSIONS = setOf(
        ".pdf", ".docx", ".xlsx", ".csv", ".tsv", ".txt", ".png", ".jpg", ".jpeg", ".html", ".json"
    )

    fun normalizeForMatch(text: String): String {
        val sb = StringBuilder(text.length)
        var lastWasSpace = true
        for (ch in text.lowercase()) {
            if (ch.isLetterOrDigit() || ch == '.' || ch == '%' || ch == '$' || ch == '€' || ch == '£' || ch == '-' || ch == '#') {
                sb.append(ch)
                lastWasSpace = false
            } else if (!lastWasSpace) {
                sb.append(' ')
                lastWasSpace = true
            }
        }
        return sb.toString().trim()
    }

    fun tokenizeAlphaNum(text: String): List<String> {
        val tokens = mutableListOf<String>()
        val cur = StringBuilder()
        for (ch in text.lowercase()) {
            if (ch.isLetterOrDigit()) {
                cur.append(ch)
            } else if (cur.isNotEmpty()) {
                tokens.add(cur.toString())
                cur.setLength(0)
            }
        }
        if (cur.isNotEmpty()) tokens.add(cur.toString())
        return tokens
    }

    fun computeBodyRecall(extractedText: String?, goldKeyFacts: List<String>): Double {
        if (goldKeyFacts.isEmpty()) return 1.0
        if (extractedText.isNullOrBlank()) return 0.0

        val normText = normalizeForMatch(extractedText)
        val textTokens = tokenizeAlphaNum(extractedText).toSet()

        var hits = 0
        for (fact in goldKeyFacts) {
            val normFact = normalizeForMatch(fact)
            if (normFact.isNotBlank() && normText.contains(normFact)) {
                hits++
                continue
            }
            val factTokens = tokenizeAlphaNum(fact).filter { it.length >= 2 }
            if (factTokens.isNotEmpty()) {
                val matchedCount = factTokens.count { it in textTokens }
                if (matchedCount.toDouble() / factTokens.size >= 0.75) {
                    hits++
                }
            }
        }
        return hits.toDouble() / goldKeyFacts.size.toDouble()
    }

    fun isValidTitle(title: String?): Boolean {
        if (title.isNullOrBlank()) return false
        val trimmed = title.trim()
        if (trimmed.length !in 3..80) return false
        val lower = trimmed.lowercase()
        if (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("www.")) return false
        if (lower in GENERIC_TITLES) return false
        if (FILE_EXTENSIONS.any { lower.endsWith(it) }) return false
        // Must contain at least 2 letters
        if (trimmed.count { it.isLetter() } < 2) return false
        return true
    }

    fun isValidSpaceName(name: String?): Boolean {
        if (!isValidTitle(name)) return false
        val trimmed = name!!.trim()
        val words = trimmed.split(' ').filter { it.isNotBlank() }
        // Space names should be compact (1-5 words) and not contain URLs or truncation ellipsis
        if (words.size > 5) return false
        if (trimmed.contains("...")) return false
        return true
    }

    fun isSummaryFormatCompliant(summary: String?): Boolean {
        if (summary.isNullOrBlank()) return false
        val trimmed = summary.trim()
        val lower = trimmed.lowercase()
        if (lower.contains("title:") || lower.contains("summary:")) return false
        val wordCount = trimmed.split(' ', '\n', '\t').count { it.isNotBlank() }
        if (wordCount < 4 || wordCount > 55) return false
        return true
    }

    fun computeRecallAtK(retrievedIds: List<String>, goldIds: List<String>, k: Int): Double {
        if (goldIds.isEmpty()) return 1.0
        val topK = retrievedIds.take(k).toSet()
        val hits = goldIds.count { it in topK }
        return hits.toDouble() / goldIds.size.toDouble()
    }

    fun computeMrr(retrievedIds: List<String>, goldIds: List<String>): Double {
        if (goldIds.isEmpty()) return 1.0
        val goldSet = goldIds.toSet()
        for ((idx, id) in retrievedIds.withIndex()) {
            if (id in goldSet) return 1.0 / (idx + 1).toDouble()
        }
        return 0.0
    }

    fun computePairwiseClusteringMetrics(
        predictedByItem: Map<String, String>,
        goldByItem: Map<String, String>,
        spaceNames: Collection<String>
    ): ClusteringMetrics {
        val commonIds = predictedByItem.keys.intersect(goldByItem.keys).sorted()
        var tp = 0
        var fp = 0
        var fn = 0
        for (i in commonIds.indices) {
            for (j in i + 1 until commonIds.size) {
                val idA = commonIds[i]
                val idB = commonIds[j]
                val samePred = predictedByItem[idA] == predictedByItem[idB]
                val sameGold = goldByItem[idA] == goldByItem[idB]
                when {
                    samePred && sameGold -> tp++
                    samePred && !sameGold -> fp++
                    !samePred && sameGold -> fn++
                }
            }
        }
        val precision = if (tp + fp == 0) 0.0 else tp.toDouble() / (tp + fp).toDouble()
        val recall = if (tp + fn == 0) 0.0 else tp.toDouble() / (tp + fn).toDouble()
        val f1 = if (precision + recall == 0.0) 0.0 else (2.0 * precision * recall) / (precision + recall)
        val validNames = if (spaceNames.isEmpty()) 0.0 else {
            spaceNames.count { isValidSpaceName(it) }.toDouble() / spaceNames.size.toDouble()
        }
        return ClusteringMetrics(
            pairwisePrecision = precision,
            pairwiseRecall = recall,
            pairwiseF1 = f1,
            predictedClusterCount = predictedByItem.values.toSet().size,
            goldClusterCount = goldByItem.values.toSet().size,
            validSpaceNameRate = validNames
        )
    }

    fun percentile(values: List<Long>, p: Double): Long {
        if (values.isEmpty()) return 0L
        val sorted = values.sorted()
        val idx = (ceil(p * sorted.size).toInt() - 1).coerceIn(0, sorted.lastIndex)
        return sorted[idx]
    }
}
