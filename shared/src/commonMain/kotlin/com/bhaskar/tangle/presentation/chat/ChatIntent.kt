package com.bhaskar.tangle.presentation.chat

sealed interface ChatIntent {
    data class SendMessage(val text: String) : ChatIntent
    data class SendInitialPrompt(val text: String?) : ChatIntent
    data object ClearChat : ChatIntent
}
