package com.bhaskar.tangle.domain.inference

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class IosModelDownloader : ModelDownloader {
    private val _status = MutableStateFlow(ModelStatus())
    override val status: StateFlow<ModelStatus> = _status.asStateFlow()

    override fun refreshStatus() {}

    override fun downloadModel(url: String, targetFileName: String) {
        _status.update { it.copy(errorMessage = "iOS model download not yet wired") }
    }

    override fun deleteModel(targetFileName: String) {
        _status.update {
            it.copy(
                llmState = ModelDownloadState.NOT_DOWNLOADED,
                llmProgressPct = 0,
                embeddingState = ModelDownloadState.NOT_DOWNLOADED,
                embeddingProgressPct = 0,
                errorMessage = null
            )
        }
    }
}

actual fun getModelDownloader(): ModelDownloader = IosModelDownloader()
