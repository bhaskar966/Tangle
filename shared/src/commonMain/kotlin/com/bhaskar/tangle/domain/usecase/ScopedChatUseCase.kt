package com.bhaskar.tangle.domain.usecase

import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.repository.ItemRepository
import com.bhaskar.tangle.domain.repository.VectorStoreRepository
import com.bhaskar.tangle.domain.tools.AgentTool
import com.bhaskar.tangle.domain.tools.AnswerFromContextInput
import com.bhaskar.tangle.domain.tools.AnswerFromContextOutput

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
        val similar = vectorStore.findSimilarWithinSpace(questionEmbedding, spaceId, topK = 10)
        val rankedTexts = similar.mapNotNull {
            itemRepo.getById(it.itemId)?.extractedText
        }
        val allSpaceTexts = itemRepo.getBySpaceId(spaceId).mapNotNull { it.extractedText }
        val relevantTexts = (rankedTexts + allSpaceTexts).distinct().take(10)
        val output = answerTool.execute(AnswerFromContextInput(question, relevantTexts, conversationHistory))
        return output.answer
    }
}
