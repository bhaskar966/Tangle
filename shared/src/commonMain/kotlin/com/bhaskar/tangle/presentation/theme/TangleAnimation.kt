package com.bhaskar.tangle.presentation.theme

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer

/**
 * Tangle Motion Tokens
 */
object TangleSpring {
    // Every tappable card, tile, pill, or button
    val Press = spring<Float>(
        dampingRatio = 0.6f,
        stiffness = 800f
    )

    // Sheets, nav pill, layout changes
    val Settle = spring<Float>(
        dampingRatio = 1.0f,
        stiffness = 400f
    )

    // An item flying or settling into its Space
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

/**
 * Subtle tactile press compression matching TangleSpring.Press.
 */
@Composable
fun Modifier.tanglePressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.975f
): Modifier {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = TangleSpring.Press,
        label = "tanglePressScale"
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
