package com.bhaskar.tangle.presentation.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bhaskar.tangle.data.parsing.writeTextToNewFile
import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.Space
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.platform.ItemProcessingScheduler
import com.bhaskar.tangle.domain.repository.ItemRepository
import com.bhaskar.tangle.domain.repository.SpaceRepository
import com.bhaskar.tangle.domain.search.FullDatabaseSearchMatcher
import com.bhaskar.tangle.domain.search.PriorityItem
import com.bhaskar.tangle.domain.search.PrioritySpotlightRanker
import com.bhaskar.tangle.domain.search.SearchMatchResult
import com.bhaskar.tangle.domain.search.SpaceSearchMatchResult
import com.bhaskar.tangle.domain.tools.SpaceAction
import com.bhaskar.tangle.domain.tools.SpaceActionType
import com.bhaskar.tangle.domain.usecase.CaptureItemUseCase
import com.bhaskar.tangle.presentation.inbox.InboxViewModel
import com.bhaskar.tangle.presentation.util.ShortcutActionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SearchViewModel(
    private val itemRepo: ItemRepository,
    private val spaceRepo: SpaceRepository,
    private val captureItemUseCase: CaptureItemUseCase,
    private val itemProcessingScheduler: ItemProcessingScheduler
) : ViewModel() {

    private val _state = MutableStateFlow(SearchState())
    val state: StateFlow<SearchState> = _state.asStateFlow()

    private val _effects = MutableSharedFlow<SearchEffect>(extraBufferCapacity = 8)
    val effects: SharedFlow<SearchEffect> = _effects.asSharedFlow()

    private var searchComputeJob: Job? = null

    init {
        handleIntent(SearchIntent.Load)
    }

    fun handleIntent(intent: SearchIntent) {
        when (intent) {
            SearchIntent.Load -> observeRepositoryData()
            is SearchIntent.UpdateQuery -> updateQuery(intent.query)
            is SearchIntent.SelectTypeFilter -> selectTypeFilter(intent.filter)
            is SearchIntent.StageClipboardDraft -> {
                if (intent.text.isNotBlank()) {
                    _state.update { it.copy(quickDraftText = intent.text) }
                }
            }
            is SearchIntent.UpdateQuickDraft -> {
                _state.update { it.copy(quickDraftText = intent.text) }
            }
            SearchIntent.DismissQuickDraft -> {
                _state.update { it.copy(quickDraftText = "") }
            }
            SearchIntent.SaveQuickDraftToInbox -> saveQuickDraftToInbox()
            SearchIntent.SearchQuickDraftText -> {
                val draft = _state.value.quickDraftText.trim()
                _state.update { it.copy(quickDraftText = "") }
                updateQuery(draft)
            }
            SearchIntent.LoadSampleData -> loadSampleData()
            is SearchIntent.ExecuteShortcutAction -> executeShortcutAction(intent.action)
            is SearchIntent.OpenPreview -> _state.update { it.copy(previewTargetId = intent.itemId) }
            SearchIntent.DismissPreview -> _state.update { it.copy(previewTargetId = null) }
        }
    }

    private fun observeRepositoryData() {
        viewModelScope.launch {
            combine(itemRepo.observeAll(), spaceRepo.observeAll()) { items, spaces ->
                val counts = items.groupingBy { it.spaceId }.eachCount()
                val syncedSpaces = spaces.map { it.copy(itemCount = counts[it.id] ?: 0) }
                val spacesMap = syncedSpaces.associateBy { it.id }
                val priority = PrioritySpotlightRanker.rank(items, spacesMap)
                val current = _state.value
                val filtered = computeFilteredResults(items, spacesMap, current.query, current.selectedTypeFilter)
                val filteredSpaces = computeFilteredSpaces(syncedSpaces, current.query, current.selectedTypeFilter)
                SearchSnapshot(items, syncedSpaces, spacesMap, priority, filtered, filteredSpaces)
            }
                .flowOn(Dispatchers.Default)
                .collect { snapshot ->
                    _state.update { current ->
                        current.copy(
                            items = snapshot.items,
                            spaces = snapshot.spaces,
                            spacesById = snapshot.spacesById,
                            priorityItems = snapshot.priorityItems,
                            filteredResults = snapshot.filteredResults,
                            filteredSpaces = snapshot.filteredSpaces,
                            isLoading = false
                        )
                    }
                }
        }
    }

    private fun updateQuery(newQuery: String) {
        _state.update { it.copy(query = newQuery) }
        recomputeSearchOnDefaultDispatcher()
    }

    private fun selectTypeFilter(filter: SearchTypeFilter) {
        _state.update { it.copy(selectedTypeFilter = filter) }
        recomputeSearchOnDefaultDispatcher()
    }

    private fun recomputeSearchOnDefaultDispatcher() {
        searchComputeJob?.cancel()
        searchComputeJob = viewModelScope.launch(Dispatchers.Default) {
            val current = _state.value
            val results = computeFilteredResults(
                items = current.items,
                spacesById = current.spacesById,
                query = current.query,
                selectedTypeFilter = current.selectedTypeFilter
            )
            val spaceResults = computeFilteredSpaces(
                spaces = current.spaces,
                query = current.query,
                selectedTypeFilter = current.selectedTypeFilter
            )
            _state.update { it.copy(filteredResults = results, filteredSpaces = spaceResults) }
        }
    }

    private fun saveQuickDraftToInbox() {
        val text = _state.value.quickDraftText.trim()
        if (text.isBlank()) return
        _state.update { it.copy(quickDraftText = "") }
        viewModelScope.launch(Dispatchers.IO) {
            val path = writeTextToNewFile(text)
            val item = captureItemUseCase.execute(ContentType.TEXT, path)
            itemProcessingScheduler.scheduleItemProcessing(item.id)
            _effects.emit(SearchEffect.ShowToast("Saved note to Inbox"))
        }
    }

    private fun loadSampleData() {
        viewModelScope.launch(Dispatchers.IO) {
            for (demoItem in InboxViewModel.DEMO_DATASET_ITEMS) {
                val path = writeTextToNewFile(demoItem)
                val item = captureItemUseCase.execute(ContentType.TEXT, path)
                itemProcessingScheduler.scheduleItemProcessing(item.id)
            }
            _effects.emit(SearchEffect.ShowToast("Loaded sample dataset (8 items)"))
        }
    }

    private fun executeShortcutAction(action: SpaceAction) {
        viewModelScope.launch(Dispatchers.Default) {
            when (action.actionType) {
                SpaceActionType.COPY_VALUE,
                SpaceActionType.SUM_EXPENSES,
                SpaceActionType.SUMMARY_NOTE -> {
                    _effects.emit(SearchEffect.CopyToClipboard(action.payload))
                }
                SpaceActionType.OPEN_LINK -> {
                    val targetUrl = ShortcutActionHandler.normalizeUrl(action.payload)
                    _effects.emit(SearchEffect.OpenUrl(targetUrl))
                }
                SpaceActionType.REMINDER -> {
                    _effects.emit(SearchEffect.CopyToClipboard(action.payload))
                    val calendarUrl = ShortcutActionHandler.buildGoogleCalendarTemplateUrl(action.payload)
                    _effects.emit(SearchEffect.OpenUrl(calendarUrl))
                }
            }
        }
    }

    private data class SearchSnapshot(
        val items: List<Item>,
        val spaces: List<Space>,
        val spacesById: Map<SpaceId, Space>,
        val priorityItems: List<PriorityItem>,
        val filteredResults: List<SearchMatchResult>,
        val filteredSpaces: List<SpaceSearchMatchResult>
    )

    companion object {
        private val CURRENCY_SYMBOL_REGEX = Regex("""[¥$€₹£]""")

        internal fun computeFilteredResults(
            items: List<Item>,
            spacesById: Map<SpaceId, Space>,
            query: String,
            selectedTypeFilter: SearchTypeFilter
        ): List<SearchMatchResult> {
            val q = query.trim()
            return items.mapNotNull { item ->
                val matchesType = when (selectedTypeFilter) {
                    SearchTypeFilter.IMAGES -> item.contentType == ContentType.IMAGE
                    SearchTypeFilter.PDFS -> item.contentType == ContentType.PDF || item.contentType == ContentType.DOCX
                    SearchTypeFilter.NOTES -> item.contentType == ContentType.TEXT && item.extractedText?.contains(CURRENCY_SYMBOL_REGEX) != true
                    SearchTypeFilter.RECEIPTS -> item.extractedText?.contains(CURRENCY_SYMBOL_REGEX) == true
                    SearchTypeFilter.ALL -> true
                }
                if (!matchesType) return@mapNotNull null

                if (q.isBlank()) {
                    val snippet = item.extractedText?.lines()?.firstOrNull { it.isNotBlank() }?.take(70)
                        ?: item.rawStoragePath.substringAfterLast('/').substringAfterLast('\\')
                    SearchMatchResult(
                        item = item,
                        score = 1,
                        matchedFieldLabel = item.contentType.name,
                        matchedSnippet = snippet
                    )
                } else {
                    val space = item.spaceId?.let { spacesById[it] }
                    FullDatabaseSearchMatcher.match(item, space, q)
                }
            }.sortedByDescending { it.score }
        }

        internal fun computeFilteredSpaces(
            spaces: List<Space>,
            query: String,
            selectedTypeFilter: SearchTypeFilter
        ): List<SpaceSearchMatchResult> {
            val q = query.trim()
            if (q.isBlank() || selectedTypeFilter != SearchTypeFilter.ALL) return emptyList()
            return spaces.mapNotNull { space ->
                FullDatabaseSearchMatcher.matchSpace(space, q)
            }.sortedWith(
                compareByDescending<SpaceSearchMatchResult> { it.score }
                    .thenByDescending { it.space.itemCount }
                    .thenBy { it.space.name.lowercase() }
            )
        }
    }
}
