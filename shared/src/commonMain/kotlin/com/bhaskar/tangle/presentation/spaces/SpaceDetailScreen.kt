package com.bhaskar.tangle.presentation.spaces

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import tangle.shared.generated.resources.*
import com.bhaskar.tangle.presentation.theme.dimens
import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.model.ExtractionStatus
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.Space
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.model.detectedAmount
import com.bhaskar.tangle.domain.tools.SpaceAction
import com.bhaskar.tangle.domain.tools.SpaceActionType
import com.bhaskar.tangle.presentation.components.CircleIconButton
import com.bhaskar.tangle.presentation.components.DotField
import com.bhaskar.tangle.presentation.components.DotPulse
import com.bhaskar.tangle.presentation.components.FragmentCard
import com.bhaskar.tangle.presentation.components.ShortcutTicket
import com.bhaskar.tangle.presentation.components.TangleIcons
import com.bhaskar.tangle.presentation.preview.MediaPreviewDialog
import com.bhaskar.tangle.presentation.theme.InkOnFill
import com.bhaskar.tangle.presentation.theme.InkOnFill2
import com.bhaskar.tangle.presentation.theme.SpacePigment
import com.bhaskar.tangle.presentation.theme.TangleTheme
import com.bhaskar.tangle.presentation.inbox.MoveOrSplitItemDialog
import androidx.compose.ui.graphics.Color
import com.bhaskar.tangle.presentation.util.ShortcutActionHandler
import com.bhaskar.tangle.presentation.util.createClipEntry
import kotlinx.coroutines.launch
import kotlin.time.Instant

/**
 * Space Detail Screen: "The Page":
 * - Top page header in Space pigment fill (32 dp bottom radius)
 * - Title in display style, tight tracking
 * - Meta chips (Dates, Items, Amounts) derived from data
 * - Shortcuts: Perforated action tickets (ShortcutTicket)
 * - Items: 2-column masonry grid of FragmentCard extending seamlessly to bottom edge
 */
