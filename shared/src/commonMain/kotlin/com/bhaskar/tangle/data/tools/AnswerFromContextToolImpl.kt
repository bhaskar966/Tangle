package com.bhaskar.tangle.data.tools

import com.bhaskar.tangle.domain.inference.InferenceResult
import com.bhaskar.tangle.domain.inference.OnDeviceInferenceClient
import com.bhaskar.tangle.domain.repository.HybridRetrievalDefaults
import com.bhaskar.tangle.domain.tools.AgentTool
import com.bhaskar.tangle.domain.tools.AnswerFromContextInput
import com.bhaskar.tangle.domain.tools.AnswerFromContextOutput

class AnswerFromContextToolImpl(private val inferenceClient: OnDeviceInferenceClient) : AgentTool<AnswerFromContextInput, AnswerFromContextOutput> {
    override suspend fun execute(input: AnswerFromContextInput): AnswerFromContextOutput {
        if (input.relevantItemTexts.isEmpty()) {
            return AnswerFromContextOutput("There are no notes in this Space yet.")
        }
        val rawQuestion = input.question.trim().take(240)
        val recentHistory = input.conversationHistory.takeLast(4)
        val lastUserQuestion = recentHistory
            .lastOrNull { it.startsWith("User: ") }
            ?.removePrefix("User: ")
            ?.trim()
        val effectiveQuestion = if (
            isShortFollowUpFragment(rawQuestion) &&
            !lastUserQuestion.isNullOrBlank() &&
            !lastUserQuestion.equals(rawQuestion, ignoreCase = true)
        ) {
            "$lastUserQuestion ($rawQuestion)"
        } else {
            rawQuestion
        }

        // Hybrid Re-ranking: sort item texts by keyword & entity match score against the question
        val hasKeywordHits = input.relevantItemTexts.any { HybridRetrievalDefaults.computeKeywordScore(effectiveQuestion, it) > 0.15f }
        val filteredItemTexts = if (hasKeywordHits) {
            input.relevantItemTexts.filter { HybridRetrievalDefaults.computeKeywordScore(effectiveQuestion, it) > 0f }
        } else {
            input.relevantItemTexts
        }
        val rankedItemTexts = filteredItemTexts
            .sortedByDescending { HybridRetrievalDefaults.computeKeywordScore(effectiveQuestion, it) }

        val boundedItemTexts = rankedItemTexts
            .take(5)
            .map { it.trim().replace(Regex("\\s+"), " ").take(280) }
        val texts = boundedItemTexts.joinToString("\n\n").take(1200)

        val historySection = if (recentHistory.isNotEmpty()) {
            val boundedHistory = recentHistory
                .map { it.replace(Regex("\\s+"), " ").take(120) }
                .joinToString("\n")
                .take(320)
            "\nRecent Chat:\n$boundedHistory\n"
        } else {
            ""
        }

        val prompt = """
            You are an intelligent memory companion. Prioritize the Saved Notes and Memories below for personal details (flights, hotels, dates, prices, IDs, receipts, codes), and combine those details with your own general world knowledge (geography, landmarks, concepts, recommendations) when answering. Give a direct, helpful answer in 1 to 3 sentences based on these notes.
            
            Saved Notes:
            $texts
            $historySection
            Question: $effectiveQuestion
            
            Answer:
        """.trimIndent()
        
        val result = inferenceClient.runTask(prompt)
        
        return when (result) {
            is InferenceResult.Success -> AnswerFromContextOutput(cleanAndDeduplicateAnswer(result.rawText))
            is InferenceResult.Unavailable -> {
                if (input.relevantItemTexts.isEmpty()) {
                    AnswerFromContextOutput("No items in this Space match your question. (${result.reason})")
                } else {
                    val snippets = extractMatchingSnippets(input.relevantItemTexts, input.question)
                    AnswerFromContextOutput("Matched from this Space:\n$snippets\n\n(Note: ${result.reason})")
                }
            }
            is InferenceResult.Error -> {
                val snippets = extractMatchingSnippets(input.relevantItemTexts, input.question)
                if (snippets.isNotBlank()) {
                    AnswerFromContextOutput("Matched from this Space:\n$snippets")
                } else {
                    AnswerFromContextOutput("Error: ${result.cause.message ?: "Inference failed"}")
                }
            }
        }
    }

