package com.bhaskar.tangle.domain.inference

interface InferenceClient {
    suspend fun generateResponse(
        prompt: String,
        role: ModelRole = ModelRole.REASONING
    ): String

    suspend fun evictActiveModel() {}
}
