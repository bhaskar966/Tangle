package com.bhaskar.tangle.presentation.inbox

import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.Space

data class InboxState(
    val items: List<Item> = emptyList(),
    val spaces: List<Space> = emptyList(),
    val isLoading: Boolean = true
)
