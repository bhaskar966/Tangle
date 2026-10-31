package com.bhaskar.tangle.presentation.spaces

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.repository.ItemRepository
import com.bhaskar.tangle.domain.repository.SpaceRepository
import com.bhaskar.tangle.domain.usecase.OverrideClusterUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SpaceDetailViewModel(
    private val spaceId: SpaceId,
    private val spaceRepo: SpaceRepository,
    private val itemRepo: ItemRepository,
    private val overrideClusterUseCase: OverrideClusterUseCase
) : ViewModel() {

    private val _state = MutableStateFlow(SpaceDetailState())
    val state: StateFlow<SpaceDetailState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            launch {
                spaceRepo.observeAll().collect { spaces ->
                    val space = spaces.find { it.id == spaceId }
                    _state.update { it.copy(space = space) }
                }
            }
            launch {
                itemRepo.observeAll().collect { allItems ->
                    val spaceItems = allItems.filter { it.spaceId == spaceId }
                    _state.update { it.copy(items = spaceItems, isLoading = false) }
                }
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
