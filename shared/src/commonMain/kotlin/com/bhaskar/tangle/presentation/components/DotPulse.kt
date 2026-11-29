package com.bhaskar.tangle.presentation.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bhaskar.tangle.presentation.theme.TangleTheme
import kotlin.math.sin

/**
 * 3x3 Dot Pulse Matrix:
 * - Calm organic ripple wave (1000 ms loop)
 * - Replaces mechanical spinners with Tangle's tactile dot motif
 */
@Composable
fun DotPulse(
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    dotColor: Color = TangleTheme.colors.ink
) {
    val transition = rememberInfiniteTransition(label = "DotPulse")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * kotlin.math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    Canvas(modifier = modifier.size(size)) {
        val radius = 1.75.dp.toPx()
        val stepX = (this.size.width - 2 * radius) / 2f
        val stepY = (this.size.height - 2 * radius) / 2f

        for (r in 0 until 3) {
            for (c in 0 until 3) {
                val delay = (r + c) * 0.48f
                val wave = ((sin(phase + delay) + 1f) / 2f).coerceIn(0.18f, 1f)
                val cx = radius + c * stepX
                val cy = radius + r * stepY

                drawCircle(
                    color = dotColor.copy(alpha = wave),
                    radius = radius * (0.78f + 0.32f * wave),
                    center = Offset(cx, cy)
                )
            }
        }
    }
}

@Preview
@Composable
fun DotPulsePreview() {
    TangleTheme(darkTheme = false) {
        DotPulse()
    }
}

@Preview
@Composable
fun DotPulseDarkPreview() {
    TangleTheme(darkTheme = true) {
        DotPulse(dotColor = TangleTheme.colors.ink)
    }
}
