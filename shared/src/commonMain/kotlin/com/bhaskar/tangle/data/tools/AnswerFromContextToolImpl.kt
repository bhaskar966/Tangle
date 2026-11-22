package com.bhaskar.tangle.data.tools

import com.bhaskar.tangle.domain.inference.InferenceResult
import com.bhaskar.tangle.domain.inference.OnDeviceInferenceClient
import com.bhaskar.tangle.domain.repository.HybridRetrievalDefaults
import com.bhaskar.tangle.domain.tools.AgentTool
import com.bhaskar.tangle.domain.tools.AnswerFromContextInput
import com.bhaskar.tangle.domain.tools.AnswerFromContextOutput

class AnswerFromContextToolImpl(
    private val inferenceClient: OnDeviceInferenceClient
) : AgentTool<AnswerFromContextInput, AnswerFromContextOutput> {

    override suspend fun execute(input: AnswerFromContextInput): AnswerFromContextOutput {
        if (input.relevantItemTexts.isEmpty()) {
            return AnswerFromContextOutput("There are no notes in this Space yet.")
        }
        val rawQuestion = input.question.trim().take(240)
        if (isConversationalGreeting(rawQuestion)) {
            return AnswerFromContextOutput(
                "Hi! I can help you answer questions about your saved notes in this Space. What would you like to know?"
            )
        }

        val cleanedHistory = sanitizeConversationHistory(input.conversationHistory)
        val lastValidTurn = cleanedHistory.lastOrNull()
        val effectiveQuestion = when {
            isBroadSummaryQuestion(rawQuestion) ->
                "Summarize what these saved notes are about, including the key topics, entities, dates, and details."
            isPronounFollowUpQuestion(rawQuestion) && lastValidTurn != null -> {
                val contextHint = (lastValidTurn.second ?: lastValidTurn.first).take(140)
                "$rawQuestion (regarding: $contextHint)"
            }
            isShortFollowUpFragment(rawQuestion) &&
                lastValidTurn != null &&
                !lastValidTurn.first.equals(rawQuestion, ignoreCase = true) &&
                !isConversationalGreeting(lastValidTurn.first) -> {
                "${lastValidTurn.first} ($rawQuestion)"
            }
            else -> rawQuestion
        }

        // Preserve upstream RRF order when no strong keyword signal overrides it,
        // and filter out zero-keyword items only when strong lexical matches exist.
        val scoredWithIndex = input.relevantItemTexts.mapIndexed { idx, text ->
            Triple(idx, text, HybridRetrievalDefaults.computeKeywordScore(effectiveQuestion, text))
        }
        val hasStrongKeywordHits = scoredWithIndex.any { it.third >= 0.22f }
        val filtered = if (hasStrongKeywordHits) {
            scoredWithIndex.filter { it.third > 0f || it.first == 0 }
        } else {
            scoredWithIndex
        }
        val rankedItemTexts = filtered
            .sortedWith(compareByDescending<Triple<Int, String, Float>> { it.third }.thenBy { it.first })
            .map { it.second }

        // Select salient paragraphs/rows per item (~560 chars/item, up to 2400 chars total) instead of blind take(280)
        val selectedChunks = rankedItemTexts
            .take(5)
            .mapIndexed { idx, itemText ->
                val chunk = selectSalientChunkForItem(itemText, effectiveQuestion, maxChars = 560)
                "[${idx + 1}] $chunk"
            }
        val texts = selectedChunks.joinToString("\n\n").take(2400)

        val historyLines = cleanedHistory.takeLast(2).flatMap { (userQ, assistantA) ->
            buildList {
                add("User: ${collapseWhitespace(userQ).take(120)}")
                if (!assistantA.isNullOrBlank()) {
                    add("Assistant: ${collapseWhitespace(assistantA).take(160)}")
                }
            }
        }
        val historySection = if (historyLines.isNotEmpty()) {
            "\nRecent ChatContext (for resolving pronouns only; always check Saved Notes above for every new question):\n" +
                historyLines.joinToString("\n").take(360) + "\n"
        } else {
            ""
        }

        val prompt = """
            You are an intelligent memory companion answering the user's question from their Saved Notes below.
            Rules:
            - Answer the current Question directly using the Saved Notes below, even if an earlier question in Recent ChatContext could not be answered.
            - Base all personal details (flights, hotels, dates, prices, IDs, receipts, codes, settings, names, quantities, URLs) strictly on the Saved Notes below.
            - Include exact numbers, codes, dates, URLs, and names from the matching note(s) in 1 to 3 concise sentences.
            - If the user asks about a personal detail or record that is NOT present in the Saved Notes below, state clearly: "I couldn't find that in your saved notes." Do not guess or invent missing numbers, codes, or facts.
            - You may use general world knowledge only when the user asks a general geography or landmark question about a destination already mentioned in their notes.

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

    internal fun selectSalientChunkForItem(
        rawItemText: String,
        question: String,
        maxChars: Int = 560
    ): String {
        val cleanLines = rawItemText
            .lineSequence()
            .map { collapseWhitespace(it) }
            .filter { line ->
                line.isNotBlank() &&
                    !line.startsWith("Thumbnail Path:", ignoreCase = true) &&
                    !line.startsWith("Thumbnail URL:", ignoreCase = true)
            }
            .distinct()
            .toList()

        if (cleanLines.isEmpty()) return collapseWhitespace(rawItemText).take(maxChars)

        val fullJoined = cleanLines.joinToString("\n")
        if (fullJoined.length <= maxChars) return fullJoined

        val qLower = question.lowercase()
        val asksForLink = qLower.contains("link") || qLower.contains("url") || qLower.contains("website") || qLower.contains("source")

        // Always keep line 0 (the item title / header), then score remaining lines/blocks by query relevance
        val header = cleanLines.first()
        val remaining = cleanLines.drop(1)
        val scoredIndices = remaining.indices
            .map { idx ->
                val line = remaining[idx]
                val lineScore = HybridRetrievalDefaults.computeKeywordScore(question, line)
                val urlBonus = if (asksForLink && (line.startsWith("Source URL:", ignoreCase = true) || line.contains("http://") || line.contains("https://"))) {
                    0.75f
                } else {
                    0f
                }
                // Small position prior so early summary/table header lines break ties
                val positionPrior = (1f / (idx + 2).toFloat()) * 0.05f
                idx to (lineScore + urlBonus + positionPrior)
            }
            .sortedByDescending { it.second }

        val chosenIndices = mutableSetOf<Int>()
        var currentLen = header.length
        for ((idx, _) in scoredIndices) {
            val candidateLen = remaining[idx].length + 1
            if (currentLen + candidateLen <= maxChars) {
                chosenIndices.add(idx)
                currentLen += candidateLen
            } else if (chosenIndices.isEmpty()) {
                chosenIndices.add(idx)
                break
            }
        }

        val orderedLines = buildList {
            add(header)
            for (idx in remaining.indices) {
                if (idx in chosenIndices) {
                    add(remaining[idx])
                }
            }
        }
        return orderedLines.joinToString("\n").take(maxChars)
    }

    internal fun extractMatchingSnippets(relevantTexts: List<String>, question: String): String {
        val snippets = relevantTexts.take(4).mapNotNull { itemText ->
            val cleaned = collapseWhitespace(itemText)
            if (cleaned.isBlank()) return@mapNotNull null
            val sentences = splitSentences(cleaned)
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

    internal fun isConversationalGreeting(question: String): Boolean {
        val cleaned = question.trim().trimEnd('?', '.', '!').lowercase()
        return cleaned in setOf("hi", "hello", "hey", "hi there", "hello there", "good morning", "good evening")
    }

    internal fun isBroadSummaryQuestion(question: String): Boolean {
        val cleaned = question.trim().trimEnd('?', '.', '!').lowercase()
        return cleaned == "what is it about" ||
            cleaned == "what's it about" ||
            cleaned == "what it's about" ||
            cleaned == "whats it about" ||
            cleaned == "what is this about" ||
            cleaned == "what's this about" ||
            cleaned == "what is this space about" ||
            cleaned == "what are these notes about"
    }

    internal fun isPronounFollowUpQuestion(question: String): Boolean {
        val cleaned = question.trim().trimEnd('?', '.', '!').lowercase()
        val words = splitWhitespace(cleaned)
        if (words.isEmpty() || words.size > 7) return false
        val hasPronoun = words.any { it in setOf("it", "its", "that", "this", "there", "they", "them", "their") }
        return hasPronoun && !isBroadSummaryQuestion(question)
    }

    internal fun sanitizeConversationHistory(history: List<String>): List<Pair<String, String?>> {
        val pairs = mutableListOf<Pair<String, String?>>()
        var pendingUser: String? = null
        for (line in history) {
            when {
                line.startsWith("User: ") -> {
                    val u = line.removePrefix("User: ").trim()
                    if (pendingUser != null && !isConversationalGreeting(pendingUser)) {
                        pairs.add(pendingUser to null)
                    }
                    pendingUser = u
                }
                line.startsWith("Assistant: ") -> {
                    val a = line.removePrefix("Assistant: ").trim()
                    val u = pendingUser
                    pendingUser = null
                    if (u != null) {
                        val isAbstentionOrGreeting =
                            isConversationalGreeting(u) ||
                                a.contains("couldn't find that in your saved notes", ignoreCase = true) ||
                                a.contains("couldn't find any information", ignoreCase = true) ||
                                a.startsWith("Hi! I can help you", ignoreCase = true) ||
                                a.startsWith("Error:", ignoreCase = true)
                        if (!isAbstentionOrGreeting) {
                            pairs.add(u to a)
                        }
                    }
                }
            }
        }
        return pairs
    }

    private fun extractTopicAnchor(previousQuestion: String, previousAnswer: String?): String {
        // Prefer the previous answer's key nouns/entities if available, otherwise the previous question
        val source = previousAnswer?.takeIf { it.isNotBlank() } ?: previousQuestion
        return collapseWhitespace(source).take(110)
    }

    internal fun isShortFollowUpFragment(question: String): Boolean {
        val cleaned = question.trim().trimEnd('?', '.', '!').lowercase()
        if (isConversationalGreeting(cleaned) || isBroadSummaryQuestion(cleaned)) return false
        val words = splitWhitespace(cleaned)
        if (words.isEmpty() || words.size > 4) return false
        if (
            cleaned.startsWith("what is ") ||
            cleaned.startsWith("what are ") ||
            cleaned.startsWith("where is ") ||
            cleaned.startsWith("who is ") ||
            cleaned.startsWith("is ")
        ) {
            return false
        }
        // Only treat as an implicit follow-up fragment when it starts with a prepositional/continuation cue
        // or contains a pronoun ("in flight", "in which terminal?", "what about the hotel?", "how much was it?").
        // Self-contained noun queries like "flight number?", "website link", "hotel price?" should NOT be rewritten
        // with the previous turn's failed question!
        return cleaned.startsWith("in ") ||
            cleaned.startsWith("on ") ||
            cleaned.startsWith("for ") ||
            cleaned.startsWith("from ") ||
            cleaned.startsWith("at ") ||
            cleaned.startsWith("by ") ||
            cleaned.startsWith("with ") ||
            cleaned.startsWith("what about ") ||
            cleaned.startsWith("how about ") ||
            cleaned.startsWith("and ") ||
            words.any { it in setOf("it", "its", "that", "this", "there", "they", "them") }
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
        if (beforeMarkers.isEmpty()) return "I couldn't find that in your saved notes."

        val paragraphs = beforeMarkers
            .lines()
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
        val sentences = splitSentences(firstParagraph)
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

    private fun collapseWhitespace(text: String): String {
        val sb = StringBuilder(text.length)
        var lastWasSpace = true
        for (ch in text) {
            if (ch.isWhitespace()) {
                if (!lastWasSpace) {
                    sb.append(' ')
                    lastWasSpace = true
                }
            } else {
                sb.append(ch)
                lastWasSpace = false
            }
        }
        return sb.toString().trim()
    }

    private fun splitWhitespace(text: String): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        for (ch in text) {
            if (ch.isWhitespace()) {
                if (sb.isNotEmpty()) {
                    out.add(sb.toString())
                    sb.setLength(0)
                }
            } else {
                sb.append(ch)
            }
        }
        if (sb.isNotEmpty()) out.add(sb.toString())
        return out
    }

    private fun splitSentences(text: String): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        for (i in text.indices) {
            val ch = text[i]
            sb.append(ch)
            if ((ch == '.' || ch == '!' || ch == '?') &&
                (i + 1 == text.length || text[i + 1].isWhitespace())
            ) {
                val s = sb.toString().trim()
                if (s.isNotEmpty()) out.add(s)
                sb.setLength(0)
            }
        }
        val tail = sb.toString().trim()
        if (tail.isNotEmpty()) out.add(tail)
        return out
    }
}