    internal fun extractMatchingSnippets(relevantTexts: List<String>, question: String): String {
        val snippets = relevantTexts.take(4).mapNotNull { itemText ->
            val cleaned = itemText.trim().replace(Regex("\\s+"), " ")
            if (cleaned.isBlank()) return@mapNotNull null
            val sentences = cleaned.split(Regex("(?<=[.!?])\\s+"))
            val scoredSentences = sentences
                .map { s -> s to HybridRetrievalDefaults.computeKeywordScore(question, s) }
                .filter { it.second > 0f }
                .sortedByDescending { it.second }
                .map { it.first }

            val snippet = if (scoredSentences.isNotEmpty()) {
                scoredSentences.joinToString(" ").take(200)
            } else {
                cleaned.take(200)
            }
            snippet.trim()
        }.distinct()

        return if (snippets.isEmpty()) {
            relevantTexts.take(3).joinToString("\n• ", prefix = "• ") {
                it.replace("\n", " ").take(180)
            }
        } else {
            snippets.joinToString("\n• ", prefix = "• ")
        }
    }

    internal fun isShortFollowUpFragment(question: String): Boolean {
        val cleaned = question.trim().trimEnd('?', '.', '!').lowercase()
        val words = cleaned.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty() || words.size > 4) return false
        // Standalone questions starting with "what is/are", "where is/are", "who is", "is there" are complete questions
        if (
            cleaned.startsWith("what is ") ||
            cleaned.startsWith("what are ") ||
            cleaned.startsWith("where is ") ||
            cleaned.startsWith("who is ") ||
            cleaned.startsWith("is ")
        ) {
            return false
        }
        return words.size <= 3 || cleaned.startsWith("in which ") || cleaned.startsWith("what about ")
    }

    internal fun cleanAndDeduplicateAnswer(raw: String): String {
        val beforeMarkers = raw
            .substringBefore("\nQuestion:")
            .substringBefore("\nUser:")
            .substringBefore("\nNotes:")
            .substringBefore("\nSpace Notes:")
            .substringBefore("\nSaved Notes:")
            .substringBefore("\nRecent Chat:")
            .trim()
        if (beforeMarkers.isEmpty()) return "I couldn't find that in this Space's notes."

        val paragraphs = beforeMarkers
            .split(Regex("\\n\\s*\\n|\\r?\\n"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val uniqueParagraphs = mutableListOf<String>()
        for (p in paragraphs) {
            val isDuplicateOrPrefix = uniqueParagraphs.any { existing ->
                existing.equals(p, ignoreCase = true) ||
                    existing.startsWith(p, ignoreCase = true) ||
                    p.startsWith(existing, ignoreCase = true)
            }
            if (!isDuplicateOrPrefix) {
                uniqueParagraphs.add(p)
            }
        }

        val firstParagraph = uniqueParagraphs.firstOrNull() ?: beforeMarkers
        // Also deduplicate repeated sentences within a single paragraph
        val sentences = firstParagraph.split(Regex("(?<=[.!?])\\s+"))
        val uniqueSentences = mutableListOf<String>()
        for (s in sentences) {
            val trimmedSentence = s.trim()
            if (trimmedSentence.isEmpty()) continue
            val alreadySeen = uniqueSentences.any { existing ->
                existing.equals(trimmedSentence, ignoreCase = true) ||
                    (trimmedSentence.length >= 15 && existing.startsWith(trimmedSentence, ignoreCase = true))
            }
            if (!alreadySeen) {
                uniqueSentences.add(trimmedSentence)
            }
        }
        return uniqueSentences.joinToString(" ").ifBlank { firstParagraph }
    }
}
