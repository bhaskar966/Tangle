package com.bhaskar.tangle.domain.inference

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream

class JvmModelDownloader : ModelDownloader {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val modelsDir = File(System.getProperty("user.home"), ".tangle/models")

    private val _status = MutableStateFlow(ModelStatus(modelsDirectory = modelsDir.absolutePath))
    override val status: StateFlow<ModelStatus> = _status.asStateFlow()

    init {
        refreshStatus()
    }

    override fun refreshStatus() {
        val llmExists = File(modelsDir, ModelStatus.DEFAULT_LLM_FILE).let { it.exists() && it.length() > 0L }
        val embExists = (File(modelsDir, ModelStatus.DEFAULT_EMBEDDING_FILE).let { it.exists() && it.length() > 0L }) ||
            (File(modelsDir, "embeddinggemma-300m.litertlm").let { it.exists() && it.length() > 0L })
        _status.update { current ->
            current.copy(
                llmState = if (llmExists) ModelDownloadState.DOWNLOADED else if (current.llmState == ModelDownloadState.DOWNLOADING) ModelDownloadState.DOWNLOADING else ModelDownloadState.NOT_DOWNLOADED,
                llmProgressPct = if (llmExists) 100 else current.llmProgressPct,
                embeddingState = if (embExists) ModelDownloadState.DOWNLOADED else if (current.embeddingState == ModelDownloadState.DOWNLOADING) ModelDownloadState.DOWNLOADING else ModelDownloadState.NOT_DOWNLOADED,
                embeddingProgressPct = if (embExists) 100 else current.embeddingProgressPct,
                modelsDirectory = modelsDir.absolutePath
            )
        }
    }

    override fun downloadModel(url: String, targetFileName: String) {
        val isEmbedding = targetFileName.contains("embedding", ignoreCase = true)
        modelsDir.mkdirs()
        val outputFile = File(modelsDir, targetFileName)
        val tempFile = File(modelsDir, "$targetFileName.part")

        _status.update {
            if (isEmbedding) {
                it.copy(embeddingState = ModelDownloadState.DOWNLOADING, embeddingProgressPct = 0, errorMessage = null)
            } else {
                it.copy(llmState = ModelDownloadState.DOWNLOADING, llmProgressPct = 0, errorMessage = null)
            }
        }

        scope.launch {
            try {
                FileOutputStream(tempFile).use { output ->
                    downloadWithKtor(
                        url = url,
                        onProgress = { pct ->
                            _status.update { st ->
                                if (isEmbedding) st.copy(embeddingProgressPct = pct)
                                else st.copy(llmProgressPct = pct)
                            }
                        },
                        onChunk = { buffer, count ->
                            output.write(buffer, 0, count)
                        }
                    )
                }

                if (outputFile.exists()) outputFile.delete()
                tempFile.renameTo(outputFile)

                _status.update {
                    if (isEmbedding) {
                        it.copy(embeddingState = ModelDownloadState.DOWNLOADED, embeddingProgressPct = 100, errorMessage = null)
                    } else {
                        it.copy(llmState = ModelDownloadState.DOWNLOADED, llmProgressPct = 100, errorMessage = null)
                    }
                }
            } catch (e: Throwable) {
                tempFile.delete()
                _status.update {
                    val msg = e.message ?: "Download failed"
                    if (isEmbedding) {
                        it.copy(embeddingState = ModelDownloadState.FAILED, errorMessage = msg)
                    } else {
                        it.copy(llmState = ModelDownloadState.FAILED, errorMessage = msg)
                    }
                }
            }
        }
    }

    override fun deleteModel(targetFileName: String) {
        val isEmbedding = targetFileName.contains("embedding", ignoreCase = true)
        File(modelsDir, targetFileName).delete()
        File(modelsDir, "$targetFileName.part").delete()
        if (isEmbedding) {
            File(modelsDir, "embeddinggemma-300m.litertlm").delete()
        }
        _status.update {
            if (isEmbedding) {
                it.copy(embeddingState = ModelDownloadState.NOT_DOWNLOADED, embeddingProgressPct = 0, errorMessage = null)
            } else {
                it.copy(llmState = ModelDownloadState.NOT_DOWNLOADED, llmProgressPct = 0, errorMessage = null)
            }
        }
        refreshStatus()
    }
}

actual fun getModelDownloader(): ModelDownloader = JvmModelDownloader()
