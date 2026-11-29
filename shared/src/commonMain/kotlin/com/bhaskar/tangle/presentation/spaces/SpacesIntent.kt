package com.bhaskar.tangle.presentation.spaces

import com.bhaskar.tangle.domain.model.SpaceId

sealed interface SpacesIntent {
    object Load : SpacesIntent
    data class OpenSpace(val id: SpaceId) : SpacesIntent
    data class CreateSpace(val name: String) : SpacesIntent
    data class RenameSpace(val id: SpaceId, val newName: String) : SpacesIntent
    data class MergeSpace(val sourceId: SpaceId, val targetId: SpaceId) : SpacesIntent
    data class DeleteSpace(val id: SpaceId) : SpacesIntent

    data object OpenCreateDialog : SpacesIntent
    data class UpdateCreateDraft(val draft: String) : SpacesIntent
    data object DismissCreateDialog : SpacesIntent
    data class OpenRenameDialog(val id: SpaceId) : SpacesIntent
    data class UpdateRenameDraft(val draft: String) : SpacesIntent
    data object DismissRenameDialog : SpacesIntent
    data class OpenMergeDialog(val id: SpaceId) : SpacesIntent
    data object DismissMergeDialog : SpacesIntent
}
