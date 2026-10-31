package com.bhaskar.tangle.domain.inference

import com.bhaskar.tangle.domain.model.AgentToolSpec
import com.bhaskar.tangle.domain.model.ToolInvocation

interface OnDeviceInferenceClient : InferenceClient {
    val isAvailable: Boolean
    val loadedRole: ModelRole?
        get() = null
    val loadedModelPath: String?
        get() = null

    suspend fun runTask(
        prompt: String,
        availableTools: List<AgentToolSpec> = emptyList()
    ): InferenceResult

    suspend fun runTask(
        prompt: String,
        availableTools: List<AgentToolSpec> = emptyList(),
        role: ModelRole
    ): InferenceResult = runTask(prompt, availableTools)

    override suspend fun generateResponse(
        prompt: String,
        role: ModelRole
    ): String {
        return when (val result = runTask(prompt = prompt, availableTools = emptyList(), role = role)) {
            is InferenceResult.Success -> result.rawText
            is InferenceResult.Unavailable -> ""
            is InferenceResult.Error -> throw result.cause
        }
    }
}

sealed interface InferenceResult {
    data class Success(val rawText: String, val toolInvocation: ToolInvocation?) : InferenceResult
    data class Unavailable(val reason: String) : InferenceResult
    data class Error(val cause: Throwable) : InferenceResult
}
