package com.bhaskar.tangle.presentation.util

sealed interface PasteRoutingResult {
    data class Captured(val count: Int, val firstFileName: String) : PasteRoutingResult
    data class StagedText(val text: String) : PasteRoutingResult
    data object IgnoredFocusedText : PasteRoutingResult
    data object Empty : PasteRoutingResult
}

object ClipboardPasteRouter {

    suspend fun route(
        payload: ClipboardPayload,
        isTextFieldFocused: Boolean,
        onCaptureMedia: suspend (CapturedClipboardFile) -> Unit,
        onStageText: (String) -> Unit
    ): PasteRoutingResult {
        return when (payload) {
            is ClipboardPayload.MediaOrFiles -> {
                if (payload.files.isEmpty()) return PasteRoutingResult.Empty
                for (file in payload.files) {
                    onCaptureMedia(file)
                }
                PasteRoutingResult.Captured(
                    count = payload.files.size,
                    firstFileName = payload.files.first().displayName
                )
            }
            is ClipboardPayload.Text -> {
                if (isTextFieldFocused) {
                    // Let standard Compose text paste insert at cursor without auto-submitting
                    PasteRoutingResult.IgnoredFocusedText
                } else {
                    onStageText(payload.text)
                    PasteRoutingResult.StagedText(payload.text)
                }
            }
            is ClipboardPayload.Empty -> PasteRoutingResult.Empty
        }
    }
}
