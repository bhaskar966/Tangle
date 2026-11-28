package com.bhaskar.tangle.presentation.clusterexplain

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import tangle.shared.generated.resources.*
import com.bhaskar.tangle.presentation.theme.dimens
import com.bhaskar.tangle.domain.model.ClusterExplanation
import com.bhaskar.tangle.domain.model.DecisionMethod
import com.bhaskar.tangle.domain.model.MatchedSignal
import com.bhaskar.tangle.domain.model.visibleProvenanceSignals
import com.bhaskar.tangle.presentation.components.DotMeter
import com.bhaskar.tangle.presentation.components.DotPulse
import com.bhaskar.tangle.presentation.components.WovenProvenanceCanvas
import com.bhaskar.tangle.presentation.theme.TangleTheme

/**
 * Cluster Explainability Sheet:
 * - Woven Provenance Bézier thread canvas
 * - Decision method badge & 20-dot DotMeter with human match label
 * - Matched signals breakdown in clean surface tiles
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClusterExplainSheet(
    state: ClusterExplainState,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = TangleTheme.colors.surface,
        contentColor = TangleTheme.colors.ink,
        modifier = modifier
    ) {
        ClusterExplainContent(state = state)
    }
}

@Composable
fun ClusterExplainContent(
    state: ClusterExplainState,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = TangleTheme.dimens.spacing.lg)
            .padding(bottom = TangleTheme.dimens.spacing.xxl)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(TangleTheme.dimens.spacing.md)
    ) {
        // Header Title
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(Res.string.cluster_explain_why_here),
                style = TangleTheme.typography.headline,
                color = TangleTheme.colors.ink
            )
            Text(
                text = stringResource(Res.string.cluster_explain_subtitle),
                style = TangleTheme.typography.body,
                color = TangleTheme.colors.ink2
            )
        }

        if (state.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp),
                contentAlignment = Alignment.Center
            ) {
                DotPulse(modifier = Modifier.size(36.dp))
            }
        } else {
            val explanation = state.explanation
            if (explanation == null) {
                Text(
                    text = stringResource(Res.string.cluster_explain_no_explanation),
                    style = TangleTheme.typography.body,
                    color = TangleTheme.colors.ink2
                )
            } else {
                val visibleSignals = explanation.visibleProvenanceSignals()
                // 1. Woven Provenance Bézier Thread Canvas
                WovenProvenanceCanvas(
                    signals = visibleSignals,
                    height = 110.dp
                )

                // 2. Decision Method & 20-Dot Confidence Meter Card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(TangleTheme.dimens.radius.lg))
                        .background(TangleTheme.colors.surfaceSunken)
                        .border(1.dp, TangleTheme.colors.hairline, RoundedCornerShape(TangleTheme.dimens.radius.lg))
                        .padding(TangleTheme.dimens.spacing.md)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(Res.string.cluster_explain_decision_method_header),
                                style = TangleTheme.typography.caption,
                                color = TangleTheme.colors.ink3
                            )
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(TangleTheme.colors.surface)
                                    .border(1.dp, TangleTheme.colors.hairline, CircleShape)
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = explanation.decisionMethod.name,
                                    style = TangleTheme.typography.diag,
                                    color = TangleTheme.colors.ink
                                )
                            }
                        }

                        // 20-Dot Segmented Confidence Meter
                        if (explanation.similarityScore != null) {
                            DotMeter(
                                score = explanation.similarityScore,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                // 3. Matched Signals Breakdown
                Column(verticalArrangement = Arrangement.spacedBy(TangleTheme.dimens.spacing.sm)) {
                    Text(
                        text = stringResource(Res.string.cluster_explain_matched_signals_header),
                        style = TangleTheme.typography.caption,
                        color = TangleTheme.colors.ink3
                    )

                    if (visibleSignals.isNotEmpty()) {
                        visibleSignals.forEach { signal ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(TangleTheme.dimens.radius.md))
                                    .background(TangleTheme.colors.surface)
                                    .border(1.dp, TangleTheme.colors.hairline, RoundedCornerShape(TangleTheme.dimens.radius.md))
                                    .padding(TangleTheme.dimens.spacing.md)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(TangleTheme.colors.surfaceSunken)
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = signal.label,
                                            style = TangleTheme.typography.caption,
                                            color = TangleTheme.colors.ink
                                        )
                                    }
                                    Text(
                                        text = signal.detail,
                                        style = TangleTheme.typography.body,
                                        color = TangleTheme.colors.ink2
                                    )
                                }
                            }
                        }
                    } else {
                        Text(
                            text = stringResource(Res.string.cluster_explain_no_signals),
                            style = TangleTheme.typography.body,
                            color = TangleTheme.colors.ink3
                        )
                    }
                }
            }
        }
    }
}

@Preview
@Composable
fun ClusterExplainContentPreview() {
    val sampleExplanation = ClusterExplanation(
        matchedSignals = listOf(
            MatchedSignal("Vector Cosine", "0.88 similarity"),
            MatchedSignal("Entity Match", "Tokyo, Narita, Flight NH008"),
            MatchedSignal("Date Range", "Nov 14–18, 2026")
        ),
        similarityScore = 0.88f,
        decisionMethod = DecisionMethod.DETERMINISTIC_SIMILARITY
    )
    TangleTheme(darkTheme = false) {
        Surface(color = TangleTheme.colors.surface) {
            ClusterExplainContent(
                state = ClusterExplainState(
                    explanation = sampleExplanation,
                    isLoading = false
                )
            )
        }
    }
}

@Preview
@Composable
fun ClusterExplainContentDarkPreview() {
    val sampleExplanation = ClusterExplanation(
        matchedSignals = listOf(
            MatchedSignal("Agent Reasoning", "Tax-free receipt matching vacation itinerary")
        ),
        similarityScore = 0.74f,
        decisionMethod = DecisionMethod.AGENT_JUDGMENT
    )
    TangleTheme(darkTheme = true) {
        Surface(color = TangleTheme.colors.surface) {
            ClusterExplainContent(
                state = ClusterExplainState(
                    explanation = sampleExplanation,
                    isLoading = false
                )
            )
        }
    }
}

@Preview
@Composable
fun ClusterExplainContentLoadingPreview() {
    TangleTheme(darkTheme = false) {
        Surface(color = TangleTheme.colors.surface) {
            ClusterExplainContent(
                state = ClusterExplainState(
                    explanation = null,
                    isLoading = true
                )
            )
        }
    }
}
