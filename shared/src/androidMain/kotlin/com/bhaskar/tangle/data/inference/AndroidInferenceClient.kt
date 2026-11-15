package com.bhaskar.tangle.data.inference

import ai.koog.agents.core.agent.AIAgent
import ai.koog.prompt.executor.clients.litert.LiteRTClientConfig
import ai.koog.prompt.executor.clients.litert.LiteRTLLMClient
import ai.koog.prompt.executor.clients.litert.LiteRTLLModels
import ai.koog.prompt.executor.llms.MultiLLMPromptExecutor
import com.bhaskar.tangle.domain.inference.BaseOnDeviceInferenceClient
import com.bhaskar.tangle.domain.inference.InferenceResult
import com.bhaskar.tangle.domain.inference.ModelRole
import com.bhaskar.tangle.domain.inference.ModelStatus
import com.bhaskar.tangle.domain.model.AgentToolSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

class AndroidInferenceClient(modelOrDirPath: String) : BaseOnDeviceInferenceClient() {
    private val mutex = Mutex()
    private val modelsDir: File = File(modelOrDirPath).let { f ->
        if (f.name.endsWith(".litertlm")) f.parentFile ?: f else f
    }

    override var loadedRole: ModelRole? = null
        private set
    override var loadedModelPath: String? = null
        private set
    private var activeClient: LiteRTLLMClient? = null

    private fun validFileNames(): List<String> {
        return modelsDir.listFiles()
            ?.filter { it.isFile && it.length() > 0L && !it.name.endsWith(".part") }
            ?.map { it.name }
            .orEmpty()
    }

    override val isAvailable: Boolean
        get() = ModelStatus.resolveLlmFileName(ModelRole.REASONING, validFileNames()) != null

    override suspend fun runTask(
        prompt: String,
        availableTools: List<AgentToolSpec>
    ): InferenceResult = runTask(prompt, availableTools, ModelRole.REASONING)

    override suspend fun runTask(
        prompt: String,
        availableTools: List<AgentToolSpec>,
        role: ModelRole
    ): InferenceResult = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                val resolved = ModelStatus.resolveLlmFileName(role, validFileNames())
                if (resolved == null) {
                    evictUnlocked()
                    return@withLock InferenceResult.Unavailable("On-device model not found in ${modelsDir.absolutePath}")
                }
                val (resolvedRole, fileName) = resolved
                val targetFile = File(modelsDir, fileName)

                if (activeClient == null || loadedModelPath != targetFile.absolutePath) {
                    evictUnlocked()
                    val model = LiteRTLLModels.FunctionGemma.copy(id = targetFile.name)
                    val clientConfig = LiteRTClientConfig(
                        defaultModel = model,
                        modelsPath = targetFile.parent ?: modelsDir.absolutePath
                    )
                    activeClient = LiteRTLLMClient(clientConfig)
                    loadedRole = resolvedRole
                    loadedModelPath = targetFile.absolutePath
                }

                val client = activeClient ?: return@withLock InferenceResult.Unavailable("LiteRT client unavailable")
                val model = LiteRTLLModels.FunctionGemma.copy(id = targetFile.name)
                val executor = MultiLLMPromptExecutor(client)

                val agent = AIAgent.builder()
                    .promptExecutor(executor)
                    .llmModel(model)
                    .build()

                val rawText = agent.run(prompt)
                InferenceResult.Success(rawText = rawText.trim(), toolInvocation = null)
            } catch (e: Throwable) {
                evictUnlocked()
                InferenceResult.Error(cause = e)
            }
        }
    }

    override suspend fun evictActiveModel() = withContext(Dispatchers.IO) {
        mutex.withLock {
            evictUnlocked()
        }
    }

    private fun evictUnlocked() {
        runCatching { (activeClient as? AutoCloseable)?.close() }
        activeClient = null
        loadedRole = null
        loadedModelPath = null
    }
}
