package com.bhaskar.tangle.domain.inference

object InferenceConstants {
    // Generation Hyperparameters
    const val DEFAULT_TEMPERATURE = 0.2f
    const val DEFAULT_TOP_P = 0.95f
    const val DEFAULT_MAX_TOKENS = 1024

    // Embedding & Retrieval
    const val FALLBACK_EMBEDDING_DIM = 128
    const val DEFAULT_SIMILARITY_THRESHOLD = 0.8f
    const val DEFAULT_TOP_K_SIMILAR = 5
    const val DEFAULT_TOP_K_SPACES = 3

    // Network Download Parameters
    const val KTOR_CONNECT_TIMEOUT_MS = 20_000L
    const val KTOR_SOCKET_TIMEOUT_MS = 60_000L
    const val KTOR_BUFFER_SIZE_BYTES = 16 * 1024

    // Action Tool Parameters
    const val MAX_ACTIONS_PER_SPACE = 3
    const val MAX_ACTION_SNIPPETS = 8
    const val MAX_ACTION_SNIPPET_LENGTH = 240

    // User Agent
    const val USER_AGENT_TANGLE = "Tangle-App/1.0"
}
