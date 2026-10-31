package com.bhaskar.tangle.domain.platform

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.model.Item
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.rendering.PDFRenderer
import org.apache.pdfbox.text.PDFTextStripper
import org.jetbrains.skia.Image
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipFile
import javax.imageio.ImageIO

actual fun decodeImageBitmap(bytes: ByteArray): ImageBitmap? {
    return runCatching {
        Image.makeFromEncoded(bytes).toComposeImageBitmap()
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
            var pdfText: String? = item.extractedText
            var pageCount = 1
            runCatching {
                PDDocument.load(file).use { doc ->
                    pageCount = doc.numberOfPages
                    if (pageCount > 0) {
                        val renderer = PDFRenderer(doc)
                        val bim = renderer.renderImageWithDPI(0, 120f)
                        val baos = ByteArrayOutputStream()
                        ImageIO.write(bim, "png", baos)
                        pageBytes = baos.toByteArray()
                    }
                    if (pdfText.isNullOrBlank()) {
                        pdfText = PDFTextStripper().getText(doc).trim().takeIf { it.isNotBlank() }
                    }
                }
            }
            MediaPreviewData(
                title = title,
                subtitle = "$subtitle • $pageCount page(s)",
                imageBytes = pageBytes,
                textContent = pdfText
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
