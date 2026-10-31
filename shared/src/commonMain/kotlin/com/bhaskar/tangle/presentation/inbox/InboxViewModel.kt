package com.bhaskar.tangle.presentation.inbox

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bhaskar.tangle.data.parsing.writeTextToNewFile
import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.Space
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.platform.ItemProcessingScheduler
import com.bhaskar.tangle.domain.repository.ItemRepository
import com.bhaskar.tangle.domain.repository.SpaceRepository
import com.bhaskar.tangle.domain.usecase.CaptureItemUseCase
import com.bhaskar.tangle.domain.usecase.OverrideClusterUseCase
import com.bhaskar.tangle.domain.usecase.ProcessItemUseCase
import com.bhaskar.tangle.domain.util.getCurrentInstant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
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
            is InboxIntent.ReclusterAll -> reclusterAll()
            is InboxIntent.CaptionItem -> captionItem(intent.id, intent.caption)
            is InboxIntent.MoveItem -> moveItem(intent.id, intent.targetSpaceId)
            is InboxIntent.SplitToNewSpace -> splitToNewSpace(intent.id, intent.newSpaceName)
            is InboxIntent.DeleteItem -> deleteItem(intent.id)
        }
    }

    private fun loadData() {
        viewModelScope.launch {
            launch {
                itemRepo.observeAll().collect { items ->
                    _state.update { it.copy(items = items.sortedByDescending { item -> item.capturedAt }, isLoading = false) }
                    for (item in items) {
                        if (!processItemUseCase.isItemAlreadyClustered(item)) {
                            itemProcessingScheduler.scheduleItemProcessing(item.id)
                        }
                    }
                }
            }
            launch {
                spaceRepo.observeAll().collect { spaces ->
                    _state.update { it.copy(spaces = spaces) }
                }
            }
        }
    }

    private fun addNote(text: String) {
        if (text.isBlank()) return
        viewModelScope.launch {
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
        viewModelScope.launch {
            for (sample in samples) {
                val path = writeTextToNewFile(sample)
                val item = captureItemUseCase.execute(ContentType.TEXT, path)
                itemProcessingScheduler.scheduleItemProcessing(item.id)
            }
        }
    }

    private fun reclusterAll() {
        viewModelScope.launch {
            val allItems = _state.value.items
            for (item in allItems) {
                processItemUseCase.resetClusterState(item.id)
                itemRepo.update(item.copy(spaceId = null, clusterExplanation = null))
            }
            for (sp in _state.value.spaces) {
                if (sp.itemCount > 0 || !isUserKeepSpace(sp.name)) {
                    spaceRepo.delete(sp.id)
                }
            }
            for (item in allItems) {
                itemProcessingScheduler.scheduleItemProcessing(item.id)
            }
        }
    }

    private fun isUserKeepSpace(name: String): Boolean = false

    private fun captionItem(id: ItemId, caption: String) {
        viewModelScope.launch {
            processItemUseCase.captionAndCluster(id, caption)
        }
    }

    private fun moveItem(id: ItemId, targetSpaceId: SpaceId?) {
        viewModelScope.launch {
            overrideClusterUseCase.execute(id, targetSpaceId)
        }
    }

    private fun splitToNewSpace(id: ItemId, newSpaceName: String) {
        val name = newSpaceName.trim()
        if (name.isBlank()) return
        viewModelScope.launch {
            val newSpace = Space(
                id = SpaceId(Uuid.random().toString()),
                name = name,
                createdAt = getCurrentInstant(),
                itemCount = 0
            )
            spaceRepo.save(newSpace)
            overrideClusterUseCase.execute(id, newSpace.id)
        }
    }

    private fun deleteItem(id: ItemId) {
        viewModelScope.launch {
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
}
