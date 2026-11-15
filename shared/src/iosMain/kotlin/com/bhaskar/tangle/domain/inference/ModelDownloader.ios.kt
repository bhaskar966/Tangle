package com.bhaskar.tangle.domain.inference

import com.bhaskar.tangle.data.network.downloadWithKtor

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSNumber
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUserDomainMask
import platform.posix.fclose
import platform.posix.fopen
import platform.posix.fwrite
import platform.posix.remove
import platform.posix.rename

@OptIn(ExperimentalForeignApi::class)
internal fun iosModelsDirPath(): String {
    val fileManager = NSFileManager.defaultManager
    val appSupport = fileManager.URLForDirectory(
        directory = NSApplicationSupportDirectory,
        inDomain = NSUserDomainMask,
        appropriateForURL = null,
        create = true,
        error = null
    )!!
    val modelsDir: NSURL = appSupport.URLByAppendingPathComponent("models")!!
    fileManager.createDirectoryAtURL(modelsDir, withIntermediateDirectories = true, attributes = null, error = null)
    modelsDir.setResourceValue(NSNumber(bool = true), forKey = NSURLIsExcludedFromBackupKey, error = null)
    return modelsDir.path!!
}

@OptIn(ExperimentalForeignApi::class)
internal fun iosLiteRtCacheDirPath(): String {
    val fileManager = NSFileManager.defaultManager
    val caches = fileManager.URLForDirectory(
        directory = NSCachesDirectory,
        inDomain = NSUserDomainMask,
        appropriateForURL = null,
        create = true,
        error = null
    )!!
    val cacheDir: NSURL = caches.URLByAppendingPathComponent("litertlm")!!
    fileManager.createDirectoryAtURL(cacheDir, withIntermediateDirectories = true, attributes = null, error = null)
    return cacheDir.path!!
}

/**
 * Returns true when running inside the iOS Simulator (`CoreSimulator`).
 * The iOS Simulator's virtual Metal device does not support `MTLResidencySet` or Metal argument
 * buffers required by `CLiteRTLM`'s `GpuBackendMetal`, and calling `[MTLDebugDevice newResidencySetWithDescriptor:error:]`
 * on Simulator triggers a fatal `SIGABRT` assertion in `MTLDebugDevice`.
 */
internal fun isIosSimulator(): Boolean {
    val env = NSProcessInfo.processInfo.environment
    return env["SIMULATOR_DEVICE_NAME"] != null || env["SIMULATOR_UDID"] != null
}

@OptIn(ExperimentalForeignApi::class)
class IosModelDownloader : ModelDownloader {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val modelsDir = iosModelsDirPath()

    private val _status = MutableStateFlow(ModelStatus(modelsDirectory = modelsDir))
    override val status: StateFlow<ModelStatus> = _status.asStateFlow()

    init {
        refreshStatus()
    }

    private fun validFileNames(): List<String> {
        val fm = NSFileManager.defaultManager
        val contents = fm.contentsOfDirectoryAtPath(modelsDir, error = null)
        return contents
            ?.filterIsInstance<String>()
            ?.filter { !it.endsWith(".part") && fm.fileExistsAtPath("$modelsDir/$it") }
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
                modelsDirectory = modelsDir
            )
        }
    }

    override fun downloadModel(url: String, targetFileName: String) {
        val role = ModelStatus.roleForFileName(targetFileName)
        val outputPath = "$modelsDir/$targetFileName"
        val tempPath = "$modelsDir/$targetFileName.part"

        _status.update {
            when (role) {
                ModelRole.REASONING -> it.copy(reasoningState = ModelDownloadState.DOWNLOADING, reasoningProgressPct = 0, errorMessage = null)
                ModelRole.ACTION -> it.copy(actionState = ModelDownloadState.DOWNLOADING, actionProgressPct = 0, errorMessage = null)
                ModelRole.EMBEDDING -> it.copy(embeddingState = ModelDownloadState.DOWNLOADING, embeddingProgressPct = 0, errorMessage = null)
            }
        }

        scope.launch {
            val filePtr = fopen(tempPath, "wb")
            if (filePtr == null) {
                _status.update {
                    val msg = "Cannot open $tempPath for writing"
                    when (role) {
                        ModelRole.REASONING -> it.copy(reasoningState = ModelDownloadState.FAILED, errorMessage = msg)
                        ModelRole.ACTION -> it.copy(actionState = ModelDownloadState.FAILED, errorMessage = msg)
                        ModelRole.EMBEDDING -> it.copy(embeddingState = ModelDownloadState.FAILED, errorMessage = msg)
                    }
                }
                return@launch
            }
            try {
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
                        buffer.usePinned { pinned ->
                            fwrite(pinned.addressOf(0), 1u, count.toULong(), filePtr)
                        }
                    }
                )
                fclose(filePtr)
                remove(outputPath)
                rename(tempPath, outputPath)

                _status.update {
                    when (role) {
                        ModelRole.REASONING -> it.copy(reasoningState = ModelDownloadState.DOWNLOADED, reasoningProgressPct = 100, errorMessage = null)
                        ModelRole.ACTION -> it.copy(actionState = ModelDownloadState.DOWNLOADED, actionProgressPct = 100, errorMessage = null)
                        ModelRole.EMBEDDING -> it.copy(embeddingState = ModelDownloadState.DOWNLOADED, embeddingProgressPct = 100, errorMessage = null)
                    }
                }
            } catch (e: Throwable) {
                fclose(filePtr)
                remove(tempPath)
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
        remove("$modelsDir/$targetFileName")
        remove("$modelsDir/$targetFileName.part")
        when (role) {
            ModelRole.EMBEDDING -> {
                remove("$modelsDir/${ModelStatus.LEGACY_EMBEDDING_FILE}")
                remove("$modelsDir/${ModelStatus.LEGACY_EMBEDDING_SHORT_FILE}")
            }
            ModelRole.ACTION -> {
                remove("$modelsDir/${ModelStatus.DEFAULT_ACTION_FILE}")
                remove("$modelsDir/${ModelStatus.LEGACY_ACTION_FILE}")
            }
            ModelRole.REASONING -> {
                ModelStatus.findReasoningFileName(validFileNames())?.let { remove("$modelsDir/$it") }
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

actual fun getModelDownloader(): ModelDownloader = IosModelDownloader()
