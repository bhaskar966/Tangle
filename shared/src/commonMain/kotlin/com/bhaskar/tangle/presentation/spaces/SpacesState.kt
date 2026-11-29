package com.bhaskar.tangle.presentation.spaces

import com.bhaskar.tangle.domain.model.Space
import com.bhaskar.tangle.domain.model.SpaceId

data class SpacesState(
    val spaces: List<Space> = emptyList(),
    val isLoading: Boolean = true,
    val showCreateDialog: Boolean = false,
    val createSpaceDraft: String = "",
    val renameTargetId: SpaceId? = null,
    val renameDraft: String = "",
    val mergeSourceId: SpaceId? = null
)
