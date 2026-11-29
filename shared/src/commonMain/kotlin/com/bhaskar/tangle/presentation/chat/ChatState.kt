package com.bhaskar.tangle.presentation.chat

import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.Space

data class ChatState(
    val messages: List<ChatMessage> = emptyList(),
    val isThinking: Boolean = false,
    val isGlobalChat: Boolean = false,
    val referencedItems: List<Item> = emptyList(),
    val spacesById: Map<String, Space> = emptyMap(),
    val initialPrompt: String? = null,
    val inputText: String = "",
    val previewItemId: ItemId? = null
)
