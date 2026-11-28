package com.bhaskar.tangle.domain.platform

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.bhaskar.tangle.data.parsing.IosZipReader
import com.bhaskar.tangle.data.parsing.WebLinkParser
import com.bhaskar.tangle.data.parsing.extractPdfTextFromBytes
import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.model.Item
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.stringWithContentsOfFile
import platform.posix.memcpy

actual fun decodeImageBitmap(bytes: ByteArray): ImageBitmap? {
    return runCatching {
        Image.makeFromEncoded(bytes).toComposeImageBitmap()
    }.getOrNull()
}

@OptIn(ExperimentalForeignApi::class)
actual suspend fun loadMediaPreview(item: Item): MediaPreviewData = withContext(Dispatchers.Default) {
    val path = item.rawStoragePath
    val title = DocumentPreviewParser.displayFileName(path)
    val ext = path.substringAfterLast('.', "").lowercase()
    val exists = path.isNotBlank() && NSFileManager.defaultManager.fileExistsAtPath(path)
    val subtitle = ext.uppercase().takeIf { it.isNotBlank() } ?: item.contentType.name

    val readBytesHelper: (String) -> ByteArray? = { filePath ->
        if (filePath.isNotBlank() && NSFileManager.defaultManager.fileExistsAtPath(filePath)) {
            readFileBytes(filePath)
        } else {
            null
        }
    }

    val base = when {
        exists && (item.contentType == ContentType.IMAGE || ext in setOf("png", "jpg", "jpeg", "webp", "bmp", "heic")) -> {
            val bytes = readFileBytes(path)
            MediaPreviewData(
                title = title,
                subtitle = subtitle,
                imageBytes = bytes,
                textContent = item.extractedText
            )
        }

        exists && (item.contentType == ContentType.PDF || ext == "pdf") -> {
            val pdfText = item.extractedText?.takeIf { it.isNotBlank() }
                ?: readFileBytes(path)?.let { extractPdfTextFromBytes(it) }
            MediaPreviewData(
                title = title,
                subtitle = subtitle,
                imageBytes = null,
                textContent = pdfText ?: "Unable to preview PDF.",
                originalData = pdfText
            )
        }

        exists && ext in setOf("csv", "tsv") -> {
            val rawFromItem = item.extractedText?.takeIf { it.isNotBlank() }
            val rawFromFile = NSString.stringWithContentsOfFile(path, NSUTF8StringEncoding, null)
                ?.let { WebLinkParser.truncateAtBoundary(it) }
                ?.takeIf { it.isNotBlank() }
            val useFile = rawFromFile != null && (rawFromItem == null || rawFromFile.length > rawFromItem.length)
            val raw = if (useFile) rawFromFile else rawFromItem.orEmpty()
            val rows = if (!useFile && raw.contains(" | ")) {
                DocumentPreviewParser.parseCsvOrTsv(raw, '|')
            } else {
                DocumentPreviewParser.parseCsvOrTsv(raw, if (ext == "tsv") '\t' else ',')
            }
            MediaPreviewData(
                title = title,
                subtitle = "$subtitle • ${rows.size} row(s)",
                tableRows = rows,
                textContent = if (rows.isEmpty()) raw else null,
                originalData = raw
            )
        }

        exists && (item.contentType == ContentType.DOCX || ext in setOf("docx", "xlsx")) -> {
            val parsed = runCatching { IosZipReader.extractDocxOrXlsx(path) }.getOrNull()
            val rows = parsed?.tableRows.orEmpty()
            val docText = parsed?.text ?: item.extractedText
            MediaPreviewData(
                title = title,
                subtitle = if (rows.isNotEmpty()) "$subtitle • ${rows.size} row(s)" else subtitle,
                tableRows = rows,
                textContent = if (rows.isEmpty()) (docText ?: "Unable to preview document.") else null,
                originalData = if (rows.isNotEmpty()) DocumentPreviewParser.formatTableAsText(rows) else docText
            )
        }

        else -> {
            val fileText = if (exists) {
                NSString.stringWithContentsOfFile(path, NSUTF8StringEncoding, null)
                    ?.let { WebLinkParser.truncateAtBoundary(it) }
            } else {
                null
            }
            val text = item.extractedText?.takeIf { it.isNotBlank() } ?: fileText
            MediaPreviewData(
                title = title,
                subtitle = subtitle,
                textContent = text ?: "No preview available on iOS.",
                originalData = text
            )
        }
    }

    enrichMediaPreviewForItem(item, base, readBytesHelper)
}

@OptIn(ExperimentalForeignApi::class)
private fun readFileBytes(path: String): ByteArray? {
    val data = NSData.dataWithContentsOfFile(path) ?: return null
    val length = data.length.toInt()
    if (length <= 0) return null
    val bytes = ByteArray(length)
    bytes.usePinned { pinned ->
        memcpy(pinned.addressOf(0), data.bytes, data.length)
    }
    return bytes
}
