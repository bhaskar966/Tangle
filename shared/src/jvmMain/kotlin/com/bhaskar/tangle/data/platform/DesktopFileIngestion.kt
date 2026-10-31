package com.bhaskar.tangle.data.platform

import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.platform.ItemProcessingScheduler
import com.bhaskar.tangle.domain.usecase.CaptureItemUseCase
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.util.UUID

class DesktopFileIngestion(
    private val captureItemUseCase: CaptureItemUseCase,
    private val itemProcessingScheduler: ItemProcessingScheduler
) {
    suspend fun pickAndIngestFile(): Item? {
        val dialog = FileDialog(null as Frame?, "Select a file to add to Tangle", FileDialog.LOAD)
        dialog.isVisible = true
        val directory = dialog.directory ?: return null
        val file = dialog.file ?: return null
        return ingestFile(File(directory, file))
    }

    suspend fun ingestFile(sourceFile: File): Item? {
        if (!sourceFile.exists() || !sourceFile.isFile) return null
        val tangleItemsDir = File(System.getProperty("user.home"), ".tangle/items").apply { mkdirs() }
        val destFile = File(tangleItemsDir, "${UUID.randomUUID()}_${sourceFile.name}")
        sourceFile.copyTo(destFile, overwrite = true)

        val contentType = when (destFile.extension.lowercase()) {
            "txt", "md", "yaml", "yml", "json", "csv", "tsv", "xml", "log" -> ContentType.TEXT
            "pdf" -> ContentType.PDF
            "docx", "xlsx" -> ContentType.DOCX
            "png", "jpg", "jpeg", "webp", "bmp" -> ContentType.IMAGE
            else -> ContentType.TEXT
        }

        val item = captureItemUseCase.execute(contentType, destFile.absolutePath)
        itemProcessingScheduler.scheduleItemProcessing(item.id)
        return item
    }
}
