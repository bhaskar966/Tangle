package com.bhaskar.tangle.presentation.spaces

import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.Space

data class SpaceDetailState(
    val space: Space? = null,
    val items: List<Item> = emptyList(),
    val isLoading: Boolean = true
)
