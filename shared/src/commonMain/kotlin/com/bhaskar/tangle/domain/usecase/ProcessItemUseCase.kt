package com.bhaskar.tangle.domain.usecase

import com.bhaskar.tangle.data.parsing.ContentExtractorFactory
import com.bhaskar.tangle.domain.inference.VectorEmbeddingClient
import com.bhaskar.tangle.domain.inference.computeFallbackEmbedding
import com.bhaskar.tangle.domain.model.ExtractionStatus
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.network.PeerNetworkController
import com.bhaskar.tangle.domain.repository.ItemRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class ClusteringProgress(
    val isClustering: Boolean = false,
    val activeItemId: ItemId? = null,
    val queuedItemIds: Set<ItemId> = emptySet(),
    val completedItemIds: Set<ItemId> = emptySet(),
    val completedInBatch: Int = 0,
    val totalInBatch: Int = 0
)

class ProcessItemUseCase(
    private val itemRepo: ItemRepository,
    private val contentExtractorFactory: ContentExtractorFactory,
    private val vectorEmbeddingClient: VectorEmbeddingClient,
    private val clusterItemUseCase: ClusterItemUseCase,
    private val peerNetworkController: PeerNetworkController? = null
) {
    private val mutex = Mutex()

    private val _clusteringProgress = MutableStateFlow(ClusteringProgress())
    val clusteringProgress: StateFlow<ClusteringProgress> = _clusteringProgress.asStateFlow()

    fun resetClusterState(itemId: ItemId) {
        _clusteringProgress.update { it.copy(completedItemIds = it.completedItemIds - itemId) }
    }

    fun isItemAlreadyClustered(item: Item): Boolean {
        val persistedDone = item.spaceId != null ||
            item.clusterExplanation != null ||
            item.extractionStatus == ExtractionStatus.FAILED
        if (persistedDone) {
            if (item.id !in _clusteringProgress.value.completedItemIds) {
                _clusteringProgress.update { it.copy(completedItemIds = it.completedItemIds + item.id) }
            }
            return true
        }
        return item.id in _clusteringProgress.value.completedItemIds
    }

    fun tryEnqueue(itemId: ItemId): Boolean {
        var added = false
        _clusteringProgress.update { current ->
            if (itemId in current.completedItemIds || itemId in current.queuedItemIds || current.activeItemId == itemId) {
                added = false
                current
            } else {
                added = true
                val nextQueued = current.queuedItemIds + itemId
                current.copy(
                    isClustering = true,
                    queuedItemIds = nextQueued,
                    totalInBatch = current.totalInBatch + 1
                )
            }
        }
        return added
    }

    private fun markActive(itemId: ItemId) {
        _clusteringProgress.update { current ->
            val wasQueued = itemId in current.queuedItemIds
            val nextTotal = if (!wasQueued && current.activeItemId != itemId) current.totalInBatch + 1 else current.totalInBatch
            current.copy(
                isClustering = true,
                activeItemId = itemId,
                queuedItemIds = current.queuedItemIds - itemId,
                totalInBatch = nextTotal
            )
        }
    }

    private fun markFinished(itemId: ItemId, countTowardBatch: Boolean = true) {
        _clusteringProgress.update { current ->
            val wasTracked = itemId in current.queuedItemIds || current.activeItemId == itemId
            val nextQueued = current.queuedItemIds - itemId
            val nextActive = if (current.activeItemId == itemId) null else current.activeItemId
            val stillRunning = nextActive != null || nextQueued.isNotEmpty()
            val nextCompletedCount = if (!stillRunning) {
                0
            } else if (wasTracked && countTowardBatch) {
                (current.completedInBatch + 1).coerceAtMost(current.totalInBatch.coerceAtLeast(1))
            } else {
                current.completedInBatch
            }
            val nextTotalCount = if (!stillRunning) 0 else current.totalInBatch
            current.copy(
                isClustering = stillRunning,
                activeItemId = nextActive,
                queuedItemIds = nextQueued,
                completedItemIds = current.completedItemIds + itemId,
                completedInBatch = nextCompletedCount,
                totalInBatch = nextTotalCount
            )
        }
    }

    suspend fun executeAndDrainPending(primaryItemId: ItemId? = null) {
        if (primaryItemId != null) {
            execute(primaryItemId)
        }
        while (true) {
            val nextQueued = _clusteringProgress.value.queuedItemIds.firstOrNull()
            if (nextQueued != null) {
                execute(nextQueued)
                continue
            }
            val allItems = itemRepo.observeAll().first()
            val pendingItem = allItems
                .sortedBy { it.capturedAt }
                .firstOrNull { !isItemAlreadyClustered(it) }
            if (pendingItem != null) {
                tryEnqueue(pendingItem.id)
                execute(pendingItem.id)
            } else {
                break
            }
        }
    }

    suspend fun execute(itemId: ItemId) = mutex.withLock {
        val item = itemRepo.getById(itemId)
        if (item == null) {
            markFinished(itemId, countTowardBatch = false)
            return@withLock
        }
        if (isItemAlreadyClustered(item)) {
            markFinished(itemId, countTowardBatch = false)
            return@withLock
        }

        markActive(itemId)
        try {
            val text = if (!item.extractedText.isNullOrBlank()) {
                item.extractedText
            } else {
                val extractor = contentExtractorFactory.getExtractor(item.contentType)
                if (extractor == null) {
                    itemRepo.update(item.copy(extractionStatus = ExtractionStatus.FAILED))
                    return@withLock
                }
                val extractedContent = extractor.extract(item.rawStoragePath, item.contentType)
                extractedContent.text ?: ""
            }

            if (text.isBlank()) {
                itemRepo.update(item.copy(extractionStatus = ExtractionStatus.FAILED))
                return@withLock
            }

            val itemWithText = item.copy(
                extractedText = text,
                extractionStatus = ExtractionStatus.SUCCESS
            )
            itemRepo.update(itemWithText)

            try {
                val embedding = try {
                    vectorEmbeddingClient.getEmbedding(text)
                } catch (_: Throwable) {
                    computeFallbackEmbedding(text)
                }
                clusterItemUseCase.execute(itemWithText, embedding)
                peerNetworkController?.triggerAutoSyncIfEnabled()
            } catch (e: Throwable) {
                e.printStackTrace()
            }
        } catch (e: Throwable) {
            e.printStackTrace()
            val latest = itemRepo.getById(itemId)
            if (latest != null && latest.extractedText.isNullOrBlank()) {
                itemRepo.update(latest.copy(extractionStatus = ExtractionStatus.FAILED))
            }
        } finally {
            markFinished(itemId)
        }
    }

    suspend fun captionAndCluster(itemId: ItemId, caption: String) = mutex.withLock {
        val text = caption.trim()
        if (text.isBlank()) return@withLock
        _clusteringProgress.update { it.copy(completedItemIds = it.completedItemIds - itemId) }
        markActive(itemId)
        try {
            val item = itemRepo.getById(itemId) ?: return@withLock
            val updated = item.copy(
                extractedText = text,
                extractionStatus = ExtractionStatus.SUCCESS
            )
            itemRepo.update(updated)
            val embedding = try {
                vectorEmbeddingClient.getEmbedding(text)
            } catch (_: Throwable) {
                computeFallbackEmbedding(text)
            }
            clusterItemUseCase.execute(updated, embedding)
            peerNetworkController?.triggerAutoSyncIfEnabled()
        } catch (e: Throwable) {
            e.printStackTrace()
        } finally {
            markFinished(itemId)
        }
    }
}
