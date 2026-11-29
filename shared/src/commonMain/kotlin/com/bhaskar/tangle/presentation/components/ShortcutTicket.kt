package com.bhaskar.tangle.presentation.components

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.bhaskar.tangle.domain.tools.SpaceAction
import com.bhaskar.tangle.domain.tools.SpaceActionType
import com.bhaskar.tangle.presentation.theme.TangleTheme
import com.bhaskar.tangle.presentation.theme.tanglePressScale

/**
 * Custom Ticket Shape with side perforation notches aligned cleanly at [notchOffsetYRatio]
 * so the dashed perforation line sits between header metadata and primary payload.
 */
class PerforatedTicketShape(
    private val cornerRadius: Float,
    private val notchRadius: Float,
    private val notchOffsetYRatio: Float = 0.36f
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val notchY = size.height * notchOffsetYRatio
        val baseCard = Path().apply {
            addRoundRect(
                RoundRect(
                    left = 0f,
                    top = 0f,
                    right = size.width,
                    bottom = size.height,
                    radiusX = cornerRadius,
                    radiusY = cornerRadius
                )
            )
        }

        val leftNotch = Path().apply {
            addOval(
                Rect(
                    left = -notchRadius,
                    top = notchY - notchRadius,
                    right = notchRadius,
                    bottom = notchY + notchRadius
                )
            )
        }

        val rightNotch = Path().apply {
            addOval(
                Rect(
                    left = size.width - notchRadius,
                    top = notchY - notchRadius,
                    right = size.width + notchRadius,
                    bottom = notchY + notchRadius
                )
            )
        }

        val cutPath = Path.combine(PathOperation.Difference, baseCard, leftNotch)
        val finalPath = Path.combine(PathOperation.Difference, cutPath, rightNotch)
        return Outline.Generic(finalPath)
    }
}

/**
 * Shortcut Action Ticket:
 * - Surface stub with perforated side notches placed cleanly between header row and value
 * - Sentence-case labels with tactile press feedback
 */
@Composable
fun ShortcutTicket(
    action: SpaceAction,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cornerRadiusPx = 16.dp
    val notchRadiusPx = 6.dp
    val notchRatio = 0.35f
    val hairlineColor = TangleTheme.colors.hairlineStrong
    val surfaceColor = TangleTheme.colors.surface
    val interactionSource = remember { MutableInteractionSource() }

    val (actionIcon, defaultActionText) = when (action.actionType) {
        SpaceActionType.OPEN_LINK -> TangleIcons.ExternalLink to "Open link"
        SpaceActionType.REMINDER -> TangleIcons.Calendar to "Add reminder"
        SpaceActionType.COPY_VALUE -> TangleIcons.Copy to "Copy value"
        SpaceActionType.SUM_EXPENSES -> TangleIcons.Receipt to "Total expenses"
        SpaceActionType.SUMMARY_NOTE -> TangleIcons.FileText to "Summary note"
    }

    Box(
        modifier = modifier
            .width(196.dp)
            .height(92.dp)
            .tanglePressScale(interactionSource, pressedScale = 0.965f)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val cr = cornerRadiusPx.toPx()
            val nr = notchRadiusPx.toPx()
            val shape = PerforatedTicketShape(cr, nr, notchRatio)
            val outline = shape.createOutline(size, layoutDirection, this)

            if (outline is Outline.Generic) {
                drawPath(path = outline.path, color = surfaceColor)
                drawPath(path = outline.path, color = hairlineColor, style = Stroke(width = 0.75.dp.toPx()))

                val dashY = size.height * notchRatio
                val dashLength = 3.5.dp.toPx()
                val dashGap = 3.5.dp.toPx()
                var currentX = nr + 6.dp.toPx()
                val maxX = size.width - nr - 6.dp.toPx()
                while (currentX < maxX) {
                    drawLine(
                        color = hairlineColor.copy(alpha = 0.75f),
                        start = Offset(currentX, dashY),
                        end = Offset((currentX + dashLength).coerceAtMost(maxX), dashY),
                        strokeWidth = 0.75.dp.toPx()
                    )
                    currentX += dashLength + dashGap
                }
            }
        }

        Column(
            modifier = Modifier
                .matchParentSize()
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Icon(
                        imageVector = actionIcon,
                        contentDescription = action.label,
                        tint = TangleTheme.colors.ink2,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = action.label,
                        style = TangleTheme.typography.caption,
                        color = TangleTheme.colors.ink2,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            val primaryDisplay = remember(action) {
                when (action.actionType) {
                    SpaceActionType.OPEN_LINK -> {
                        val clean = action.payload
                            .removePrefix("https://")
                            .removePrefix("http://")
                            .removePrefix("www.")
                        clean.takeIf { it.isNotBlank() } ?: defaultActionText
                    }
                    SpaceActionType.REMINDER -> {
                        if (action.payload.isNotBlank()) action.payload else "Set reminder"
                    }
                    else -> action.payload
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = primaryDisplay,
                    style = TangleTheme.typography.title,
                    color = TangleTheme.colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = action.reasoning.ifBlank { defaultActionText },
                    style = TangleTheme.typography.caption,
                    color = TangleTheme.colors.ink3,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Preview
@Composable
fun ShortcutTicketPreview() {
    TangleTheme(darkTheme = false) {
        ShortcutTicket(
            action = SpaceAction(
                label = "Flight PNR",
                actionType = SpaceActionType.COPY_VALUE,
                payload = "NH008",
                reasoning = "Tokyo Narita flight code"
            ),
            onClick = {}
        )
    }
}

@Preview
@Composable
fun ShortcutTicketDarkPreview() {
    TangleTheme(darkTheme = true) {
        ShortcutTicket(
            action = SpaceAction(
                label = "Hotel Expense",
                actionType = SpaceActionType.SUM_EXPENSES,
                payload = "¥48,200",
                reasoning = "Krakow Grand Hotel invoice"
            ),
            onClick = {}
        )
    }
}

@Preview
@Composable
fun ShortcutTicketLinkPreview() {
    TangleTheme(darkTheme = false) {
        ShortcutTicket(
            action = SpaceAction(
                label = "Flight Booking",
                actionType = SpaceActionType.OPEN_LINK,
                payload = "https://airline.com/manage/NH008",
                reasoning = "View boarding pass online"
            ),
            onClick = {}
        )
    }
}

@Preview
@Composable
fun ShortcutTicketReminderPreview() {
    TangleTheme(darkTheme = true) {
        ShortcutTicket(
            action = SpaceAction(
                label = "Checkout Reminder",
                actionType = SpaceActionType.REMINDER,
                payload = "Tomorrow at 11:00 AM",
                reasoning = "Hotel checkout deadline"
            ),
            onClick = {}
        )
    }
}
