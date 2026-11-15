package com.bhaskar.tangle.presentation.util

expect class ClipboardPasteHandler {
    suspend fun readClipboard(): ClipboardPayload
    fun readClipboardSync(): ClipboardPayload
}
