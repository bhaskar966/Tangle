package com.bhaskar.tangle.domain.usecase

import com.bhaskar.tangle.data.parsing.extractSignalsFromText
import com.bhaskar.tangle.domain.model.ClusterExplanation
import com.bhaskar.tangle.domain.model.DecisionMethod
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.MatchedSignal
import com.bhaskar.tangle.domain.model.SHORTCUT_ACTION_SIGNAL_LABEL
import com.bhaskar.tangle.domain.model.SHORTCUT_SCANNED_SIGNAL_LABEL
import com.bhaskar.tangle.domain.model.Space
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.model.hasScannedShortcutsForCurrentContent
import com.bhaskar.tangle.domain.model.toCleanSpaceNamingView
import com.bhaskar.tangle.domain.model.withPersistedShortcuts
import com.bhaskar.tangle.domain.repository.HybridRetrievalDefaults
import com.bhaskar.tangle.domain.repository.ItemRepository
import com.bhaskar.tangle.domain.repository.SpaceRepository
import com.bhaskar.tangle.domain.repository.VectorStoreRepository
import com.bhaskar.tangle.domain.tools.AgentTool
import com.bhaskar.tangle.domain.tools.SuggestSpaceActionsInput
import com.bhaskar.tangle.domain.tools.SuggestSpaceActionsOutput
import com.bhaskar.tangle.domain.tools.SuggestSpaceInput
import com.bhaskar.tangle.domain.tools.SuggestSpaceOutput
import com.bhaskar.tangle.domain.tools.SummarizeSpaceInput
import com.bhaskar.tangle.domain.tools.SummarizeSpaceOutput
import com.bhaskar.tangle.domain.util.getCurrentInstant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlin.uuid.Uuid

/**
 * Clusters ingested memories into cohesive contextual Spaces using a 3-tier routing cascade:
 * 1. Fast-Path (cosine similarity >= 0.78): Deterministically joins an existing Space without invoking an LLM.
 * 2. Agent Escalation (similarity 0.58..0.78): Resolves borderline/ambiguous candidates via [SuggestSpaceTool].
 * 3. Synthesis (< 0.58): Derives a novel Space with title generation from structured item views and signals.
 */
