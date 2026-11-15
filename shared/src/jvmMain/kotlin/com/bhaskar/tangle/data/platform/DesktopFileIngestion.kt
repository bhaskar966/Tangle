package com.bhaskar.tangle.data.platform

import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.platform.ItemProcessingScheduler
import com.bhaskar.tangle.domain.usecase.CaptureItemUseCase
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.dialogs.FileKitMode
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.openFilePicker
import io.github.vinceglb.filekit.extension
import io.github.vinceglb.filekit.name
import io.github.vinceglb.filekit.readBytes
import java.io.File
import java.util.UUID

class DesktopFileIngestion(
    private val captureItemUseCase: CaptureItemUseCase,
    private val itemProcessingScheduler: ItemProcessingScheduler
) {
    suspend fun pickAndIngestFile(): Item? {
        val pickedFiles = FileKit.openFilePicker(
            type = FileKitType.File(),
            mode = FileKitMode.Multiple()
        ) ?: return null
        var lastItem: Item? = null
        for (platformFile in pickedFiles) {
            lastItem = ingestPlatformFile(platformFile)
        }
        return lastItem
    }

    suspend fun ingestFile(sourceFile: File): Item? {
        if (!sourceFile.exists() || !sourceFile.isFile) return null
        return ingestPlatformFile(PlatformFile(sourceFile))
    }

    suspend fun ingestPlatformFile(platformFile: PlatformFile): Item? {
        val bytes = runCatching { platformFile.readBytes() }.getOrNull() ?: return null
        val safeName = platformFile.name.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "file.txt" }
        val tangleItemsDir = File(System.getProperty("user.home"), ".tangle/items").apply { mkdirs() }
        val destFile = File(tangleItemsDir, "${UUID.randomUUID()}_$safeName")
        destFile.writeBytes(bytes)

        val ext = platformFile.extension.lowercase()
        val contentType = when (ext) {
            "txt", "md", "yaml", "yml", "json", "csv", "tsv", "xml", "log" -> ContentType.TEXT
            "pdf" -> ContentType.PDF
            "docx", "xlsx" -> ContentType.DOCX
            "png", "jpg", "jpeg", "webp", "bmp", "heic", "gif" -> ContentType.IMAGE
            else -> ContentType.TEXT
        }

        val item = captureItemUseCase.execute(contentType, destFile.absolutePath)
        itemProcessingScheduler.scheduleItemProcessing(item.id)
        return item
    }
}
