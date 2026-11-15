package com.bhaskar.tangle.data.parsing

import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.platform.DocumentPreviewParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

class TextExtractor(
    private val webLinkExtractor: WebLinkExtractor = WebLinkExtractor()
) : ContentExtractor {
    override suspend fun extract(rawPath: String, contentType: ContentType): ExtractedContent = withContext(Dispatchers.IO) {
        if (contentType != ContentType.TEXT) {
            return@withContext ExtractedContent(null, emptyList(), null)
        }
        val rawText = try {
            readTextFromFile(rawPath).takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        } ?: rawPath.takeIf { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }

        if (rawText.isNullOrBlank()) {
            return@withContext ExtractedContent(null, emptyList(), null)
        }

        val lowerPath = rawPath.lowercase()
        if (!lowerPath.startsWith("http://") &&
            !lowerPath.startsWith("https://") &&
            (lowerPath.endsWith(".csv") || lowerPath.endsWith(".tsv"))
        ) {
            val delimiter = if (lowerPath.endsWith(".tsv")) '\t' else ','
            val rows = DocumentPreviewParser.parseCsvOrTsv(
                text = rawText.take(64_000),
                delimiter = delimiter,
                maxRows = 30,
                maxCols = 8
            )
            val formatted = DocumentPreviewParser.formatTableAsText(rows).ifBlank { rawText.take(4000) }
            val signals = extractSignalsFromText(formatted)
            return@withContext ExtractedContent(formatted, signals, null)
        }

        webLinkExtractor.extractFromText(rawText)
    }
}

