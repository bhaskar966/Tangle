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
        val joined = input.itemSummaries.joinToString("\n")
        val prompt = """
            Write a concise, meaningful 2 to 3 word category title for the following note (for example: Japan Trip, Cloud Server Billing).
            Reply with ONLY the 2-3 word title, no quotes, no markdown, and no extra explanation.

            Note:
            $joined

            Title:
        """.trimIndent()
        val result = inferenceClient.runTask(prompt)
        if (result is InferenceResult.Success) {
            val cleaned = result.rawText
                .lineSequence()
                .map {
                    it.trim()
                        .removePrefix("Title:")
                        .removePrefix("Category:")
                        .trim('*', '#', '-', '"', '\'', '`', '.', ' ')
                }
                .firstOrNull { it.isNotBlank() && !it.equals("none", ignoreCase = true) }
                .orEmpty()
            if (cleaned.isNotBlank()) {
                val words = cleaned.split(Regex("\\s+")).take(4).joinToString(" ")
                return SummarizeSpaceOutput(words.take(32))
            }
        }
        return SummarizeSpaceOutput("")
    }
}
