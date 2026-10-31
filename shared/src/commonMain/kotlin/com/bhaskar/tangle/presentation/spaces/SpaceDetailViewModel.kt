package com.bhaskar.tangle.presentation.spaces

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.repository.ItemRepository
import com.bhaskar.tangle.domain.repository.SpaceRepository
import com.bhaskar.tangle.domain.tools.AgentTool
import com.bhaskar.tangle.domain.tools.SuggestSpaceActionsInput
import com.bhaskar.tangle.domain.tools.SuggestSpaceActionsOutput
import com.bhaskar.tangle.domain.usecase.OverrideClusterUseCase
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SpaceDetailViewModel(
    private val spaceId: SpaceId,
    private val spaceRepo: SpaceRepository,
    private val itemRepo: ItemRepository,
    private val overrideClusterUseCase: OverrideClusterUseCase,
    private val suggestSpaceActionsTool: AgentTool<SuggestSpaceActionsInput, SuggestSpaceActionsOutput>? = null
) : ViewModel() {

    private val _state = MutableStateFlow(SpaceDetailState())
    val state: StateFlow<SpaceDetailState> = _state.asStateFlow()

    private var actionsJob: Job? = null
    private var lastActionsSignature: String? = null

    init {
        viewModelScope.launch {
            launch {
                spaceRepo.observeAll().collect { spaces ->
                    val space = spaces.find { it.id == spaceId }
                    _state.update { it.copy(space = space) }
                    maybeRefreshActions()
                }
            }
            launch {
                itemRepo.observeAll().collect { allItems ->
                    val spaceItems = allItems.filter { it.spaceId == spaceId }
                    _state.update { it.copy(items = spaceItems, isLoading = false) }
                    maybeRefreshActions()
                }
            }
        }
    }

    fun handleIntent(intent: SpaceDetailIntent) {
        when (intent) {
            is SpaceDetailIntent.UnclusterItem -> unclusterItem(intent.itemId)
            is SpaceDetailIntent.DeleteItem -> deleteItem(intent.itemId)
            is SpaceDetailIntent.ExecuteAction -> {
                _state.update { it.copy(selectedAction = intent.action) }
            }
            is SpaceDetailIntent.RefreshActions -> refreshActions(force = true)
            is SpaceDetailIntent.DismissSelectedAction -> {
                _state.update { it.copy(selectedAction = null) }
            }
        }
    }

    private fun maybeRefreshActions() {
        val current = _state.value
        val snippets = current.items.mapNotNull { it.extractedText?.takeIf { text -> text.isNotBlank() } }
        val signature = "${current.space?.name.orEmpty()}|${snippets.joinToString("#") { it.take(64) }}"
        if (signature == lastActionsSignature) return
        refreshActions(force = false, signatureOverride = signature)
    }

    private fun refreshActions(force: Boolean, signatureOverride: String? = null) {
        val tool = suggestSpaceActionsTool ?: return
        val current = _state.value
        val snippets = current.items.mapNotNull { it.extractedText?.takeIf { text -> text.isNotBlank() } }
        if (snippets.isEmpty()) {
            lastActionsSignature = ""
            _state.update { it.copy(suggestedActions = emptyList(), isActionsLoading = false) }
            return
        }
        val signature = signatureOverride ?: "${current.space?.name.orEmpty()}|${snippets.joinToString("#") { it.take(64) }}"
        if (!force && signature == lastActionsSignature) return
        lastActionsSignature = signature

        actionsJob?.cancel()
        actionsJob = viewModelScope.launch {
            _state.update { it.copy(isActionsLoading = true) }
            val output = runCatching {
                tool.execute(
                    SuggestSpaceActionsInput(
                        spaceName = current.space?.name ?: "Space",
                        itemSnippets = snippets
                    )
                )
            }.getOrNull()
            _state.update {
                it.copy(
                    suggestedActions = output?.actions.orEmpty(),
                    isActionsLoading = false
                )
            }
        }
    }

    fun unclusterItem(itemId: ItemId) {
        viewModelScope.launch {
            overrideClusterUseCase.execute(itemId, null)
        }
    }

    fun deleteItem(itemId: ItemId) {
        viewModelScope.launch {
            itemRepo.delete(itemId)
            val sp = spaceRepo.getById(spaceId)
            if (sp != null) {
                val count = itemRepo.getBySpaceId(spaceId).size
                spaceRepo.update(sp.copy(itemCount = count))
            }
        }
    }
}
