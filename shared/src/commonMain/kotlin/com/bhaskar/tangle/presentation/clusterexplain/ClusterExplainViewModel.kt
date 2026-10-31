package com.bhaskar.tangle.presentation.clusterexplain

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.usecase.ExplainClusteringUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ClusterExplainViewModel(
    private val itemId: ItemId,
    private val explainClusteringUseCase: ExplainClusteringUseCase
) : ViewModel() {

    private val _state = MutableStateFlow(ClusterExplainState())
    val state: StateFlow<ClusterExplainState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val explanation = explainClusteringUseCase.execute(itemId)
            _state.update { it.copy(explanation = explanation, isLoading = false) }
        }
    }
}
