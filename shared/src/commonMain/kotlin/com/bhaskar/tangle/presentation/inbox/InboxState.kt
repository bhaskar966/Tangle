package com.bhaskar.tangle.presentation.inbox

import com.bhaskar.tangle.domain.model.ExtractionStatus
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.Space
import com.bhaskar.tangle.domain.model.SpaceId

data class InboxState(
    val items: List<Item> = emptyList(),
    val spaces: List<Space> = emptyList(),
    val isLoading: Boolean = true,
    val filterMode: Int = 0,
    val filterSpaceId: SpaceId? = null,
    val filteredItems: List<Item> = items,
    val failedCount: Int = items.count { it.extractionStatus == ExtractionStatus.FAILED },
    val unsortedCount: Int = items.count { it.spaceId == null },
    val spacesById: Map<SpaceId, Space> = spaces.associateBy { it.id }
)
