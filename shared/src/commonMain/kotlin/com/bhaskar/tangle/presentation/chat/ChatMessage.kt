package com.bhaskar.tangle.presentation.chat

import com.bhaskar.tangle.domain.model.Item

data class ChatMessage(
    val text: String,
    val isFromUser: Boolean,
    val id: String = "",
    val attachedItems: List<Item> = emptyList()
)
