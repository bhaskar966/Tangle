package com.bhaskar.tangle.domain.inference

import android.content.Context
import com.bhaskar.tangle.TangleApplication
import com.bhaskar.tangle.data.network.downloadWithKtor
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

class AndroidModelDownloader(private val context: Context) : ModelDownloader {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val modelsDir: File get() = context.filesDir

    private val _status = MutableStateFlow(ModelStatus(modelsDirectory = modelsDir.absolutePath))
    override val status: StateFlow<ModelStatus> = _status.asStateFlow()

    init {
        scope.launch { refreshStatus() }
    }

    private fun validFileNames(): List<String> {
        return modelsDir.listFiles()
            ?.filter { it.isFile && it.length() > 0L && !it.name.endsWith(".part") }
            ?.map { it.name }
            .orEmpty()
    }

    override fun refreshStatus() {
        val existing = validFileNames()
        val reasoningExists = ModelStatus.findReasoningFileName(existing) != null
        val actionExists = ModelStatus.findActionFileName(existing) != null
        val embExists = ModelStatus.findEmbeddingFileName(existing) != null
        _status.update { current ->
            current.copy(
                reasoningState = if (reasoningExists) ModelDownloadState.DOWNLOADED else if (current.reasoningState == ModelDownloadState.DOWNLOADING) ModelDownloadState.DOWNLOADING else ModelDownloadState.NOT_DOWNLOADED,
                reasoningProgressPct = if (reasoningExists) 100 else current.reasoningProgressPct,
                actionState = if (actionExists) ModelDownloadState.DOWNLOADED else if (current.actionState == ModelDownloadState.DOWNLOADING) ModelDownloadState.DOWNLOADING else ModelDownloadState.NOT_DOWNLOADED,
                actionProgressPct = if (actionExists) 100 else current.actionProgressPct,
                embeddingState = if (embExists) ModelDownloadState.DOWNLOADED else if (current.embeddingState == ModelDownloadState.DOWNLOADING) ModelDownloadState.DOWNLOADING else ModelDownloadState.NOT_DOWNLOADED,
                embeddingProgressPct = if (embExists) 100 else current.embeddingProgressPct,
                modelsDirectory = modelsDir.absolutePath
            )
        }
    }

    override fun downloadModel(url: String, targetFileName: String) {
        val role = ModelStatus.roleForFileName(targetFileName)
        modelsDir.mkdirs()
        val outputFile = File(modelsDir, targetFileName)
        val tempFile = File(modelsDir, "$targetFileName.part")

        _status.update {
            when (role) {
                ModelRole.REASONING -> it.copy(reasoningState = ModelDownloadState.DOWNLOADING, reasoningProgressPct = 0, errorMessage = null)
                ModelRole.ACTION -> it.copy(actionState = ModelDownloadState.DOWNLOADING, actionProgressPct = 0, errorMessage = null)
                ModelRole.EMBEDDING -> it.copy(embeddingState = ModelDownloadState.DOWNLOADING, embeddingProgressPct = 0, errorMessage = null)
            }
        }

        scope.launch {
            try {
                FileOutputStream(tempFile).use { output ->
                    downloadWithKtor(
                        url = url,
                        onProgress = { pct ->
                            _status.update { st ->
                                when (role) {
                                    ModelRole.REASONING -> st.copy(reasoningProgressPct = pct)
                                    ModelRole.ACTION -> st.copy(actionProgressPct = pct)
                                    ModelRole.EMBEDDING -> st.copy(embeddingProgressPct = pct)
                                }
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
                    when (role) {
                        ModelRole.REASONING -> it.copy(reasoningState = ModelDownloadState.DOWNLOADED, reasoningProgressPct = 100, errorMessage = null)
                        ModelRole.ACTION -> it.copy(actionState = ModelDownloadState.DOWNLOADED, actionProgressPct = 100, errorMessage = null)
                        ModelRole.EMBEDDING -> it.copy(embeddingState = ModelDownloadState.DOWNLOADED, embeddingProgressPct = 100, errorMessage = null)
                    }
                }
            } catch (e: Throwable) {
                tempFile.delete()
                _status.update {
                    val msg = e.message ?: "Download failed"
                    when (role) {
                        ModelRole.REASONING -> it.copy(reasoningState = ModelDownloadState.FAILED, errorMessage = msg)
                        ModelRole.ACTION -> it.copy(actionState = ModelDownloadState.FAILED, errorMessage = msg)
                        ModelRole.EMBEDDING -> it.copy(embeddingState = ModelDownloadState.FAILED, errorMessage = msg)
                    }
                }
            }
        }
    }

    override fun deleteModel(targetFileName: String) {
        val role = ModelStatus.roleForFileName(targetFileName)
        File(modelsDir, targetFileName).delete()
        File(modelsDir, "$targetFileName.part").delete()
        when (role) {
            ModelRole.EMBEDDING -> {
                File(modelsDir, ModelStatus.LEGACY_EMBEDDING_FILE).delete()
                File(modelsDir, ModelStatus.LEGACY_EMBEDDING_SHORT_FILE).delete()
            }
            ModelRole.ACTION -> {
                File(modelsDir, ModelStatus.DEFAULT_ACTION_FILE).delete()
                File(modelsDir, ModelStatus.LEGACY_ACTION_FILE).delete()
            }
            ModelRole.REASONING -> {
                ModelStatus.findReasoningFileName(validFileNames())?.let { File(modelsDir, it).delete() }
            }
        }
        _status.update {
            when (role) {
                ModelRole.REASONING -> it.copy(reasoningState = ModelDownloadState.NOT_DOWNLOADED, reasoningProgressPct = 0, errorMessage = null)
                ModelRole.ACTION -> it.copy(actionState = ModelDownloadState.NOT_DOWNLOADED, actionProgressPct = 0, errorMessage = null)
                ModelRole.EMBEDDING -> it.copy(embeddingState = ModelDownloadState.NOT_DOWNLOADED, embeddingProgressPct = 0, errorMessage = null)
            }
        }
        refreshStatus()
    }
}

actual fun getModelDownloader(): ModelDownloader {
    return AndroidModelDownloader(TangleApplication.appContext ?: error("Context not initialized"))
}
