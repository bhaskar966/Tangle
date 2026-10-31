package com.bhaskar.tangle.data.inference

import com.bhaskar.tangle.domain.inference.InferenceResult
import com.bhaskar.tangle.domain.inference.OnDeviceInferenceClient
import com.bhaskar.tangle.domain.model.AgentToolSpec

class IosInferenceClient : OnDeviceInferenceClient {
    override val isAvailable: Boolean = false
    override suspend fun runTask(prompt: String, availableTools: List<AgentToolSpec>): InferenceResult =
        InferenceResult.Unavailable("iOS on-device inference not yet implemented — see §9 of the PRD for the roadmap.")
}
