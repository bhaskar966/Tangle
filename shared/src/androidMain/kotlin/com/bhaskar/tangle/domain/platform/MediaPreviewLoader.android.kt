package com.bhaskar.tangle.domain.platform

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.model.Item
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipFile

actual fun decodeImageBitmap(bytes: ByteArray): ImageBitmap? {
    return runCatching {
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    }.getOrNull()
}

actual suspend fun loadMediaPreview(item: Item): MediaPreviewData = withContext(Dispatchers.IO) {
    val file = File(item.rawStoragePath)
    val title = DocumentPreviewParser.displayFileName(item.rawStoragePath)
    val ext = file.extension.lowercase()
    val sizeLabel = if (file.exists() && file.isFile) "${(file.length() / 1024).coerceAtLeast(1)} KB" else "In-App Note"
    val subtitle = "${ (ext.uppercase().takeIf { it.isNotBlank() } ?: item.contentType.name) } • $sizeLabel"

    if (!file.exists() || !file.isFile) {
        return@withContext MediaPreviewData(
            title = title,
            subtitle = subtitle,
            textContent = item.extractedText ?: "No content available."
        )
    }

    when {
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
            var pageBytes: ByteArray? = null
            var pageCount = 1
            runCatching {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)?.use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        pageCount = renderer.pageCount
                        if (pageCount > 0) {
                            renderer.openPage(0).use { page ->
                                val width = (page.width * 2).coerceAtLeast(1)
                                val height = (page.height * 2).coerceAtLeast(1)
                                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                                bitmap.eraseColor(android.graphics.Color.WHITE)
                                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                val baos = ByteArrayOutputStream()
                                bitmap.compress(Bitmap.CompressFormat.PNG, 90, baos)
                                pageBytes = baos.toByteArray()
                            }
                        }
                    }
                }
            }
            MediaPreviewData(
                title = title,
                subtitle = "$subtitle • $pageCount page(s)",
                imageBytes = pageBytes,
                textContent = item.extractedText
            )
        }

        ext in setOf("csv", "tsv") -> {
            val raw = runCatching { file.readText() }.getOrNull() ?: item.extractedText.orEmpty()
            val rows = DocumentPreviewParser.parseCsvOrTsv(raw, if (ext == "tsv") '\t' else ',')
            MediaPreviewData(
                title = title,
                subtitle = "$subtitle • ${rows.size} row(s)",
                tableRows = rows,
                textContent = if (rows.isEmpty()) raw else null
            )
        }

        item.contentType == ContentType.DOCX || ext in setOf("docx", "xlsx") -> {
            var rows: List<List<String>> = emptyList()
            var docText: String? = null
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
            MediaPreviewData(
                title = title,
                subtitle = if (rows.isNotEmpty()) "$subtitle • ${rows.size} row(s)" else subtitle,
                tableRows = rows,
                textContent = if (rows.isEmpty()) (docText ?: item.extractedText ?: "Unable to preview document.") else null
            )
        }

        else -> {
            val rawText = runCatching { file.readText().take(32_000) }.getOrNull() ?: item.extractedText
            MediaPreviewData(
                title = title,
                subtitle = subtitle,
                textContent = rawText ?: "No text content."
            )
        }
    }
}
