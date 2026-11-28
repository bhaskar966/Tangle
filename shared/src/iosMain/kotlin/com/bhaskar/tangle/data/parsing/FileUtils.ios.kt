package com.bhaskar.tangle.data.parsing

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSString
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUUID
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.stringWithContentsOfFile
import platform.Foundation.writeToFile
import platform.PDFKit.PDFDocument

@OptIn(ExperimentalForeignApi::class)
actual fun readTextFromFile(path: String): String {
    if (path.isBlank()) return ""
    return if (NSFileManager.defaultManager.fileExistsAtPath(path)) {
        NSString.stringWithContentsOfFile(path, NSUTF8StringEncoding, null) ?: ""
    } else {
        path
    }
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
actual fun writeTextToNewFile(text: String): String {
    val path = "${NSTemporaryDirectory()}${NSUUID().UUIDString}.txt"
    val bytes = text.encodeToByteArray()
    if (bytes.isEmpty()) {
        NSData().writeToFile(path, atomically = true)
    } else {
        bytes.usePinned { pinned ->
            val nsData = NSData.create(bytes = pinned.addressOf(0), length = bytes.size.toULong())
            nsData.writeToFile(path, atomically = true)
        }
    }
    return path
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
actual fun writeBytesToNewFile(bytes: ByteArray, extension: String): String {
    val cleanExt = extension.trim().trimStart('.').ifBlank { "jpg" }
    val path = "${NSTemporaryDirectory()}web_thumb_${NSUUID().UUIDString}.$cleanExt"
    if (bytes.isEmpty()) {
        NSData().writeToFile(path, atomically = true)
    } else {
        bytes.usePinned { pinned ->
            val nsData = NSData.create(bytes = pinned.addressOf(0), length = bytes.size.toULong())
            nsData.writeToFile(path, atomically = true)
        }
    }
    return path
}

@OptIn(ExperimentalForeignApi::class)
actual fun extractPdfTextFromBytes(bytes: ByteArray): String? {
    if (bytes.isEmpty()) return null
    val tempPath = writeBytesToNewFile(bytes, "pdf")
    return try {
        val url = NSURL.fileURLWithPath(tempPath)
        val pdfDoc = PDFDocument(uRL = url)
        val pageCount = pdfDoc.pageCount.toInt().coerceAtMost(200)
        buildString {
            for (i in 0 until pageCount) {
                val pageText = pdfDoc.pageAtIndex(i.toULong())?.string?.trim()
                if (!pageText.isNullOrBlank()) {
                    if (isNotEmpty()) append("\n\n")
                    append(pageText)
                }
            }
        }.trim().takeIf { it.isNotBlank() }
    } catch (_: Exception) {
        null
    } finally {
        runCatching { NSFileManager.defaultManager.removeItemAtPath(tempPath, null) }
    }
}

@OptIn(ExperimentalForeignApi::class)
actual fun deleteLocalFile(path: String) {
    if (path.isBlank()) return
    runCatching { NSFileManager.defaultManager.removeItemAtPath(path, null) }
}