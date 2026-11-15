package com.bhaskar.tangle.presentation.theme

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.Color

/**
 * Tangle Motion Tokens
 */
object TangleSpring {
    // Every tappable card or button (scale 0.97)
    val Press = spring<Float>(
        dampingRatio = 0.6f,
        stiffness = 800f
    )

    // Sheets, nav pill, layout changes
    val Settle = spring<Float>(
        dampingRatio = 1.0f,
        stiffness = 400f
    )

    // An item flying into its Space (signature moment)
    val Sort = spring<Float>(
        dampingRatio = 0.75f,
        stiffness = 200f
    )

    // Color transitions for sorting & highlights
    val ColorSort = spring<Color>(
        dampingRatio = 0.75f,
        stiffness = 200f
    )

    // Dot meters filling (18ms stagger per dot)
    val DotCascade = tween<Float>(
        durationMillis = 220,
        easing = FastOutSlowInEasing
    )

    // Compatibility aliases
    val Snappy = Press
    val ColorSnappy = ColorSort
    val Smooth = Settle
    val Gentle = Sort
}
