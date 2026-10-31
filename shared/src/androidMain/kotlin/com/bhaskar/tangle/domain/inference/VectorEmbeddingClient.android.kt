package com.bhaskar.tangle.domain.inference

class AndroidVectorEmbeddingClient : VectorEmbeddingClient {
    override suspend fun getEmbedding(text: String): FloatArray {
        return computeFallbackEmbedding(text)
    }
}

actual fun getVectorEmbeddingClient(): VectorEmbeddingClient = AndroidVectorEmbeddingClient()
