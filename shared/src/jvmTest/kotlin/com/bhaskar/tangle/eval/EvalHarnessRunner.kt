package com.bhaskar.tangle.eval

import com.bhaskar.tangle.data.parsing.ContentExtractor
import com.bhaskar.tangle.data.parsing.ContentExtractorFactory
import com.bhaskar.tangle.data.parsing.DesktopImageOcrExtractor
import com.bhaskar.tangle.data.parsing.DocxExtractor
import com.bhaskar.tangle.data.parsing.JvmPdfExtractor
import com.bhaskar.tangle.data.parsing.ParsedWebPage
import com.bhaskar.tangle.data.parsing.TextExtractor
import com.bhaskar.tangle.data.parsing.WebLinkExtractor
import com.bhaskar.tangle.data.parsing.WebLinkParser
import com.bhaskar.tangle.data.persistence.EmbeddingDao
import com.bhaskar.tangle.data.persistence.EmbeddingEntity
import com.bhaskar.tangle.data.persistence.InMemoryVectorStoreRepository
import com.bhaskar.tangle.data.tools.AnswerFromContextToolImpl
import com.bhaskar.tangle.data.tools.SuggestSpaceActionsToolImpl
import com.bhaskar.tangle.data.tools.SuggestSpaceToolImpl
import com.bhaskar.tangle.data.tools.SummarizeSpaceToolImpl
import com.bhaskar.tangle.domain.fakes.FakeItemRepository
import com.bhaskar.tangle.domain.fakes.FakeSpaceRepository
import com.bhaskar.tangle.domain.inference.DesktopInferenceClient
import com.bhaskar.tangle.domain.inference.EmbeddingTask
import com.bhaskar.tangle.domain.inference.JvmVectorEmbeddingClient
import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.model.ExtractionStatus
import com.bhaskar.tangle.domain.model.GLOBAL_SPACE_ID
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.model.displayDescription
import com.bhaskar.tangle.domain.model.displayTitle
import com.bhaskar.tangle.domain.model.toCleanSpaceNamingView
import com.bhaskar.tangle.domain.repository.HybridRetrievalDefaults
import com.bhaskar.tangle.domain.tools.AgentTool
import com.bhaskar.tangle.domain.tools.SuggestSpaceActionsInput
import com.bhaskar.tangle.domain.tools.SuggestSpaceInput
import com.bhaskar.tangle.domain.tools.SuggestSpaceOutput
import com.bhaskar.tangle.domain.tools.SummarizeSpaceInput
import com.bhaskar.tangle.domain.tools.SummarizeSpaceOutput
import com.bhaskar.tangle.domain.usecase.ClusterItemUseCase
import com.bhaskar.tangle.domain.usecase.ProcessItemUseCase
import com.bhaskar.tangle.domain.usecase.ScopedChatUseCase
import com.bhaskar.tangle.domain.usecase.synthesizeWebTitleAndSummary
import com.bhaskar.tangle.domain.util.getCurrentInstant
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File
import java.time.LocalDate

class InMemoryEmbeddingDao : EmbeddingDao {
    private val map = linkedMapOf<String, EmbeddingEntity>()
    override suspend fun insert(embedding: EmbeddingEntity) {
        map[embedding.itemId] = embedding
    }
    override suspend fun findAll(): List<EmbeddingEntity> = map.values.toList()
    override suspend fun deleteByItemId(itemId: String) {
        map.remove(itemId)
    }
    override suspend fun deleteAll() {
        map.clear()
    }
}

