package com.bhaskar.tangle.domain.fakes

import com.bhaskar.tangle.domain.tools.AgentTool
import com.bhaskar.tangle.domain.tools.SuggestSpaceInput
import com.bhaskar.tangle.domain.tools.SuggestSpaceOutput

class FakeSuggestSpaceTool(var response: String? = null) : AgentTool<SuggestSpaceInput, SuggestSpaceOutput> {
    override suspend fun execute(input: SuggestSpaceInput): SuggestSpaceOutput {
        return SuggestSpaceOutput(response)
    }
}
