package com.bhaskar.tangle.data.parsing

import com.bhaskar.tangle.TangleApplication
import com.bhaskar.tangle.domain.model.ContentType
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class PdfExtractor : ContentExtractor {
    override suspend fun extract(rawPath: String, contentType: ContentType): ExtractedContent = withContext(Dispatchers.IO) {
        if (contentType != ContentType.PDF) {
            return@withContext ExtractedContent(null, emptyList(), null)
        }

        val text: String? = try {
            TangleApplication.appContext?.let { PDFBoxResourceLoader.init(it) }
            PDDocument.load(File(rawPath)).use { document ->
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
