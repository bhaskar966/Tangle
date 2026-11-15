package com.bhaskar.tangle.domain.usecase

import com.bhaskar.tangle.data.parsing.ContentExtractorFactory
import com.bhaskar.tangle.data.parsing.ParsedWebPage
import com.bhaskar.tangle.data.parsing.WebLinkExtractor
import com.bhaskar.tangle.data.parsing.WebLinkParser
import com.bhaskar.tangle.domain.inference.InferenceResult
import com.bhaskar.tangle.domain.inference.OnDeviceInferenceClient
import com.bhaskar.tangle.domain.inference.VectorEmbeddingClient
import com.bhaskar.tangle.domain.inference.computeFallbackEmbedding
import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.model.ExtractionStatus
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.network.PeerNetworkController
import com.bhaskar.tangle.domain.repository.ItemRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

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
    private val peerNetworkController: PeerNetworkController? = null,
    private val inferenceClient: OnDeviceInferenceClient? = null,
    private val webLinkExtractor: WebLinkExtractor = WebLinkExtractor(
        contentSynthesizer = if (inferenceClient != null) { page ->
            synthesizeWebTitleAndSummary(inferenceClient, page)
        } else null
    )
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
        val hasUnenrichedUrl = item.contentType == ContentType.TEXT &&
                !item.extractedText.isNullOrBlank() &&
                !item.extractedText.contains("\nSource URL: ") &&
                WebLinkParser.extractUrls(item.extractedText).isNotEmpty()
        if (hasUnenrichedUrl && item.id !in _clusteringProgress.value.completedItemIds) {
            return false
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
            val nextTotal =
                if (!wasQueued && current.activeItemId != itemId) current.totalInBatch + 1 else current.totalInBatch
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

    suspend fun drainPendingQueue(primaryItemId: ItemId? = null) {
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

    suspend fun executeAndDrainPending(primaryItemId: ItemId? = null) = drainPendingQueue(primaryItemId)

    suspend fun execute(itemId: ItemId) = withContext(Dispatchers.IO) {
        mutex.withLock {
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
                val effectiveContentType = resolveEffectiveContentType(item.contentType, item.rawStoragePath)
                val rawText = if (!item.extractedText.isNullOrBlank()) {
                    item.extractedText
                } else {
                    val extractor = contentExtractorFactory.getExtractor(effectiveContentType)
                    if (extractor == null) {
                        itemRepo.update(item.copy(extractionStatus = ExtractionStatus.FAILED))
                        return@withLock
                    }
                    val extractedContent = extractor.extract(item.rawStoragePath, effectiveContentType)
                    extractedContent.text ?: ""
                }

                val isLocalSpreadsheetFile = item.rawStoragePath.lowercase().let {
                    it.endsWith(".csv") || it.endsWith(".tsv") || it.endsWith(".xlsx")
                }
                val hasUrls = withContext(Dispatchers.Default) {
                    effectiveContentType == ContentType.TEXT &&
                            !isLocalSpreadsheetFile &&
                            WebLinkParser.extractUrls(rawText).isNotEmpty() &&
                            !rawText.contains("\nSource URL: ")
                }
                val text = if (hasUrls) {
                    webLinkExtractor.enrichTextIfContainsUrl(rawText)
                } else {
                    rawText
                }

                if (text.isBlank()) {
                    itemRepo.update(item.copy(extractionStatus = ExtractionStatus.FAILED))
                    return@withLock
                }

                val itemWithText = item.copy(
                    contentType = effectiveContentType,
                    extractedText = text,
                    extractionStatus = ExtractionStatus.SUCCESS
                )
                itemRepo.update(itemWithText)

                try {
                    val embedding = try {
                        vectorEmbeddingClient.getEmbedding(text)
                    } catch (_: Throwable) {
                        withContext(Dispatchers.Default) { computeFallbackEmbedding(text) }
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
    }

    suspend fun captionAndCluster(itemId: ItemId, caption: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val text = caption.trim()
            if (text.isBlank()) return@withLock
            _clusteringProgress.update { it.copy(completedItemIds = it.completedItemIds - itemId) }
            markActive(itemId)
            try {
                val item = itemRepo.getById(itemId) ?: return@withLock
                val enrichedText =
                    if (item.contentType == ContentType.TEXT && WebLinkParser.extractUrls(text)
                            .isNotEmpty()
                    ) {
                        webLinkExtractor.enrichTextIfContainsUrl(text)
                    } else {
                        text
                    }
                val updated = item.copy(
                    extractedText = enrichedText,
                    extractionStatus = ExtractionStatus.SUCCESS
                )
                itemRepo.update(updated)
                val embedding = try {
                    vectorEmbeddingClient.getEmbedding(enrichedText)
                } catch (_: Throwable) {
                    withContext(Dispatchers.Default) { computeFallbackEmbedding(enrichedText) }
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
    private fun resolveEffectiveContentType(current: ContentType, rawStoragePath: String): ContentType {
        val ext = rawStoragePath.substringBefore('?').substringBefore('#').substringAfterLast('.', "").lowercase()
        return when (ext) {
            "pdf" -> ContentType.PDF
            "docx", "xlsx" -> ContentType.DOCX
            "png", "jpg", "jpeg", "webp", "bmp", "heic", "gif" -> ContentType.IMAGE
            "csv", "tsv", "txt", "md", "json" -> ContentType.TEXT
            else -> if (current == ContentType.UNKNOWN) ContentType.TEXT else current
        }
    }
}

internal suspend fun synthesizeWebTitleAndSummary(
    inferenceClient: OnDeviceInferenceClient,
    page: ParsedWebPage
): Pair<String, String>? {
    if (!inferenceClient.isAvailable) return null
    val cleanBody = page.readableText.trim().take(1800)
    if (cleanBody.length < 30 && page.description.isNullOrBlank()) return null

    val prompt = """
        You are summarizing a saved web page after all HTML, JS, and CSS have been removed.
        URL: ${page.url}
        Site: ${page.siteName}
        Page Title: ${page.title}
        Meta Description: ${page.description.orEmpty()}
        Cleaned Page Content:
        $cleanBody

        Respond in EXACTLY two lines:
        TITLE: <a clear, human-readable title for this page or post (keep the original title if it is already clear)>
        SUMMARY: <a concise 2-sentence summary explaining what this page/post is about>
    """.trimIndent()

    val result = runCatching {
        inferenceClient.runTask(prompt)
    }.getOrNull() ?: return null

    if (result !is InferenceResult.Success) return null

    var parsedTitle: String? = null
    var parsedSummary: String? = null
    for (line in result.rawText.lineSequence()) {
        val trimmed = line.trim().trim('*', '#', '-', ' ')
        when {
            trimmed.startsWith("TITLE:", ignoreCase = true) -> {
                parsedTitle = trimmed.substringAfter(':').trim().trim('"', '\'')
            }
            trimmed.startsWith("SUMMARY:", ignoreCase = true) -> {
                parsedSummary = trimmed.substringAfter(':').trim().trim('"', '\'')
            }
        }
    }

    val finalTitle = parsedTitle?.takeIf {
        it.length >= 4 &&
            !it.equals("none", ignoreCase = true) &&
            !it.startsWith("<")
    } ?: page.title

    val finalSummary = parsedSummary?.takeIf {
        it.length >= 15 &&
            !it.equals("none", ignoreCase = true) &&
            !it.startsWith("<")
    } ?: page.summary

    return finalTitle to finalSummary
}
