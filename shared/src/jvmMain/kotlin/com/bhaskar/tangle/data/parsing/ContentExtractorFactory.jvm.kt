package com.bhaskar.tangle.data.parsing

import com.bhaskar.tangle.domain.model.ContentType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.pdfbox.Loader
import org.apache.pdfbox.text.PDFTextStripper
import java.io.File

class JvmPdfExtractor : ContentExtractor {
    override suspend fun extract(rawPath: String, contentType: ContentType): ExtractedContent = withContext(Dispatchers.IO) {
        if (contentType != ContentType.PDF) return@withContext ExtractedContent(null, emptyList(), null)
        val text = try {
            Loader.loadPDF(File(rawPath)).use { document ->
                val stripper = PDFTextStripper().apply {
                    sortByPosition = true
                }
                stripper.getText(document)
                    ?.let { normalizeExtractedDocumentText(it) }
                    ?.takeIf { it.isNotBlank() }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
        val signals = if (!text.isNullOrBlank()) extractSignalsFromText(text) else emptyList()
        ExtractedContent(text, signals, null)
    }
}

class JvmContentExtractorFactory : ContentExtractorFactory {
    private val textExtractor = TextExtractor()
    private val docxExtractor = DocxExtractor()
    private val pdfExtractor = JvmPdfExtractor()
    private val imageOcrExtractor = DesktopImageOcrExtractor()

    override fun getExtractor(contentType: ContentType): ContentExtractor? {
        return when (contentType) {
            ContentType.TEXT -> textExtractor
            ContentType.DOCX -> docxExtractor
            ContentType.PDF -> pdfExtractor
            ContentType.IMAGE -> imageOcrExtractor
            else -> null
        }
    }
}

actual fun createContentExtractorFactory(): ContentExtractorFactory = JvmContentExtractorFactory()
