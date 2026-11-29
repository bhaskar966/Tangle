package com.bhaskar.tangle.presentation.clusterexplain

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.bhaskar.tangle.domain.model.ClusterExplanation
import com.bhaskar.tangle.domain.model.DecisionMethod
import com.bhaskar.tangle.domain.model.MatchedSignal
import com.bhaskar.tangle.domain.model.visibleProvenanceSignals
import com.bhaskar.tangle.presentation.components.DotMeter
import com.bhaskar.tangle.presentation.components.DotPulse
import com.bhaskar.tangle.presentation.components.WovenProvenanceCanvas
import com.bhaskar.tangle.presentation.theme.TangleTheme
import com.bhaskar.tangle.presentation.theme.dimens
import org.jetbrains.compose.resources.stringResource
import tangle.shared.generated.resources.*

/**
 * Cluster Explainability Sheet:
 * - Unified 28 dp top sheet chrome
 * - Woven Provenance Bézier thread canvas
 * - Human-readable DecisionMethod pills (never raw enum names)
 * - 20-dot DotMeter confidence indicator and clean signal cards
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
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = TangleTheme.colors.surface,
        contentColor = TangleTheme.colors.ink,
        scrimColor = if (TangleTheme.colors.isDark) Color(0x99000000) else Color(0x66141417),
        dragHandle = { BottomSheetDefaults.DragHandle(color = TangleTheme.colors.hairlineStrong) },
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
    val gutter = TangleTheme.dimens.spacing.screenGutter

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = gutter)
            .navigationBarsPadding()
            .padding(bottom = 24.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = stringResource(Res.string.cluster_explain_why_here),
                style = TangleTheme.typography.headline,
                color = TangleTheme.colors.ink
            )
            Text(
                text = stringResource(Res.string.cluster_explain_subtitle),
                style = TangleTheme.typography.caption,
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
                DotPulse(modifier = Modifier.size(32.dp))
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
                WovenProvenanceCanvas(
                    signals = visibleSignals,
                    height = 108.dp
                )

                val meterShape = RoundedCornerShape(16.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(meterShape)
                        .background(TangleTheme.colors.surfaceSunken)
                        .border(0.5.dp, TangleTheme.colors.hairline, meterShape)
                        .padding(14.dp)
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
                                color = TangleTheme.colors.ink2
                            )
                            val humanMethodLabel = when (explanation.decisionMethod) {
                                DecisionMethod.DETERMINISTIC_SIMILARITY -> "Pattern match"
                                DecisionMethod.AGENT_JUDGMENT -> "Tangle judgment"
                                DecisionMethod.USER_MANUAL -> "Moved by you"
                            }
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(TangleTheme.colors.surface)
                                    .border(0.5.dp, TangleTheme.colors.hairline, CircleShape)
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = humanMethodLabel,
                                    style = TangleTheme.typography.caption,
                                    color = TangleTheme.colors.ink
                                )
                            }
                        }

                        if (explanation.similarityScore != null) {
                            DotMeter(
                                score = explanation.similarityScore,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(Res.string.cluster_explain_matched_signals_header),
                        style = TangleTheme.typography.label,
                        color = TangleTheme.colors.ink2
                    )

                    if (visibleSignals.isNotEmpty()) {
                        visibleSignals.forEach { signal ->
                            val signalShape = RoundedCornerShape(14.dp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(signalShape)
                                    .background(TangleTheme.colors.surfaceSunken)
                                    .border(0.5.dp, TangleTheme.colors.hairline, signalShape)
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(TangleTheme.colors.surface)
                                        .border(0.5.dp, TangleTheme.colors.hairline, CircleShape)
                                        .padding(horizontal = 9.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = signal.label,
                                        style = TangleTheme.typography.caption,
                                        color = TangleTheme.colors.ink
                                    )
                                }
                                Text(
                                    text = signal.detail,
                                    style = TangleTheme.typography.bodySmall,
                                    color = TangleTheme.colors.ink2,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    } else {
                        Text(
                            text = stringResource(Res.string.cluster_explain_no_signals),
                            style = TangleTheme.typography.bodySmall,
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
