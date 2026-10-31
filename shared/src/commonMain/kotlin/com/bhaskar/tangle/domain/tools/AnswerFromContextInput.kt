package com.bhaskar.tangle.domain.tools

data class AnswerFromContextInput(
    val question: String,
    val relevantItemTexts: List<String>,
    val conversationHistory: List<String> = emptyList()
)
