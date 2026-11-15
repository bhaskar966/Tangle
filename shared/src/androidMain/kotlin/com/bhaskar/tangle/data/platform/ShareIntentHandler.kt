package com.bhaskar.tangle.data.platform

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.IntentCompat
import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.usecase.CaptureItemUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class ShareIntentHandler(
    private val context: Context,
    private val captureItemUseCase: CaptureItemUseCase,
    private val workManagerScheduler: WorkManagerScheduler
) {
    fun handleIntent(intent: Intent) {
        val action = intent.action
        val type = intent.type ?: return

        CoroutineScope(Dispatchers.IO).launch {
            if (Intent.ACTION_SEND == action) {
                val streamUri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                streamUri?.let { uri ->
                    handleUri(uri, type)
                } ?: intent.getStringExtra(Intent.EXTRA_TEXT)?.let { text ->
                    handleText(text)
                }
            } else if (Intent.ACTION_SEND_MULTIPLE == action) {
                val streamUris = IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                streamUris?.forEach { uri ->
                    handleUri(uri, type)
                }
            }
        }
    }

    private suspend fun handleUri(uri: Uri, mimeType: String) {
        val displayName = resolveDisplayName(uri, mimeType)
        val ext = displayName.substringAfterLast('.', "").lowercase()
        val contentType = when {
            mimeType.startsWith("image/") || ext in setOf("png", "jpg", "jpeg", "webp", "bmp") -> ContentType.IMAGE
            mimeType == "application/pdf" || ext == "pdf" -> ContentType.PDF
            mimeType.contains("wordprocessingml") || mimeType.contains("spreadsheetml") || ext in setOf("docx", "xlsx") -> ContentType.DOCX
            mimeType.startsWith("text/") || mimeType.contains("json") || mimeType.contains("yaml") || mimeType.contains("csv") -> ContentType.TEXT
            else -> ContentType.TEXT
        }

        val itemsDir = File(context.getExternalFilesDir(null), "items")
        if (!itemsDir.exists()) itemsDir.mkdirs()
        
        val destFile = File(itemsDir, "${UUID.randomUUID()}_$displayName")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(destFile).use { output ->
                input.copyTo(output)
            }
        }

        val item = captureItemUseCase.execute(contentType, destFile.absolutePath)
        workManagerScheduler.scheduleItemProcessing(item.id)
    }

    private fun resolveDisplayName(uri: Uri, mimeType: String): String {
        val queried = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        }.getOrNull()
        val rawName = queried ?: uri.lastPathSegment?.substringAfterLast('/') ?: "file"
        val sanitized = rawName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "file" }
        if (sanitized.contains('.')) return sanitized
        val fallbackExt = when {
            mimeType.startsWith("image/png") -> ".png"
            mimeType.startsWith("image/") -> ".jpg"
            mimeType == "application/pdf" -> ".pdf"
            mimeType.contains("wordprocessingml") -> ".docx"
            mimeType.contains("spreadsheetml") -> ".xlsx"
            mimeType.contains("csv") -> ".csv"
            else -> ".txt"
        }
        return sanitized + fallbackExt
    }

    private suspend fun handleText(text: String) {
        val itemsDir = File(context.getExternalFilesDir(null), "items")
        if (!itemsDir.exists()) itemsDir.mkdirs()
        
        val destFile = File(itemsDir, "${UUID.randomUUID()}.txt")
        destFile.writeText(text)

        val item = captureItemUseCase.execute(ContentType.TEXT, destFile.absolutePath)
        workManagerScheduler.scheduleItemProcessing(item.id)
    }
}
