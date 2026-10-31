package com.bhaskar.tangle.domain.model

data class ClusterExplanation(
    val matchedSignals: List<MatchedSignal>,
    val similarityScore: Float?,
    val decisionMethod: DecisionMethod
)
