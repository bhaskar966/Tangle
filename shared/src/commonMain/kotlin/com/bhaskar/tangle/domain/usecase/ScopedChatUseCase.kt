package com.bhaskar.tangle.domain.usecase

import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.model.GLOBAL_SPACE_ID
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.model.caption
import com.bhaskar.tangle.domain.repository.HybridRetrievalDefaults
import com.bhaskar.tangle.domain.repository.ItemRepository
import com.bhaskar.tangle.domain.repository.VectorStoreRepository
import com.bhaskar.tangle.domain.tools.AgentTool
import com.bhaskar.tangle.domain.tools.AnswerFromContextInput
import com.bhaskar.tangle.domain.tools.AnswerFromContextOutput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

/**
 * Drives conversational question-answering grounded in local contextual memories.
 *
 * Utilizes a hybrid RAG ranking pipeline combining vector semantic search (0.6 weight)
 * and lexical entity matching (0.4 weight) via [HybridRetrievalDefaults].
 * Supports both Space-isolated grounded QA and cross-repository retrieval when invoked with
 * [GLOBAL_SPACE_ID] ("__GLOBAL__").
 */
class ScopedChatUseCase(
    private val vectorStore: VectorStoreRepository,
    private val itemRepo: ItemRepository,
    private val answerTool: AgentTool<AnswerFromContextInput, AnswerFromContextOutput>
) {
    suspend fun execute(
        question: String,
        spaceId: SpaceId,
        questionEmbedding: FloatArray,
        conversationHistory: List<String> = emptyList()
    ): String {
        val candidateItems = withContext(Dispatchers.IO) {
            if (spaceId.value == GLOBAL_SPACE_ID) {
                itemRepo.getAll()
            } else {
                itemRepo.getBySpaceId(spaceId)
            }
        }

        val vectorMatches = if (questionEmbedding.isNotEmpty()) {
            if (spaceId.value == GLOBAL_SPACE_ID) {
                vectorStore.findSimilar(questionEmbedding, topK = candidateItems.size.coerceAtLeast(10), threshold = 0.0f)
            } else {
                vectorStore.findSimilarWithinSpace(questionEmbedding, spaceId, topK = candidateItems.size.coerceAtLeast(10))
            }.associate { it.itemId to it.score }
        } else {
            emptyMap()
        }

        val relevantTexts = withContext(Dispatchers.Default) {
            // Apply Hybrid Scoring Formula (0.6 Vector + 0.4 Keyword / Entity)
            val scoredItems = candidateItems.map { item ->
                val vScore = vectorMatches[item.id] ?: 0f
                val searchTarget = buildSearchTarget(item)
                val kScore = HybridRetrievalDefaults.computeKeywordScore(question, searchTarget)
                val hybridScore = if (questionEmbedding.isEmpty()) {
                    kScore
                } else {
                    HybridRetrievalDefaults.computeHybridScore(vScore, kScore)
                }
                ScoredCandidate(item, hybridScore, kScore, vScore)
            }

            val filteredItems = if (spaceId.value == GLOBAL_SPACE_ID) {
                val hasKeywordHits = scoredItems.any { it.kScore > 0.15f }
                if (hasKeywordHits) {
                    scoredItems.filterNot { it.kScore == 0f && it.vScore < 0.55f }
                } else {
                    scoredItems
                }
            } else {
                scoredItems
            }

            val topLimit = if (spaceId.value == GLOBAL_SPACE_ID) 8 else 6
            val topScored = filteredItems
                .filter { it.hybridScore > 0.04f }
                .sortedByDescending { it.hybridScore }
                .mapNotNull { formatItemContext(it.item) }

            if (topScored.isNotEmpty()) {
                topScored.take(topLimit)
            } else {
                filteredItems.mapNotNull { formatItemContext(it.item) }.take(topLimit)
            }
        }

        val output = withContext(Dispatchers.IO) {
            answerTool.execute(AnswerFromContextInput(question, relevantTexts, conversationHistory))
        }
        return output.answer
    }

    private fun buildSearchTarget(item: Item): String {
        val extracted = item.extractedText.orEmpty()
        val caption = item.caption.orEmpty()
        val path = item.rawStoragePath
        val signals = item.clusterExplanation?.matchedSignals?.joinToString(" ") { "${it.label} ${it.detail}" }.orEmpty()
        return "$extracted $caption $path $signals".lowercase()
    }

    private fun formatItemContext(item: Item): String? {
        val text = item.extractedText?.trim()?.takeIf { it.isNotBlank() }
        if (text != null) return text
        val fileName = item.rawStoragePath
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .trim()
        return when (item.contentType) {
            ContentType.IMAGE -> "[Image item${if (fileName.isNotEmpty()) ": $fileName" else ""} (no OCR text detected)]"
            ContentType.PDF -> "[PDF document${if (fileName.isNotEmpty()) ": $fileName" else ""}]"
            ContentType.DOCX -> "[Document${if (fileName.isNotEmpty()) ": $fileName" else ""}]"
            else -> null
        }
    }

    private data class ScoredCandidate(
        val item: Item,
        val hybridScore: Float,
        val kScore: Float,
        val vScore: Float
    )
}
