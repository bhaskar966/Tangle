package com.bhaskar.tangle.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.model.ExtractionStatus
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.displayDescription
import com.bhaskar.tangle.domain.model.displayTitle
import com.bhaskar.tangle.domain.network.getLocalDeviceInfo
import com.bhaskar.tangle.presentation.theme.SpacePigment
import com.bhaskar.tangle.presentation.theme.TangleTheme
import kotlin.time.Instant

private val CARD_SHAPE = RoundedCornerShape(20.dp)

private val IS_DESKTOP_PLATFORM: Boolean by lazy(LazyThreadSafetyMode.PUBLICATION) {
    runCatching { getLocalDeviceInfo().platformName.equals("Desktop", ignoreCase = true) }
        .getOrDefault(false)
}

/**
 * Fragment Card:
 * - Unified visual card structure: Content-Aware Thumbnail + Title + 2-Line Ellipsed Description + Space Footer
 * - Earned color: unsorted cards have a hairline border; sorted cards gain a 3 dp top edge in the Space's pigment
 * - Mobile: Long-press opens context menu; Desktop: Right-click opens context menu
 */
@Composable
fun FragmentCard(
    item: Item,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    spaceName: String? = null,
    pigment: SpacePigment? = null,
    onWhyClick: (() -> Unit)? = null,
    onEditCaption: (() -> Unit)? = null,
    onMoveToSpace: (() -> Unit)? = null,
    onUncluster: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    isDesktop: Boolean = IS_DESKTOP_PLATFORM
) {
    val isSorted = item.spaceId != null && pigment != null
    val isFailed = item.extractionStatus == ExtractionStatus.FAILED
    val cardTitle = item.displayTitle
    val cardDescription = item.displayDescription
    val shape = CARD_SHAPE
    var showContextMenu by remember { mutableStateOf(false) }

    val topStripeColor = pigment?.fill?.takeIf { item.spaceId != null } ?: Color.Transparent

    val interactionModifier = if (isDesktop) {
        Modifier
            .clickable(onClick = onClick)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                            event.changes.forEach { it.consume() }
                            showContextMenu = true
                        }
                    }
                }
            }
    } else {
        Modifier.combinedClickable(
            onClick = onClick,
            onLongClick = {
                showContextMenu = true
            }
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(TangleTheme.colors.surface)
            .border(
                width = 1.dp,
                color = if (isFailed) TangleTheme.colors.danger.copy(alpha = 0.5f) else TangleTheme.colors.hairline,
                shape = shape
            )
            .then(interactionModifier)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 3 dp earned color top stripe
            if (isSorted) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(topStripeColor)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 1. Rich Content-Aware Thumbnail (Image / Web og:image / Spreadsheet Grid / Document Page / Note)
                ItemContentThumbnail(
                    item = item,
                    height = 108.dp,
                    cornerRadius = 12.dp
                )

                // 2. Crisp Title (1 line with ellipsis)
                Text(
                    text = cardTitle,
                    style = TangleTheme.typography.title,
                    color = TangleTheme.colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                // 3. 2-Liner Ellipsed Description (always visible)
                Text(
                    text = cardDescription,
                    style = TangleTheme.typography.bodySmall,
                    color = TangleTheme.colors.ink2,
                    maxLines = 2,
                    minLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                // 4. Footer: Earned color Space tag + Options
                if (isSorted && spaceName != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(pigment.fill)
                            )
                            Text(
                                text = spaceName,
                                style = TangleTheme.typography.caption,
                                color = TangleTheme.colors.ink2,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            if (onWhyClick != null) {
                                Text(
                                    text = "Why",
                                    style = TangleTheme.typography.diag,
                                    color = TangleTheme.colors.ink3,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable(onClick = onWhyClick)
                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { showContextMenu = true }
                                    .padding(2.dp)
                            ) {
                                Icon(
                                    imageVector = TangleIcons.MoreHorizontal,
                                    contentDescription = "Options",
                                    tint = TangleTheme.colors.ink3,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isFailed) "Needs Caption" else "Unsorted",
                            style = TangleTheme.typography.caption,
                            color = if (isFailed) TangleTheme.colors.danger else TangleTheme.colors.ink3
                        )
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { showContextMenu = true }
                                .padding(2.dp)
                        ) {
                            Icon(
                                imageVector = TangleIcons.MoreHorizontal,
                                contentDescription = "Options",
                                tint = TangleTheme.colors.ink3,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        }

        if (showContextMenu) {
            DropdownMenu(
                expanded = true,
                onDismissRequest = { showContextMenu = false },
                containerColor = TangleTheme.colors.surface
            ) {
                DropdownMenuItem(
                    text = { Text("Open Preview", style = TangleTheme.typography.bodySmall, color = TangleTheme.colors.ink) },
                    onClick = {
                        showContextMenu = false
                        onClick()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Why is this here?", style = TangleTheme.typography.bodySmall, color = TangleTheme.colors.ink) },
                    onClick = {
                        showContextMenu = false
                        (onWhyClick ?: onLongClick).invoke()
                    }
                )
                if (onEditCaption != null) {
                    DropdownMenuItem(
                        text = { Text("Edit Caption / Text", style = TangleTheme.typography.bodySmall, color = TangleTheme.colors.ink) },
                        onClick = {
                            showContextMenu = false
                            onEditCaption()
                        }
                    )
                }
                if (onMoveToSpace != null) {
                    DropdownMenuItem(
                        text = { Text("Move to Space…", style = TangleTheme.typography.bodySmall, color = TangleTheme.colors.ink) },
                        onClick = {
                            showContextMenu = false
                            onMoveToSpace()
                        }
                    )
                }
                if (onUncluster != null && item.spaceId != null) {
                    DropdownMenuItem(
                        text = { Text("Remove from Space", style = TangleTheme.typography.bodySmall, color = TangleTheme.colors.ink2) },
                        onClick = {
                            showContextMenu = false
                            onUncluster()
                        }
                    )
                }
                if (onDelete != null) {
                    HorizontalDivider(color = TangleTheme.colors.hairline)
                    DropdownMenuItem(
                        text = { Text("Delete", style = TangleTheme.typography.bodySmall, color = TangleTheme.colors.danger) },
                        onClick = {
                            showContextMenu = false
                            onDelete()
                        }
                    )
                }
            }
        }
    }
}

@Preview
@Composable
fun FragmentCardPreview() {
    TangleTheme(darkTheme = false) {
        FragmentCard(
            item = Item(
                id = ItemId("item-1"),
                contentType = ContentType.TEXT,
                rawStoragePath = "",
                extractedText = "Total ¥48,200 for Akihabara Electronics tax-free purchases on Nov 18.",
                extractionStatus = ExtractionStatus.SUCCESS,
                capturedAt = Instant.fromEpochMilliseconds(1700000000000L),
                spaceId = null,
                clusterExplanation = null
            ),
            spaceName = "Japan Trip",
            pigment = SpacePigment.TANGERINE,
            onClick = {},
            onLongClick = {}
        )
    }
}

@Preview
@Composable
fun FragmentCardPdfDarkPreview() {
    TangleTheme(darkTheme = true) {
        FragmentCard(
            item = Item(
                id = ItemId("item-2"),
                contentType = ContentType.PDF,
                rawStoragePath = "",
                extractedText = "BOARDING PASS\nPassenger: John Doe\nFlight: NH008 Narita to SFO\nDate: Nov 18, 2026",
                extractionStatus = ExtractionStatus.SUCCESS,
                capturedAt = Instant.fromEpochMilliseconds(1700000000000L),
                spaceId = null,
                clusterExplanation = null
            ),
            spaceName = "Japan Trip",
            pigment = SpacePigment.SKY,
            onClick = {},
            onLongClick = {}
        )
    }
}

@Preview
@Composable
fun FragmentCardSpreadsheetPreview() {
    TangleTheme(darkTheme = false) {
        FragmentCard(
            item = Item(
                id = ItemId("item-3"),
                contentType = ContentType.TEXT,
                rawStoragePath = "financials.xlsx",
                extractedText = "Revenue\tExpenses\tProfit\n$100,000\t$65,000\t$35,000",
                extractionStatus = ExtractionStatus.SUCCESS,
                capturedAt = Instant.fromEpochMilliseconds(1700000000000L),
                spaceId = null,
                clusterExplanation = null
            ),
            spaceName = "Finances",
            pigment = SpacePigment.MINT,
            onClick = {},
            onLongClick = {}
        )
    }
}
