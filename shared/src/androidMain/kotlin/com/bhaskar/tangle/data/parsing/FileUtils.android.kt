package com.bhaskar.tangle.data.parsing

import com.bhaskar.tangle.TangleApplication
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import java.util.UUID

actual fun readTextFromFile(path: String): String {
    return File(path).readText()
}

actual fun writeTextToNewFile(text: String): String {
    val baseDir = TangleApplication.appContext?.getExternalFilesDir(null) ?: File(System.getProperty("java.io.tmpdir") ?: "/tmp")
    val dir = File(baseDir, "items").apply { mkdirs() }
    val file = File(dir, "${UUID.randomUUID()}.txt")
    file.writeText(text)
    return file.absolutePath
}

actual fun writeBytesToNewFile(bytes: ByteArray, extension: String): String {
    val cleanExt = extension.trim().trimStart('.').ifBlank { "jpg" }
    val baseDir = TangleApplication.appContext?.getExternalFilesDir(null) ?: File(System.getProperty("java.io.tmpdir") ?: "/tmp")
    val dir = File(baseDir, "items").apply { mkdirs() }
    val file = File(dir, "web_thumb_${UUID.randomUUID()}.$cleanExt")
    file.writeBytes(bytes)
    return file.absolutePath
}

actual fun extractPdfTextFromBytes(bytes: ByteArray): String? {
    if (bytes.isEmpty()) return null
    return try {
        TangleApplication.appContext?.let { PDFBoxResourceLoader.init(it) }
        PDDocument.load(bytes).use { document ->
            val stripper = PDFTextStripper().apply {
                startPage = 1
                endPage = document.numberOfPages.coerceAtMost(200)
            }
            stripper.getText(document).trim().takeIf { it.isNotBlank() }
        }
    } catch (_: Exception) {
        null
    }
}

actual fun deleteLocalFile(path: String) {
    if (path.isBlank()) return
    runCatching { File(path).delete() }
}



