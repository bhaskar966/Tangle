package com.bhaskar.tangle.presentation.chat

sealed interface ChatIntent {
    data class SendMessage(val text: String) : ChatIntent
}
