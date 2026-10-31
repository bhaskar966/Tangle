package com.bhaskar.tangle.domain.inference

import com.bhaskar.tangle.domain.model.AgentToolSpec
import com.bhaskar.tangle.domain.model.ToolInvocation

interface OnDeviceInferenceClient {
    val isAvailable: Boolean
    suspend fun runTask(
        prompt: String,
        availableTools: List<AgentToolSpec> = emptyList()
    ): InferenceResult
}

sealed interface InferenceResult {
    data class Success(val rawText: String, val toolInvocation: ToolInvocation?) : InferenceResult
    data class Unavailable(val reason: String) : InferenceResult
    data class Error(val cause: Throwable) : InferenceResult
}
