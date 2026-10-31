package com.bhaskar.tangle.data.parsing

import com.bhaskar.tangle.domain.model.ContentType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class TextExtractor : ContentExtractor {
    override suspend fun extract(rawPath: String, contentType: ContentType): ExtractedContent = withContext(Dispatchers.Default) {
        if (contentType != ContentType.TEXT) {
            return@withContext ExtractedContent(null, emptyList(), null)
        }
        val text = try {
            readTextFromFile(rawPath)
        } catch (e: Exception) {
            null
        }
        val signals = if (!text.isNullOrBlank()) extractSignalsFromText(text) else emptyList()
        ExtractedContent(text, signals, null)
    }
}
