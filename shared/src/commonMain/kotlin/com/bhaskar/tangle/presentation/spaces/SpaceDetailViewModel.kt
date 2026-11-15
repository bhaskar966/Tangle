package com.bhaskar.tangle.presentation.spaces

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.Space
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.repository.ItemRepository
import com.bhaskar.tangle.domain.repository.SpaceRepository
import com.bhaskar.tangle.domain.tools.AgentTool
import com.bhaskar.tangle.domain.tools.SpaceAction
import com.bhaskar.tangle.domain.tools.SuggestSpaceActionsInput
import com.bhaskar.tangle.domain.tools.SuggestSpaceActionsOutput
import com.bhaskar.tangle.domain.usecase.OverrideClusterUseCase
import com.bhaskar.tangle.domain.util.getCurrentInstant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.uuid.Uuid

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
        observeSpaceStreams()
    }

    private fun observeSpaceStreams() {
        viewModelScope.launch {
            launch {
                spaceRepo.observeAll()
                    .map { spaces -> spaces.find { it.id == spaceId } to spaces }
                    .flowOn(Dispatchers.Default)
                    .collect { (space, spaces) ->
                        _state.update { it.copy(space = space, allSpaces = spaces) }
                        maybeRefreshActions()
                    }
            }
            launch {
                itemRepo.observeAll()
                    .map { allItems -> allItems.filter { it.spaceId == spaceId } }
                    .flowOn(Dispatchers.Default)
                    .collect { spaceItems ->
                        _state.update { it.copy(items = spaceItems, isLoading = false) }
                        maybeRefreshActions()
                    }
            }
        }
    }

    fun handleIntent(intent: SpaceDetailIntent) {
        when (intent) {
            is SpaceDetailIntent.UnclusterItem -> unclusterItem(intent.itemId)
            is SpaceDetailIntent.MoveItem -> moveItem(intent.itemId, intent.targetSpaceId)
            is SpaceDetailIntent.CreateSpaceAndMove -> splitToNewSpace(intent.itemId, intent.spaceName)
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

        if (!force) {
            actionsCacheState.value[signature]?.let { cachedActions ->
                _state.update { it.copy(suggestedActions = cachedActions, isActionsLoading = false) }
                return
            }
        }

        actionsJob?.cancel()
        actionsJob = viewModelScope.launch(Dispatchers.IO) {
            _state.update { it.copy(isActionsLoading = true) }
            val output = runCatching {
                tool.execute(
                    SuggestSpaceActionsInput(
                        spaceName = current.space?.name ?: "Space",
                        itemSnippets = snippets
                    )
                )
            }.getOrNull()
            val actions = output?.actions.orEmpty()
            if (actions.isNotEmpty()) {
                putCachedActions(signature, actions)
            }
            _state.update {
                it.copy(
                    suggestedActions = actions,
                    isActionsLoading = false
                )
            }
        }
    }

    fun unclusterItem(itemId: ItemId) {
        viewModelScope.launch(Dispatchers.IO) {
            overrideClusterUseCase.execute(itemId, null)
        }
    }

    fun moveItem(itemId: ItemId, targetSpaceId: SpaceId?) {
        viewModelScope.launch(Dispatchers.IO) {
            overrideClusterUseCase.execute(itemId, targetSpaceId)
        }
    }

    fun splitToNewSpace(itemId: ItemId, newSpaceName: String) {
        val name = newSpaceName.trim()
        if (name.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val newSpace = Space(
                id = SpaceId(Uuid.random().toString()),
                name = name,
                createdAt = getCurrentInstant(),
                itemCount = 0,
                isUserCreated = true
            )
            spaceRepo.save(newSpace)
            overrideClusterUseCase.execute(itemId, newSpace.id)
        }
    }

    fun deleteItem(itemId: ItemId) {
        viewModelScope.launch(Dispatchers.IO) {
            itemRepo.delete(itemId)
            val sp = spaceRepo.getById(spaceId)
            if (sp != null) {
                val count = itemRepo.getBySpaceId(spaceId).size
                spaceRepo.update(sp.copy(itemCount = count))
            }
        }
    }

    companion object {
        private const val MAX_ACTION_CACHE_ENTRIES = 50
        private val actionsCacheMutex = Mutex()
        private val actionsCacheLru = LinkedHashMap<String, List<SpaceAction>>()
        private val actionsCacheState = MutableStateFlow<Map<String, List<SpaceAction>>>(emptyMap())

        private suspend fun putCachedActions(signature: String, actions: List<SpaceAction>) {
            actionsCacheMutex.withLock {
                actionsCacheLru.remove(signature)
                actionsCacheLru[signature] = actions
                if (actionsCacheLru.size > MAX_ACTION_CACHE_ENTRIES) {
                    val eldest = actionsCacheLru.keys.firstOrNull()
                    if (eldest != null) {
                        actionsCacheLru.remove(eldest)
                    }
                }
                actionsCacheState.value = actionsCacheLru.toMap()
            }
        }
    }
}
