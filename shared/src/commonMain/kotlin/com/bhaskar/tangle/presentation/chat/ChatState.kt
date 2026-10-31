package com.bhaskar.tangle.presentation.chat

data class ChatState(
    val messages: List<ChatMessage> = emptyList(),
    val isThinking: Boolean = false
)
