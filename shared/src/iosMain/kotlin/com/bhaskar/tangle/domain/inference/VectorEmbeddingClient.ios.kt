package com.bhaskar.tangle.domain.inference

class IosVectorEmbeddingClient : VectorEmbeddingClient {
    override suspend fun getEmbedding(text: String): FloatArray = computeFallbackEmbedding(text)
}

actual fun getVectorEmbeddingClient(): VectorEmbeddingClient = IosVectorEmbeddingClient()
