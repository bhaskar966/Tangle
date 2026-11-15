package com.bhaskar.tangle.presentation.search

import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.Space
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.search.PriorityItem
import com.bhaskar.tangle.domain.search.SearchMatchResult

data class SearchState(
    val items: List<Item> = emptyList(),
    val spaces: List<Space> = emptyList(),
    val spacesById: Map<SpaceId, Space> = emptyMap(),
    val query: String = "",
    val selectedTypeFilter: SearchTypeFilter = SearchTypeFilter.ALL,
    val quickDraftText: String = "",
    val filteredResults: List<SearchMatchResult> = emptyList(),
    val priorityItems: List<PriorityItem> = emptyList(),
    val isLoading: Boolean = true
)
