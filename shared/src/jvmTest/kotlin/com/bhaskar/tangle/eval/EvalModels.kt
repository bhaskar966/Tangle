package com.bhaskar.tangle.eval

import kotlinx.serialization.Serializable

data class EvalVariantConfig(
    val variant: String = "baseline",
    val tasks: Set<String> = ALL_TASKS,
    val splitFilter: String = "all",
    val limit: Int? = null,
    val runEnabled: Boolean = false,
    val useConversationApi: Boolean = true
) {
    companion object {
        val ALL_TASKS = setOf(
            "extract",
            "title",
            "summary",
            "space_name",
            "space_match",
            "chat",
            "retrieval",
            "cluster",
            "actions"
        )

        fun fromSystemProperties(): EvalVariantConfig {
            fun propOrEnv(prop: String, env: String): String? =
                System.getProperty(prop)?.trim()?.takeIf { it.isNotBlank() }
                    ?: System.getenv(env)?.trim()?.takeIf { it.isNotBlank() }

            val variantProp = propOrEnv("eval.variant", "EVAL_VARIANT")
            val runProp = propOrEnv("eval.run", "EVAL_RUN")?.equals("true", ignoreCase = true) == true
            val tasksProp = propOrEnv("eval.tasks", "EVAL_TASKS")
            val tasks = if (tasksProp == null || tasksProp.equals("all", ignoreCase = true)) {
                ALL_TASKS
            } else {
                tasksProp.split(',').map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
            }
            val splitProp = propOrEnv("eval.split", "EVAL_SPLIT")?.lowercase()?.takeIf { it in setOf("all", "dev", "holdout") } ?: "all"
            val limitProp = propOrEnv("eval.limit", "EVAL_LIMIT")?.toIntOrNull()
            val convProp = propOrEnv("eval.conversation", "EVAL_CONVERSATION")?.equals("true", ignoreCase = true)
            val effectiveVariant = variantProp ?: "baseline"
            return EvalVariantConfig(
                variant = effectiveVariant,
                tasks = tasks,
                splitFilter = splitProp,
                limit = limitProp,
                runEnabled = runProp || variantProp != null,
                useConversationApi = convProp ?: (effectiveVariant != "baseline" && effectiveVariant != "main-120")
            )
        }
    }
}

@Serializable
data class GoldenItem(
    val id: String,
    val type: String,
    val split: String,
    val path: String,
    val url: String? = null,
    val userNote: String? = null,
    val goldTitle: String,
    val goldSummary: String,
    val goldTopic: String,
    val goldEntities: List<String> = emptyList(),
    val goldKeyFacts: List<String> = emptyList(),
    val goldCluster: String
)

@Serializable
data class GoldenChatQuestion(
    val id: String,
    val split: String,
    val question: String,
    val history: List<String> = emptyList(),
    val goldAnswer: String,
    val goldSupportingItemIds: List<String> = emptyList(),
    val answerable: Boolean
)

@Serializable
data class GoldenClusterEntry(
    val itemId: String,
    val split: String,
    val type: String,
    val goldCluster: String
)

@Serializable
data class GoldenRetrievalQuery(
    val id: String,
    val split: String,
    val query: String,
    val relevantItemIds: List<String>
)

@Serializable
data class ModelCallRecord(
    val callId: String,
    val task: String,
    val itemId: String,
    val itemType: String,
    val split: String,
    val variant: String,
    val role: String,
    val inputHash: String,
    val renderedPrompt: String,
    val rawOutput: String,
    val parsedOutput: String? = null,
    val latencyMs: Long,
    val promptTokensEst: Int,
    val outputTokensEst: Int,
    val truncatedOrTimeout: Boolean,
    val status: String
)

@Serializable
data class ItemStageRecord(
    val itemId: String,
    val type: String,
    val split: String,
    val contentType: String,
    val rawSizeChars: Int,
    val parsedTitle: String? = null,
    val parsedReadableTextLength: Int? = null,
    val parsedReadableText: String? = null,
    val parsedSummaryHeuristic: String? = null,
    val extractedTextLength: Int,
    val extractedText: String,
    val extractionStatus: String,
    val displayTitle: String,
    val displayDescription: String?,
    val embeddingDim: Int,
    val assignedSpaceId: String?,
    val assignedSpaceName: String?,
    val clusterDecisionMethod: String?,
    val bodyRecall: Double,
    val displayTitleValid: Boolean,
    val extractionFailed: Boolean
)

@Serializable
data class RetrievalResultRecord(
    val queryId: String,
    val split: String,
    val query: String,
    val goldItemIds: List<String>,
    val retrievedItemIds: List<String>,
    val topScores: List<Double>,
    val recallAt3: Double,
    val recallAt5: Double,
    val mrr: Double
)

@Serializable
data class ChatEvalRecord(
    val queryId: String,
    val split: String,
    val question: String,
    val answerable: Boolean,
    val goldSupportingItemIds: List<String>,
    val goldAnswer: String,
    val retrievedContextCount: Int,
    val retrievedContextSnippets: List<String>,
    val localAnswer: String,
    val callId: String? = null
)

@Serializable
data class ActionEvalRecord(
    val spaceId: String,
    val spaceName: String,
    val itemIds: List<String>,
    val actionsCount: Int,
    val actionTypes: List<String>,
    val actionPayloads: List<String>,
    val usedDeterministicFallback: Boolean,
    val validPayloadsCount: Int
)
