package com.bhaskar.tangle.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bhaskar.tangle.presentation.theme.TangleTheme
import kotlin.math.roundToInt

/**
 * 20-dot confidence meter:
 * - Replaces raw percentages with calibrated human labels:
 *   "Strong match" (>= 75%), "Likely match" (>= 50%), "Weak match" (< 50%)
 * - Inactive dots use `meterOff` (WCAG 3:1 non-text compliant)
 */
@Composable
fun DotMeter(
    score: Float,
    modifier: Modifier = Modifier,
    totalDots: Int = 20,
    dotHeight: Dp = 10.dp,
    activeColor: Color = TangleTheme.colors.ink,
    inactiveColor: Color = TangleTheme.colors.meterOff,
    showLabel: Boolean = true
) {
    val clampedScore = score.coerceIn(0f, 1f)
    val activeDots = (clampedScore * totalDots).roundToInt()
    val percentage = (clampedScore * 100).roundToInt()

    val label = when {
        clampedScore >= 0.75f -> "Strong match"
        clampedScore >= 0.50f -> "Likely match"
        else -> "Weak match"
    }

    Column(
        modifier = modifier.semantics {
            stateDescription = "$label, $percentage percent"
        },
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (showLabel) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = TangleTheme.typography.caption,
                    color = TangleTheme.colors.ink2
                )
                Text(
                    text = "$percentage%",
                    style = TangleTheme.typography.diag,
                    color = TangleTheme.colors.ink3
                )
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(dotHeight)
        ) {
            val radius = 2.5.dp.toPx()
            val step = if (totalDots > 1) (size.width - 2 * radius) / (totalDots - 1) else 0f
            val centerY = size.height / 2f

            for (i in 0 until totalDots) {
                val cx = radius + i * step
                val isActive = i < activeDots
                drawCircle(
                    color = if (isActive) activeColor else inactiveColor,
                    radius = radius,
                    center = Offset(cx, centerY)
                )
            }
        }
    }
}

@Preview
@Composable
fun DotMeterPreview() {
    TangleTheme(darkTheme = false) {
        DotMeter(score = 0.85f)
    }
}

@Preview
@Composable
fun DotMeterDarkPreview() {
    TangleTheme(darkTheme = true) {
        DotMeter(score = 0.42f)
    }
}

@Preview
@Composable
fun DotMeterLikelyMatchPreview() {
    TangleTheme(darkTheme = false) {
        DotMeter(score = 0.62f)
    }
}

@Preview
@Composable
fun DotMeterNoLabelPreview() {
    TangleTheme(darkTheme = false) {
        DotMeter(
            score = 0.75f,
            showLabel = false
        )
    }
}
