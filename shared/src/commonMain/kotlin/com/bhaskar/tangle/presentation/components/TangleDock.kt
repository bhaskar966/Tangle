package com.bhaskar.tangle.presentation.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import tangle.shared.generated.resources.*
import com.bhaskar.tangle.presentation.theme.dimens
import com.bhaskar.tangle.presentation.theme.TangleSpring
import com.bhaskar.tangle.presentation.theme.TangleTheme

enum class TangleDestination(val label: String, val icon: ImageVector) {
    INBOX("Inbox", TangleIcons.Inbox),
    SEARCH("Search", TangleIcons.Search),
    SPACES("Spaces", TangleIcons.Grid),
    ASK_AI("Chat", TangleIcons.MessageSquare);

    @Composable
    fun localizedLabel(): String = when (this) {
        INBOX -> stringResource(Res.string.nav_inbox)
        SEARCH -> stringResource(Res.string.nav_search)
        SPACES -> stringResource(Res.string.nav_spaces)
        ASK_AI -> stringResource(Res.string.nav_chat)
    }
}

/**
 * Floating Dock:
 * - 64 dp capsule holding 4 labeled destinations: Inbox | Spaces | Search | Ask AI
 * - Active tab = solid ink capsule with onInk text and icon
 * - One-tap recall right into Global Chat ("All Memories") and instant Search
 */
@Composable
fun TangleDock(
    currentDestination: TangleDestination,
    onNavigate: (TangleDestination) -> Unit,
    modifier: Modifier = Modifier,
    onCaptureClick: (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = TangleTheme.dimens.spacing.lg, vertical = TangleTheme.dimens.spacing.md),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Main Nav Dock (Inbox | Spaces | Ask AI)
        Row(
            modifier = Modifier
                .height(TangleTheme.dimens.component.dockHeight)
                .clip(CircleShape)
                .background(TangleTheme.colors.surface)
                .border(1.dp, TangleTheme.colors.hairline, CircleShape)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TangleDestination.entries.forEach { destination ->
                val isSelected = destination == currentDestination
                val pillBg by animateColorAsState(
                    targetValue = if (isSelected) TangleTheme.colors.ink else Color.Transparent,
                    animationSpec = TangleSpring.ColorSnappy,
                    label = "dockPillBg"
                )
                val contentColor by animateColorAsState(
                    targetValue = if (isSelected) TangleTheme.colors.onInk else TangleTheme.colors.ink2,
                    animationSpec = TangleSpring.ColorSnappy,
                    label = "dockContentColor"
                )

                Box(
                    modifier = Modifier
                        .height(52.dp)
                        .clip(CircleShape)
                        .background(pillBg)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Tab,
                            onClick = { onNavigate(destination) }
                        )
                        .padding(horizontal = TangleTheme.dimens.spacing.md),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = destination.icon,
                            contentDescription = destination.localizedLabel(),
                            tint = contentColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = destination.localizedLabel(),
                            style = TangleTheme.typography.label,
                            color = contentColor
                        )
                    }
                }
            }
        }

        // Optional Detached CaptureFab (only if explicitly provided)
        if (onCaptureClick != null) {
            Box(
                modifier = Modifier
                    .padding(start = TangleTheme.dimens.spacing.md)
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(TangleTheme.colors.ink)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onCaptureClick
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = TangleIcons.Plus,
                    contentDescription = stringResource(Res.string.nav_quick_capture),
                    tint = TangleTheme.colors.onInk,
                    modifier = Modifier.size(TangleTheme.dimens.icon.md)
                )
            }
        }
    }
}

@Preview
@Composable
fun TangleDockInboxPreview() {
    TangleTheme(darkTheme = false) {
        TangleDock(
            currentDestination = TangleDestination.INBOX,
            onNavigate = {},
            onCaptureClick = {}
        )
    }
}

@Preview
@Composable
fun TangleDockDarkPreview() {
    TangleTheme(darkTheme = true) {
        TangleDock(
            currentDestination = TangleDestination.SPACES,
            onNavigate = {},
            onCaptureClick = {}
        )
    }
}

@Preview
@Composable
fun TangleDockSearchPreview() {
    TangleTheme(darkTheme = false) {
        TangleDock(
            currentDestination = TangleDestination.SEARCH,
            onNavigate = {}
        )
    }
}

@Preview
@Composable
fun TangleDockChatPreview() {
    TangleTheme(darkTheme = true) {
        TangleDock(
            currentDestination = TangleDestination.ASK_AI,
            onNavigate = {}
        )
    }
}
