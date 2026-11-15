package com.bhaskar.tangle.presentation.inbox

import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.SpaceId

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
}
