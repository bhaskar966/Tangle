package com.bhaskar.tangle.domain.inference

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
        const val DEFAULT_ACTION_FILE = "mobile-actions_q8_ekv1024.litertlm"
        const val DEFAULT_ACTION_URL =
            "https://huggingface.co/litert-community/functiongemma-mobile-actions_q8_ekv1024.litertlm/resolve/main/mobile-actions_q8_ekv1024.litertlm"
        const val LEGACY_ACTION_FILE = "functiongemma-270m-ft-mobile-actions.litertlm"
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
            if (LEGACY_ACTION_FILE in availableFiles) return LEGACY_ACTION_FILE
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

expect fun getModelDownloader(): ModelDownloader
