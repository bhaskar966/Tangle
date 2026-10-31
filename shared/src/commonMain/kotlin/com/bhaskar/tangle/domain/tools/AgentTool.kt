package com.bhaskar.tangle.domain.tools

interface AgentTool<Input, Output> {
    suspend fun execute(input: Input): Output
}
