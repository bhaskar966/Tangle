package com.bhaskar.tangle.presentation.spaces

import com.bhaskar.tangle.domain.model.Space

data class SpacesState(
    val spaces: List<Space> = emptyList(),
    val isLoading: Boolean = true
)
