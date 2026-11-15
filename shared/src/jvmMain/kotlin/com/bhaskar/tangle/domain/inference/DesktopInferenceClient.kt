package com.bhaskar.tangle.domain.inference

import com.bhaskar.tangle.domain.model.AgentToolSpec
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.InputData
import com.google.ai.edge.litertlm.ResponseCallback
import com.google.ai.edge.litertlm.SessionConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import kotlin.time.Duration.Companion.milliseconds

class DesktopInferenceClient(
    private val modelsDir: File = File(System.getProperty("user.home"), ".tangle/models")
) : BaseOnDeviceInferenceClient() {
    private var engine: Engine? = null
    private val mutex = Mutex()

    override var loadedRole: ModelRole? = null
        private set
    override var loadedModelPath: String? = null
        private set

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

                val activeEngine = if (engine != null && loadedModelPath == targetFile.absolutePath) {
                    engine!!
                } else {
                    evictUnlocked()
                    Engine(EngineConfig(modelPath = targetFile.absolutePath)).also {
                        it.initialize()
                        engine = it
                        loadedRole = resolvedRole
                        loadedModelPath = targetFile.absolutePath
                    }
                }

                val session = activeEngine.createSession(SessionConfig())
                val responseText = try {
                    val done = CompletableDeferred<String>()
                    val sb = StringBuilder()
                    var cancelRequested = false
                    session.generateContentStream(
                        listOf(InputData.Text(prompt)),
                        object : ResponseCallback {
                            override fun onNext(response: String) {
                                val shouldCancel = synchronized(sb) {
                                    sb.append(response)
                                    val trimmed = sb.toString().trimStart()
                                    if (!cancelRequested && shouldStopGeneration(trimmed)) {
                                        cancelRequested = true
                                        true
                                    } else {
                                        false
                                    }
                                }
                                if (shouldCancel) {
                                    runCatching { session.cancelProcess() }
                                }
                            }

                            override fun onDone() {
                                val result = synchronized(sb) { sb.toString() }
                                done.complete(result)
                            }

                            override fun onError(throwable: Throwable) {
                                val partial = synchronized(sb) { sb.toString() }
                                if (partial.isNotBlank()) {
                                    done.complete(partial)
                                } else {
                                    done.completeExceptionally(throwable)
                                }
                            }
                        }
                    )
                    withTimeoutOrNull(20_000L.milliseconds) {
                        done.await()
                    } ?: run {
                        runCatching { session.cancelProcess() }
                        synchronized(sb) { sb.toString() }
                    }
                } finally {
                    runCatching { session.close() }
                }

                InferenceResult.Success(responseText.trim(), null)
            } catch (e: Throwable) {
                evictUnlocked()
                InferenceResult.Error(e)
            }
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
    }

    internal fun shouldStopGeneration(trimmed: String): Boolean {
        if (trimmed.length < 12) return false
        if (
            trimmed.contains("\n\n") ||
            trimmed.contains("\nQuestion:") ||
            trimmed.contains("\nUser:") ||
            trimmed.contains("\nNotes:") ||
            trimmed.contains("\nSpace Notes:") ||
            trimmed.contains("\nRecent Chat:")
        ) {
            return true
        }
        // Detect if the model starts repeating its opening phrase
        if (trimmed.length >= 60) {
            val prefix = trimmed.take(28)
            if (trimmed.indexOf(prefix, startIndex = 28) != -1) {
                return true
            }
        }
        if (trimmed.length >= 360 && (trimmed.endsWith(".") || trimmed.endsWith("!") || trimmed.endsWith("?"))) {
            return true
        }
        return trimmed.length >= 440
    }
}
