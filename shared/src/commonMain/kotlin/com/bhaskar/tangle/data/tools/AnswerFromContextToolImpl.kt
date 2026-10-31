package com.bhaskar.tangle.data.tools

import com.bhaskar.tangle.domain.tools.AgentTool
import com.bhaskar.tangle.domain.tools.AnswerFromContextInput
import com.bhaskar.tangle.domain.tools.AnswerFromContextOutput
import com.bhaskar.tangle.domain.inference.OnDeviceInferenceClient
import com.bhaskar.tangle.domain.inference.InferenceResult

class AnswerFromContextToolImpl(private val inferenceClient: OnDeviceInferenceClient) : AgentTool<AnswerFromContextInput, AnswerFromContextOutput> {
    override suspend fun execute(input: AnswerFromContextInput): AnswerFromContextOutput {
        if (input.relevantItemTexts.isEmpty()) {
            return AnswerFromContextOutput("There are no notes in this Space yet.")
        }
        val texts = input.relevantItemTexts.joinToString("\n\n")
        val rawQuestion = input.question.trim()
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

        val historySection = if (recentHistory.isNotEmpty()) {
            "\nRecent Chat:\n${recentHistory.joinToString("\n")}\n"
        } else {
            ""
        }

        val prompt = """
            You are an intelligent assistant for this Space. Prioritize the Space Notes for personal details (flights, hotels, dates, prices, IDs), and combine those details with your own general world knowledge (geography, landmarks, concepts, recommendations) when answering. Give a direct, helpful answer in 1 to 3 sentences.
            
            Space Notes:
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
                    val snippets = input.relevantItemTexts.take(3).joinToString("\n• ", prefix = "• ") {
                        it.replace("\n", " ").take(180)
                    }
                    AnswerFromContextOutput("Matched from this Space:\n$snippets\n\n(Note: ${result.reason})")
                }
            }
            is InferenceResult.Error -> AnswerFromContextOutput("Error: ${result.cause.message ?: "Inference failed"}")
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
