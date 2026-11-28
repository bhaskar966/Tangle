package com.bhaskar.tangle.presentation.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextOverflow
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
    ASK_AI("Chat", TangleIcons.SparkleChat);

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
 * - Capsule bar holding 3 primary destinations: Inbox | Search | Spaces
 * - Responsive tab layout: Column on narrow screens, Row on wider screens
 * - Detached circular Chat button floating to the right of the bar
 */
@Composable
fun TangleDock(
    currentDestination: TangleDestination,
    onNavigate: (TangleDestination) -> Unit,
    modifier: Modifier = Modifier,
    onCaptureClick: (() -> Unit)? = null
) {
    val barDestinations = remember {
        listOf(
            TangleDestination.INBOX,
            TangleDestination.SEARCH,
            TangleDestination.SPACES
        )
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 36.dp, end = 36.dp, bottom = 40.dp),
        contentAlignment = Alignment.Center
    ) {
        val chatButtonSize = 58.dp
        val dockGap = 12.dp
        val extraCaptureSpace = if (onCaptureClick != null) chatButtonSize + dockGap else 0.dp
        val barAvailableWidth = maxWidth - chatButtonSize - dockGap - extraCaptureSpace
        val useRowLayout = barAvailableWidth >= 312.dp
        val barHeight = if (useRowLayout) 56.dp else 60.dp

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 492.dp),
            horizontalArrangement = Arrangement.spacedBy(dockGap),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Main Nav Bar (Inbox | Search | Spaces)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(barHeight)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(TangleTheme.colors.surface)
                    .border(1.dp, TangleTheme.colors.hairline, RoundedCornerShape(percent = 50))
                    .padding(5.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                barDestinations.forEach { destination ->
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
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(percent = 50))
                            .background(pillBg)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Tab,
                                onClick = { onNavigate(destination) }
                            )
                            .padding(horizontal = if (useRowLayout) 12.dp else 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (useRowLayout) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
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
                                    color = contentColor,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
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
                                    color = contentColor,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Detached Floating Chat Action Button
            Box(
                modifier = Modifier
                    .size(chatButtonSize)
                    .clip(CircleShape)
                    .background(TangleTheme.colors.ink)
                    .border(1.dp, TangleTheme.colors.hairline, CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = { onNavigate(TangleDestination.ASK_AI) }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = TangleDestination.ASK_AI.icon,
                    contentDescription = TangleDestination.ASK_AI.localizedLabel(),
                    tint = TangleTheme.colors.onInk,
                    modifier = Modifier.size(22.dp)
                )
            }

            // Optional Detached CaptureFab (only if explicitly provided)
            if (onCaptureClick != null) {
                Box(
                    modifier = Modifier
                        .size(chatButtonSize)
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
}

@Preview(widthDp = 360)
@Composable
fun TangleDockInboxPreview() {
    TangleTheme(darkTheme = false) {
        TangleDock(
            currentDestination = TangleDestination.INBOX,
            onNavigate = {}
        )
    }
}

@Preview(widthDp = 360)
@Composable
fun TangleDockDarkPreview() {
    TangleTheme(darkTheme = true) {
        TangleDock(
            currentDestination = TangleDestination.SPACES,
            onNavigate = {}
        )
    }
}

@Preview(widthDp = 540)
@Composable
fun TangleDockWideSearchPreview() {
    TangleTheme(darkTheme = false) {
        TangleDock(
            currentDestination = TangleDestination.SEARCH,
            onNavigate = {}
        )
    }
}

@Preview(widthDp = 540)
@Composable
fun TangleDockWideDarkPreview() {
    TangleTheme(darkTheme = true) {
        TangleDock(
            currentDestination = TangleDestination.INBOX,
            onNavigate = {}
        )
    }
}
