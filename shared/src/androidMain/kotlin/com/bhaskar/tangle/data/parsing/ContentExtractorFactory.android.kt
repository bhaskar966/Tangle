package com.bhaskar.tangle.data.parsing

import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.platform.DocumentPreviewParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipFile

class AndroidDocxExtractor : ContentExtractor {
    override suspend fun extract(rawPath: String, contentType: ContentType): ExtractedContent = withContext(Dispatchers.IO) {
        if (contentType != ContentType.DOCX) return@withContext ExtractedContent(null, emptyList(), null)
        val text = try {
            ZipFile(File(rawPath)).use { zip ->
                val wordEntry = zip.getEntry("word/document.xml")
                if (wordEntry != null) {
                    val xml = zip.getInputStream(wordEntry).bufferedReader().readText()
                    DocumentPreviewParser.parseDocxXml(xml).takeIf { it.isNotBlank() }
                } else {
                    val sheetEntry = zip.getEntry("xl/worksheets/sheet1.xml")
                        ?: zip.entries().asSequence().firstOrNull { it.name.startsWith("xl/worksheets/sheet") && it.name.endsWith(".xml") }
                    if (sheetEntry != null) {
                        val sharedStringsXml = zip.getEntry("xl/sharedStrings.xml")?.let {
                            zip.getInputStream(it).bufferedReader().readText()
                        }
                        val sheetXml = zip.getInputStream(sheetEntry).bufferedReader().readText()
                        val rows = DocumentPreviewParser.parseXlsxXml(sharedStringsXml, sheetXml)
                        DocumentPreviewParser.formatTableAsText(rows).takeIf { it.isNotBlank() }
                    } else {
                        null
                    }
                }
            }
        } catch (_: Exception) {
            null
        }
        val signals = if (!text.isNullOrBlank()) extractSignalsFromText(text) else emptyList()
        ExtractedContent(text, signals, null)
    }
}

class AndroidContentExtractorFactory : ContentExtractorFactory {
    private val textExtractor = TextExtractor()
    private val pdfExtractor = PdfExtractor()
    private val docxExtractor = AndroidDocxExtractor()
    private val imageOcrExtractor = ImageOcrExtractor()

    override fun getExtractor(contentType: ContentType): ContentExtractor? {
        return when (contentType) {
            ContentType.TEXT -> textExtractor
            ContentType.PDF -> pdfExtractor
            ContentType.DOCX -> docxExtractor
            ContentType.IMAGE -> imageOcrExtractor
            else -> null
        }
    }
}

actual fun createContentExtractorFactory(): ContentExtractorFactory = AndroidContentExtractorFactory()
