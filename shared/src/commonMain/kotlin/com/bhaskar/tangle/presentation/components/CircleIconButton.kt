package com.bhaskar.tangle.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bhaskar.tangle.presentation.theme.TangleTheme

/**
 * Standardized circular icon button:
 * - 48 dp touch target on Android/Desktop (44 pt on iOS)
 * - Clean tactile surface with optional hairline border
 */
@Composable
fun CircleIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    iconSize: Dp = 20.dp,
    containerColor: Color = TangleTheme.colors.surface,
    contentColor: Color = TangleTheme.colors.ink,
    borderColor: Color? = TangleTheme.colors.hairline,
    enabled: Boolean = true
) {
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(if (enabled) containerColor else containerColor.copy(alpha = 0.38f))
            .then(
                if (borderColor != null) Modifier.border(1.dp, borderColor, CircleShape)
                else Modifier
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) contentColor else contentColor.copy(alpha = 0.38f),
            modifier = Modifier.size(iconSize)
        )
    }
}

@Preview
@Composable
fun CircleIconButtonPreview() {
    TangleTheme(darkTheme = false) {
        CircleIconButton(
            icon = TangleIcons.Settings,
            contentDescription = "Settings",
            onClick = {}
        )
    }
}

@Preview
@Composable
fun CircleIconButtonDarkPreview() {
    TangleTheme(darkTheme = true) {
        CircleIconButton(
            icon = TangleIcons.Plus,
            contentDescription = "Add",
            containerColor = TangleTheme.colors.ink,
            contentColor = TangleTheme.colors.onInk,
            borderColor = null,
            onClick = {}
        )
    }
}

@Preview
@Composable
fun CircleIconButtonDisabledPreview() {
    TangleTheme(darkTheme = false) {
        CircleIconButton(
            icon = TangleIcons.Settings,
            contentDescription = "Disabled Settings",
            enabled = false,
            onClick = {}
        )
    }
}
