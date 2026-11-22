package com.bhaskar.tangle.domain.usecase

import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.model.GLOBAL_SPACE_ID
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.model.caption
import com.bhaskar.tangle.domain.model.displayDescription
import com.bhaskar.tangle.domain.model.displayTitle
import com.bhaskar.tangle.domain.model.toCleanBodyLines
import com.bhaskar.tangle.domain.model.visibleProvenanceSignals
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
 * Utilizes a hybrid RAG ranking pipeline combining:
 * - Dense vector semantic similarity (EmbeddingGemma 2)
 * - Okapi BM25 + entity lexical matching ([HybridRetrievalDefaults])
 * - Reciprocal Rank Fusion (RRF) so both exact identifiers and semantic matches surface reliably.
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
            val isBroadSpaceOverview = spaceId.value != GLOBAL_SPACE_ID && isBroadOverviewQuestion(question)
            val searchTargets = candidateItems.map { buildSearchTarget(it) }
            val bm25Scores = HybridRetrievalDefaults.computeBm25Scores(question, searchTargets)

            val prelim = candidateItems.mapIndexed { idx, item ->
                val vScore = vectorMatches[item.id] ?: 0f
                val kScore = HybridRetrievalDefaults.computeKeywordScore(question, searchTargets[idx])
                val lexScore = maxOf(kScore, bm25Scores[idx] * 0.85f)
                Triple(item, vScore, lexScore)
            }

            val vectorRankById = prelim
                .sortedByDescending { it.second }
                .mapIndexed { rank, triple -> triple.first.id to (rank + 1) }
                .toMap()
            val lexicalRankById = prelim
                .sortedByDescending { it.third }
                .mapIndexed { rank, triple -> triple.first.id to (rank + 1) }
                .toMap()

            val scoredItems = prelim.map { (item, vScore, lexScore) ->
                val linearHybrid = if (questionEmbedding.isEmpty()) {
                    lexScore
                } else {
                    HybridRetrievalDefaults.computeHybridScore(vScore, lexScore)
                }
                val vRank = vectorRankById[item.id] ?: prelim.size
                val lRank = lexicalRankById[item.id] ?: prelim.size
                val rrfBonus = if (questionEmbedding.isEmpty()) {
                    0f
                } else {
                    val rrfRaw = (1f / (HybridRetrievalDefaults.RRF_K + vRank)) +
                        (1f / (HybridRetrievalDefaults.RRF_K + lRank))
                    (rrfRaw * (HybridRetrievalDefaults.RRF_K / 2f)) * 0.15f
                }
                val hybridScore = (linearHybrid + rrfBonus).coerceIn(0f, 1f)
                ScoredCandidate(item, hybridScore, lexScore, vScore)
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

            val topLimit = if (spaceId.value == GLOBAL_SPACE_ID) 6 else 5
            if (isBroadSpaceOverview) {
                return@withContext filteredItems
                    .sortedByDescending { it.hybridScore }
                    .mapNotNull { formatItemContext(it.item) }
                    .take(topLimit)
            }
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
        val title = item.displayTitle
        val desc = item.displayDescription
        val cleanBody = item.toCleanBodyLines().joinToString(" ")
        val caption = item.caption.orEmpty()
        val path = item.rawStoragePath
        val signals = item.clusterExplanation?.visibleProvenanceSignals()?.joinToString(" ") { "${it.label} ${it.detail}" }.orEmpty()
        return "$title $desc $cleanBody $caption $path $signals".lowercase()
    }

    private fun isBroadOverviewQuestion(question: String): Boolean {
        val q = question.trim().lowercase().trimEnd('?', '.', '!')
        return q == "what is it about" ||
            q == "what's it about" ||
            q == "what it's about" ||
            q == "whats it about" ||
            q == "what is this about" ||
            q == "what's this about" ||
            q == "what is this space about" ||
            q == "what are my saved notes" ||
            q == "summarize" ||
            q.startsWith("summarize all") ||
            q.startsWith("summarize this")
    }

    private fun formatItemContext(item: Item): String? {
        val cleanLines = item.toCleanBodyLines()
        if (cleanLines.isNotEmpty()) {
            val title = item.displayTitle
            val body = cleanLines.joinToString("\n")
            return if (title.isNotBlank() && !body.startsWith(title, ignoreCase = true)) {
                "$title\n$body"
            } else {
                body
            }
        }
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
