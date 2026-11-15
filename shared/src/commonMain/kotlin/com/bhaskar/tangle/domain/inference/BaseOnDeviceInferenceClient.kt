package com.bhaskar.tangle.domain.inference

import com.bhaskar.tangle.domain.model.AgentToolSpec

abstract class BaseOnDeviceInferenceClient : OnDeviceInferenceClient {
    override val loadedRole: ModelRole? get() = null
    override val loadedModelPath: String? get() = null

    override suspend fun runTask(
        prompt: String,
        availableTools: List<AgentToolSpec>
    ): InferenceResult = runTask(prompt, availableTools, ModelRole.REASONING)

    override suspend fun runTask(
        prompt: String,
        availableTools: List<AgentToolSpec>,
        role: ModelRole
    ): InferenceResult = InferenceResult.Unavailable("runTask not implemented")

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

    override suspend fun evictActiveModel() {}
}
