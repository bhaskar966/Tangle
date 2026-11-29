package com.bhaskar.tangle.presentation.spaces

import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.Space
import com.bhaskar.tangle.domain.tools.SpaceAction

data class SpaceDetailState(
    val space: Space? = null,
    val items: List<Item> = emptyList(),
    val allSpaces: List<Space> = emptyList(),
    val isLoading: Boolean = true,
    val suggestedActions: List<SpaceAction> = emptyList(),
    val isActionsLoading: Boolean = false,
    val selectedAction: SpaceAction? = null,
    val previewTargetId: ItemId? = null,
    val moveTargetId: ItemId? = null,
    val moveNewSpaceName: String = "",
    val deleteConfirmItemId: ItemId? = null,
    val editTargetId: ItemId? = null,
    val editTitleDraft: String = "",
    val editDescriptionDraft: String = ""
)
