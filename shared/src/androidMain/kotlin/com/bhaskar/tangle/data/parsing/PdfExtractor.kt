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
        
        var text: String? = null
        try {
            TangleApplication.appContext?.let { PDFBoxResourceLoader.init(it) }
            val document = PDDocument.load(File(rawPath))
            val stripper = PDFTextStripper()
            val extracted = stripper.getText(document)
            if (extracted.isNotBlank()) {
                text = extracted
            }
            document.close()
        } catch (e: Exception) {
            e.printStackTrace()
        }
        val signals = if (!text.isNullOrBlank()) extractSignalsFromText(text) else emptyList()
        ExtractedContent(text, signals, null)
    }
}
