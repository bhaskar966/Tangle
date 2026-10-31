package com.bhaskar.tangle.domain.platform

import androidx.compose.ui.graphics.ImageBitmap
import com.bhaskar.tangle.domain.model.Item

actual fun decodeImageBitmap(bytes: ByteArray): ImageBitmap? = null

actual suspend fun loadMediaPreview(item: Item): MediaPreviewData {
    return MediaPreviewData(
        title = DocumentPreviewParser.displayFileName(item.rawStoragePath),
        subtitle = item.contentType.name,
        textContent = item.extractedText ?: "No preview available on iOS."
    )
}
