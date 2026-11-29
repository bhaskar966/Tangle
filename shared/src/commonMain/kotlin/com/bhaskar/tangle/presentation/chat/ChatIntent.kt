package com.bhaskar.tangle.presentation.chat

import com.bhaskar.tangle.domain.model.ItemId

sealed interface ChatIntent {
    data class SendMessage(val text: String) : ChatIntent
    data class SendInitialPrompt(val text: String?) : ChatIntent
    data object ClearChat : ChatIntent
    data class UpdateInputText(val text: String) : ChatIntent
    data class OpenPreview(val itemId: ItemId) : ChatIntent
    data object DismissPreview : ChatIntent
}
