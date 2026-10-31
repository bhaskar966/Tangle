package com.bhaskar.tangle.domain.inference

import kotlin.math.sqrt

interface VectorEmbeddingClient {
    suspend fun getEmbedding(text: String): FloatArray
}

expect fun getVectorEmbeddingClient(): VectorEmbeddingClient

// shortcut: feature-hashing fallback when local litertlm model is absent, upgrade when embeddinggemma-300m.litertlm is present
fun computeFallbackEmbedding(text: String, dims: Int = 128): FloatArray {
    val vec = FloatArray(dims)
    val tokens = text.lowercase()
        .split(Regex("[^a-z0-9]+"))
        .filter { it.length > 2 }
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
    var norm = 0f
    for (v in vec) norm += v * v
    norm = sqrt(norm)
    if (norm > 0f) {
        for (i in vec.indices) vec[i] /= norm
    }
    return vec
}
