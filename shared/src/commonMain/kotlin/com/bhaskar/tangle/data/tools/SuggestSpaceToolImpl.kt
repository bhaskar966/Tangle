package com.bhaskar.tangle.data.tools

import com.bhaskar.tangle.domain.tools.AgentTool
import com.bhaskar.tangle.domain.tools.SuggestSpaceInput
import com.bhaskar.tangle.domain.tools.SuggestSpaceOutput
import com.bhaskar.tangle.domain.inference.OnDeviceInferenceClient
import com.bhaskar.tangle.domain.inference.InferenceResult

class SuggestSpaceToolImpl(private val inferenceClient: OnDeviceInferenceClient) : AgentTool<SuggestSpaceInput, SuggestSpaceOutput> {
    override suspend fun execute(input: SuggestSpaceInput): SuggestSpaceOutput {
        if (input.candidateSpaceNames.isEmpty()) {
            return SuggestSpaceOutput(null)
        }
        val candidateNames = input.candidateSpaceNames.joinToString(", ")
        val prompt = """
            Task: Decide if the note clearly belongs to one of the existing categories based on its topic and meaning.
            Rules:
            - Only pick a category if its name is a clear, meaningful topical match for the note.
            - If none of the categories clearly match the note's topic, or if a category name is random/meaningless, you MUST reply with: none
            - Reply with ONLY the exact category name or the single word 'none'. Do not add any other words.
            
            Note: ${input.itemText}
            
            Existing categories: $candidateNames
            
            Answer (exact category name or 'none'):
        """.trimIndent()
        
        val result = inferenceClient.runTask(prompt)
        
        if (result is InferenceResult.Success) {
            val responseText = result.rawText
                .lineSequence()
                .firstOrNull { it.isNotBlank() }
                ?.trim()
                ?.removePrefix("Category:")
                ?.removePrefix("Answer:")
                ?.trim('*', '"', '\'', '`', '.', ' ')
                .orEmpty()
            if (responseText.isEmpty() || responseText.lowercase() == "none") {
                return SuggestSpaceOutput(null)
            }
            
            val match = input.candidateSpaceNames.firstOrNull { it.equals(responseText, ignoreCase = true) }
            if (match != null) {
                return SuggestSpaceOutput(match)
            }
        }
        
        return SuggestSpaceOutput(null)
    }
}