class ClusterItemUseCase(
    private val vectorStore: VectorStoreRepository,
    private val itemRepo: ItemRepository,
    private val spaceRepo: SpaceRepository,
    private val suggestSpaceTool: AgentTool<SuggestSpaceInput, SuggestSpaceOutput>,
    private val summarizeSpaceTool: AgentTool<SummarizeSpaceInput, SummarizeSpaceOutput>? = null,
    private val suggestSpaceActionsTool: AgentTool<SuggestSpaceActionsInput, SuggestSpaceActionsOutput>? = null
) {
    suspend fun execute(item: Item, embedding: FloatArray) = withContext(Dispatchers.Default) {
        val isNeuralEmbedding = embedding.size > 128
        val highSimilarityThreshold = if (isNeuralEmbedding) 0.78f else 0.75f
        val minCandidateSimilarity = if (isNeuralEmbedding) 0.58f else 0.25f

        val rawCandidates = vectorStore.findSimilar(embedding, topK = 5, threshold = minCandidateSimilarity)
        val itemText = item.extractedText ?: ""
        val cleanNamingView = item.toCleanSpaceNamingView()
        val rawSignals = extractSignalsFromText(itemText)
        val matchedSignals = rawSignals.map { sig ->
            val parts = sig.split(": ", limit = 2)
            if (parts.size == 2) MatchedSignal(parts[0], parts[1]) else MatchedSignal("Signal", sig)
        }.toMutableList()

        val itemDates = matchedSignals.filter { it.label == "Date" }.map { it.detail.lowercase() }.toSet()
        val itemEntities = matchedSignals.filter { it.label == "Entity" }.map { it.detail.lowercase() }.toSet()

        val allSpaces = spaceRepo.observeAll().first()
        val validSpaces = allSpaces.filter { isMeaningfulCategoryName(it.name) }
        val validSpaceIds = validSpaces.map { it.id }.toSet()

        val candidates = if (allSpaces.isEmpty()) {
            rawCandidates
        } else {
            rawCandidates.filter { it.spaceId != null && it.spaceId in validSpaceIds }
        }

        var assignedSpaceId: SpaceId? = null
        var decisionMethod: DecisionMethod? = null
        var bestMatchedScore: Float? = candidates.firstOrNull()?.score

        // 1. High similarity deterministic match
        if (candidates.isNotEmpty() && candidates.first().score > highSimilarityThreshold) {
            val bestCandidate = candidates.first()
            if (bestCandidate.spaceId != null) {
                assignedSpaceId = bestCandidate.spaceId
                decisionMethod = DecisionMethod.DETERMINISTIC_SIMILARITY
                appendSharedSignals(bestCandidate.spaceId, itemDates, itemEntities, matchedSignals)
                matchedSignals.add(0, MatchedSignal("Vector Match", "Cosine similarity ${(bestCandidate.score * 100).toInt()}%"))
            }
        }

        // 2. Shared Entity / Signal match against valid existing Spaces
        if (assignedSpaceId == null && validSpaces.isNotEmpty()) {
            for (sp in validSpaces) {
                val existingItems = itemRepo.getBySpaceId(sp.id)
                val spaceVectorScore = candidates.filter { it.spaceId == sp.id }.maxOfOrNull { it.score }

                // If neural embeddings are active and this non-empty space didn't even meet minCandidateSimilarity, skip it
                if (isNeuralEmbedding && existingItems.isNotEmpty() && spaceVectorScore == null) {
                    continue
                }

                val existingSignals = existingItems.flatMap {
                    it.clusterExplanation?.matchedSignals.orEmpty()
                }
                val sharedEntity = existingSignals.firstOrNull { ex ->
                    ex.label == "Entity" && itemEntities.any { ent ->
                        val exLower = ex.detail.lowercase()
                        exLower == ent || (ent.length >= 4 && exLower.length >= 4 && (exLower.contains(ent) || ent.contains(exLower)))
                    }
                }
                val sharedDate = existingSignals.firstOrNull {
                    it.label == "Date" && it.detail.lowercase() in itemDates
                }

                if (sharedEntity != null) {
                    assignedSpaceId = sp.id
                    decisionMethod = DecisionMethod.DETERMINISTIC_SIMILARITY
                    bestMatchedScore = spaceVectorScore ?: bestMatchedScore
                    if (sharedDate != null) {
                        matchedSignals.add(0, MatchedSignal("Shared Date", sharedDate.detail))
                    }
                    matchedSignals.add(0, MatchedSignal("Shared Entity", sharedEntity.detail))
                    if (spaceVectorScore != null) {
                        matchedSignals.add(0, MatchedSignal("Vector Match", "Cosine similarity ${(spaceVectorScore * 100).toInt()}%"))
                    }
                    break
                }
            }
        }

        // 3. Ambiguous case -> Agent judgment over narrowed plausible candidates
        if (assignedSpaceId == null) {
            val lowerItemText = itemText.lowercase()
            val candidateSpacesForAgent = validSpaces.filter { sp ->
                val hasCandidateVector = candidates.any { it.spaceId == sp.id }
                val existingItems = itemRepo.getBySpaceId(sp.id)
                val nameWordsMatch = HybridRetrievalDefaults.tokenize(sp.name, minLen = 4)
                    .any { word -> lowerItemText.contains(word) }
                hasCandidateVector || (existingItems.isEmpty() && nameWordsMatch) || (!isNeuralEmbedding && existingItems.isEmpty())
            }

            if (candidateSpacesForAgent.isNotEmpty() || (allSpaces.isEmpty() && candidates.isNotEmpty())) {
                val candidateNames = candidateSpacesForAgent.map { it.name }
                val agentInputText = if (cleanNamingView.isNotBlank()) cleanNamingView else itemText.take(320)
                val output = suggestSpaceTool.execute(SuggestSpaceInput(agentInputText, candidateNames))

                if (output.suggestedName != null && output.suggestedName.lowercase() != "none") {
                    val matchedSpace = candidateSpacesForAgent.find { it.name.equals(output.suggestedName, ignoreCase = true) }
                    if (matchedSpace != null) {
                        assignedSpaceId = matchedSpace.id
                        decisionMethod = DecisionMethod.AGENT_JUDGMENT
                        appendSharedSignals(matchedSpace.id, itemDates, itemEntities, matchedSignals)
                        matchedSignals.add(0, MatchedSignal("Agent Match", "Matched space '${matchedSpace.name}'"))
                    }
                }
            }

            // 4. Bag-of-words fallback ONLY when neural embedding model is absent (!isNeuralEmbedding)
            if (assignedSpaceId == null && !isNeuralEmbedding) {
                val bestVector = candidates.firstOrNull { it.spaceId != null && it.score >= 0.35f }
                if (bestVector?.spaceId != null && validSpaces.any { it.id == bestVector.spaceId }) {
                    assignedSpaceId = bestVector.spaceId
                    decisionMethod = DecisionMethod.DETERMINISTIC_SIMILARITY
                    bestMatchedScore = bestVector.score
                    appendSharedSignals(bestVector.spaceId, itemDates, itemEntities, matchedSignals)
                    matchedSignals.add(0, MatchedSignal("Vector Match", "Cosine similarity ${(bestVector.score * 100).toInt()}%"))
                }
            }
        }

        // 5. Create a new Space when no existing cluster fits
        if (assignedSpaceId == null) {
            val namingInput = if (cleanNamingView.isNotBlank()) cleanNamingView else itemText.take(320)
            val summarized = summarizeSpaceTool?.execute(SummarizeSpaceInput(listOf(namingInput)))
                ?.description
                ?.takeIf { it.isNotBlank() && isMeaningfulCategoryName(it) }
            val generatedName = summarized ?: deriveSpaceName(itemText, matchedSignals)
            val newSpace = Space(
                id = SpaceId(Uuid.random().toString()),
                name = generatedName,
                createdAt = getCurrentInstant(),
                itemCount = 1
            )
            spaceRepo.save(newSpace)
            assignedSpaceId = newSpace.id
            decisionMethod = DecisionMethod.AGENT_JUDGMENT
            matchedSignals.add(0, MatchedSignal("Created Space", generatedName))
        }

        val existingShortcutSignals = if (item.hasScannedShortcutsForCurrentContent()) {
            item.clusterExplanation?.matchedSignals.orEmpty().filter {
                it.label == SHORTCUT_SCANNED_SIGNAL_LABEL || it.label == SHORTCUT_ACTION_SIGNAL_LABEL
            }
        } else {
            emptyList()
        }

        var updatedItem = item.copy(
            spaceId = assignedSpaceId,
            clusterExplanation = ClusterExplanation(
                matchedSignals = matchedSignals.distinctBy { "${it.label}:${it.detail}" } + existingShortcutSignals,
                similarityScore = bestMatchedScore,
                decisionMethod = decisionMethod ?: DecisionMethod.AGENT_JUDGMENT
            )
        )

        if (!updatedItem.hasScannedShortcutsForCurrentContent() && suggestSpaceActionsTool != null && itemText.isNotBlank()) {
            val spaceTitle = spaceRepo.getById(assignedSpaceId)?.name ?: "Space"
            val itemActions = runCatching {
                suggestSpaceActionsTool.execute(
                    SuggestSpaceActionsInput(
                        spaceName = spaceTitle,
                        itemSnippets = listOf(itemText)
                    )
                ).actions
            }.getOrDefault(emptyList())
            updatedItem = updatedItem.withPersistedShortcuts(itemActions)
        }

        itemRepo.update(updatedItem)
        vectorStore.storeEmbedding(item.id, embedding, assignedSpaceId)

        val targetSpace = spaceRepo.getById(assignedSpaceId)
        if (targetSpace != null) {
            val count = itemRepo.getBySpaceId(assignedSpaceId).size
            spaceRepo.update(targetSpace.copy(itemCount = if (count > 0) count else 1))
        }
    }

    private suspend fun appendSharedSignals(
        spaceId: SpaceId,
        itemDates: Set<String>,
        itemEntities: Set<String>,
        matchedSignals: MutableList<MatchedSignal>
    ) {
        val existingItems = itemRepo.getBySpaceId(spaceId)
        val existingSignals = existingItems.flatMap { it.clusterExplanation?.matchedSignals.orEmpty() }
        val sharedDate = existingSignals.firstOrNull { it.label == "Date" && it.detail.lowercase() in itemDates }
        val sharedEntity = existingSignals.firstOrNull { ex ->
            ex.label == "Entity" && itemEntities.any { ent ->
                val exLower = ex.detail.lowercase()
                exLower == ent || (ent.length >= 4 && exLower.length >= 4 && (exLower.contains(ent) || ent.contains(exLower)))
            }
        }
        if (sharedDate != null) {
            matchedSignals.add(0, MatchedSignal("Shared Date", sharedDate.detail))
        }
        if (sharedEntity != null) {
            matchedSignals.add(0, MatchedSignal("Shared Entity", sharedEntity.detail))
        }
    }

    internal fun isMeaningfulCategoryName(name: String): Boolean {
        val trimmed = name.trim()
        if (trimmed.length < 2) return false
        val lower = trimmed.lowercase()
        if (lower in setOf("none", "null", "n/a", "unsorted", "unknown")) return false

        val letters = lower.filter { it.isLetter() }
        if (letters.length < 2) return false

        // Reject periodic/repeated gibberish like "wedfwedf", "asdfasdf", "ababab"
        if (letters.length >= 4 && (letters + letters).indexOf(letters, 1) < letters.length) {
            return false
        }

        // Reject single-word keyboard mashes or vowel-less gibberish
        if (!trimmed.contains(' ')) {
            val keyboardRows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm", "poiuytrewq", "lkjhgfdsa", "mnbvcxz")
            if (letters.length >= 4) {
                for (i in 0..letters.length - 4) {
                    val sub = letters.substring(i, i + 4)
                    if (keyboardRows.any { it.contains(sub) }) return false
                }
            }
            val vowels = letters.count { it in "aeiouy" }
            if (letters.length >= 5 && vowels == 0) return false
            var consecutiveConsonants = 0
            for (ch in letters) {
                if (ch !in "aeiouy") {
                    consecutiveConsonants++
                    if (consecutiveConsonants >= 5) return false
                } else {
                    consecutiveConsonants = 0
                }
            }
        }

        return true
    }

    private fun deriveSpaceName(text: String, signals: List<MatchedSignal>): String {
        val entities = signals.filter { it.label == "Entity" }.map { it.detail }
        if (entities.size >= 2) return "${entities[0]} & ${entities[1]}".take(28)
        if (entities.size == 1) return entities[0].take(28)
        val firstLine = text.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
        val words = buildList {
            val sb = StringBuilder()
            for (ch in firstLine) {
                if (ch.isWhitespace()) {
                    if (sb.isNotEmpty()) {
                        add(sb.toString())
                        sb.setLength(0)
                    }
                } else {
                    sb.append(ch)
                }
            }
            if (sb.isNotEmpty()) add(sb.toString())
        }
            .filter { it.any { c -> c.isLetterOrDigit() } }
            .take(3)
            .joinToString(" ") { it.trim(',', '.', ':', ';', '#', '*', '"') }
        return if (words.isNotBlank()) words.take(28) else "New Space"
    }
}
