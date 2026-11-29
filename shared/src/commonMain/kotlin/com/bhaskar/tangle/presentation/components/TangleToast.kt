package com.bhaskar.tangle.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.bhaskar.tangle.presentation.theme.TangleTheme

/**
 * Tangle Toast:
 * - 44 dp capsule, solid ink fill with onInk text and crisp floating shadow
 */
@Composable
fun TangleToast(
    message: String,
    visible: Boolean,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    val shadowColor = if (TangleTheme.colors.isDark) Color.Black.copy(alpha = 0.5f) else Color(0x22141417)

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .height(44.dp)
                .shadow(
                    elevation = 8.dp,
                    shape = CircleShape,
                    ambientColor = shadowColor,
                    spotColor = shadowColor
                )
                .clip(CircleShape)
                .background(TangleTheme.colors.ink)
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = message,
                style = TangleTheme.typography.label,
                color = TangleTheme.colors.onInk
            )

            if (actionLabel != null && onActionClick != null) {
                Text(
                    text = actionLabel,
                    style = TangleTheme.typography.label,
                    color = TangleTheme.colors.onInk.copy(alpha = 0.78f),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onActionClick)
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Preview
@Composable
fun TangleToastPreview() {
    TangleTheme(darkTheme = false) {
        TangleToast(
            message = "Moved to Japan Trip",
            visible = true,
            actionLabel = "Undo",
            onActionClick = {}
        )
    }
}

@Preview
@Composable
fun TangleToastDarkPreview() {
    TangleTheme(darkTheme = true) {
        TangleToast(
            message = "Copied to clipboard",
            visible = true
        )
    }
}
