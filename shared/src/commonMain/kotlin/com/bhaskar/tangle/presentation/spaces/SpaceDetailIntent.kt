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

    data class OpenPreview(val itemId: ItemId) : SpaceDetailIntent
    data object DismissPreview : SpaceDetailIntent
    data class OpenMoveDialog(val itemId: ItemId) : SpaceDetailIntent
    data class UpdateMoveNewSpaceName(val name: String) : SpaceDetailIntent
    data object DismissMoveDialog : SpaceDetailIntent
    data class RequestDeleteConfirm(val itemId: ItemId) : SpaceDetailIntent
    data object DismissDeleteConfirm : SpaceDetailIntent
    data class OpenEditDialog(val itemId: ItemId) : SpaceDetailIntent
    data class UpdateEditTitleDraft(val title: String) : SpaceDetailIntent
    data class UpdateEditDescriptionDraft(val description: String) : SpaceDetailIntent
    data class SaveItemEdit(val itemId: ItemId, val title: String, val description: String) : SpaceDetailIntent
    data object DismissEditDialog : SpaceDetailIntent
}
