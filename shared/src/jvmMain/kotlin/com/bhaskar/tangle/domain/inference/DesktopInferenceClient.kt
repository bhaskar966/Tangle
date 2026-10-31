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

class DesktopInferenceClient : OnDeviceInferenceClient {
    private val defaultModelPath = System.getProperty("user.home") + "/.tangle/models/" + ModelStatus.DEFAULT_LLM_FILE
    private var engine: Engine? = null
    private val mutex = Mutex()

    override val isAvailable: Boolean
        get() = File(defaultModelPath).let { it.exists() && it.length() > 0L }

    override suspend fun runTask(
        prompt: String,
        availableTools: List<AgentToolSpec>
    ): InferenceResult = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                if (!isAvailable) {
                    engine?.let { runCatching { it.close() } }
                    engine = null
                    return@withLock InferenceResult.Unavailable("On-device model not found at $defaultModelPath")
                }

                val activeEngine = engine ?: Engine(
                    EngineConfig(modelPath = defaultModelPath)
                ).also {
                    it.initialize()
                    engine = it
                }

                val session = activeEngine.createSession(SessionConfig())
                val responseText = try {
                    val done = CompletableDeferred<String>()
                    val sb = StringBuilder()
                    var cancelRequested = false
                    session.generateContentStream(
                        listOf(InputData.Text(prompt)),
                        object : ResponseCallback {
                            override fun onNext(chunk: String) {
                                val shouldCancel = synchronized(sb) {
                                    sb.append(chunk)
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

                            override fun onError(t: Throwable) {
                                val partial = synchronized(sb) { sb.toString() }
                                if (partial.isNotBlank()) {
                                    done.complete(partial)
                                } else {
                                    done.completeExceptionally(t)
                                }
                            }
                        }
                    )
                    withTimeoutOrNull(20_000L) {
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
                engine?.let { runCatching { it.close() } }
                engine = null
                InferenceResult.Error(e)
            }
        }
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
