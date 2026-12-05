package com.bhaskar.tangle.presentation.search

import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.tools.SpaceAction

sealed interface SearchIntent {
    data object Load : SearchIntent
    data class UpdateQuery(val query: String) : SearchIntent
    data class SelectTypeFilter(val filter: SearchTypeFilter) : SearchIntent
    data class StageClipboardDraft(val text: String) : SearchIntent
    data class UpdateQuickDraft(val text: String) : SearchIntent
    data object DismissQuickDraft : SearchIntent
    data object SaveQuickDraftToInbox : SearchIntent
    data object SearchQuickDraftText : SearchIntent
    data object LoadSampleData : SearchIntent
    data class ExecuteShortcutAction(val action: SpaceAction) : SearchIntent
    data class OpenPreview(val itemId: ItemId) : SearchIntent
    data object DismissPreview : SearchIntent
}