@Composable
fun SpaceDetailScreen(
    state: SpaceDetailState,
    onBack: () -> Unit,
    onChat: () -> Unit,
    onItemLongPress: (ItemId) -> Unit,
    onItemUncluster: (ItemId) -> Unit = {},
    onItemDelete: (ItemId) -> Unit,
    onIntent: (SpaceDetailIntent) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var previewTarget by remember { mutableStateOf<Item?>(null) }
    var moveTarget by remember { mutableStateOf<Item?>(null) }
    var deleteConfirmItem by remember { mutableStateOf<Item?>(null) }
    val clipboard = LocalClipboard.current
    val coroutineScope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current

    val space = state.space
    val pigment = remember(space) { space?.let { SpacePigment.forSpace(it) } ?: SpacePigment.TANGERINE }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(TangleTheme.colors.canvas)
    ) {
        if (state.isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                DotPulse(modifier = Modifier.size(TangleTheme.dimens.component.buttonHeight))
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 0.dp),
                horizontalArrangement = Arrangement.spacedBy(TangleTheme.dimens.spacing.md),
                verticalArrangement = Arrangement.spacedBy(TangleTheme.dimens.spacing.md)
            ) {
                // 1. TOP HEADER SHEET (32 dp bottom radius, full pigment fill)
                item(span = { GridItemSpan(2) }) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
                            .background(pigment.fill)
                            .statusBarsPadding()
                            .padding(horizontal = TangleTheme.dimens.spacing.lg, vertical = TangleTheme.dimens.spacing.md)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            // Navigation bar: Back and Scoped Chat buttons
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircleIconButton(
                                    icon = TangleIcons.ArrowLeft,
                                    contentDescription = stringResource(Res.string.btn_back),
                                    onClick = onBack
                                )

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(TangleTheme.dimens.spacing.sm)
                                ) {
                                    CircleIconButton(
                                        icon = TangleIcons.MessageSquare,
                                        contentDescription = stringResource(Res.string.space_detail_scoped_chat),
                                        onClick = onChat
                                    )
                                }
                            }

                            // Space Title
                            Text(
                                text = space?.name ?: stringResource(Res.string.spaces_title),
                                style = TangleTheme.typography.display,
                                color = InkOnFill,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            // Meta Chips: derived from data
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(TangleTheme.dimens.spacing.sm),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Items count chip
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(InkOnFill.copy(alpha = 0.14f))
                                        .padding(horizontal = TangleTheme.dimens.spacing.md, vertical = TangleTheme.dimens.spacing.xs)
                                    ) {
                                    Text(
                                        text = stringResource(Res.string.space_detail_items_count_chip, state.items.size),
                                        style = TangleTheme.typography.caption,
                                        color = InkOnFill
                                    )
                                }

                                // Detected amount chip if present in any item
                                val totalAmountMatch = remember(state.items) {
                                    state.items.firstNotNullOfOrNull { it.detectedAmount }
                                }
                                if (totalAmountMatch != null) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(InkOnFill.copy(alpha = 0.14f))
                                            .padding(horizontal = TangleTheme.dimens.spacing.md, vertical = TangleTheme.dimens.spacing.xs)
                                    ) {
                                        Text(
                                            text = totalAmountMatch,
                                            style = TangleTheme.typography.caption,
                                            color = InkOnFill
                                        )
                                    }
                                }

                                // Date chip
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(InkOnFill.copy(alpha = 0.14f))
                                        .padding(horizontal = TangleTheme.dimens.spacing.md, vertical = TangleTheme.dimens.spacing.xs)
                                    ) {
                                    Text(
                                        text = stringResource(Res.string.space_detail_updated_recently),
                                        style = TangleTheme.typography.caption,
                                        color = InkOnFill2
                                    )
                                }
                            }

                            // 16x4 Dot Field for item count
                            DotField(
                                itemCount = state.items.size,
                                cols = 16,
                                rows = 4,
                                height = 36.dp,
                                activeDotColor = InkOnFill,
                                inactiveDotColor = InkOnFill.copy(alpha = 0.12f)
                            )
                        }
                    }
                }

                // 2. SHORTCUTS SECTION (ShortcutTicket)
                if (state.suggestedActions.isNotEmpty() || state.isActionsLoading) {
                    item(span = { GridItemSpan(2) }) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = TangleTheme.dimens.spacing.lg, vertical = TangleTheme.dimens.spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(TangleTheme.dimens.spacing.sm)
                                ) {
                                    Text(
                                        text = stringResource(Res.string.shortcuts_title),
                                        style = TangleTheme.typography.headline,
                                        color = TangleTheme.colors.ink
                                    )
                                    if (state.isActionsLoading) {
                                        DotPulse(modifier = Modifier.size(TangleTheme.dimens.icon.sm))
                                    }
                                }

                                TextButton(
                                    onClick = { onIntent(SpaceDetailIntent.RefreshActions) },
                                    contentPadding = PaddingValues(horizontal = TangleTheme.dimens.spacing.sm, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = stringResource(Res.string.btn_refresh),
                                        style = TangleTheme.typography.label,
                                        color = TangleTheme.colors.ink2
                                    )
                                }
                            }

                            // Horizontal tickets row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                state.suggestedActions.forEach { action ->
                                    ShortcutTicket(
                                        action = action,
                                        onClick = {
                                            ShortcutActionHandler.execute(
                                                action = action,
                                                clipboard = clipboard,
                                                uriHandler = uriHandler,
                                                coroutineScope = coroutineScope
                                            )
                                            onIntent(SpaceDetailIntent.ExecuteAction(action))
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. SECTION TITLE: ITEMS
                item(span = { GridItemSpan(2) }) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = TangleTheme.dimens.spacing.lg, vertical = TangleTheme.dimens.spacing.sm),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(Res.string.space_detail_items_format, state.items.size),
                            style = TangleTheme.typography.headline,
                            color = TangleTheme.colors.ink
                        )
                    }
                }

                // 4. CLUSTERED ITEMS GRID CARDS
                if (state.items.isEmpty()) {
                    item(span = { GridItemSpan(2) }) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(40.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(Res.string.space_detail_empty),
                                style = TangleTheme.typography.body,
                                color = TangleTheme.colors.ink2
                            )
                        }
                    }
                } else {
                    items(
                        items = state.items,
                        key = { it.id.value },
                        contentType = { it.contentType }
                    ) { item ->
                        Box(modifier = Modifier.padding(horizontal = 4.dp)) {
                            FragmentCard(
                                item = item,
                                spaceName = space?.name,
                                pigment = pigment,
                                onClick = { previewTarget = item },
                                onLongClick = { onItemLongPress(item.id) },
                                onWhyClick = { onItemLongPress(item.id) },
                                onMoveToSpace = { moveTarget = item },
                                onUncluster = { onItemUncluster(item.id) },
                                onDelete = { deleteConfirmItem = item }
                            )
                        }
                    }
                }
            }
        }
    }

    // --- OVERLAYS: PREVIEWS & ACTIONS ---
    previewTarget?.let { item ->
        MediaPreviewDialog(
            item = item,
            onDismiss = { previewTarget = null }
        )
    }

    moveTarget?.let { item ->
        MoveOrSplitItemDialog(
            item = item,
            spaces = state.allSpaces,
            onDismiss = { moveTarget = null },
            onMoveToSpace = { targetSpaceId ->
                onIntent(SpaceDetailIntent.MoveItem(item.id, targetSpaceId))
                moveTarget = null
            },
            onSplitToNewSpace = { newSpaceName ->
                onIntent(SpaceDetailIntent.CreateSpaceAndMove(item.id, newSpaceName))
                moveTarget = null
            }
        )
    }

    deleteConfirmItem?.let { item ->
        AlertDialog(
            onDismissRequest = { deleteConfirmItem = null },
            title = { Text("Delete Memory", style = TangleTheme.typography.title) },
            text = {
                Text(
                    "Are you sure you want to permanently delete this item? This action cannot be undone.",
                    style = TangleTheme.typography.body,
                    color = TangleTheme.colors.ink2
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onItemDelete(item.id)
                        deleteConfirmItem = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TangleTheme.colors.danger,
                        contentColor = Color.White
                    ),
                    shape = CircleShape
                ) {
                    Text("Delete", style = TangleTheme.typography.label)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmItem = null }) {
                    Text(stringResource(Res.string.btn_cancel), style = TangleTheme.typography.label)
                }
            }
        )
    }

    state.selectedAction?.let { action ->
        AlertDialog(
            onDismissRequest = { onIntent(SpaceDetailIntent.DismissSelectedAction) },
            title = { Text(action.label, style = TangleTheme.typography.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(TangleTheme.dimens.spacing.sm)) {
                    Text(action.payload, style = TangleTheme.typography.body)
                    Text(
                        text = action.reasoning,
                        style = TangleTheme.typography.caption,
                        color = TangleTheme.colors.ink2
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        coroutineScope.launch {
                            clipboard.setClipEntry(createClipEntry(action.payload))
                        }
                        onIntent(SpaceDetailIntent.DismissSelectedAction)
                    },
                    shape = CircleShape
                ) {
                    Text(stringResource(Res.string.space_detail_copy_value), style = TangleTheme.typography.label)
                }
            },
            dismissButton = {
                TextButton(onClick = { onIntent(SpaceDetailIntent.DismissSelectedAction) }) {
                    Text(stringResource(Res.string.btn_close), style = TangleTheme.typography.label)
                }
            }
        )
    }
}

