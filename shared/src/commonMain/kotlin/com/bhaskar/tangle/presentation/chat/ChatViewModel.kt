package com.bhaskar.tangle.presentation.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bhaskar.tangle.domain.inference.EmbeddingTask
import com.bhaskar.tangle.domain.inference.VectorEmbeddingClient
import com.bhaskar.tangle.domain.model.GLOBAL_SPACE_ID
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.model.visibleProvenanceSignals
import com.bhaskar.tangle.domain.repository.ChatRepository
import com.bhaskar.tangle.domain.repository.ItemRepository
import com.bhaskar.tangle.domain.repository.SpaceRepository
import com.bhaskar.tangle.domain.repository.StoredChatMessage
import com.bhaskar.tangle.domain.usecase.ScopedChatUseCase
import com.bhaskar.tangle.domain.util.getCurrentInstant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.uuid.Uuid

class ChatViewModel(
    private val spaceId: SpaceId,
    private val scopedChatUseCase: ScopedChatUseCase,
    private val vectorEmbeddingClient: VectorEmbeddingClient,
    private val chatRepository: ChatRepository? = null,
    private val itemRepository: ItemRepository? = null,
    private val spaceRepository: SpaceRepository? = null
) : ViewModel() {

    private val _state = MutableStateFlow(ChatState())
    val state: StateFlow<ChatState> = _state.asStateFlow()
    private val attachedItemsByMessageId = mutableMapOf<String, List<Item>>()

    init {
        if (spaceId.value == GLOBAL_SPACE_ID) {
            _state.update { it.copy(isGlobalChat = true) }
        }
        observePersistedChatHistory()
        observeSpacesMap()
    }

    private fun observePersistedChatHistory() {
        val repo = chatRepository ?: return
        viewModelScope.launch {
            repo.observeMessagesForSpace(spaceId.value)
                .map { entities ->
                    entities.map { entity ->
                        ChatMessage(
                            id = entity.id,
                            text = entity.text,
                            isFromUser = entity.isUser,
                            attachedItems = attachedItemsByMessageId[entity.id].orEmpty()
                        )
                    }
                }
                .flowOn(Dispatchers.Default)
                .collect { mappedMessages ->
                    _state.update { current ->
                        current.copy(messages = mappedMessages)
                    }
                }
        }
    }

    private fun observeSpacesMap() {
        val repo = spaceRepository ?: return
        viewModelScope.launch {
            repo.observeAll()
                .map { spaces -> spaces.associateBy { it.id.value } }
                .flowOn(Dispatchers.Default)
                .collect { spacesMap ->
                    _state.update { current ->
                        current.copy(spacesById = spacesMap)
                    }
                }
        }
    }

    fun handleIntent(intent: ChatIntent) {
        when (intent) {
            is ChatIntent.SendMessage -> sendMessage(intent.text)
            is ChatIntent.SendInitialPrompt -> sendInitialPromptIfPresent(intent.text)
            is ChatIntent.ClearChat -> clearChat()
            is ChatIntent.UpdateInputText -> _state.update { it.copy(inputText = intent.text) }
            is ChatIntent.OpenPreview -> _state.update { it.copy(previewItemId = intent.itemId) }
            ChatIntent.DismissPreview -> _state.update { it.copy(previewItemId = null) }
        }
    }

    fun clearChat() {
        viewModelScope.launch(Dispatchers.IO) {
            chatRepository?.deleteMessagesForSpace(spaceId.value)
            attachedItemsByMessageId.clear()
            _state.update {
                it.copy(
                    messages = emptyList(),
                    referencedItems = emptyList(),
                    isThinking = false,
                    initialPrompt = null
                )
            }
        }
    }

    fun sendInitialPromptIfPresent(prompt: String?) {
        if (!prompt.isNullOrBlank() && _state.value.initialPrompt != prompt) {
            _state.update { it.copy(initialPrompt = prompt) }
            sendMessage(prompt)
        }
    }

    private fun sendMessage(text: String) {
        val trimmed = text.trim()
        if (trimmed.isBlank()) return
        val priorHistory = _state.value.messages.takeLast(6).map { msg ->
            if (msg.isFromUser) "User: ${msg.text}" else "Assistant: ${msg.text}"
        }

        val userMsgId = Uuid.random().toString()
        _state.update {
            it.copy(
                inputText = "",
                messages = it.messages + ChatMessage(id = userMsgId, text = trimmed, isFromUser = true),
                isThinking = true
            )
        }

        viewModelScope.launch(Dispatchers.IO) {
            val userTimestamp = getCurrentInstant().toEpochMilliseconds()
            chatRepository?.insertMessage(
                StoredChatMessage(
                    id = userMsgId,
                    spaceId = spaceId.value,
                    text = trimmed,
                    isUser = true,
                    createdAt = userTimestamp
                )
            )
            try {
                val embedding = vectorEmbeddingClient.getEmbedding(trimmed, EmbeddingTask.SEARCH_QUERY)
                val response = scopedChatUseCase.execute(trimmed, spaceId, embedding, priorHistory)
                val matchedItems = matchCitedItems(response, trimmed)
                val assistantMsgId = Uuid.random().toString()
                attachedItemsByMessageId[assistantMsgId] = matchedItems

                chatRepository?.insertMessage(
                    StoredChatMessage(
                        id = assistantMsgId,
                        spaceId = spaceId.value,
                        text = response,
                        isUser = false,
                        createdAt = getCurrentInstant().toEpochMilliseconds().coerceAtLeast(userTimestamp + 1L)
                    )
                )
                if (chatRepository == null) {
                    _state.update {
                        it.copy(
                            messages = it.messages + ChatMessage(
                                id = assistantMsgId,
                                text = response,
                                isFromUser = false,
                                attachedItems = matchedItems
                            ),
                            isThinking = false,
                            referencedItems = matchedItems
                        )
                    }
                } else {
                    _state.update {
                        it.copy(
                            isThinking = false,
                            referencedItems = matchedItems
                        )
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                val errText = "Error: Could not retrieve answer."
                val errorMsgId = Uuid.random().toString()
                chatRepository?.insertMessage(
                    StoredChatMessage(
                        id = errorMsgId,
                        spaceId = spaceId.value,
                        text = errText,
                        isUser = false,
                        createdAt = getCurrentInstant().toEpochMilliseconds().coerceAtLeast(userTimestamp + 1L)
                    )
                )
                if (chatRepository == null) {
                    _state.update {
                        it.copy(
                            messages = it.messages + ChatMessage(id = errorMsgId, text = errText, isFromUser = false),
                            isThinking = false
                        )
                    }
                } else {
                    _state.update { it.copy(isThinking = false) }
                }
            }
        }
    }

    private suspend fun matchCitedItems(response: String, query: String): List<Item> {
        val allItems = withContext(Dispatchers.IO) {
            itemRepository?.getAll() ?: emptyList()
        }
        if (allItems.isEmpty() || response.isBlank()) return emptyList()

        return withContext(Dispatchers.Default) {
            val stopWords = setOf(
                "the", "and", "for", "with", "from", "that", "this", "your", "have", "are",
                "was", "were", "you", "not", "all", "can", "has", "had", "will", "would",
                "could", "should", "been", "there", "their", "they", "what", "which", "when",
                "where", "who", "why", "how", "item", "items", "notes", "space", "device",
                "based", "according", "here", "some", "more", "about", "into"
            )
            val combinedText = "$query $response"
            val responseTokens = Regex("[A-Za-z0-9_-]{3,}")
                .findAll(combinedText.lowercase())
                .map { it.value }
                .filter { it !in stopWords }
                .toSet()

            val numbersAndCodes = Regex("[A-Za-z]*\\d+[A-Za-z0-9]*")
                .findAll(response)
                .map { it.value.lowercase() }
                .filter { it.length >= 2 }
                .toSet()

            val candidateItems = if (_state.value.isGlobalChat) {
                allItems
            } else {
                allItems.filter { it.spaceId == spaceId }
            }

            candidateItems
                .map { item ->
                    var score = 0
                    val text = item.extractedText?.lowercase() ?: ""
                    val filename = item.rawStoragePath.substringAfterLast('/').substringAfterLast('\\').lowercase()

                    for (code in numbersAndCodes) {
                        if (text.contains(code) || filename.contains(code)) {
                            score += 5
                        }
                    }

                    val cleanFilename = filename.substringBeforeLast('.')
                    if (cleanFilename.isNotBlank() && response.contains(cleanFilename, ignoreCase = true)) {
                        score += 8
                    }

                    for (token in responseTokens) {
                        if (text.contains(token)) {
                            score += 1
                        }
                    }

                    item.clusterExplanation?.visibleProvenanceSignals()?.forEach { signal ->
                        if (response.contains(signal.label, ignoreCase = true) ||
                            response.contains(signal.detail, ignoreCase = true)
                        ) {
                            score += 3
                        }
                    }

                    item to score
                }
                .filter { it.second >= 3 }
                .sortedByDescending { it.second }
                .map { it.first }
                .take(5)
        }
    }
}
