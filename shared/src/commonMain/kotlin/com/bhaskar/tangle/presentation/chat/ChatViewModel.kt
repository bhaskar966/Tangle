package com.bhaskar.tangle.presentation.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bhaskar.tangle.domain.inference.VectorEmbeddingClient
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.usecase.ScopedChatUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ChatViewModel(
    private val spaceId: SpaceId,
    private val scopedChatUseCase: ScopedChatUseCase,
    private val vectorEmbeddingClient: VectorEmbeddingClient
) : ViewModel() {

    private val _state = MutableStateFlow(ChatState())
    val state: StateFlow<ChatState> = _state.asStateFlow()

    fun handleIntent(intent: ChatIntent) {
        when (intent) {
            is ChatIntent.SendMessage -> sendMessage(intent.text)
        }
    }

    private fun sendMessage(text: String) {
        if (text.isBlank()) return
        val priorHistory = _state.value.messages.takeLast(6).map { msg ->
            if (msg.isFromUser) "User: ${msg.text}" else "Assistant: ${msg.text}"
        }
        
        _state.update { it.copy(
            messages = it.messages + ChatMessage(text, isFromUser = true),
            isThinking = true
        ) }
        
        viewModelScope.launch {
            try {
                val embedding = vectorEmbeddingClient.getEmbedding(text)
                val response = scopedChatUseCase.execute(text, spaceId, embedding, priorHistory)
                
                _state.update { it.copy(
                    messages = it.messages + ChatMessage(response, isFromUser = false),
                    isThinking = false
                ) }
            } catch (e: Exception) {
                e.printStackTrace()
                _state.update { it.copy(
                    messages = it.messages + ChatMessage("Error: Could not retrieve answer.", isFromUser = false),
                    isThinking = false
                ) }
            }
        }
    }
}
