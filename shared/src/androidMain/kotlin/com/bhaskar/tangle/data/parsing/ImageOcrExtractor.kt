package com.bhaskar.tangle.data.parsing

import android.net.Uri
import com.bhaskar.tangle.TangleApplication
import com.bhaskar.tangle.domain.model.ContentType
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class ImageOcrExtractor : ContentExtractor {
    override suspend fun extract(rawPath: String, contentType: ContentType): ExtractedContent = withContext(Dispatchers.IO) {
        if (contentType != ContentType.IMAGE) {
            return@withContext ExtractedContent(null, emptyList(), null)
        }
        
        val context = TangleApplication.appContext ?: return@withContext ExtractedContent(null, emptyList(), null)
        
        val text = try {
            val image = InputImage.fromFilePath(context, Uri.fromFile(File(rawPath)))
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

            suspendCancellableCoroutine<String?> { continuation ->
                recognizer.process(image)
                    .addOnSuccessListener { visionText ->
                        if (visionText.text.isNotBlank()) {
                            continuation.resume(visionText.text)
                        } else {
                            continuation.resume(null)
                        }
                    }
                    .addOnFailureListener { e ->
                        continuation.resumeWithException(e)
                    }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
        
        val fallbackLabel = File(rawPath).name
            .substringBeforeLast('.')
            .replace(Regex("[_\\-]+"), " ")
            .trim()
            .takeIf { it.isNotBlank() }
            ?.let { "Image: $it" }
            ?: "Captured Image"
        val effectiveText = text?.trim()?.takeIf { it.isNotBlank() } ?: fallbackLabel
        val signals = extractSignalsFromText(effectiveText)
        ExtractedContent(effectiveText, signals, null)
    }
}
