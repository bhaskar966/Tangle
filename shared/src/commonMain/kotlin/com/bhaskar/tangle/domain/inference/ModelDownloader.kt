package com.bhaskar.tangle.domain.inference

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.flow.StateFlow

enum class ModelRole {
    REASONING,
    ACTION,
    EMBEDDING
}

enum class ModelDownloadState {
    NOT_DOWNLOADED,
    DOWNLOADING,
    DOWNLOADED,
    FAILED
}

data class ModelStatus(
    val reasoningState: ModelDownloadState = ModelDownloadState.NOT_DOWNLOADED,
    val reasoningProgressPct: Int = 0,
    val actionState: ModelDownloadState = ModelDownloadState.NOT_DOWNLOADED,
    val actionProgressPct: Int = 0,
    val embeddingState: ModelDownloadState = ModelDownloadState.NOT_DOWNLOADED,
    val embeddingProgressPct: Int = 0,
    val errorMessage: String? = null,
    val modelsDirectory: String = ""
) {
    val llmState: ModelDownloadState
        get() = reasoningState

    val llmProgressPct: Int
        get() = reasoningProgressPct

    companion object {
        const val DEFAULT_LLM_FILE = "gemma-4-E2B-it.litertlm"
        const val DEFAULT_LLM_URL =
            "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm"
        const val DEFAULT_ACTION_FILE = "functiongemma-270m-ft-mobile-actions.litertlm"
        const val DEFAULT_ACTION_URL =
            "https://huggingface.co/litert-community/functiongemma-270m-ft-mobile-actions-litert-lm/resolve/main/functiongemma-270m-ft-mobile-actions.litertlm"
        const val DEFAULT_EMBEDDING_FILE = "embeddinggemma-2-text-270m.litertlm"
        const val DEFAULT_EMBEDDING_URL =
            "https://huggingface.co/litert-community/embeddinggemma-2-text-270m-litert-lm/resolve/main/embeddinggemma-2-text-270m.litertlm"
        const val LEGACY_EMBEDDING_FILE = "embeddinggemma-300m-01072026.litertlm"
        const val LEGACY_EMBEDDING_SHORT_FILE = "embeddinggemma-300m.litertlm"

        fun roleForFileName(fileName: String): ModelRole {
            val lower = fileName.lowercase()
            return when {
                lower.contains("embedding") -> ModelRole.EMBEDDING
                lower.contains("functiongemma") || lower.contains("mobile-actions") -> ModelRole.ACTION
                else -> ModelRole.REASONING
            }
        }

        fun findReasoningFileName(availableFiles: Collection<String>): String? {
            if (DEFAULT_LLM_FILE in availableFiles) return DEFAULT_LLM_FILE
            return availableFiles.firstOrNull { name ->
                val lower = name.lowercase()
                lower.endsWith(".litertlm") &&
                    lower.startsWith("gemma-") &&
                    !lower.contains("embedding") &&
                    !lower.contains("functiongemma")
            }
        }

        fun findActionFileName(availableFiles: Collection<String>): String? {
            if (DEFAULT_ACTION_FILE in availableFiles) return DEFAULT_ACTION_FILE
            return availableFiles.firstOrNull { name ->
                val lower = name.lowercase()
                lower.endsWith(".litertlm") &&
                    (lower.startsWith("functiongemma") || lower.contains("mobile-actions"))
            }
        }

        fun findEmbeddingFileName(availableFiles: Collection<String>): String? {
            if (DEFAULT_EMBEDDING_FILE in availableFiles) return DEFAULT_EMBEDDING_FILE
            if (LEGACY_EMBEDDING_FILE in availableFiles) return LEGACY_EMBEDDING_FILE
            if (LEGACY_EMBEDDING_SHORT_FILE in availableFiles) return LEGACY_EMBEDDING_SHORT_FILE
            return availableFiles.firstOrNull { name ->
                val lower = name.lowercase()
                lower.endsWith(".litertlm") && lower.contains("embedding")
            }
        }

        /**
         * Resolves the model file for [requestedRole], falling back between [ModelRole.ACTION]
         * and [ModelRole.REASONING] when only one LLM is present on disk.
         */
        fun resolveLlmFileName(
            requestedRole: ModelRole,
            availableFiles: Collection<String>
        ): Pair<ModelRole, String>? {
            return when (requestedRole) {
                ModelRole.ACTION -> {
                    findActionFileName(availableFiles)?.let { ModelRole.ACTION to it }
                        ?: findReasoningFileName(availableFiles)?.let { ModelRole.REASONING to it }
                }
                ModelRole.REASONING, ModelRole.EMBEDDING -> {
                    findReasoningFileName(availableFiles)?.let { ModelRole.REASONING to it }
                        ?: findActionFileName(availableFiles)?.let { ModelRole.ACTION to it }
                }
            }
        }
    }
}

interface ModelDownloader {
    val status: StateFlow<ModelStatus>
    fun refreshStatus()
    fun downloadModel(
        url: String = ModelStatus.DEFAULT_LLM_URL,
        targetFileName: String = ModelStatus.DEFAULT_LLM_FILE
    )
    fun deleteModel(
        targetFileName: String = ModelStatus.DEFAULT_LLM_FILE
    )
}

internal suspend fun downloadWithKtor(
    url: String,
    onProgress: (Int) -> Unit,
    onChunk: (ByteArray, Int) -> Unit
) {
    val client = HttpClient {
        followRedirects = true
        install(HttpTimeout) {
            connectTimeoutMillis = 20_000
            socketTimeoutMillis = 60_000
        }
    }
    try {
        client.prepareGet(url) {
            header(HttpHeaders.UserAgent, "Tangle-App/1.0")
        }.execute { response ->
            if (!response.status.isSuccess()) {
                throw IllegalStateException("HTTP ${response.status.value} from $url")
            }
            val totalBytes = response.contentLength() ?: -1L
            val channel = response.bodyAsChannel()
            val buffer = ByteArray(16 * 1024)
            var downloadedBytes = 0L
            var lastPct = 0

            while (!channel.isClosedForRead) {
                val read = channel.readAvailable(buffer, 0, buffer.size)
                if (read <= 0) break
                onChunk(buffer, read)
                downloadedBytes += read
                if (totalBytes > 0L) {
                    val pct = ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 99)
                    if (pct > lastPct) {
                        lastPct = pct
                        onProgress(pct)
                    }
                }
            }
        }
    } finally {
        client.close()
    }
}

expect fun getModelDownloader(): ModelDownloader
