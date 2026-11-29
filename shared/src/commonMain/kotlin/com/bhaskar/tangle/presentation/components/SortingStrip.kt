package com.bhaskar.tangle.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.bhaskar.tangle.presentation.theme.TangleSpring
import com.bhaskar.tangle.presentation.theme.TangleTheme
import kotlin.math.roundToInt

/**
 * Sorting Strip:
 * - Displays active sorting progress with Swiss micro-dot meter or failure status
 * - Only visible while active sorting or review is pending
 */
@Composable
fun SortingStrip(
    visible: Boolean,
    processedCount: Int,
    totalCount: Int,
    modifier: Modifier = Modifier,
    backendLabel: String = "on device",
    failedCount: Int = 0,
    onReviewClick: (() -> Unit)? = null
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically()
    ) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val dotCols = 12
            val targetProgress = if (totalCount > 0) (processedCount.toFloat() / totalCount).coerceIn(0f, 1f) else 0f
            val animatedProgress by animateFloatAsState(
                targetValue = targetProgress,
                animationSpec = TangleSpring.Sort,
                label = "sortingProgress"
            )
            val activeCols = (animatedProgress * dotCols).roundToInt()
            val activeColor = if (failedCount > 0) TangleTheme.colors.danger else TangleTheme.colors.ink
            val inactiveColor = TangleTheme.colors.meterOff

            Canvas(
                modifier = Modifier
                    .width(88.dp)
                    .height(10.dp)
            ) {
                val activeR = 1.85.dp.toPx()
                val inactiveR = 1.15.dp.toPx()
                val step = (size.width - 2 * activeR) / (dotCols - 1)
                val cy = size.height / 2f
                for (i in 0 until dotCols) {
                    val cx = activeR + i * step
                    val isActive = i < activeCols
                    drawCircle(
                        color = if (isActive) activeColor else inactiveColor,
                        radius = if (isActive) activeR else inactiveR,
                        center = Offset(cx, cy)
                    )
                }
            }

            val text = when {
                failedCount > 0 -> "$failedCount couldn't be read · Review"
                processedCount < totalCount -> "Sorting $processedCount of $totalCount · $backendLabel"
                else -> "Sorted · $backendLabel"
            }

            Text(
                text = text,
                style = TangleTheme.typography.caption,
                color = if (failedCount > 0) TangleTheme.colors.danger else TangleTheme.colors.ink2,
                modifier = if (failedCount > 0 && onReviewClick != null) Modifier.clickable(onClick = onReviewClick) else Modifier
            )
        }
    }
}

@Preview
@Composable
fun SortingStripPreview() {
    TangleTheme(darkTheme = false) {
        SortingStrip(
            visible = true,
            processedCount = 3,
            totalCount = 12,
            backendLabel = "on device"
        )
    }
}

@Preview
@Composable
fun SortingStripDarkPreview() {
    TangleTheme(darkTheme = true) {
        SortingStrip(
            visible = true,
            processedCount = 2,
            totalCount = 8,
            failedCount = 2
        )
    }
}

@Preview
@Composable
fun SortingStripCompletedPreview() {
    TangleTheme(darkTheme = false) {
        SortingStrip(
            visible = true,
            processedCount = 12,
            totalCount = 12,
            backendLabel = "on device"
        )
    }
}
