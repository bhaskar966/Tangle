package com.bhaskar.tangle.domain.inference

import com.bhaskar.tangle.domain.model.AgentToolSpec

/**
 * Hardware acceleration preference for local LiteRT-LM execution.
 */
enum class InferenceBackend(
    val title: String,
    val shortLabel: String,
    val description: String
) {
    GPU(
        title = "GPU (Accelerated)",
        shortLabel = "GPU",
        description = "Hardware GPU (OpenCL / Metal / WebGPU) with automatic CPU fallback"
    ),
    CPU(
        title = "CPU (Compatibility)",
        shortLabel = "CPU",
        description = "Multi-core CPU (XNNPACK) for maximum cross-device stability"
    )
}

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
    val preferredBackend: InferenceBackend
        get() = InferenceBackend.GPU
    val activeHardwareBackend: InferenceBackend?
        get() = null

    suspend fun setPreferredBackend(backend: InferenceBackend) {}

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
