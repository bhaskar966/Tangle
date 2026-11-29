package com.bhaskar.tangle.presentation.inbox

import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.presentation.components.ComposerMode

sealed interface InboxIntent {
    object Load : InboxIntent
    data class AddNote(val text: String) : InboxIntent
    object AddSampleItems : InboxIntent
    data object SeedDemoItems : InboxIntent
    object ReclusterAll : InboxIntent
    data class CaptionItem(val id: ItemId, val caption: String) : InboxIntent
    data class MoveItem(val id: ItemId, val targetSpaceId: SpaceId?) : InboxIntent
    data class SplitToNewSpace(val id: ItemId, val newSpaceName: String) : InboxIntent
    data class DeleteItem(val id: ItemId) : InboxIntent
    data class SelectFilter(val filterMode: Int, val spaceId: SpaceId? = null) : InboxIntent

    data class UpdateComposerText(val text: String) : InboxIntent
    data class SelectComposerMode(val mode: ComposerMode) : InboxIntent
    data class AppendStagedDraft(val text: String) : InboxIntent
    data object ClearComposer : InboxIntent

    data class SetOverflowMenuVisible(val visible: Boolean) : InboxIntent
    data class OpenPreview(val id: ItemId) : InboxIntent
    data object DismissPreview : InboxIntent
    data class OpenCaptionDialog(val id: ItemId) : InboxIntent
    data class UpdateEditTitleDraft(val title: String) : InboxIntent
    data class UpdateEditDescriptionDraft(val description: String) : InboxIntent
    data class SaveItemEdit(val id: ItemId, val title: String, val description: String) : InboxIntent
    data object DismissCaptionDialog : InboxIntent
    data class OpenMoveDialog(val id: ItemId) : InboxIntent
    data class UpdateMoveNewSpaceName(val name: String) : InboxIntent
    data object DismissMoveDialog : InboxIntent
    data class RequestDeleteConfirm(val id: ItemId) : InboxIntent
    data object DismissDeleteConfirm : InboxIntent
}