@Preview
@Composable
fun SpaceDetailScreenPreview() {
    val sampleSpace = Space(
        id = SpaceId("sp-detail-1"),
        name = "Japan Trip",
        createdAt = Instant.fromEpochMilliseconds(1700000000000L),
        itemCount = 8,
        isUserCreated = true
    )
    val sampleItems = listOf(
        Item(
            id = ItemId("item-1"),
            contentType = ContentType.PDF,
            rawStoragePath = "",
            extractedText = "BOARDING PASS NH008 Narita to SFO on Nov 18.",
            extractionStatus = ExtractionStatus.SUCCESS,
            capturedAt = Instant.fromEpochMilliseconds(1700000000000L),
            spaceId = sampleSpace.id,
            clusterExplanation = null
        ),
        Item(
            id = ItemId("item-2"),
            contentType = ContentType.TEXT,
            rawStoragePath = "",
            extractedText = "Akihabara ¥48,200 tax-free camera lens purchase.",
            extractionStatus = ExtractionStatus.SUCCESS,
            capturedAt = Instant.fromEpochMilliseconds(1700000000000L),
            spaceId = sampleSpace.id,
            clusterExplanation = null
        )
    )
    val sampleActions = listOf(
        SpaceAction(
            label = "Copy PNR",
            actionType = SpaceActionType.COPY_VALUE,
            payload = "NH008",
            reasoning = "Flight reservation code extracted from Boarding Pass"
        ),
        SpaceAction(
            label = "Total Expense",
            actionType = SpaceActionType.COPY_VALUE,
            payload = "¥48,200",
            reasoning = "Sum of receipts in this space"
        )
    )

    TangleTheme(darkTheme = false) {
        SpaceDetailScreen(
            state = SpaceDetailState(
                space = sampleSpace,
                items = sampleItems,
                suggestedActions = sampleActions
            ),
            onBack = {},
            onChat = {},
            onItemLongPress = {},
            onItemDelete = {}
        )
    }
}

@Preview
@Composable
fun SpaceDetailScreenDarkPreview() {
    val sampleSpace = Space(
        id = SpaceId("sp-detail-1"),
        name = "Japan Trip",
        createdAt = Instant.fromEpochMilliseconds(1700000000000L),
        itemCount = 8,
        isUserCreated = true
    )
    val sampleItems = listOf(
        Item(
            id = ItemId("item-1"),
            contentType = ContentType.PDF,
            rawStoragePath = "",
            extractedText = "BOARDING PASS NH008 Narita to SFO on Nov 18.",
            extractionStatus = ExtractionStatus.SUCCESS,
            capturedAt = Instant.fromEpochMilliseconds(1700000000000L),
            spaceId = sampleSpace.id,
            clusterExplanation = null
        )
    )

    TangleTheme(darkTheme = true) {
        SpaceDetailScreen(
            state = SpaceDetailState(
                space = sampleSpace,
                items = sampleItems
            ),
            onBack = {},
            onChat = {},
            onItemLongPress = {},
            onItemDelete = {}
        )
    }
}

@Preview
@Composable
fun SpaceDetailScreenEmptyPreview() {
    val sampleSpace = Space(
        id = SpaceId("sp-detail-empty"),
        name = "New Empty Space",
        createdAt = Instant.fromEpochMilliseconds(1700000000000L),
        itemCount = 0,
        isUserCreated = true
    )
    TangleTheme(darkTheme = false) {
        SpaceDetailScreen(
            state = SpaceDetailState(
                space = sampleSpace,
                items = emptyList()
            ),
            onBack = {},
            onChat = {},
            onItemLongPress = {},
            onItemDelete = {}
        )
    }
}
