package com.bhaskar.tangle.data.parsing

import com.bhaskar.tangle.domain.model.ContentType
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.Foundation.NSFileManager
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.stringWithContentsOfFile
import platform.PDFKit.PDFDocument
import platform.Vision.VNImageRequestHandler
import platform.Vision.VNRecognizeTextRequest
import platform.Vision.VNRecognizedText
import platform.Vision.VNRecognizedTextObservation
import platform.Vision.VNRequestTextRecognitionLevelAccurate

@OptIn(ExperimentalForeignApi::class)
class IosTextExtractor : ContentExtractor {
    override suspend fun extract(rawPath: String, contentType: ContentType): ExtractedContent = withContext(Dispatchers.Default) {
        val text = runCatching {
            if (rawPath.isBlank()) {
                null
            } else if (NSFileManager.defaultManager.fileExistsAtPath(rawPath)) {
                NSString.stringWithContentsOfFile(rawPath, NSUTF8StringEncoding, null)
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
            } else {
                rawPath.trim().takeIf { it.isNotBlank() }
            }
        }.getOrNull()
        val signals = if (!text.isNullOrBlank()) extractSignalsFromText(text) else emptyList()
        ExtractedContent(text, signals, null)
    }
}

class IosPdfExtractor : ContentExtractor {
    override suspend fun extract(rawPath: String, contentType: ContentType): ExtractedContent = withContext(Dispatchers.Default) {
        if (contentType != ContentType.PDF) return@withContext ExtractedContent(null, emptyList(), null)
        val text = runCatching {
            if (!NSFileManager.defaultManager.fileExistsAtPath(rawPath)) return@runCatching null
            val url = NSURL.fileURLWithPath(rawPath)
            val pdfDoc = PDFDocument(uRL = url) ?: return@runCatching null
            val pageCount = pdfDoc.pageCount.toInt()
            buildString {
                for (i in 0 until pageCount) {
                    val pageText = pdfDoc.pageAtIndex(i.toULong())?.string?.trim()
                    if (!pageText.isNullOrBlank()) {
                        if (isNotEmpty()) append("\n\n")
                        append(pageText)
                    }
                }
            }.trim().takeIf { it.isNotBlank() }
        }.getOrNull()
        val signals = if (!text.isNullOrBlank()) extractSignalsFromText(text) else emptyList()
        ExtractedContent(text, signals, null)
    }
}

@OptIn(ExperimentalForeignApi::class)
class IosImageOcrExtractor : ContentExtractor {
    override suspend fun extract(rawPath: String, contentType: ContentType): ExtractedContent = withContext(Dispatchers.Default) {
        if (contentType != ContentType.IMAGE) return@withContext ExtractedContent(null, emptyList(), null)
        val text = runCatching {
            if (!NSFileManager.defaultManager.fileExistsAtPath(rawPath)) return@runCatching null
            val url = NSURL.fileURLWithPath(rawPath)
            val request = VNRecognizeTextRequest().apply {
                recognitionLevel = VNRequestTextRecognitionLevelAccurate
                usesLanguageCorrection = true
            }
            val handler = VNImageRequestHandler(uRL = url, options = emptyMap<Any?, Any>())
            val ok = handler.performRequests(listOf(request), error = null)
            if (!ok) return@runCatching null
            val observations = request.results as? List<*> ?: return@runCatching null
            observations.mapNotNull { obs ->
                val observation = obs as? VNRecognizedTextObservation ?: return@mapNotNull null
                val candidate = observation.topCandidates(1u).firstOrNull() as? VNRecognizedText
                candidate?.string?.trim()?.takeIf { it.isNotBlank() }
            }.joinToString("\n").trim().takeIf { it.isNotBlank() }
        }.getOrNull()
        val signals = if (!text.isNullOrBlank()) extractSignalsFromText(text) else emptyList()
        ExtractedContent(text, signals, null)
    }
}

class IosDocxExtractor : ContentExtractor {
    override suspend fun extract(rawPath: String, contentType: ContentType): ExtractedContent = withContext(Dispatchers.Default) {
        if (contentType != ContentType.DOCX) return@withContext ExtractedContent(null, emptyList(), null)
        val parsed = runCatching { IosZipReader.extractDocxOrXlsx(rawPath).text }.getOrNull()
        val signals = if (!parsed.isNullOrBlank()) extractSignalsFromText(parsed) else emptyList()
        ExtractedContent(parsed, signals, null)
    }
}

class IosContentExtractorFactory : ContentExtractorFactory {
    private val textExtractor = IosTextExtractor()
    private val pdfExtractor = IosPdfExtractor()
    private val docxExtractor = IosDocxExtractor()
    private val imageOcrExtractor = IosImageOcrExtractor()

    override fun getExtractor(contentType: ContentType): ContentExtractor? {
        return when (contentType) {
            ContentType.TEXT -> textExtractor
            ContentType.PDF -> pdfExtractor
            ContentType.IMAGE -> imageOcrExtractor
            ContentType.DOCX -> docxExtractor
            else -> null
        }
    }
}

actual fun createContentExtractorFactory(): ContentExtractorFactory = IosContentExtractorFactory()
