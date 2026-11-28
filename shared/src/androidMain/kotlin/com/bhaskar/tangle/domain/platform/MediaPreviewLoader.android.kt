package com.bhaskar.tangle.domain.platform

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.bhaskar.tangle.data.parsing.WebLinkParser
import com.bhaskar.tangle.data.parsing.extractPdfTextFromBytes
import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.model.Item
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipFile

actual fun decodeImageBitmap(bytes: ByteArray): ImageBitmap? {
    return runCatching {
        val boundsOptions = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOptions)

        val maxDimensionPx = 1024
        var sampleSize = 1
        val outWidth = boundsOptions.outWidth
        val outHeight = boundsOptions.outHeight
        if (outWidth > 0 && outHeight > 0) {
            while ((outWidth / sampleSize) > maxDimensionPx || (outHeight / sampleSize) > maxDimensionPx) {
                sampleSize *= 2
            }
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOptions)?.asImageBitmap()
    }.getOrNull()
}

actual suspend fun loadMediaPreview(item: Item): MediaPreviewData = withContext(Dispatchers.IO) {
    val file = File(item.rawStoragePath)
    val title = DocumentPreviewParser.displayFileName(item.rawStoragePath)
    val ext = file.extension.lowercase()
    val sizeLabel = if (file.exists() && file.isFile) "${(file.length() / 1024).coerceAtLeast(1)} KB" else "In-App Note"
    val subtitle = "${(ext.uppercase().takeIf { it.isNotBlank() } ?: item.contentType.name)} • $sizeLabel"

    val readBytesHelper: (String) -> ByteArray? = { path ->
        runCatching { File(path).takeIf { it.exists() && it.isFile }?.readBytes() }.getOrNull()
    }

    if (!file.exists() || !file.isFile) {
        val base = MediaPreviewData(
            title = title,
            subtitle = subtitle,
            textContent = item.extractedText ?: "No content available."
        )
        return@withContext enrichMediaPreviewForItem(item, base, readBytesHelper)
    }

    val base = when {
        item.contentType == ContentType.IMAGE || ext in setOf("png", "jpg", "jpeg", "webp", "bmp") -> {
            val bytes = runCatching { file.readBytes() }.getOrNull()
            MediaPreviewData(
                title = title,
                subtitle = subtitle,
                imageBytes = bytes,
                textContent = item.extractedText
            )
        }

        item.contentType == ContentType.PDF || ext == "pdf" -> {
            val pdfText = item.extractedText?.takeIf { it.isNotBlank() }
                ?: runCatching { extractPdfTextFromBytes(file.readBytes()) }.getOrNull()
            MediaPreviewData(
                title = title,
                subtitle = subtitle,
                imageBytes = null,
                textContent = pdfText,
                originalData = pdfText
            )
        }

        ext in setOf("csv", "tsv") -> {
            val rawFromItem = item.extractedText?.takeIf { it.isNotBlank() }
            val rawFromFile = runCatching { WebLinkParser.truncateAtBoundary(file.readText()) }
                .getOrNull()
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

        item.contentType == ContentType.DOCX || ext in setOf("docx", "xlsx") -> {
            var rows: List<List<String>> = emptyList()
            var docText: String? = item.extractedText
            if (ext == "xlsx" || (docText?.contains(" | ") == true)) {
                val existingPipeRows = docText
                    ?.takeIf { it.contains(" | ") }
                    ?.let { DocumentPreviewParser.parseCsvOrTsv(it, '|') }
                    .orEmpty()
                if (existingPipeRows.isNotEmpty()) {
                    rows = existingPipeRows
                }
            }
            if (rows.isEmpty() && docText.isNullOrBlank()) {
                runCatching {
                    ZipFile(file).use { zip ->
                        val wordEntry = zip.getEntry("word/document.xml")
                        if (wordEntry != null) {
                            val xml = zip.getInputStream(wordEntry).bufferedReader().readText()
                            docText = DocumentPreviewParser.parseDocxXml(xml)
                        } else {
                            val sheetEntry = zip.getEntry("xl/worksheets/sheet1.xml")
                                ?: zip.entries().asSequence().firstOrNull { it.name.startsWith("xl/worksheets/sheet") && it.name.endsWith(".xml") }
                            if (sheetEntry != null) {
                                val sharedStringsXml = zip.getEntry("xl/sharedStrings.xml")?.let {
                                    zip.getInputStream(it).bufferedReader().readText()
                                }
                                val sheetXml = zip.getInputStream(sheetEntry).bufferedReader().readText()
                                rows = DocumentPreviewParser.parseXlsxXml(sharedStringsXml, sheetXml)
                            }
                        }
                    }
                }
            }
            MediaPreviewData(
                title = title,
                subtitle = if (rows.isNotEmpty()) "$subtitle • ${rows.size} row(s)" else subtitle,
                tableRows = rows,
                textContent = if (rows.isEmpty()) (docText ?: "Unable to preview document.") else null,
                originalData = if (rows.isNotEmpty()) DocumentPreviewParser.formatTableAsText(rows) else docText
            )
        }

        else -> {
            val fileText = runCatching { WebLinkParser.truncateAtBoundary(file.readText()) }.getOrNull()
            val effectiveText = item.extractedText?.takeIf { it.isNotBlank() } ?: fileText
            MediaPreviewData(
                title = title,
                subtitle = subtitle,
                textContent = effectiveText ?: "No text content.",
                originalData = effectiveText ?: fileText
            )
        }
    }

    enrichMediaPreviewForItem(item, base, readBytesHelper)
}
