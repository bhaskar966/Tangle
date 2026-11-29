package com.bhaskar.tangle.presentation.inbox

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bhaskar.tangle.data.parsing.writeTextToNewFile
import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.model.DecisionMethod
import com.bhaskar.tangle.domain.model.ExtractionStatus
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.Space
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.model.composeUpdatedExtractedText
import com.bhaskar.tangle.domain.model.extractEditableTitleAndDescription
import com.bhaskar.tangle.domain.platform.ItemProcessingScheduler
import com.bhaskar.tangle.domain.repository.ItemRepository
import com.bhaskar.tangle.domain.repository.SpaceRepository
import com.bhaskar.tangle.domain.usecase.CaptureItemUseCase
import com.bhaskar.tangle.domain.usecase.OverrideClusterUseCase
import com.bhaskar.tangle.domain.usecase.ProcessItemUseCase
import com.bhaskar.tangle.domain.util.getCurrentInstant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.uuid.Uuid

class InboxViewModel(
    private val itemRepo: ItemRepository,
    private val spaceRepo: SpaceRepository,
    private val captureItemUseCase: CaptureItemUseCase,
    private val processItemUseCase: ProcessItemUseCase,
    private val overrideClusterUseCase: OverrideClusterUseCase,
    private val itemProcessingScheduler: ItemProcessingScheduler
) : ViewModel() {

    private val _state = MutableStateFlow(InboxState())
    val state: StateFlow<InboxState> = _state.asStateFlow()

    init {
        handleIntent(InboxIntent.Load)
    }

    fun handleIntent(intent: InboxIntent) {
        when (intent) {
            is InboxIntent.Load -> loadData()
            is InboxIntent.AddNote -> addNote(intent.text)
            is InboxIntent.AddSampleItems -> addSamples()
            is InboxIntent.SeedDemoItems -> seedDemoItems()
            is InboxIntent.ReclusterAll -> reclusterAll()
            is InboxIntent.CaptionItem -> captionItem(intent.id, intent.caption)
            is InboxIntent.MoveItem -> moveItem(intent.id, intent.targetSpaceId)
            is InboxIntent.SplitToNewSpace -> splitToNewSpace(intent.id, intent.newSpaceName)
            is InboxIntent.DeleteItem -> deleteItem(intent.id)
            is InboxIntent.SelectFilter -> selectFilter(intent.filterMode, intent.spaceId)

            is InboxIntent.UpdateComposerText -> _state.update { it.copy(composerText = intent.text) }
            is InboxIntent.SelectComposerMode -> _state.update { it.copy(composerMode = intent.mode) }
            is InboxIntent.AppendStagedDraft -> _state.update { current ->
                val merged = if (current.composerText.isBlank()) intent.text else "${current.composerText}\n${intent.text}"
                current.copy(composerText = merged)
            }
            InboxIntent.ClearComposer -> _state.update { it.copy(composerText = "") }

            is InboxIntent.SetOverflowMenuVisible -> _state.update { it.copy(showOverflowMenu = intent.visible) }
            is InboxIntent.OpenPreview -> _state.update { it.copy(previewTargetId = intent.id) }
            InboxIntent.DismissPreview -> _state.update { it.copy(previewTargetId = null) }
            is InboxIntent.OpenCaptionDialog -> _state.update { current ->
                val target = current.items.firstOrNull { it.id == intent.id }
                val (title, description) = target?.extractEditableTitleAndDescription() ?: ("" to "")
                current.copy(
                    captionTargetId = intent.id,
                    editTitleDraft = title,
                    editDescriptionDraft = description
                )
            }
            is InboxIntent.UpdateEditTitleDraft -> _state.update { it.copy(editTitleDraft = intent.title) }
            is InboxIntent.UpdateEditDescriptionDraft -> _state.update { it.copy(editDescriptionDraft = intent.description) }
            is InboxIntent.SaveItemEdit -> saveItemEdit(intent.id, intent.title, intent.description)
            InboxIntent.DismissCaptionDialog -> _state.update {
                it.copy(captionTargetId = null, editTitleDraft = "", editDescriptionDraft = "")
            }
            is InboxIntent.OpenMoveDialog -> _state.update {
                it.copy(moveTargetId = intent.id, moveNewSpaceName = "")
            }
            is InboxIntent.UpdateMoveNewSpaceName -> _state.update { it.copy(moveNewSpaceName = intent.name) }
            InboxIntent.DismissMoveDialog -> _state.update { it.copy(moveTargetId = null, moveNewSpaceName = "") }
            is InboxIntent.RequestDeleteConfirm -> _state.update { it.copy(deleteConfirmItemId = intent.id) }
            InboxIntent.DismissDeleteConfirm -> _state.update { it.copy(deleteConfirmItemId = null) }
        }
    }

    private fun selectFilter(filterMode: Int, spaceId: SpaceId?) {
        viewModelScope.launch(Dispatchers.Default) {
            _state.update { current ->
                current.copy(
                    filterMode = filterMode,
                    filterSpaceId = spaceId,
                    filteredItems = filterItemsList(current.items, filterMode, spaceId)
                )
            }
        }
    }

    private fun filterItemsList(items: List<Item>, filterMode: Int, filterSpaceId: SpaceId?): List<Item> {
        return when (filterMode) {
            1 -> items.filter { it.spaceId == null }
            2 -> if (filterSpaceId != null) items.filter { it.spaceId == filterSpaceId } else items
            3 -> items.filter { it.extractionStatus == ExtractionStatus.FAILED }
            else -> items
        }
    }

    private fun loadData() {
        viewModelScope.launch {
            launch {
                itemRepo.observeAll()
                    .map { items ->
                        val sorted = items.sortedByDescending { item -> item.capturedAt }
                        val failed = sorted.count { it.extractionStatus == ExtractionStatus.FAILED }
                        val unsorted = sorted.count { it.spaceId == null }
                        Triple(sorted, failed, unsorted)
                    }
                    .flowOn(Dispatchers.Default)
                    .collect { (sortedItems, failed, unsorted) ->
                        val modeSnapshot = _state.value.filterMode
                        val spaceSnapshot = _state.value.filterSpaceId
                        val filtered = withContext(Dispatchers.Default) {
                            filterItemsList(sortedItems, modeSnapshot, spaceSnapshot)
                        }
                        _state.update { current ->
                            val finalFiltered = if (
                                current.filterMode == modeSnapshot &&
                                current.filterSpaceId == spaceSnapshot
                            ) {
                                filtered
                            } else {
                                filterItemsList(sortedItems, current.filterMode, current.filterSpaceId)
                            }
                            current.copy(
                                items = sortedItems,
                                filteredItems = finalFiltered,
                                failedCount = failed,
                                unsortedCount = unsorted,
                                isLoading = false
                            )
                        }
                        withContext(Dispatchers.IO) {
                            for (item in sortedItems) {
                                if (!processItemUseCase.isItemAlreadyClustered(item)) {
                                    itemProcessingScheduler.scheduleItemProcessing(item.id)
                                }
                            }
                        }
                    }
            }
            launch {
                spaceRepo.observeAll()
                    .map { spaces -> spaces to spaces.associateBy { it.id } }
                    .flowOn(Dispatchers.Default)
                    .collect { (spaces, mapById) ->
                        _state.update { it.copy(spaces = spaces, spacesById = mapById) }
                    }
            }
        }
    }

    private fun addNote(text: String) {
        if (text.isBlank()) return
        _state.update { it.copy(composerText = "") }
        viewModelScope.launch(Dispatchers.IO) {
            val path = writeTextToNewFile(text.trim())
            val item = captureItemUseCase.execute(ContentType.TEXT, path)
            itemProcessingScheduler.scheduleItemProcessing(item.id)
        }
    }

    private fun addSamples() {
        val samples = listOf(
            "Japan Trip Flight Ticket: Tokyo Narita arrival on Dec 15, 2026. Airline: ANA Flight NH105. Confirmation #TK902.",
            "Shibuya Stream Hotel Tokyo booking confirmed for Dec 15, 2026 to Dec 20, 2026. Japan Trip itinerary & JR Rail Pass.",
            "AWS Cloud Infrastructure Invoice for Oct 12, 2026: EC2 and RDS database cluster hosting total $240.00.",
            "Cloud Server Billing Receipt Oct 12, 2026: Production Kubernetes & RDS database backup storage $85.00."
        )
        viewModelScope.launch(Dispatchers.IO) {
            for (sample in samples) {
                val path = writeTextToNewFile(sample)
                val item = captureItemUseCase.execute(ContentType.TEXT, path)
                itemProcessingScheduler.scheduleItemProcessing(item.id)
            }
        }
    }

    private fun seedDemoItems() {
        viewModelScope.launch(Dispatchers.IO) {
            for (demoItem in DEMO_DATASET_ITEMS) {
                val path = writeTextToNewFile(demoItem)
                val item = captureItemUseCase.execute(ContentType.TEXT, path)
                itemProcessingScheduler.scheduleItemProcessing(item.id)
            }
        }
    }

    private fun reclusterAll() {
        viewModelScope.launch(Dispatchers.IO) {
            val allItems = _state.value.items
            val allSpaces = _state.value.spaces
            val manualSpaceIds = withContext(Dispatchers.Default) {
                allItems
                    .filter { it.clusterExplanation?.decisionMethod == DecisionMethod.USER_MANUAL && it.spaceId != null }
                    .mapNotNull { it.spaceId }
                    .toSet()
            }

            val itemsToRecluster = mutableListOf<Item>()
            for (item in allItems) {
                if (item.clusterExplanation?.decisionMethod == DecisionMethod.USER_MANUAL && item.spaceId != null) {
                    continue
                }
                processItemUseCase.resetClusterState(item.id)
                itemRepo.update(item.copy(spaceId = null, clusterExplanation = null))
                itemsToRecluster.add(item)
            }

            for (sp in allSpaces) {
                if (isUserKeepSpace(sp, manualSpaceIds)) {
                    val remainingManualCount = allItems.count {
                        it.spaceId == sp.id && it.clusterExplanation?.decisionMethod == DecisionMethod.USER_MANUAL
                    }
                    spaceRepo.update(sp.copy(itemCount = remainingManualCount, isUserCreated = true))
                } else {
                    spaceRepo.delete(sp.id)
                }
            }

            for (item in itemsToRecluster) {
                itemProcessingScheduler.scheduleItemProcessing(item.id)
            }
        }
    }

    internal fun isUserKeepSpace(space: Space, manualSpaceIds: Set<SpaceId> = emptySet()): Boolean {
        return space.isUserCreated || space.id in manualSpaceIds
    }

    private fun captionItem(id: ItemId, caption: String) {
        viewModelScope.launch(Dispatchers.IO) {
            processItemUseCase.captionAndCluster(id, caption)
        }
    }

    private fun saveItemEdit(id: ItemId, title: String, description: String) {
        val target = _state.value.items.firstOrNull { it.id == id }
        val composed = target?.composeUpdatedExtractedText(title, description)
            ?: listOf(title.trim(), description.trim()).filter { it.isNotBlank() }.joinToString("\n")
        if (composed.isBlank()) return
        captionItem(id, composed)
    }

    private fun moveItem(id: ItemId, targetSpaceId: SpaceId?) {
        viewModelScope.launch(Dispatchers.IO) {
            overrideClusterUseCase.execute(id, targetSpaceId)
        }
    }

    private fun splitToNewSpace(id: ItemId, newSpaceName: String) {
        val name = newSpaceName.trim()
        if (name.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val newSpace = Space(
                id = SpaceId(Uuid.random().toString()),
                name = name,
                createdAt = getCurrentInstant(),
                itemCount = 0,
                isUserCreated = true
            )
            spaceRepo.save(newSpace)
            overrideClusterUseCase.execute(id, newSpace.id)
        }
    }

    private fun deleteItem(id: ItemId) {
        viewModelScope.launch(Dispatchers.IO) {
            val item = itemRepo.getById(id)
            itemRepo.delete(id)
            val spId = item?.spaceId
            if (spId != null) {
                val sp = spaceRepo.getById(spId)
                if (sp != null) {
                    val count = itemRepo.getBySpaceId(spId).size
                    spaceRepo.update(sp.copy(itemCount = count))
                }
            }
        }
    }

    companion object {
        val DEMO_DATASET_ITEMS: List<String> = listOf(
            "Flight Confirmation: LOT Polish Airlines LO3923 to Kraków (KRK) on 2027-05-19. Booking PNR: KC2027X. Seat 14A. Gate closes at 08:15.",
            "Hotel Receipt: Hotel Stary Kraków, Stare Miasto. Check-in: 2027-05-19, Check-out: 2027-05-23. Total Paid: $640.00. Confirmation #STARY884.",
            "KotlinConf 2027 Kraków Checklist: Prepare 3-minute demo video, test LiteRT-LM on-device inference on Android & iOS, bring USB-C HDMI adapter before May 19, 2027.",
            "Invoice #INV-9021 from Hetzner Cloud Services on 2026-10-28. Dedicated GPU Runner & Storage. Total Amount: $74.50. Paid via Visa.",
            "Apple Developer Program Renewal Receipt on 2026-10-28. Annual Membership Fee: $99.00. Order ID: MK992014.",
            "Keychron Q1 Pro Wireless Custom Mechanical Keyboard receipt. Order #KC-4410. Total: $199.00. Warranty registration link: https://www.keychron.com",
            "Architecture Note: Tangle uses a 3-model LiteRT-LM cascade with Gemma Reasoning, FunctionGemma 270M for actions, and EmbeddingGemma for cosine similarity in SQLite.",
            "Benchmarking Note: Koog strict JSON tool parsers often fail on 270M parameter models. Constrained plain-text emission with deterministic Kotlin validation achieves 100% reliability."
        )
    }
}
