package com.bhaskar.tangle.domain.inference

import kotlin.math.sqrt

/**
 * Asymmetric task instruction prefixes per the official Google AI Edge EmbeddingGemma 2 specification:
 * https://developers.google.com/edge/litert-lm/embedding_models#kotlin
 */
enum class EmbeddingTask(val prefix: String) {
    DOCUMENT("task: search result | text: "),
    SEARCH_QUERY("task: search query | text: "),
    CLUSTERING("task: clustering | text: "),
    CLASSIFICATION("task: classification | text: "),
    SIMILARITY("task: sentence similarity | text: "),
    RAW("")
}

fun formatForEmbeddingGemma2(text: String, task: EmbeddingTask): String {
    val sanitized = sanitizeBmpUtf8(text).trim()
    if (sanitized.isEmpty() || task == EmbeddingTask.RAW || sanitized.startsWith("task: ")) {
        return sanitized
    }
    return "${task.prefix}$sanitized"
}

/**
 * Strips UTF-16 surrogates (emojis / astral plane) and C0 control characters so JNI's
 * Modified UTF-8 (`GetStringUTFChars`) is 100% byte-identical to standard RFC-8259 UTF-8.
 */
internal fun sanitizeBmpUtf8(input: String): String {
    if (input.isEmpty()) return input
    val sb = StringBuilder(input.length)
    var i = 0
    while (i < input.length) {
        val ch = input[i]
        when {
            ch.isHighSurrogate() -> {
                if (i + 1 < input.length && input[i + 1].isLowSurrogate()) i += 2 else i += 1
            }
            ch.isLowSurrogate() -> i += 1
            ch == '\n' || ch == '\r' || ch == '\t' -> {
                sb.append(ch)
                i += 1
            }
            ch.code < 0x20 || ch.code == 0x7F || ch.code == 0xFFFE || ch.code == 0xFFFF -> i += 1
            else -> {
                sb.append(ch)
                i += 1
            }
        }
    }
    return sb.toString()
}

fun normalizeVectorL2(vec: FloatArray): FloatArray {
    if (vec.isEmpty()) return vec
    var normSq = 0f
    for (v in vec) normSq += v * v
    val norm = sqrt(normSq)
    if (norm > 0f && kotlin.math.abs(norm - 1f) > 1e-4f) {
        for (i in vec.indices) vec[i] /= norm
    }
    return vec
}

interface VectorEmbeddingClient {
    suspend fun getEmbedding(text: String): FloatArray

    suspend fun getEmbedding(text: String, task: EmbeddingTask): FloatArray =
        getEmbedding(formatForEmbeddingGemma2(text, task))

    suspend fun getEmbeddingsBatch(
        texts: List<String>,
        task: EmbeddingTask = EmbeddingTask.DOCUMENT
    ): List<FloatArray> = texts.map { getEmbedding(it, task) }
}

expect fun getVectorEmbeddingClient(): VectorEmbeddingClient

internal fun tokenizeAlphaNumLower(text: String, minLen: Int = 2): List<String> {
    val result = mutableListOf<String>()
    val sb = StringBuilder()
    for (ch in text) {
        if (ch.isLetterOrDigit()) {
            sb.append(ch.lowercaseChar())
        } else if (sb.isNotEmpty()) {
            if (sb.length >= minLen) {
                result.add(sb.toString())
            }
            sb.setLength(0)
        }
    }
    if (sb.length >= minLen) {
        result.add(sb.toString())
    }
    return result
}

// shortcut: feature-hashing fallback when local litertlm model is absent, upgrade when embeddinggemma-300m.litertlm is present
fun computeFallbackEmbedding(text: String, dims: Int = 128): FloatArray {
    val vec = FloatArray(dims)
    val stripped = if (text.startsWith("task: ") && text.contains(" | text: ")) {
        text.substringAfter(" | text: ")
    } else {
        text
    }
    val tokens = tokenizeAlphaNumLower(stripped, minLen = 3)
    if (tokens.isEmpty()) return vec

    for (i in tokens.indices) {
        val token = tokens[i]
        val h1 = (token.hashCode() and 0x7fffffff) % dims
        vec[h1] += 1f
        if (token.length >= 4) {
            val stem = token.take(4)
            val hStem = (stem.hashCode() and 0x7fffffff) % dims
            vec[hStem] += 0.5f
        }
        if (i + 1 < tokens.size) {
            val bigram = "$token:${tokens[i + 1]}"
            val h2 = (bigram.hashCode() and 0x7fffffff) % dims
            vec[h2] += 0.75f
        }
    }
    return normalizeVectorL2(vec)
}
