package com.bhaskar.tangle.domain.inference

import com.bhaskar.tangle.domain.model.AgentToolSpec

/**
 * Contract for managing local neural inference across the 3-model RAM residency cascade:
 * [ModelRole.EMBEDDING], [ModelRole.REASONING], and [ModelRole.ACTION].
 *
 * Implementations enforce strict single-model RAM residency guarded by synchronization mutexes,
 * ensuring low-memory mobile devices avoid OS process termination while switching between specialized weights.
 */
interface OnDeviceInferenceClient : InferenceClient {
    val isAvailable: Boolean
    val loadedRole: ModelRole?
    val loadedModelPath: String?

    suspend fun runTask(
        prompt: String,
        availableTools: List<AgentToolSpec> = emptyList()
    ): InferenceResult

    suspend fun runTask(
        prompt: String,
        availableTools: List<AgentToolSpec> = emptyList(),
        role: ModelRole
    ): InferenceResult
}
