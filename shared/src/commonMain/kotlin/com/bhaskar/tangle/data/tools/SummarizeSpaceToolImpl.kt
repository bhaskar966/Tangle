package com.bhaskar.tangle.data.tools

import com.bhaskar.tangle.domain.inference.InferenceResult
import com.bhaskar.tangle.domain.inference.OnDeviceInferenceClient
import com.bhaskar.tangle.domain.tools.AgentTool
import com.bhaskar.tangle.domain.tools.SummarizeSpaceInput
import com.bhaskar.tangle.domain.tools.SummarizeSpaceOutput

class SummarizeSpaceToolImpl(
    private val inferenceClient: OnDeviceInferenceClient
) : AgentTool<SummarizeSpaceInput, SummarizeSpaceOutput> {

    override suspend fun execute(input: SummarizeSpaceInput): SummarizeSpaceOutput {
        val cleanedNotes = input.itemSummaries
            .map { cleanRawNoteForNaming(it) }
            .filter { it.isNotBlank() }
            .joinToString("\n")
            .take(420)

        if (cleanedNotes.isBlank()) return SummarizeSpaceOutput("")

        val prompt = """
            Write a concise, specific 2 to 3 word topic category title for the note below.
            Rules:
            - Use a 2 to 3 word Title Case noun phrase naming the topic (not a full sentence, not a URL, not column headers).
            - Reply with ONLY the 2 to 3 word category title, no quotes, no markdown, and no explanation.

            Examples:
            Note: LOT Polish Airlines Flight LO3923 WAW to KRK PNR KC2027X Seat 14A
            Title: Travel & Flights

            Note: r/homeautomation: Zigbee motion sensors dropping offline when 2.4GHz Wi-Fi runs
            Title: Smart Home Networking

            Note: Quarter | SolarKWh | GridImportKWh | ExportedKWh | NetBillUSD
            Title: Solar Energy Billing

            Note:
            $cleanedNotes

            Title:
        """.trimIndent()

        val result = inferenceClient.runTask(prompt)
        if (result is InferenceResult.Success) {
            val cleaned = result.rawText
                .lineSequence()
                .map {
                    it.trim()
                        .removePrefix("Title:")
                        .removePrefix("TITLE:")
                        .removePrefix("Category:")
                        .removePrefix("CATEGORY:")
                        .trim('*', '#', '-', '"', '\'', '`', '.', ':', ' ')
                }
                .firstOrNull {
                    it.isNotBlank() &&
                        !it.equals("none", ignoreCase = true) &&
                        !it.startsWith("http://", ignoreCase = true) &&
                        !it.startsWith("https://", ignoreCase = true)
                }
                .orEmpty()
            if (cleaned.isNotBlank()) {
                val words = splitWhitespaceWords(cleaned).take(4)
                val trimmedWords = if (words.size >= 3 && words.last().lowercase() in TRAILING_CONNECTOR_WORDS) {
                    words.dropLast(1)
                } else {
                    words
                }
                val finalTitle = trimmedWords.joinToString(" ").take(32).trim()
                if (finalTitle.isNotBlank()) {
                    return SummarizeSpaceOutput(finalTitle)
                }
            }
        }
        return SummarizeSpaceOutput("")
    }

    private fun cleanRawNoteForNaming(raw: String): String {
        return raw.lineSequence()
            .map { it.trim() }
            .filter { line ->
                line.isNotBlank() &&
                    !line.startsWith("Thumbnail Path:", ignoreCase = true) &&
                    !line.startsWith("Thumbnail URL:", ignoreCase = true) &&
                    !line.startsWith("Source URL:", ignoreCase = true)
            }
            .take(5)
            .joinToString("\n")
    }

    private fun splitWhitespaceWords(text: String): List<String> {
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

    private companion object {
        val TRAILING_CONNECTOR_WORDS = setOf("and", "or", "in", "on", "for", "with", "to", "of", "the", "a", "an", "&")
    }
}
