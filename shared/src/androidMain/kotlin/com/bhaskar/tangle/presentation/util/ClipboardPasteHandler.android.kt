package com.bhaskar.tangle.presentation.util

import android.content.ClipboardManager
import android.content.Context
import com.bhaskar.tangle.TangleApplication
import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.network.getSharedItemsDirectoryPath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

actual class ClipboardPasteHandler(
    private val contextProvider: () -> Context? = { TangleApplication.appContext }
) {

    actual suspend fun readClipboard(): ClipboardPayload = withContext(Dispatchers.IO) {
        readClipboardSync()
    }

    actual fun readClipboardSync(): ClipboardPayload {
        return runCatching {
            val context = contextProvider() ?: return ClipboardPayload.Empty
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                ?: return ClipboardPayload.Empty
            val primaryClip = clipboard.primaryClip ?: return ClipboardPayload.Empty
            if (primaryClip.itemCount == 0) return ClipboardPayload.Empty

            val item = primaryClip.getItemAt(0)
            val uri = item.uri

            // Priority 1: Content URI (Images / PDFs / Files)
            if (uri != null) {
                val mimeType = context.contentResolver.getType(uri).orEmpty().lowercase()
                if (mimeType.startsWith("image/") || mimeType.startsWith("application/")) {
                    val ext = when {
                        mimeType.contains("png") -> "png"
                        mimeType.contains("jpeg") || mimeType.contains("jpg") -> "jpg"
                        mimeType.contains("webp") -> "webp"
                        mimeType.contains("pdf") -> "pdf"
                        mimeType.contains("docx") -> "docx"
                        mimeType.contains("xlsx") -> "xlsx"
                        else -> "bin"
                    }
                    val contentType = when {
                        mimeType.startsWith("image/") -> ContentType.IMAGE
                        mimeType.contains("pdf") -> ContentType.PDF
                        mimeType.contains("word") || mimeType.contains("officedocument") -> ContentType.DOCX
                        else -> ContentType.TEXT
                    }
                    val timestamp = System.currentTimeMillis()
                    val fileName = "clipboard_$timestamp.$ext"
                    val destFile = File(getSharedItemsDirectoryPath(), fileName)
                    destFile.parentFile?.mkdirs()
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(destFile).use { output ->
                            input.copyTo(output)
                        }
                    }
                    if (destFile.exists() && destFile.length() > 0) {
                        return ClipboardPayload.MediaOrFiles(
                            listOf(
                                CapturedClipboardFile(
                                    localPath = destFile.absolutePath,
                                    contentType = contentType,
                                    displayName = fileName
                                )
                            )
                        )
                    }
                }
            }

            // Priority 2: Text
            val text = item.coerceToText(context)?.toString()?.trim()
            if (!text.isNullOrBlank()) {
                return ClipboardPayload.Text(text)
            }

            ClipboardPayload.Empty
        }.getOrDefault(ClipboardPayload.Empty)
    }
}
