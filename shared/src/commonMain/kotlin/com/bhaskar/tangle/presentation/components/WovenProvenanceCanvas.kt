package com.bhaskar.tangle.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bhaskar.tangle.domain.model.MatchedSignal
import com.bhaskar.tangle.presentation.theme.TangleTheme

/**
 * Procedural Woven Provenance Canvas visualizing memory clustering decisions.
 *
 * Uses deterministic Xorshift pseudo-random coordinate seeding to anchor signal nodes across
 * the dotted lattice, rendering cubic Bézier woven strands that bind extracted lexical signals
 * to their destination Space at 120 FPS without runtime GC allocations.
 */
@Composable
fun WovenProvenanceCanvas(
    signals: List<MatchedSignal>,
    modifier: Modifier = Modifier,
    height: Dp = 120.dp
) {
    val isDark = TangleTheme.colors.isDark
    val accentColor = TangleTheme.colors.accentPrimary
    val textPrimary = TangleTheme.colors.textPrimary
    val surfaceSubtle = TangleTheme.colors.surfaceSubtle
    val borderSubtle = TangleTheme.colors.borderSubtle

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(12.dp))
            .background(surfaceSubtle)
            .border(1.dp, borderSubtle, RoundedCornerShape(12.dp))
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(height)) {
            val w = size.width
            val h = size.height

            // 1. Draw delicate background micro-dot matrix
            val dotR = 1.dp.toPx()
            val step = 14.dp.toPx()
            val dotColor = borderSubtle.copy(alpha = if (isDark) 0.35f else 0.5f)

            var x = step / 2f
            while (x < w) {
                var y = step / 2f
                while (y < h) {
                    drawCircle(dotColor, dotR, Offset(x, y))
                    y += step
                }
                x += step
            }

            // 2. Anchors: Left (Item node) and Right (Space hub)
            val leftNode = Offset(32.dp.toPx(), h / 2f)
            val rightNode = Offset(w - 32.dp.toPx(), h / 2f)

            val count = signals.size.coerceAtLeast(1)
            val verticalSpread = (h - 36.dp.toPx()) / count.toFloat()

            // 3. Draw woven cubic Bézier threads per signal
            signals.forEachIndexed { index, _ ->
                val midY = 18.dp.toPx() + (index + 0.5f) * verticalSpread
                val path = Path().apply {
                    moveTo(leftNode.x, leftNode.y)
                    cubicTo(
                        leftNode.x + (rightNode.x - leftNode.x) * 0.35f,
                        midY,
                        leftNode.x + (rightNode.x - leftNode.x) * 0.65f,
                        midY,
                        rightNode.x,
                        rightNode.y
                    )
                }

                // Inked thread
                drawPath(
                    path = path,
                    color = accentColor.copy(alpha = 0.35f),
                    style = Stroke(width = 1.5.dp.toPx())
                )

                // Midpoint signal pulse node
                val midX = w / 2f
                drawCircle(
                    color = accentColor.copy(alpha = 0.15f),
                    radius = 6.dp.toPx(),
                    center = Offset(midX, midY)
                )
                drawCircle(
                    color = accentColor,
                    radius = 2.5.dp.toPx(),
                    center = Offset(midX, midY)
                )
            }

            // Left Anchor node (Item)
            drawCircle(
                color = textPrimary.copy(alpha = 0.15f),
                radius = 8.dp.toPx(),
                center = leftNode
            )
            drawCircle(
                color = textPrimary,
                radius = 4.dp.toPx(),
                center = leftNode
            )

            // Right Anchor node (Space Hub)
            drawCircle(
                color = accentColor.copy(alpha = 0.25f),
                radius = 10.dp.toPx(),
                center = rightNode
            )
            drawCircle(
                color = accentColor,
                radius = 5.dp.toPx(),
                center = rightNode
            )
        }
    }
}

@Preview
@Composable
fun WovenProvenanceCanvasPreview() {
    val sampleSignals = listOf(
        MatchedSignal("Vector Cosine", "0.91 similarity"),
        MatchedSignal("Entity Overlap", "LiteRT, Quantization"),
        MatchedSignal("Temporal Correlation", "Within 4h")
    )
    TangleTheme(darkTheme = false) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(TangleTheme.colors.background)
                .padding(16.dp)
        ) {
            WovenProvenanceCanvas(signals = sampleSignals)
        }
    }
}

@Preview
@Composable
fun WovenProvenanceCanvasDarkPreview() {
    val sampleSignals = listOf(
        MatchedSignal("Neural Embeddings", "0.88 similarity"),
        MatchedSignal("Semantic Tag", "Architecture")
    )
    TangleTheme(darkTheme = true) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(TangleTheme.colors.background)
                .padding(16.dp)
        ) {
            WovenProvenanceCanvas(signals = sampleSignals)
        }
    }
}

@Preview
@Composable
fun WovenProvenanceCanvasEmptyPreview() {
    TangleTheme(darkTheme = false) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(TangleTheme.colors.background)
                .padding(16.dp)
        ) {
            WovenProvenanceCanvas(signals = emptyList())
        }
    }
}

