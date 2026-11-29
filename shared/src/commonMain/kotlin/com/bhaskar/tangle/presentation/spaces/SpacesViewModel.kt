package com.bhaskar.tangle.presentation.spaces

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bhaskar.tangle.domain.model.Space
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.repository.ItemRepository
import com.bhaskar.tangle.domain.repository.SpaceRepository
import com.bhaskar.tangle.domain.usecase.OverrideClusterUseCase
import com.bhaskar.tangle.domain.usecase.ProcessItemUseCase
import com.bhaskar.tangle.domain.util.getCurrentInstant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.uuid.Uuid

class SpacesViewModel(
    private val spaceRepo: SpaceRepository,
    private val itemRepo: ItemRepository,
    private val overrideClusterUseCase: OverrideClusterUseCase,
    private val processItemUseCase: ProcessItemUseCase? = null
) : ViewModel() {

    private val _state = MutableStateFlow(SpacesState())
    val state: StateFlow<SpacesState> = _state.asStateFlow()

    init {
        handleIntent(SpacesIntent.Load)
    }

    fun handleIntent(intent: SpacesIntent) {
        when (intent) {
            is SpacesIntent.Load -> loadSpaces()
            is SpacesIntent.OpenSpace -> {}
            is SpacesIntent.CreateSpace -> createSpace(intent.name)
            is SpacesIntent.RenameSpace -> renameSpace(intent.id, intent.newName)
            is SpacesIntent.MergeSpace -> mergeSpaces(intent.sourceId, intent.targetId)
            is SpacesIntent.DeleteSpace -> deleteSpace(intent.id)

            SpacesIntent.OpenCreateDialog -> _state.update {
                it.copy(showCreateDialog = true, createSpaceDraft = "")
            }
            is SpacesIntent.UpdateCreateDraft -> _state.update {
                it.copy(createSpaceDraft = intent.draft)
            }
            SpacesIntent.DismissCreateDialog -> _state.update {
                it.copy(showCreateDialog = false, createSpaceDraft = "")
            }
            is SpacesIntent.OpenRenameDialog -> _state.update { current ->
                val target = current.spaces.firstOrNull { it.id == intent.id }
                current.copy(renameTargetId = intent.id, renameDraft = target?.name.orEmpty())
            }
            is SpacesIntent.UpdateRenameDraft -> _state.update {
                it.copy(renameDraft = intent.draft)
            }
            SpacesIntent.DismissRenameDialog -> _state.update {
                it.copy(renameTargetId = null, renameDraft = "")
            }
            is SpacesIntent.OpenMergeDialog -> _state.update {
                it.copy(mergeSourceId = intent.id)
            }
            SpacesIntent.DismissMergeDialog -> _state.update {
                it.copy(mergeSourceId = null)
            }
        }
    }

    private fun loadSpaces() {
        viewModelScope.launch {
            combine(spaceRepo.observeAll(), itemRepo.observeAll()) { spaces, items ->
                val counts = items.groupingBy { it.spaceId }.eachCount()
                spaces.map { sp -> sp.copy(itemCount = counts[sp.id] ?: 0) }
            }
                .flowOn(Dispatchers.Default)
                .collect { spaces ->
                    _state.update { it.copy(spaces = spaces, isLoading = false) }
                }
        }
    }

    private fun createSpace(name: String) {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            spaceRepo.save(
                Space(
                    id = SpaceId(Uuid.random().toString()),
                    name = trimmed,
                    createdAt = getCurrentInstant(),
                    itemCount = 0,
                    isUserCreated = true
                )
            )
        }
    }

    private fun renameSpace(id: SpaceId, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val existing = spaceRepo.getById(id) ?: return@launch
            spaceRepo.update(existing.copy(name = trimmed))
        }
    }

    private fun mergeSpaces(sourceId: SpaceId, targetId: SpaceId) {
        if (sourceId == targetId) return
        viewModelScope.launch(Dispatchers.IO) {
            val sourceItems = itemRepo.getBySpaceId(sourceId)
            for (item in sourceItems) {
                overrideClusterUseCase.execute(item.id, targetId)
            }
            spaceRepo.delete(sourceId)
        }
    }

    private fun deleteSpace(id: SpaceId) {
        viewModelScope.launch(Dispatchers.IO) {
            val items = itemRepo.getBySpaceId(id)
            spaceRepo.delete(id)
            for (item in items) {
                processItemUseCase?.resetClusterState(item.id)
                itemRepo.update(item.copy(spaceId = null, clusterExplanation = null))
            }
        }
    }
}
