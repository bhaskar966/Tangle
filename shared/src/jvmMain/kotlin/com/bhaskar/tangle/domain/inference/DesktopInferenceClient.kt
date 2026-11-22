package com.bhaskar.tangle.domain.inference

import com.bhaskar.tangle.domain.model.AgentToolSpec
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.InputData
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.MessageCallback
import com.google.ai.edge.litertlm.ResponseCallback
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.SessionConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import kotlin.time.Duration.Companion.milliseconds

class DesktopInferenceClient(
    private val modelsDir: File = File(System.getProperty("user.home"), ".tangle/models"),
    private val useConversationApi: Boolean = true
) : BaseOnDeviceInferenceClient() {
    private var engine: Engine? = null
    private val mutex = Mutex()

    override var loadedRole: ModelRole? = null
        private set
    override var loadedModelPath: String? = null
        private set

    init {
        preferredBackend = loadSavedBackendPreference(modelsDir)
    }

    override suspend fun setPreferredBackend(backend: InferenceBackend) {
        saveBackendPreference(modelsDir, backend)
        super.setPreferredBackend(backend)
    }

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

                val currentEngine = engine
                val activeEngine = if (currentEngine != null && loadedModelPath == targetFile.absolutePath) {
                    currentEngine
                } else {
                    evictUnlocked()
                    createAndInitializeEngine(targetFile).also {
                        engine = it
                        loadedRole = resolvedRole
                        loadedModelPath = targetFile.absolutePath
                    }
                }

                val safePrompt = sanitizeForNativeJsonUtf8(prompt)
                val (responseText, wasTruncated) = if (useConversationApi) {
                    runWithConversation(activeEngine, safePrompt)
                } else {
                    runWithSession(activeEngine, safePrompt)
                }

                InferenceResult.Success(
                    rawText = responseText.trim(),
                    toolInvocation = null,
                    truncated = wasTruncated
                )
            } catch (e: Throwable) {
                evictUnlocked()
                InferenceResult.Error(e)
            }
        }
    }

    private fun createAndInitializeEngine(targetFile: File): Engine {
        val cacheDir = File(modelsDir, ".litert_cache").apply { mkdirs() }.absolutePath
        if (preferredBackend == InferenceBackend.GPU) {
            val gpuEngine = runCatching {
                Engine(
                    EngineConfig(
                        modelPath = targetFile.absolutePath,
                        backend = Backend.GPU(),
                        cacheDir = cacheDir
                    )
                ).also { it.initialize() }
            }.getOrNull()
            if (gpuEngine != null) {
                activeHardwareBackend = InferenceBackend.GPU
                return gpuEngine
            }
        }

        return Engine(
            EngineConfig(
                modelPath = targetFile.absolutePath,
                backend = Backend.CPU(),
                cacheDir = cacheDir
            )
        ).also {
            it.initialize()
            activeHardwareBackend = InferenceBackend.CPU
        }
    }

    private suspend fun runWithSession(activeEngine: Engine, prompt: String): Pair<String, Boolean> {
        val session = activeEngine.createSession(SessionConfig())
        return streamWithStopGuard(
            prompt = prompt,
            start = { onChunk, onDone, onError ->
                session.generateContentStream(
                    listOf(InputData.Text(prompt)),
                    object : ResponseCallback {
                        override fun onNext(response: String) = onChunk(response)
                        override fun onDone() = onDone()
                        override fun onError(throwable: Throwable) = onError(throwable)
                    }
                )
            },
            cancel = { runCatching { session.cancelProcess() } },
            close = { runCatching { session.close() } }
        )
    }

    private suspend fun runWithConversation(activeEngine: Engine, prompt: String): Pair<String, Boolean> {
        val sampler = if (isConversationalPrompt(prompt)) {
            SamplerConfig(20, InferenceConstants.DEFAULT_TOP_P.toDouble(), InferenceConstants.DEFAULT_TEMPERATURE.toDouble(), 42)
        } else {
            SamplerConfig(1, 1.0, 0.0, 42)
        }
        val config = ConversationConfig(
            samplerConfig = sampler,
            maxOutputToken = maxOutputTokensForPrompt(prompt),
            thinkingConfig = ThinkingConfig(false, 0)
        )
        val conversation = activeEngine.createConversation(config)
        return streamWithStopGuard(
            prompt = prompt,
            start = { onChunk, onDone, onError ->
                conversation.sendMessageAsync(
                    Contents.of(prompt),
                    object : MessageCallback {
                        override fun onMessage(message: Message) {
                            val chunk = message.contents.contents
                                .filterIsInstance<Content.Text>()
                                .joinToString("") { it.text }
                            if (chunk.isNotEmpty()) onChunk(chunk)
                        }
                        override fun onDone() = onDone()
                        override fun onError(throwable: Throwable) = onError(throwable)
                    }
                )
            },
            cancel = { runCatching { conversation.cancelProcess() } },
            close = { runCatching { conversation.close() } }
        )
    }

    private suspend fun streamWithStopGuard(
        prompt: String,
        start: (onChunk: (String) -> Unit, onDone: () -> Unit, onError: (Throwable) -> Unit) -> Unit,
        cancel: () -> Unit,
        close: () -> Unit
    ): Pair<String, Boolean> {
        val done = CompletableDeferred<String>()
        val sb = StringBuilder()
        var stopCollected = false
        var hitHardLengthCap = false
        return try {
            start(
                { chunk ->
                    synchronized(sb) {
                        if (!stopCollected) {
                            sb.append(chunk)
                            val trimmed = sb.toString().trimStart()
                            if (shouldStopGeneration(trimmed, prompt)) {
                                stopCollected = true
                                if (trimmed.length >= 720) hitHardLengthCap = true
                            }
                        }
                    }
                },
                {
                    done.complete(synchronized(sb) { sb.toString() })
                },
                { throwable ->
                    val partial = synchronized(sb) { sb.toString() }
                    if (partial.isNotBlank()) {
                        done.complete(partial)
                    } else {
                        done.completeExceptionally(throwable)
                    }
                }
            )
            val awaited = withTimeoutOrNull(25_000L.milliseconds) {
                done.await()
            }
            if (awaited != null) {
                awaited to hitHardLengthCap
            } else {
                cancel()
                withTimeoutOrNull(1_500L.milliseconds) {
                    runCatching { done.await() }
                }
                synchronized(sb) { sb.toString() } to true
            }
        } catch (ce: kotlinx.coroutines.CancellationException) {
            cancel()
            withContext(kotlinx.coroutines.NonCancellable) {
                withTimeoutOrNull(1_500L.milliseconds) {
                    runCatching { done.await() }
                }
            }
            throw ce
        } finally {
            close()
        }
    }

    override suspend fun evictActiveModel() = withContext(Dispatchers.IO) {
        mutex.withLock {
            evictUnlocked()
        }
    }

    private fun evictUnlocked() {
        engine?.let { runCatching { it.close() } }
        engine = null
        loadedRole = null
        loadedModelPath = null
        activeHardwareBackend = null
    }

    private companion object {
        const val BACKEND_PREF_FILE = ".litert_backend_pref"

        fun loadSavedBackendPreference(modelsDir: File): InferenceBackend {
            val text = runCatching {
                val file = File(modelsDir, BACKEND_PREF_FILE)
                if (file.isFile) file.readText().trim().uppercase() else ""
            }.getOrDefault("")
            return InferenceBackend.entries.firstOrNull { it.name == text } ?: InferenceBackend.GPU
        }

        fun saveBackendPreference(modelsDir: File, backend: InferenceBackend) {
            runCatching {
                modelsDir.mkdirs()
                File(modelsDir, BACKEND_PREF_FILE).writeText(backend.name)
            }
        }
    }
}
