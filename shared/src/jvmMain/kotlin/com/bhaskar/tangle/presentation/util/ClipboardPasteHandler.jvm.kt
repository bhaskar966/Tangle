package com.bhaskar.tangle.presentation.util

import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.network.getSharedItemsDirectoryPath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.Image
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.random.Random

actual class ClipboardPasteHandler {

    actual suspend fun readClipboard(): ClipboardPayload = withContext(Dispatchers.IO) {
        readClipboardSync()
    }

    actual fun readClipboardSync(): ClipboardPayload {
        return runCatching {
            val clipboard = Toolkit.getDefaultToolkit().systemClipboard

            // Priority 1: Files copied in macOS Finder / Windows Explorer
            if (clipboard.isDataFlavorAvailable(DataFlavor.javaFileListFlavor)) {
                val files = (clipboard.getData(DataFlavor.javaFileListFlavor) as? List<*>)?.filterIsInstance<File>()
                if (!files.isNullOrEmpty()) {
                    val captured = files.mapNotNull { srcFile ->
                        if (!srcFile.exists() || !srcFile.isFile) return@mapNotNull null
                        val ext = srcFile.extension.lowercase()
                        val contentType = when (ext) {
                            "png", "jpg", "jpeg", "webp", "bmp", "heic", "gif" -> ContentType.IMAGE
                            "pdf" -> ContentType.PDF
                            "docx", "xlsx" -> ContentType.DOCX
                            else -> ContentType.TEXT
                        }
                        val uniquePrefix = Random.nextLong(100_000L, 999_999_999L)
                        val safeName = "${uniquePrefix}_${srcFile.name}"
                        val destFile = File(getSharedItemsDirectoryPath(), safeName)
                        destFile.parentFile?.mkdirs()
                        srcFile.copyTo(destFile, overwrite = true)
                        CapturedClipboardFile(
                            localPath = destFile.absolutePath,
                            contentType = contentType,
                            displayName = srcFile.name
                        )
                    }
                    if (captured.isNotEmpty()) {
                        return ClipboardPayload.MediaOrFiles(captured)
                    }
                }
            }

            // Priority 2: Copied image or screenshot (Cmd+Ctrl+Shift+4 / Win+Shift+S)
            if (clipboard.isDataFlavorAvailable(DataFlavor.imageFlavor)) {
                val awtImage = clipboard.getData(DataFlavor.imageFlavor) as? Image
                if (awtImage != null) {
                    val width = awtImage.getWidth(null).coerceAtLeast(1)
                    val height = awtImage.getHeight(null).coerceAtLeast(1)
                    val buffered = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
                    val g = buffered.createGraphics()
                    g.drawImage(awtImage, 0, 0, null)
                    g.dispose()

                    val timestamp = System.currentTimeMillis()
                    val fileName = "clipboard_$timestamp.png"
                    val destFile = File(getSharedItemsDirectoryPath(), fileName)
                    destFile.parentFile?.mkdirs()
                    val success = ImageIO.write(buffered, "png", destFile)
                    if (success && destFile.exists()) {
                        return ClipboardPayload.MediaOrFiles(
                            listOf(
                                CapturedClipboardFile(
                                    localPath = destFile.absolutePath,
                                    contentType = ContentType.IMAGE,
                                    displayName = fileName
                                )
                            )
                        )
                    }
                }
            }

            // Priority 3: Plain text
            if (clipboard.isDataFlavorAvailable(DataFlavor.stringFlavor)) {
                val text = clipboard.getData(DataFlavor.stringFlavor) as? String
                if (!text.isNullOrBlank()) {
                    return ClipboardPayload.Text(text)
                }
            }

            ClipboardPayload.Empty
        }.getOrDefault(ClipboardPayload.Empty)
    }
}
