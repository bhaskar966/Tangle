package com.bhaskar.tangle.presentation.spaces

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.Space
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.model.composeUpdatedExtractedText
import com.bhaskar.tangle.domain.model.contentFingerprint
import com.bhaskar.tangle.domain.model.extractEditableTitleAndDescription
import com.bhaskar.tangle.domain.model.hasScannedShortcutsForCurrentContent
import com.bhaskar.tangle.domain.model.persistedShortcuts
import com.bhaskar.tangle.domain.model.withPersistedShortcuts
import com.bhaskar.tangle.domain.repository.ItemRepository
import com.bhaskar.tangle.domain.repository.SpaceRepository
import com.bhaskar.tangle.domain.tools.AgentTool
import com.bhaskar.tangle.domain.tools.SpaceAction
import com.bhaskar.tangle.domain.tools.SpaceActionType
import com.bhaskar.tangle.domain.tools.SuggestSpaceActionsInput
import com.bhaskar.tangle.domain.tools.SuggestSpaceActionsOutput
import com.bhaskar.tangle.domain.usecase.OverrideClusterUseCase
import com.bhaskar.tangle.domain.usecase.ProcessItemUseCase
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
    private val suggestSpaceActionsTool: AgentTool<SuggestSpaceActionsInput, SuggestSpaceActionsOutput>? = null,
    private val processItemUseCase: ProcessItemUseCase? = null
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

            is SpaceDetailIntent.OpenPreview -> _state.update { it.copy(previewTargetId = intent.itemId) }
            SpaceDetailIntent.DismissPreview -> _state.update { it.copy(previewTargetId = null) }
            is SpaceDetailIntent.OpenMoveDialog -> _state.update {
                it.copy(moveTargetId = intent.itemId, moveNewSpaceName = "")
            }
            is SpaceDetailIntent.UpdateMoveNewSpaceName -> _state.update {
                it.copy(moveNewSpaceName = intent.name)
            }
            SpaceDetailIntent.DismissMoveDialog -> _state.update {
                it.copy(moveTargetId = null, moveNewSpaceName = "")
            }
            is SpaceDetailIntent.RequestDeleteConfirm -> _state.update {
                it.copy(deleteConfirmItemId = intent.itemId)
            }
            SpaceDetailIntent.DismissDeleteConfirm -> _state.update {
                it.copy(deleteConfirmItemId = null)
            }
            is SpaceDetailIntent.OpenEditDialog -> _state.update { current ->
                val target = current.items.firstOrNull { it.id == intent.itemId }
                val (title, description) = target?.extractEditableTitleAndDescription() ?: ("" to "")
                current.copy(
                    editTargetId = intent.itemId,
                    editTitleDraft = title,
                    editDescriptionDraft = description
                )
            }
            is SpaceDetailIntent.UpdateEditTitleDraft -> _state.update {
                it.copy(editTitleDraft = intent.title)
            }
            is SpaceDetailIntent.UpdateEditDescriptionDraft -> _state.update {
                it.copy(editDescriptionDraft = intent.description)
            }
            is SpaceDetailIntent.SaveItemEdit -> saveItemEdit(intent.itemId, intent.title, intent.description)
            SpaceDetailIntent.DismissEditDialog -> _state.update {
                it.copy(editTargetId = null, editTitleDraft = "", editDescriptionDraft = "")
            }
        }
    }

    private fun maybeRefreshActions() {
        val current = _state.value
        val items = current.items.filter { !it.extractedText.isNullOrBlank() }
        val signature = items.joinToString("#") { "${it.id.value}:${it.contentFingerprint()}:${it.hasScannedShortcutsForCurrentContent()}" }
        if (signature == lastActionsSignature) return
        refreshActions(force = false, signatureOverride = signature)
    }

    private fun refreshActions(force: Boolean, signatureOverride: String? = null) {
        val current = _state.value
        val itemsWithText = current.items.filter { !it.extractedText.isNullOrBlank() }
        if (itemsWithText.isEmpty()) {
            lastActionsSignature = ""
            _state.update { it.copy(suggestedActions = emptyList(), isActionsLoading = false) }
            return
        }

        val signature = signatureOverride
            ?: itemsWithText.joinToString("#") { "${it.id.value}:${it.contentFingerprint()}:${it.hasScannedShortcutsForCurrentContent()}" }
        if (!force && signature == lastActionsSignature) return
        lastActionsSignature = signature

        // Immediately show already-persisted shortcuts from items currently in this Space
        val existingShortcuts = mergeSpaceItemShortcuts(itemsWithText)
        val unscannedItems = if (force) {
            itemsWithText
        } else {
            itemsWithText.filterNot { it.hasScannedShortcutsForCurrentContent() }
        }

        val tool = suggestSpaceActionsTool
        if (unscannedItems.isEmpty() || tool == null) {
            _state.update {
                it.copy(
                    suggestedActions = existingShortcuts,
                    isActionsLoading = false
                )
            }
            return
        }

        // Update UI right away with any shortcuts we already have while scanning only the unscanned item(s)
        _state.update {
            it.copy(
                suggestedActions = existingShortcuts,
                isActionsLoading = true
            )
        }

        actionsJob?.cancel()
        actionsJob = viewModelScope.launch(Dispatchers.IO) {
            val spaceTitle = _state.value.space?.name ?: "Space"
            val updatedById = mutableMapOf<ItemId, Item>()
            for (item in unscannedItems) {
                val snippet = item.extractedText?.trim().orEmpty()
                if (snippet.isBlank()) continue
                val itemActions = runCatching {
                    tool.execute(
                        SuggestSpaceActionsInput(
                            spaceName = spaceTitle,
                            itemSnippets = listOf(snippet)
                        )
                    ).actions
                }.getOrDefault(emptyList())
                val persisted = item.withPersistedShortcuts(itemActions)
                updatedById[item.id] = persisted
                runCatching { itemRepo.update(persisted) }
            }

            val latestItems = _state.value.items
                .filter { !it.extractedText.isNullOrBlank() }
                .map { updatedById[it.id] ?: it }
            val merged = mergeSpaceItemShortcuts(latestItems)
            lastActionsSignature = latestItems.joinToString("#") {
                "${it.id.value}:${it.contentFingerprint()}:${it.hasScannedShortcutsForCurrentContent()}"
            }
            _state.update {
                it.copy(
                    suggestedActions = merged,
                    isActionsLoading = false
                )
            }
        }
    }

    internal fun mergeSpaceItemShortcuts(items: List<Item>): List<SpaceAction> {
        val allActions = items.flatMap { it.persistedShortcuts() }
        if (allActions.isEmpty()) return emptyList()

        // Prioritize specific actionable shortcuts (OPEN_LINK, COPY_VALUE, SUM_EXPENSES, REMINDER) over generic SUMMARY_NOTE
        val prioritized = allActions
            .distinctBy { "${it.actionType.name}:${it.payload.lowercase()}" }
            .sortedBy { action ->
                when (action.actionType) {
                    SpaceActionType.OPEN_LINK -> 0
                    SpaceActionType.COPY_VALUE -> 1
                    SpaceActionType.SUM_EXPENSES -> 2
                    SpaceActionType.REMINDER -> 3
                    SpaceActionType.SUMMARY_NOTE -> 4
                }
            }
        val nonSummary = prioritized.filter { it.actionType != SpaceActionType.SUMMARY_NOTE }
        return if (nonSummary.isNotEmpty()) {
            nonSummary.take(4)
        } else {
            prioritized.take(3)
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

    private fun saveItemEdit(itemId: ItemId, title: String, description: String) {
        val target = _state.value.items.firstOrNull { it.id == itemId }
        val composed = target?.composeUpdatedExtractedText(title, description)
            ?: listOf(title.trim(), description.trim()).filter { it.isNotBlank() }.joinToString("\n")
        if (composed.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            processItemUseCase?.captionAndCluster(itemId, composed)
        }
    }
}
