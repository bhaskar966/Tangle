package com.bhaskar.tangle.presentation.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import com.bhaskar.tangle.domain.model.detectedAmount
import com.bhaskar.tangle.domain.model.displayDescription
import com.bhaskar.tangle.domain.model.displayTitle
import com.bhaskar.tangle.domain.model.isDocumentSheet
import com.bhaskar.tangle.domain.model.isSpreadsheet
import com.bhaskar.tangle.domain.model.sourceUri
import com.bhaskar.tangle.domain.network.getLocalDeviceInfo
import com.bhaskar.tangle.domain.platform.ThumbnailBitmapCache
import com.bhaskar.tangle.domain.platform.thumbnailCacheKeyForItem
import com.bhaskar.tangle.presentation.theme.SpacePigment
import com.bhaskar.tangle.presentation.theme.TangleSpring
import com.bhaskar.tangle.presentation.theme.TangleTheme
import com.bhaskar.tangle.presentation.theme.tanglePressScale
import kotlin.time.Instant

private val CARD_SHAPE = RoundedCornerShape(20.dp)

private val IS_DESKTOP_PLATFORM: Boolean by lazy(LazyThreadSafetyMode.PUBLICATION) {
    runCatching { getLocalDeviceInfo().platformName.equals("Desktop", ignoreCase = true) }
        .getOrDefault(false)
}

/**
 * Fragment Card:
 * - Clean type-aware face: pure text notes render directly as editorial text; rich files/images/receipts render thumbnail + title + excerpt
 * - Earned color: unsorted cards have a whisper hairline; sorted cards animate a 3 dp top stripe in the Space's pigment
 * - Tactile press scale and unified context menu (long-press mobile / right-click desktop / overflow button)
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
    val interactionSource = remember { MutableInteractionSource() }

    val thumbKey = thumbnailCacheKeyForItem(item)
    val hasCachedBitmap = remember(thumbKey) { ThumbnailBitmapCache.get(thumbKey) != null }
    val isPureTextNote = !isFailed &&
        item.contentType == ContentType.TEXT &&
        !item.isSpreadsheet &&
        !item.isDocumentSheet &&
        item.sourceUri == null &&
        item.detectedAmount == null &&
        !hasCachedBitmap

    val targetStripeColor = pigment?.fill?.takeIf { item.spaceId != null } ?: Color.Transparent
    val topStripeColor by animateColorAsState(
        targetValue = targetStripeColor,
        animationSpec = TangleSpring.ColorSort,
        label = "fragmentStripe"
    )

    val interactionModifier = if (isDesktop) {
        Modifier
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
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
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick,
            onLongClick = { showContextMenu = true }
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .tanglePressScale(interactionSource, pressedScale = 0.975f)
            .clip(shape)
            .background(TangleTheme.colors.surface)
            .border(
                width = if (isFailed) 1.dp else 0.5.dp,
                color = if (isFailed) TangleTheme.colors.danger.copy(alpha = 0.55f) else TangleTheme.colors.hairline,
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
                if (isFailed) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(TangleTheme.colors.danger.copy(alpha = 0.08f))
                            .padding(horizontal = 10.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = TangleIcons.CircleAlert,
                            contentDescription = null,
                            tint = TangleTheme.colors.danger,
                            modifier = Modifier.size(16.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Couldn't read this",
                                style = TangleTheme.typography.label,
                                color = TangleTheme.colors.danger
                            )
                            Text(
                                text = "Tap to preview or add a note",
                                style = TangleTheme.typography.caption,
                                color = TangleTheme.colors.ink2
                            )
                        }
                    }
                } else if (isPureTextNote) {
                    // Clean editorial note face without duplicating text inside a miniature box
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = cardTitle,
                            style = TangleTheme.typography.title,
                            color = TangleTheme.colors.ink,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        val noteExcerpt = remember(item.extractedText, cardTitle, cardDescription) {
                            val raw = item.extractedText?.trim().orEmpty()
                            val firstLine = raw.lines().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
                            if (raw.isNotBlank() && firstLine == cardTitle) {
                                raw.lines().drop(1).joinToString(" ").trim().ifBlank { cardDescription }
                            } else {
                                cardDescription
                            }
                        }
                        Text(
                            text = noteExcerpt,
                            style = TangleTheme.typography.bodySmall,
                            color = TangleTheme.colors.ink2,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    ItemContentThumbnail(
                        item = item,
                        height = 108.dp,
                        cornerRadius = 12.dp
                    )

                    Text(
                        text = cardTitle,
                        style = TangleTheme.typography.title,
                        color = TangleTheme.colors.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Text(
                        text = cardDescription,
                        style = TangleTheme.typography.bodySmall,
                        color = TangleTheme.colors.ink2,
                        maxLines = 2,
                        minLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Footer: Earned color Space pill (tappable for Why) or Unsorted + Options
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (isSorted && spaceName != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .clip(CircleShape)
                                .then(
                                    if (onWhyClick != null) Modifier.clickable(onClick = onWhyClick)
                                    else Modifier
                                )
                                .padding(vertical = 2.dp, horizontal = 2.dp)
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
                    } else {
                        Text(
                            text = if (isFailed) "Add note" else "Unsorted",
                            style = TangleTheme.typography.caption,
                            color = if (isFailed) TangleTheme.colors.danger else TangleTheme.colors.ink3,
                            modifier = if (isFailed && onEditCaption != null) {
                                Modifier.clickable(onClick = onEditCaption)
                            } else {
                                Modifier
                            }
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable { showContextMenu = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = TangleIcons.MoreHorizontal,
                            contentDescription = "Options",
                            tint = TangleTheme.colors.ink3,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }

        if (showContextMenu) {
            DropdownMenu(
                expanded = true,
                onDismissRequest = { showContextMenu = false },
                containerColor = TangleTheme.colors.surfaceElevated,
                shape = RoundedCornerShape(16.dp)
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
                        text = { Text("Edit note", style = TangleTheme.typography.bodySmall, color = TangleTheme.colors.ink) },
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
