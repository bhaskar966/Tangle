package com.bhaskar.tangle.presentation.spaces

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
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
import com.bhaskar.tangle.presentation.components.EditItemDialog
import com.bhaskar.tangle.presentation.components.FragmentCard
import com.bhaskar.tangle.presentation.components.ShortcutTicket
import com.bhaskar.tangle.presentation.components.TangleIcons
import com.bhaskar.tangle.presentation.inbox.MoveOrSplitItemDialog
import com.bhaskar.tangle.presentation.preview.MediaPreviewDialog
import com.bhaskar.tangle.presentation.theme.InkOnFill
import com.bhaskar.tangle.presentation.theme.InkOnFill2
import com.bhaskar.tangle.presentation.theme.SpacePigment
import com.bhaskar.tangle.presentation.theme.TangleTheme
import com.bhaskar.tangle.presentation.theme.dimens
import com.bhaskar.tangle.presentation.util.ShortcutActionHandler
import com.bhaskar.tangle.presentation.util.createClipEntry
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import tangle.shared.generated.resources.*
import kotlin.time.Instant

/**
 * Space Detail Screen: "The Page":
 * - Top page header in Space pigment fill (28 dp bottom radius) with integrated translucent controls
 * - Clean vector meta chips (zero emojis)
 * - Perforated ShortcutTickets & adaptive 2+ column FragmentCard grid with unified 20 dp gutters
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
    val previewTarget = remember(state.previewTargetId, state.items) {
        state.previewTargetId?.let { id -> state.items.firstOrNull { it.id == id } }
    }
    val moveTarget = remember(state.moveTargetId, state.items) {
        state.moveTargetId?.let { id -> state.items.firstOrNull { it.id == id } }
    }
    val deleteConfirmItem = remember(state.deleteConfirmItemId, state.items) {
        state.deleteConfirmItemId?.let { id -> state.items.firstOrNull { it.id == id } }
    }
    val editTarget = remember(state.editTargetId, state.items) {
        state.editTargetId?.let { id -> state.items.firstOrNull { it.id == id } }
    }
    val clipboard = LocalClipboard.current
    val coroutineScope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current

    val space = state.space
    val pigment = remember(space) { space?.let { SpacePigment.forSpace(it) } ?: SpacePigment.TANGERINE }
    val gutter = TangleTheme.dimens.spacing.screenGutter
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(TangleTheme.colors.canvas)
    ) {
        val columnCount = ((maxWidth - gutter * 2 + TangleTheme.dimens.spacing.gridGap) /
            (164.dp + TangleTheme.dimens.spacing.gridGap)).toInt().coerceAtLeast(2)
        val itemRows = remember(state.items, columnCount) { state.items.chunked(columnCount) }

        if (state.isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                DotPulse(modifier = Modifier.size(36.dp))
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 164.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 32.dp + navBottom),
                horizontalArrangement = Arrangement.spacedBy(TangleTheme.dimens.spacing.gridGap),
                verticalArrangement = Arrangement.spacedBy(TangleTheme.dimens.spacing.gridGap)
            ) {
                // 1. TOP HEADER SHEET
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
                            .background(pigment.fill)
                            .statusBarsPadding()
                            .padding(horizontal = gutter, vertical = 16.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircleIconButton(
                                    icon = TangleIcons.ArrowLeft,
                                    contentDescription = stringResource(Res.string.btn_back),
                                    containerColor = InkOnFill.copy(alpha = 0.10f),
                                    contentColor = InkOnFill,
                                    borderColor = null,
                                    onClick = onBack
                                )

                                CircleIconButton(
                                    icon = TangleIcons.Ask,
                                    contentDescription = stringResource(Res.string.space_detail_scoped_chat),
                                    containerColor = InkOnFill,
                                    contentColor = pigment.fill,
                                    borderColor = null,
                                    onClick = onChat
                                )
                            }

                            Text(
                                text = space?.name ?: stringResource(Res.string.spaces_title),
                                style = TangleTheme.typography.display,
                                color = InkOnFill,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SpaceMetaChip(
                                    icon = TangleIcons.Grid,
                                    label = stringResource(Res.string.space_detail_items_count_chip, state.items.size),
                                    textColor = InkOnFill
                                )

                                val totalAmountMatch = remember(state.items) {
                                    state.items.firstNotNullOfOrNull { it.detectedAmount }
                                }
                                if (totalAmountMatch != null) {
                                    SpaceMetaChip(
                                        icon = TangleIcons.Receipt,
                                        label = totalAmountMatch,
                                        textColor = InkOnFill
                                    )
                                }

                                SpaceMetaChip(
                                    icon = TangleIcons.Clock,
                                    label = stringResource(Res.string.space_detail_updated_recently),
                                    textColor = InkOnFill2
                                )
                            }

                            DotField(
                                itemCount = state.items.size,
                                cols = 18,
                                rows = 4,
                                height = 34.dp,
                                activeDotColor = InkOnFill,
                                inactiveDotColor = InkOnFill.copy(alpha = 0.16f)
                            )
                        }
                    }
                }

                // 2. SHORTCUTS SECTION
                if (state.suggestedActions.isNotEmpty() || state.isActionsLoading) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = gutter),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = stringResource(Res.string.shortcuts_title),
                                        style = TangleTheme.typography.headline,
                                        color = TangleTheme.colors.ink
                                    )
                                    if (state.isActionsLoading) {
                                        DotPulse(modifier = Modifier.size(16.dp))
                                    }
                                }

                                TextButton(
                                    onClick = { onIntent(SpaceDetailIntent.RefreshActions) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = stringResource(Res.string.btn_refresh),
                                        style = TangleTheme.typography.label,
                                        color = TangleTheme.colors.ink2
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = gutter),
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

                // 3. ITEMS SECTION HEADER
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = gutter, vertical = 4.dp),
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

                // 4. ITEMS GRID
                if (state.items.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = gutter, vertical = 40.dp),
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
                        items = itemRows,
                        key = { row -> row.first().id.value },
                        span = { GridItemSpan(maxLineSpan) }
                    ) { rowItems ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = gutter),
                            horizontalArrangement = Arrangement.spacedBy(TangleTheme.dimens.spacing.gridGap)
                        ) {
                            rowItems.forEach { item ->
                                Box(modifier = Modifier.weight(1f)) {
                                    FragmentCard(
                                        item = item,
                                        spaceName = space?.name,
                                        pigment = pigment,
                                        onClick = { onIntent(SpaceDetailIntent.OpenPreview(item.id)) },
                                        onLongClick = { onItemLongPress(item.id) },
                                        onWhyClick = { onItemLongPress(item.id) },
                                        onEditCaption = { onIntent(SpaceDetailIntent.OpenEditDialog(item.id)) },
                                        onMoveToSpace = { onIntent(SpaceDetailIntent.OpenMoveDialog(item.id)) },
                                        onUncluster = { onItemUncluster(item.id) },
                                        onDelete = { onIntent(SpaceDetailIntent.RequestDeleteConfirm(item.id)) }
                                    )
                                }
                            }
                            repeat(columnCount - rowItems.size) {
                                Box(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }

    // --- OVERLAYS ---
    previewTarget?.let { item ->
        MediaPreviewDialog(
            item = item,
            onDismiss = { onIntent(SpaceDetailIntent.DismissPreview) }
        )
    }

    moveTarget?.let { item ->
        MoveOrSplitItemDialog(
            item = item,
            spaces = state.allSpaces,
            newSpaceName = state.moveNewSpaceName,
            onNewSpaceNameChange = { onIntent(SpaceDetailIntent.UpdateMoveNewSpaceName(it)) },
            onDismiss = { onIntent(SpaceDetailIntent.DismissMoveDialog) },
            onMoveToSpace = { targetSpaceId ->
                onIntent(SpaceDetailIntent.MoveItem(item.id, targetSpaceId))
                onIntent(SpaceDetailIntent.DismissMoveDialog)
            },
            onSplitToNewSpace = { newSpaceName ->
                onIntent(SpaceDetailIntent.CreateSpaceAndMove(item.id, newSpaceName))
                onIntent(SpaceDetailIntent.DismissMoveDialog)
            }
        )
    }

    editTarget?.let { item ->
        EditItemDialog(
            title = state.editTitleDraft,
            description = state.editDescriptionDraft,
            onTitleChange = { onIntent(SpaceDetailIntent.UpdateEditTitleDraft(it)) },
            onDescriptionChange = { onIntent(SpaceDetailIntent.UpdateEditDescriptionDraft(it)) },
            onConfirm = {
                onIntent(
                    SpaceDetailIntent.SaveItemEdit(
                        itemId = item.id,
                        title = state.editTitleDraft,
                        description = state.editDescriptionDraft
                    )
                )
                onIntent(SpaceDetailIntent.DismissEditDialog)
            },
            onDismiss = { onIntent(SpaceDetailIntent.DismissEditDialog) }
        )
    }

    deleteConfirmItem?.let { item ->
        AlertDialog(
            onDismissRequest = { onIntent(SpaceDetailIntent.DismissDeleteConfirm) },
            containerColor = TangleTheme.colors.surface,
            shape = TangleTheme.shapes.card,
            title = { Text("Delete item", style = TangleTheme.typography.headline, color = TangleTheme.colors.ink) },
            text = {
                Text(
                    "This removes the item permanently from your device.",
                    style = TangleTheme.typography.body,
                    color = TangleTheme.colors.ink2
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onItemDelete(item.id)
                        onIntent(SpaceDetailIntent.DismissDeleteConfirm)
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
                TextButton(onClick = { onIntent(SpaceDetailIntent.DismissDeleteConfirm) }) {
                    Text(stringResource(Res.string.btn_cancel), style = TangleTheme.typography.label, color = TangleTheme.colors.ink2)
                }
            }
        )
    }

    state.selectedAction?.let { action ->
        AlertDialog(
            onDismissRequest = { onIntent(SpaceDetailIntent.DismissSelectedAction) },
            containerColor = TangleTheme.colors.surface,
            shape = TangleTheme.shapes.card,
            title = { Text(action.label, style = TangleTheme.typography.headline, color = TangleTheme.colors.ink) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(TangleTheme.dimens.spacing.sm)) {
                    Text(action.payload, style = TangleTheme.typography.body, color = TangleTheme.colors.ink)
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
                    Text(stringResource(Res.string.btn_close), style = TangleTheme.typography.label, color = TangleTheme.colors.ink2)
                }
            }
        )
    }
}

@Composable
private fun SpaceMetaChip(
    icon: ImageVector,
    label: String,
    textColor: Color
) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(InkOnFill.copy(alpha = 0.10f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = textColor,
            modifier = Modifier.size(12.dp)
        )
        Text(
            text = label,
            style = TangleTheme.typography.caption,
            color = textColor,
            maxLines = 1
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
