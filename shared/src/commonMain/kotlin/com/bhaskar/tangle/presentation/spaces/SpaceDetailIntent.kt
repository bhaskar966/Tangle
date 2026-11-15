package com.bhaskar.tangle.presentation.spaces

import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.tools.SpaceAction

sealed interface SpaceDetailIntent {
    data class UnclusterItem(val itemId: ItemId) : SpaceDetailIntent
    data class MoveItem(val itemId: ItemId, val targetSpaceId: SpaceId?) : SpaceDetailIntent
    data class CreateSpaceAndMove(val itemId: ItemId, val spaceName: String) : SpaceDetailIntent
    data class DeleteItem(val itemId: ItemId) : SpaceDetailIntent
    data class ExecuteAction(val action: SpaceAction) : SpaceDetailIntent
    data object RefreshActions : SpaceDetailIntent
    data object DismissSelectedAction : SpaceDetailIntent
}
