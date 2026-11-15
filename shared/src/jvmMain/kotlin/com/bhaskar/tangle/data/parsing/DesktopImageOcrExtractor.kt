package com.bhaskar.tangle.data.parsing

import com.bhaskar.tangle.domain.model.ContentType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

class DesktopImageOcrExtractor : ContentExtractor {

    override suspend fun extract(rawPath: String, contentType: ContentType): ExtractedContent = withContext(Dispatchers.IO) {
        if (contentType != ContentType.IMAGE) {
            return@withContext ExtractedContent(null, emptyList(), null)
        }
        val imageFile = File(rawPath)
        if (!imageFile.exists() || !imageFile.isFile) {
            return@withContext ExtractedContent(null, emptyList(), null)
        }

        val isMac = System.getProperty("os.name").orEmpty().contains("Mac", ignoreCase = true)
        val ocrText = (if (isMac) runMacVisionOcr(imageFile) else null)
            ?: runTesseractOcr(imageFile)

        val fallbackLabel = imageFile.nameWithoutExtension
            .replace(Regex("[_\\-]+"), " ")
            .trim()
            .takeIf { it.isNotBlank() }
            ?.let { "Image: $it" }
            ?: "Captured Image"
        val cleaned = ocrText?.trim()?.takeIf { it.isNotBlank() } ?: fallbackLabel
        val signals = extractSignalsFromText(cleaned)
        ExtractedContent(cleaned, signals, null)
    }

    private fun runMacVisionOcr(imageFile: File): String? {
        val swiftBinary = File("/usr/bin/swift")
        if (!swiftBinary.exists()) return null

        val script = """
            import Foundation
            import Vision
            let path = ProcessInfo.processInfo.environment["IMAGE_PATH"] ?? (CommandLine.arguments.count > 1 ? CommandLine.arguments[1] : "")
            guard !path.isEmpty else { exit(0) }
            let url = URL(fileURLWithPath: path)
            let request = VNRecognizeTextRequest()
            request.recognitionLevel = .accurate
            request.usesLanguageCorrection = true
            let handler = VNImageRequestHandler(url: url, options: [:])
            try? handler.perform([request])
            let lines = (request.results ?? []).compactMap { $0.topCandidates(1).first?.string }
            print(lines.joined(separator: "\n"))
        """.trimIndent()

        return runCatching {
            val pb = ProcessBuilder("/usr/bin/swift", "-", imageFile.absolutePath)
            pb.environment()["IMAGE_PATH"] = imageFile.absolutePath
            pb.redirectErrorStream(false)
            val process = pb.start()
            process.outputStream.bufferedWriter().use { writer ->
                writer.write(script)
            }
            val finished = process.waitFor(15, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return@runCatching null
            }
            if (process.exitValue() != 0) return@runCatching null
            process.inputStream.bufferedReader().readText().trim().takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    private fun runTesseractOcr(imageFile: File): String? {
        return runCatching {
            val pb = ProcessBuilder(
                "tesseract",
                imageFile.absolutePath,
                "stdout",
                "--oem",
                "1",
                "-l",
                "eng"
            )
            pb.redirectErrorStream(false)
            val process = pb.start()
            val finished = process.waitFor(15, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return@runCatching null
            }
            if (process.exitValue() != 0) return@runCatching null
            process.inputStream.bufferedReader().readText().trim().takeIf { it.isNotBlank() }
        }.getOrNull()
    }
}
