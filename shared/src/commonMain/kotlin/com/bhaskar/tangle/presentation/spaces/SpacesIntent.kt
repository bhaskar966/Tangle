package com.bhaskar.tangle.presentation.spaces

import com.bhaskar.tangle.domain.model.SpaceId

sealed interface SpacesIntent {
    object Load : SpacesIntent
    data class OpenSpace(val id: SpaceId) : SpacesIntent
    data class CreateSpace(val name: String) : SpacesIntent
    data class RenameSpace(val id: SpaceId, val newName: String) : SpacesIntent
    data class MergeSpace(val sourceId: SpaceId, val targetId: SpaceId) : SpacesIntent
    data class DeleteSpace(val id: SpaceId) : SpacesIntent
}
