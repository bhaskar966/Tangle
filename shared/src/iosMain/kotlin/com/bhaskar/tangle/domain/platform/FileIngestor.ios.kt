package com.bhaskar.tangle.domain.platform

import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.network.writeSharedItemFileBytes
import com.bhaskar.tangle.domain.usecase.CaptureItemUseCase
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.dialogs.FileKitMode
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.openFilePicker
import io.github.vinceglb.filekit.extension
import io.github.vinceglb.filekit.name
import io.github.vinceglb.filekit.readBytes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import platform.Foundation.NSURL
import platform.Foundation.NSUUID

class IosFileIngestor(
    private val captureItemUseCase: CaptureItemUseCase,
    private val itemProcessingScheduler: ItemProcessingScheduler
) : FileIngestor {

    override val isSupported: Boolean = true

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun pickFile() {
        scope.launch {
            val files = FileKit.openFilePicker(
                type = FileKitType.File(),
                mode = FileKitMode.Multiple()
            ) ?: return@launch
            files.forEach { file ->
                ingestPlatformFile(file)
            }
        }
    }

    fun ingestExternalUrl(url: NSURL) {
        scope.launch {
            val accessed = url.startAccessingSecurityScopedResource()
            try {
                ingestPlatformFile(PlatformFile(url))
            } finally {
                if (accessed) {
                    url.stopAccessingSecurityScopedResource()
                }
            }
        }
    }

    suspend fun ingestPlatformFile(platformFile: PlatformFile) {
        val bytes = runCatching { platformFile.readBytes() }.getOrNull() ?: return
        val rawName = platformFile.name.ifBlank { "file.txt" }
        val uniqueName = "${NSUUID().UUIDString}_$rawName"
        val destPath = writeSharedItemFileBytes(uniqueName, bytes) ?: return
        val contentType = inferContentType(platformFile.extension)
        val item = captureItemUseCase.execute(contentType, destPath)
        itemProcessingScheduler.scheduleItemProcessing(item.id)
    }

    private fun inferContentType(extRaw: String): ContentType {
        return when (extRaw.lowercase()) {
            "png", "jpg", "jpeg", "webp", "bmp", "heic", "gif" -> ContentType.IMAGE
            "pdf" -> ContentType.PDF
            "docx", "xlsx" -> ContentType.DOCX
            else -> ContentType.TEXT
        }
    }
}
