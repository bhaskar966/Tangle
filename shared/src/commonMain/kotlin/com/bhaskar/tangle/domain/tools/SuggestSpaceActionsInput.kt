package com.bhaskar.tangle.domain.tools

enum class SpaceActionType { COPY_VALUE, SUM_EXPENSES, REMINDER, OPEN_LINK, SUMMARY_NOTE }

data class SuggestSpaceActionsInput(
    val spaceName: String,
    val itemSnippets: List<String>
)

data class SpaceAction(
    val label: String,
    val actionType: SpaceActionType,
    val payload: String,
    val reasoning: String
)

data class SuggestSpaceActionsOutput(
    val actions: List<SpaceAction>
)
