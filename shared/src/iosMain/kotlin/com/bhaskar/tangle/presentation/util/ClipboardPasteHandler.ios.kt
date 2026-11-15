package com.bhaskar.tangle.presentation.util

import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.network.getSharedItemsDirectoryPath
import platform.Foundation.NSDate
import platform.Foundation.timeIntervalSince1970
import platform.Foundation.writeToFile
import platform.UIKit.UIImagePNGRepresentation
import platform.UIKit.UIPasteboard

actual class ClipboardPasteHandler {

    actual suspend fun readClipboard(): ClipboardPayload {
        return readClipboardSync()
    }

    actual fun readClipboardSync(): ClipboardPayload {
        return runCatching {
            val pasteboard = UIPasteboard.generalPasteboard

            // Priority 1: Image
            val image = pasteboard.image
            if (image != null) {
                val pngData = UIImagePNGRepresentation(image)
                if (pngData != null && pngData.length.toLong() > 0) {
                    val timestamp = (NSDate().timeIntervalSince1970 * 1000).toLong()
                    val fileName = "clipboard_$timestamp.png"
                    val destPath = "${getSharedItemsDirectoryPath()}/$fileName"
                    val success = pngData.writeToFile(destPath, atomically = true)
                    if (success) {
                        return ClipboardPayload.MediaOrFiles(
                            listOf(
                                CapturedClipboardFile(
                                    localPath = destPath,
                                    contentType = ContentType.IMAGE,
                                    displayName = fileName
                                )
                            )
                        )
                    }
                }
            }

            // Priority 2: Plain text
            val text = pasteboard.string?.trim()
            if (!text.isNullOrBlank()) {
                return ClipboardPayload.Text(text)
            }

            ClipboardPayload.Empty
        }.getOrDefault(ClipboardPayload.Empty)
    }
}
