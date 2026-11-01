package com.bhaskar.tangle.presentation.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bhaskar.tangle.data.persistence.ChatDao
import com.bhaskar.tangle.data.persistence.ChatMessageEntity
import com.bhaskar.tangle.domain.inference.VectorEmbeddingClient
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.usecase.ScopedChatUseCase
import com.bhaskar.tangle.domain.util.getCurrentInstant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.uuid.Uuid

class ChatViewModel(
    private val spaceId: SpaceId,
    private val scopedChatUseCase: ScopedChatUseCase,
    private val vectorEmbeddingClient: VectorEmbeddingClient,
    private val chatDao: ChatDao? = null
) : ViewModel() {

    private val _state = MutableStateFlow(ChatState())
    val state: StateFlow<ChatState> = _state.asStateFlow()

    init {
        if (chatDao != null) {
            viewModelScope.launch {
                chatDao.getMessagesForSpace(spaceId.value).collect { entities ->
                    _state.update { current ->
                        current.copy(
                            messages = entities.map { ChatMessage(text = it.text, isFromUser = it.isUser) }
                        )
                    }
                }
            }
        }
    }

    fun handleIntent(intent: ChatIntent) {
        when (intent) {
            is ChatIntent.SendMessage -> sendMessage(intent.text)
        }
    }

    private fun sendMessage(text: String) {
        val trimmed = text.trim()
        if (trimmed.isBlank()) return
        val priorHistory = _state.value.messages.takeLast(6).map { msg ->
            if (msg.isFromUser) "User: ${msg.text}" else "Assistant: ${msg.text}"
        }

        _state.update {
            it.copy(
                messages = it.messages + ChatMessage(trimmed, isFromUser = true),
                isThinking = true
            )
        }

        viewModelScope.launch {
            val userTimestamp = getCurrentInstant().toEpochMilliseconds()
            chatDao?.insertMessage(
                ChatMessageEntity(
                    id = Uuid.random().toString(),
                    spaceId = spaceId.value,
                    text = trimmed,
                    isUser = true,
                    createdAt = userTimestamp
                )
            )
            try {
                val embedding = vectorEmbeddingClient.getEmbedding(trimmed)
                val response = scopedChatUseCase.execute(trimmed, spaceId, embedding, priorHistory)

                chatDao?.insertMessage(
                    ChatMessageEntity(
                        id = Uuid.random().toString(),
                        spaceId = spaceId.value,
                        text = response,
                        isUser = false,
                        createdAt = getCurrentInstant().toEpochMilliseconds().coerceAtLeast(userTimestamp + 1L)
                    )
                )
                if (chatDao == null) {
                    _state.update {
                        it.copy(
                            messages = it.messages + ChatMessage(response, isFromUser = false),
                            isThinking = false
                        )
                    }
                } else {
                    _state.update { it.copy(isThinking = false) }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                val errText = "Error: Could not retrieve answer."
                chatDao?.insertMessage(
                    ChatMessageEntity(
                        id = Uuid.random().toString(),
                        spaceId = spaceId.value,
                        text = errText,
                        isUser = false,
                        createdAt = getCurrentInstant().toEpochMilliseconds().coerceAtLeast(userTimestamp + 1L)
                    )
                )
                if (chatDao == null) {
                    _state.update {
                        it.copy(
                            messages = it.messages + ChatMessage(errText, isFromUser = false),
                            isThinking = false
                        )
                    }
                } else {
                    _state.update { it.copy(isThinking = false) }
                }
            }
        }
    }
}
