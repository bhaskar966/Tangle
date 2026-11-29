package com.bhaskar.tangle.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bhaskar.tangle.presentation.theme.SpacePigment
import com.bhaskar.tangle.presentation.theme.TangleTheme

/**
 * Deterministic Swiss Dot Field:
 * - Exactly one dot per item, laid out row-by-row, left-to-right.
 * - Precision micro-dots: active r = 2.4 dp, inactive r = 1.15 dp.
 * - Single Canvas pass with zero per-frame allocations.
 */
@Composable
fun DotField(
    itemCount: Int,
    modifier: Modifier = Modifier,
    cols: Int = 16,
    rows: Int = 4,
    height: Dp = 44.dp,
    activeDotColor: Color = TangleTheme.colors.inkOnFill,
    inactiveDotColor: Color = activeDotColor.copy(alpha = 0.16f)
) {
    val totalCapacity = cols * rows
    val filledCount = itemCount.coerceIn(0, totalCapacity)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val activeRadius = 2.4.dp.toPx()
        val inactiveRadius = 1.15.dp.toPx()

        val stepX = if (cols > 1) (size.width - 2 * activeRadius) / (cols - 1) else 0f
        val stepY = if (rows > 1) (size.height - 2 * activeRadius) / (rows - 1) else 0f

        var dotIndex = 0
        for (r in 0 until rows) {
            val y = activeRadius + r * stepY
            for (c in 0 until cols) {
                val x = activeRadius + c * stepX
                val isFilled = dotIndex < filledCount
                drawCircle(
                    color = if (isFilled) activeDotColor else inactiveDotColor,
                    radius = if (isFilled) activeRadius else inactiveRadius,
                    center = Offset(x, y)
                )
                dotIndex++
            }
        }
    }
}

@Preview
@Composable
fun DotFieldHeroPreview() {
    TangleTheme(darkTheme = false) {
        DotField(
            itemCount = 8,
            cols = 16,
            rows = 4,
            height = 48.dp,
            activeDotColor = SpacePigment.TANGERINE.fill
        )
    }
}

@Preview
@Composable
fun DotFieldCompactPreview() {
    TangleTheme(darkTheme = true) {
        DotField(
            itemCount = 12,
            cols = 8,
            rows = 4,
            height = 36.dp,
            activeDotColor = SpacePigment.MUSTARD.fill
        )
    }
}

@Preview
@Composable
fun DotFieldEmptyPreview() {
    TangleTheme(darkTheme = false) {
        DotField(
            itemCount = 0,
            cols = 16,
            rows = 4,
            height = 48.dp,
            activeDotColor = SpacePigment.TANGERINE.fill
        )
    }
}

@Preview
@Composable
fun DotFieldFullPreview() {
    TangleTheme(darkTheme = false) {
        DotField(
            itemCount = 64,
            cols = 16,
            rows = 4,
            height = 48.dp,
            activeDotColor = SpacePigment.TANGERINE.fill
        )
    }
}
