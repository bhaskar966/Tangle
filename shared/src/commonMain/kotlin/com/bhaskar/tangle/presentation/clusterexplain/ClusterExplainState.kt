package com.bhaskar.tangle.presentation.clusterexplain

import com.bhaskar.tangle.domain.model.ClusterExplanation

data class ClusterExplainState(
    val explanation: ClusterExplanation? = null,
    val isLoading: Boolean = true
)
