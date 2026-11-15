package com.bhaskar.tangle.presentation.util

sealed interface ClipboardPayload {
    data class Text(val text: String) : ClipboardPayload
    data class MediaOrFiles(val files: List<CapturedClipboardFile>) : ClipboardPayload
    data object Empty : ClipboardPayload
}
