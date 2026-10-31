package com.bhaskar.tangle.domain.fakes

import com.bhaskar.tangle.domain.tools.AgentTool
import com.bhaskar.tangle.domain.tools.AnswerFromContextInput
import com.bhaskar.tangle.domain.tools.AnswerFromContextOutput

class FakeAnswerFromContextTool(var response: String = "Fake answer") : AgentTool<AnswerFromContextInput, AnswerFromContextOutput> {
    var lastInput: AnswerFromContextInput? = null
    override suspend fun execute(input: AnswerFromContextInput): AnswerFromContextOutput {
        lastInput = input
        return AnswerFromContextOutput(response)
    }
}
