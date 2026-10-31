package com.bhaskar.tangle.data.inference

import ai.koog.agents.core.agent.AIAgent
import ai.koog.prompt.executor.clients.litert.LiteRTClientConfig
import ai.koog.prompt.executor.clients.litert.LiteRTLLMClient
import ai.koog.prompt.executor.clients.litert.LiteRTLLModels
import ai.koog.prompt.executor.llms.MultiLLMPromptExecutor
import com.bhaskar.tangle.domain.inference.InferenceResult
import com.bhaskar.tangle.domain.inference.OnDeviceInferenceClient
import com.bhaskar.tangle.domain.model.AgentToolSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

class AndroidInferenceClient(private val modelPath: String) : OnDeviceInferenceClient {
    private val mutex = Mutex()

    override val isAvailable: Boolean
        get() = File(modelPath).let { it.exists() && it.length() > 0L }

    override suspend fun runTask(prompt: String, availableTools: List<AgentToolSpec>): InferenceResult = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                if (!isAvailable) {
                    return@withLock InferenceResult.Unavailable("On-device model not found at $modelPath")
                }

                val file = File(modelPath)
                val modelId = file.name
                val parentPath = file.parent ?: ""

                // Koog relies on LiteRTLLModels structure
                val model = LiteRTLLModels.FunctionGemma.copy(id = modelId)
                val clientConfig = LiteRTClientConfig(defaultModel = model, modelsPath = parentPath)
                val client = LiteRTLLMClient(clientConfig)
                val executor = MultiLLMPromptExecutor(client)

                // Plain text prompting as per PRD Step 3.5. Avoid complex Agent ToolRegistries
                val agent = AIAgent.builder()
                    .promptExecutor(executor)
                    .llmModel(model)
                    .build()

                val rawText = agent.run(prompt)
                InferenceResult.Success(rawText = rawText.trim(), toolInvocation = null)
            } catch (e: Throwable) {
                InferenceResult.Error(cause = e)
            }
        }
    }
}