class EvalHarnessRunner(private val config: EvalVariantConfig) {

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
        encodeDefaults = true
    }

    private val prettyJson = Json {
        prettyPrint = true
        encodeDefaults = true
    }

    fun resolveRepoRoot(): File {
        var dir: File? = File(System.getProperty("user.dir")).absoluteFile
        while (dir != null) {
            if (File(dir, "docs/ai/eval/fixtures/golden/items.jsonl").exists()) {
                return dir
            }
            dir = dir.parentFile
        }
        error("Could not locate repo root containing docs/ai/eval/fixtures/golden/items.jsonl from ${System.getProperty("user.dir")}")
    }

    suspend fun run(): File {
        val repoRoot = resolveRepoRoot()
        val evalRoot = File(repoRoot, "docs/ai/eval")
        val goldenDir = File(evalRoot, "fixtures/golden")

        val allItems = readJsonl<GoldenItem>(File(goldenDir, "items.jsonl"))
        val allChat = readJsonl<GoldenChatQuestion>(File(goldenDir, "chat.jsonl"))
        val allClusters = readJsonl<GoldenClusterEntry>(File(goldenDir, "clusters.jsonl"))
        val allRetrieval = readJsonl<GoldenRetrievalQuery>(File(goldenDir, "retrieval.jsonl"))

        val filteredItems = allItems
            .filter { config.splitFilter == "all" || it.split == config.splitFilter }
            .let { if (config.limit != null) it.take(config.limit) else it }
        val filteredItemIds = filteredItems.map { it.id }.toSet()

        val filteredChat = allChat
            .filter { config.splitFilter == "all" || it.split == config.splitFilter }
            .filter { it.goldSupportingItemIds.isEmpty() || it.goldSupportingItemIds.all { id -> id in filteredItemIds } }

        val dateStr = LocalDate.now().toString()
        val runDir = File(evalRoot, "runs/$dateStr-${config.variant}").apply { mkdirs() }

        val desktopClient = DesktopInferenceClient(
            useConversationApi = config.useConversationApi
        )
        check(desktopClient.isAvailable) { "DesktopInferenceClient model not available in ~/.tangle/models!" }
        val loggingClient = LoggingInferenceClient(desktopClient, config.variant)
        val embeddingClient = JvmVectorEmbeddingClient()

        // Snapshot HTML map for zero-network fetching
        val snapshotHtmlByUrl = mutableMapOf<String, String>()
        val rawSizeByItemId = mutableMapOf<String, Int>()
        for (gItem in filteredItems) {
            val file = File(evalRoot, gItem.path)
            check(file.exists()) { "Missing fixture file: ${file.absolutePath}" }
            if (gItem.url != null) {
                val html = file.readText(Charsets.UTF_8)
                snapshotHtmlByUrl[gItem.url] = html
                rawSizeByItemId[gItem.id] = html.length
            } else if (gItem.path.endsWith(".txt") || gItem.path.endsWith(".csv")) {
                rawSizeByItemId[gItem.id] = file.readText(Charsets.UTF_8).length
            } else {
                rawSizeByItemId[gItem.id] = file.length().toInt()
            }
        }

        var currentItem: GoldenItem? = null
        val preSynthesisPages = mutableMapOf<String, ParsedWebPage>()

        val offlineWebLinkExtractor = WebLinkExtractor(
            htmlFetcher = { url -> snapshotHtmlByUrl[url] },
            imageFetcher = { null },
            contentSynthesizer = { page ->
                val active = currentItem
                if (active != null) {
                    preSynthesisPages[active.id] = page
                    loggingClient.withContext("web_title_summary", active.id, active.type, active.split)
                }
                val pair = synthesizeWebTitleAndSummary(loggingClient, page)
                loggingClient.attachParsedOutputToLast(pair?.let { "TITLE: ${it.first} | SUMMARY: ${it.second}" })
                pair
            }
        )

        val textExtractor = TextExtractor(offlineWebLinkExtractor)
        val docxExtractor = DocxExtractor()
        val pdfExtractor = JvmPdfExtractor()
        val imageOcrExtractor = DesktopImageOcrExtractor()

        val extractorFactory = object : ContentExtractorFactory {
            override fun getExtractor(contentType: ContentType): ContentExtractor? = when (contentType) {
                ContentType.TEXT -> textExtractor
                ContentType.DOCX -> docxExtractor
                ContentType.PDF -> pdfExtractor
                ContentType.IMAGE -> imageOcrExtractor
                else -> null
            }
        }

        val itemRepo = FakeItemRepository()
        val spaceRepo = FakeSpaceRepository()
        val vectorStore = InMemoryVectorStoreRepository(InMemoryEmbeddingDao())

        val realSuggestTool = SuggestSpaceToolImpl(loggingClient)
        val realSummarizeTool = SummarizeSpaceToolImpl(loggingClient)

        val trackedSuggestTool = object : AgentTool<SuggestSpaceInput, SuggestSpaceOutput> {
            override suspend fun execute(input: SuggestSpaceInput): SuggestSpaceOutput {
                val active = currentItem
                if (active != null) {
                    loggingClient.withContext("space_match", active.id, active.type, active.split)
                }
                val out = realSuggestTool.execute(input)
                loggingClient.attachParsedOutputToLast(out.suggestedName ?: "none")
                return out
            }
        }

        val trackedSummarizeTool = object : AgentTool<SummarizeSpaceInput, SummarizeSpaceOutput> {
            override suspend fun execute(input: SummarizeSpaceInput): SummarizeSpaceOutput {
                val active = currentItem
                if (active != null) {
                    loggingClient.withContext("space_name", active.id, active.type, active.split)
                }
                val out = realSummarizeTool.execute(input)
                loggingClient.attachParsedOutputToLast(out.description)
                return out
            }
        }

        val clusterUseCase = ClusterItemUseCase(
            vectorStore = vectorStore,
            itemRepo = itemRepo,
            spaceRepo = spaceRepo,
            suggestSpaceTool = trackedSuggestTool,
            summarizeSpaceTool = trackedSummarizeTool
        )

        val processUseCase = ProcessItemUseCase(
            itemRepo = itemRepo,
            contentExtractorFactory = extractorFactory,
            vectorEmbeddingClient = embeddingClient,
            clusterItemUseCase = clusterUseCase,
            peerNetworkController = null,
            inferenceClient = loggingClient,
            webLinkExtractor = offlineWebLinkExtractor
        )

        val stageRecords = mutableListOf<ItemStageRecord>()
        val itemEmbeddings = mutableMapOf<String, FloatArray>()

        // Phase 1: Ingest, extract, synthesize, embed, cluster
        for (gItem in filteredItems) {
            currentItem = gItem
            val file = File(evalRoot, gItem.path)
            val contentType = when {
                gItem.path.endsWith(".pdf") -> ContentType.PDF
                gItem.path.endsWith(".docx") || gItem.path.endsWith(".xlsx") -> ContentType.DOCX
                gItem.path.endsWith(".png") -> ContentType.IMAGE
                else -> ContentType.TEXT
            }
            val rawPath = gItem.url ?: file.absolutePath
            val initialItem = Item(
                id = ItemId(gItem.id),
                contentType = contentType,
                rawStoragePath = rawPath,
                extractedText = if (gItem.url != null && gItem.userNote != null) "${gItem.userNote}\n${gItem.url}" else null,
                extractionStatus = ExtractionStatus.PENDING,
                capturedAt = getCurrentInstant(),
                spaceId = null,
                clusterExplanation = null
            )
            itemRepo.save(initialItem)
            processUseCase.execute(initialItem.id)

            val processed = itemRepo.getById(initialItem.id) ?: initialItem
            val emb = vectorStore.getEmbedding(initialItem.id) ?: FloatArray(0)
            itemEmbeddings[gItem.id] = emb

            val space = processed.spaceId?.let { spaceRepo.getById(it) }
            val prePage = preSynthesisPages[gItem.id]
            val extracted = processed.extractedText.orEmpty()
            val bodyRecall = EvalMetrics.computeBodyRecall(extracted, gItem.goldKeyFacts)
            val dTitle = processed.displayTitle
            val dDesc = processed.displayDescription

            stageRecords.add(
                ItemStageRecord(
                    itemId = gItem.id,
                    type = gItem.type,
                    split = gItem.split,
                    contentType = processed.contentType.name,
                    rawSizeChars = rawSizeByItemId[gItem.id] ?: 0,
                    parsedTitle = prePage?.title,
                    parsedReadableTextLength = prePage?.readableText?.length,
                    parsedReadableText = prePage?.readableText?.take(1200),
                    parsedSummaryHeuristic = prePage?.summary,
                    extractedTextLength = extracted.length,
                    extractedText = extracted.take(2000),
                    extractionStatus = processed.extractionStatus.name,
                    displayTitle = dTitle,
                    displayDescription = dDesc,
                    embeddingDim = emb.size,
                    assignedSpaceId = processed.spaceId?.value,
                    assignedSpaceName = space?.name,
                    clusterDecisionMethod = processed.clusterExplanation?.decisionMethod?.name,
                    bodyRecall = bodyRecall,
                    displayTitleValid = EvalMetrics.isValidTitle(dTitle),
                    extractionFailed = processed.extractionStatus == ExtractionStatus.FAILED || extracted.isBlank()
                )
            )
        }
        currentItem = null

        // Phase 2: Per-item space_name probe across all items so all 8 types have paired space-naming data
        if ("space_name" in config.tasks) {
            for (gItem in filteredItems) {
                val processed = itemRepo.getById(ItemId(gItem.id)) ?: continue
                val namingView = processed.toCleanSpaceNamingView()
                if (namingView.isBlank()) continue
                loggingClient.withContext("space_name_probe", gItem.id, gItem.type, gItem.split)
                val out = realSummarizeTool.execute(SummarizeSpaceInput(listOf(namingView)))
                loggingClient.attachParsedOutputToLast(out.description)
            }
        }

        // Phase 3: Retrieval & Chat
        val retrievalRecords = mutableListOf<RetrievalResultRecord>()
        val chatRecords = mutableListOf<ChatEvalRecord>()
        val answerTool = AnswerFromContextToolImpl(loggingClient)
        val scopedChat = ScopedChatUseCase(vectorStore, itemRepo, answerTool)

        val allPersistedItems = itemRepo.getAll()
        if ("retrieval" in config.tasks || "chat" in config.tasks) {
            for (q in filteredChat) {
                val qEmbedding = embeddingClient.getEmbedding(q.question, EmbeddingTask.SEARCH_QUERY)

                // Mirror ScopedChatUseCase global retrieval ranking for Recall@k / MRR diagnostics
                val vectorMatches = vectorStore.findSimilar(qEmbedding, topK = allPersistedItems.size.coerceAtLeast(10), threshold = 0.0f)
                    .associate { it.itemId to it.score }

                val scored = allPersistedItems.map { item ->
                    val vScore = vectorMatches[item.id] ?: 0f
                    val searchTarget = item.extractedText.orEmpty()
                    val kScore = HybridRetrievalDefaults.computeKeywordScore(q.question, searchTarget)
                    val hybrid = HybridRetrievalDefaults.computeHybridScore(vScore, kScore)
                    Triple(item, hybrid, Pair(kScore, vScore))
                }
                val hasKeywordHits = scored.any { it.third.first > 0.15f }
                val filtered = if (hasKeywordHits) {
                    scored.filterNot { it.third.first == 0f && it.third.second < 0.55f }
                } else {
                    scored
                }
                val ranked = filtered
                    .filter { it.second > 0.04f }
                    .sortedByDescending { it.second }
                    .ifEmpty { filtered.sortedByDescending { it.second } }

                val retrievedIds = ranked.map { it.first.id.value }
                val topScores = ranked.take(5).map { it.second.toDouble() }

                if (q.answerable && q.goldSupportingItemIds.isNotEmpty()) {
                    retrievalRecords.add(
                        RetrievalResultRecord(
                            queryId = q.id,
                            split = q.split,
                            query = q.question,
                            goldItemIds = q.goldSupportingItemIds,
                            retrievedItemIds = retrievedIds.take(10),
                            topScores = topScores,
                            recallAt3 = EvalMetrics.computeRecallAtK(retrievedIds, q.goldSupportingItemIds, 3),
                            recallAt5 = EvalMetrics.computeRecallAtK(retrievedIds, q.goldSupportingItemIds, 5),
                            mrr = EvalMetrics.computeMrr(retrievedIds, q.goldSupportingItemIds)
                        )
                    )
                }

                if ("chat" in config.tasks) {
                    val primaryGoldId = q.goldSupportingItemIds.firstOrNull() ?: "unanswerable"
                    val primaryType = filteredItems.firstOrNull { it.id == primaryGoldId }?.type ?: "UNANSWERABLE"
                    loggingClient.withContext("chat", q.id, primaryType, q.split)
                    val callsBefore = loggingClient.records.size
                    val answer = scopedChat.execute(
                        question = q.question,
                        spaceId = SpaceId(GLOBAL_SPACE_ID),
                        questionEmbedding = qEmbedding,
                        conversationHistory = q.history
                    )
                    val callId = if (loggingClient.records.size > callsBefore) {
                        loggingClient.attachParsedOutputToLast(answer)
                        loggingClient.records.last().callId
                    } else null

                    val snippets = ranked.take(8).mapNotNull { it.first.extractedText?.take(280) }
                    chatRecords.add(
                        ChatEvalRecord(
                            queryId = q.id,
                            split = q.split,
                            question = q.question,
                            answerable = q.answerable,
                            goldSupportingItemIds = q.goldSupportingItemIds,
                            goldAnswer = q.goldAnswer,
                            retrievedContextCount = snippets.size,
                            retrievedContextSnippets = snippets.take(5),
                            localAnswer = answer,
                            callId = callId
                        )
                    )
                }
            }
        }

        // Phase 4: Actions (FunctionGemma) — run last to avoid model RAM thrashing
        val actionRecords = mutableListOf<ActionEvalRecord>()
        if ("actions" in config.tasks) {
            val actionsTool = SuggestSpaceActionsToolImpl(loggingClient)
            val spaces = spaceRepo.getAll()
                .sortedByDescending { sp -> allPersistedItems.count { it.spaceId == sp.id } }
                .take(12)
            for (sp in spaces) {
                val spaceItems = allPersistedItems.filter { it.spaceId == sp.id }
                val snippets = spaceItems.mapNotNull { it.extractedText?.trim()?.takeIf { t -> t.isNotBlank() } }
                if (snippets.isEmpty()) continue
                val firstItem = filteredItems.firstOrNull { it.id == spaceItems.first().id.value }
                loggingClient.withContext("actions", sp.id.value, firstItem?.type ?: "MIXED", firstItem?.split ?: "dev")
                val callsBefore = loggingClient.records.size
                val out = actionsTool.execute(SuggestSpaceActionsInput(sp.name, snippets))
                if (loggingClient.records.size > callsBefore) {
                    loggingClient.attachParsedOutputToLast(
                        out.actions.joinToString("; ") { "${it.actionType}|${it.label}|${it.payload}" }
                    )
                }
                val usedFallback = out.actions.isNotEmpty() && out.actions.all {
                    it.reasoning.contains("deterministic", ignoreCase = true) ||
                        it.reasoning.contains("fallback", ignoreCase = true) ||
                        !it.reasoning.contains("Action LLM", ignoreCase = true)
                }
                val joinedSrc = snippets.joinToString("\n").lowercase()
                val validPayloads = out.actions.count { act ->
                    when (act.actionType.name) {
                        "OPEN_LINK" -> act.payload.startsWith("https://") || act.payload.startsWith("http://")
                        "COPY_VALUE" -> act.payload.length >= 2 && joinedSrc.contains(act.payload.lowercase())
                        else -> act.payload.isNotBlank()
                    }
                }
                actionRecords.add(
                    ActionEvalRecord(
                        spaceId = sp.id.value,
                        spaceName = sp.name,
                        itemIds = spaceItems.map { it.id.value },
                        actionsCount = out.actions.size,
                        actionTypes = out.actions.map { it.actionType.name },
                        actionPayloads = out.actions.map { it.payload },
                        usedDeterministicFallback = usedFallback,
                        validPayloadsCount = validPayloads
                    )
                )
            }
        }

        // Clustering metrics
        val predClusters = stageRecords.associate { it.itemId to (it.assignedSpaceId ?: "UNASSIGNED") }
        val goldClusters = allClusters.filter { it.itemId in predClusters }.associate { it.itemId to it.goldCluster }
        val spaceNames = stageRecords.mapNotNull { it.assignedSpaceName }.distinct()
        val clusteringMetrics = EvalMetrics.computePairwiseClusteringMetrics(predClusters, goldClusters, spaceNames)

        // Write artifacts
        writeJsonl(File(runDir, "outputs.jsonl"), loggingClient.records)
        writeJsonl(File(runDir, "stages.jsonl"), stageRecords)
        writeJsonl(File(runDir, "retrieval_scores.jsonl"), retrievalRecords)
        writeJsonl(File(runDir, "chat_results.jsonl"), chatRecords)
        writeJsonl(File(runDir, "action_results.jsonl"), actionRecords)

        val summaryObj = buildSummaryJson(
            stageRecords = stageRecords,
            callRecords = loggingClient.records,
            retrievalRecords = retrievalRecords,
            chatRecords = chatRecords,
            actionRecords = actionRecords,
            clusteringMetrics = clusteringMetrics
        )
        File(runDir, "summary.json").writeText(prettyJson.encodeToString(JsonObject.serializer(), summaryObj) + "\n")

        println("EvalHarness completed variant=${config.variant} in ${runDir.absolutePath}")
        println(prettyJson.encodeToString(JsonObject.serializer(), summaryObj))
        return runDir
    }

    private fun buildSummaryJson(
        stageRecords: List<ItemStageRecord>,
        callRecords: List<ModelCallRecord>,
        retrievalRecords: List<RetrievalResultRecord>,
        chatRecords: List<ChatEvalRecord>,
        actionRecords: List<ActionEvalRecord>,
        clusteringMetrics: ClusteringMetrics
    ): JsonObject = buildJsonObject {
        put("variant", config.variant)
        put("totalItems", stageRecords.size)
        put("totalModelCalls", callRecords.size)
        put("extractionFailedCount", stageRecords.count { it.extractionFailed })
        put("avgBodyRecall", stageRecords.map { it.bodyRecall }.averageOrZero())
        put("displayTitleValidRate", stageRecords.count { it.displayTitleValid }.toDouble() / stageRecords.size.coerceAtLeast(1))

        val byType = stageRecords.groupBy { it.type }
        put("byType", buildJsonObject {
            for ((type, list) in byType.entries.sortedBy { it.key }) {
                put(type, buildJsonObject {
                    put("count", list.size)
                    put("devCount", list.count { it.split == "dev" })
                    put("holdoutCount", list.count { it.split == "holdout" })
                    put("avgBodyRecall", list.map { it.bodyRecall }.averageOrZero())
                    put("displayTitleValidRate", list.count { it.displayTitleValid }.toDouble() / list.size.coerceAtLeast(1))
                    put("extractionFailedCount", list.count { it.extractionFailed })
                })
            }
        })

        put("retrieval", buildJsonObject {
            put("queryCount", retrievalRecords.size)
            put("recallAt3", retrievalRecords.map { it.recallAt3 }.averageOrZero())
            put("recallAt5", retrievalRecords.map { it.recallAt5 }.averageOrZero())
            put("mrr", retrievalRecords.map { it.mrr }.averageOrZero())
        })

        put("clustering", buildJsonObject {
            put("pairwisePrecision", clusteringMetrics.pairwisePrecision)
            put("pairwiseRecall", clusteringMetrics.pairwiseRecall)
            put("pairwiseF1", clusteringMetrics.pairwiseF1)
            put("predictedSpaces", clusteringMetrics.predictedClusterCount)
            put("goldSpaces", clusteringMetrics.goldClusterCount)
            put("validSpaceNameRate", clusteringMetrics.validSpaceNameRate)
        })

        put("actions", buildJsonObject {
            put("spacesEvaluated", actionRecords.size)
            put("totalActions", actionRecords.sumOf { it.actionsCount })
            put("fallbackRate", if (actionRecords.isEmpty()) 0.0 else actionRecords.count { it.usedDeterministicFallback }.toDouble() / actionRecords.size)
            val totalAct = actionRecords.sumOf { it.actionsCount }
            put("payloadValidityRate", if (totalAct == 0) 0.0 else actionRecords.sumOf { it.validPayloadsCount }.toDouble() / totalAct)
        })

        put("callsByTask", buildJsonObject {
            for ((task, calls) in callRecords.groupBy { it.task }.entries.sortedBy { it.key }) {
                val latencies = calls.map { it.latencyMs }
                put(task, buildJsonObject {
                    put("count", calls.size)
                    put("p50LatencyMs", EvalMetrics.percentile(latencies, 0.50))
                    put("p95LatencyMs", EvalMetrics.percentile(latencies, 0.95))
                    put("truncationOrTimeoutRate", calls.count { it.truncatedOrTimeout }.toDouble() / calls.size.coerceAtLeast(1))
                    put("emptyOutputRate", calls.count { it.rawOutput.isBlank() }.toDouble() / calls.size.coerceAtLeast(1))
                })
            }
        })

        put("chatCount", chatRecords.size)
    }

    private fun List<Double>.averageOrZero(): Double = if (isEmpty()) 0.0 else sum() / size

    private inline fun <reified T> readJsonl(file: File): List<T> {
        return file.readLines(Charsets.UTF_8)
            .filter { it.isNotBlank() }
            .map { json.decodeFromString<T>(it) }
    }

    private inline fun <reified T> writeJsonl(file: File, items: List<T>) {
        val content = items.joinToString("\n") { json.encodeToString(it) }
        file.writeText(if (content.isEmpty()) "" else "$content\n", Charsets.UTF_8)
    }
}
