package com.bhaskar.tangle.presentation.inbox

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.bhaskar.tangle.domain.inference.ModelStatus
import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.model.ExtractionStatus
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.Space
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.usecase.ClusteringProgress
import com.bhaskar.tangle.presentation.components.CircleIconButton
import com.bhaskar.tangle.presentation.components.Composer
import com.bhaskar.tangle.presentation.components.DotField
import com.bhaskar.tangle.presentation.components.DotPulse
import com.bhaskar.tangle.presentation.components.FilterPill
import com.bhaskar.tangle.presentation.components.FragmentCard
import com.bhaskar.tangle.presentation.components.SortingStrip
import com.bhaskar.tangle.presentation.components.TangleIcons
import com.bhaskar.tangle.presentation.preview.MediaPreviewDialog
import com.bhaskar.tangle.presentation.theme.SpacePigment
import com.bhaskar.tangle.presentation.theme.TangleTheme
import com.bhaskar.tangle.presentation.theme.dimens
import org.jetbrains.compose.resources.stringResource
import tangle.shared.generated.resources.*
import kotlin.time.Instant

/**
 * Inbox Screen: "The Sorting Table":
 * - Strict 20 dp horizontal gutter across header, composer, filter row, and adaptive grid
 * - Dual "Drop or Ask" composer
 * - Sorting strip with progress dots (visible only while sorting or reviewing failed)
 * - Outline filter pills with earned Space pigment dots
 * - Adaptive 2+ column grid of FragmentCard variants
 */
@Composable
fun InboxScreen(
    state: InboxState,
    onIntent: (InboxIntent) -> Unit,
    onItemLongPress: (ItemId) -> Unit,
    onOpenSpace: (SpaceId) -> Unit = {},
    onPickFile: (() -> Unit)? = null,
    modelStatus: ModelStatus = ModelStatus(),
    clusteringProgress: ClusteringProgress = ClusteringProgress(),
    onOpenModelDownload: () -> Unit = {},
    onOpenPeerMesh: () -> Unit = {},
    onAskAI: (String) -> Unit = {},
    stagedDraftText: String? = null,
    onClearStagedDraft: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(stagedDraftText) {
        if (!stagedDraftText.isNullOrBlank()) {
            onIntent(InboxIntent.AppendStagedDraft(stagedDraftText))
            onClearStagedDraft?.invoke()
        }
    }
    val gridState = rememberLazyGridState()

    val previewTarget = remember(state.previewTargetId, state.items) {
        state.previewTargetId?.let { id -> state.items.firstOrNull { it.id == id } }
    }
    val captionTarget = remember(state.captionTargetId, state.items) {
        state.captionTargetId?.let { id -> state.items.firstOrNull { it.id == id } }
    }
    val moveTarget = remember(state.moveTargetId, state.items) {
        state.moveTargetId?.let { id -> state.items.firstOrNull { it.id == id } }
    }
    val deleteConfirmItem = remember(state.deleteConfirmItemId, state.items) {
        state.deleteConfirmItemId?.let { id -> state.items.firstOrNull { it.id == id } }
    }

    val filterMode = state.filterMode
    val filterSpaceId = state.filterSpaceId
    val filteredItems = state.filteredItems
    val failedCount = state.failedCount
    val unsortedCount = state.unsortedCount
    val spacesById = state.spacesById
    val gutter = TangleTheme.dimens.spacing.screenGutter
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(TangleTheme.colors.canvas)
    ) {
        // --- TOP BAR ---
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = gutter, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(Res.string.nav_inbox),
                style = TangleTheme.typography.display,
                color = TangleTheme.colors.ink
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircleIconButton(
                    icon = TangleIcons.Wifi,
                    contentDescription = stringResource(Res.string.peer_mesh_title),
                    onClick = onOpenPeerMesh
                )
                CircleIconButton(
                    icon = TangleIcons.Cpu,
                    contentDescription = stringResource(Res.string.models_title),
                    onClick = onOpenModelDownload
                )
                Box {
                    CircleIconButton(
                        icon = TangleIcons.MoreHorizontal,
                        contentDescription = stringResource(Res.string.space_detail_actions_title),
                        onClick = { onIntent(InboxIntent.SetOverflowMenuVisible(true)) }
                    )
                    DropdownMenu(
                        expanded = state.showOverflowMenu,
                        onDismissRequest = { onIntent(InboxIntent.SetOverflowMenuVisible(false)) },
                        containerColor = TangleTheme.colors.surfaceElevated,
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.inbox_load_sample_dataset), style = TangleTheme.typography.bodySmall) },
                            onClick = {
                                onIntent(InboxIntent.SetOverflowMenuVisible(false))
                                onIntent(InboxIntent.SeedDemoItems)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.inbox_recluster_all), style = TangleTheme.typography.bodySmall) },
                            onClick = {
                                onIntent(InboxIntent.SetOverflowMenuVisible(false))
                                onIntent(InboxIntent.ReclusterAll)
                            }
                        )
                    }
                }
            }
        }

        // --- DUAL "DROP OR ASK" COMPOSER ---
        Composer(
            value = state.composerText,
            onValueChange = { onIntent(InboxIntent.UpdateComposerText(it)) },
            activeMode = state.composerMode,
            onModeChange = { onIntent(InboxIntent.SelectComposerMode(it)) },
            onSubmit = {
                if (state.composerText.isNotBlank()) {
                    onIntent(InboxIntent.AddNote(state.composerText.trim()))
                }
            },
            onPickFile = onPickFile,
            onAskSubmit = { query ->
                onIntent(InboxIntent.ClearComposer)
                onAskAI(query)
            },
            modifier = Modifier.padding(horizontal = gutter, vertical = 2.dp)
        )

        // --- SORTING STRIP ---
        if (clusteringProgress.isClustering) {
            val total = clusteringProgress.totalInBatch.coerceAtLeast(1)
            val current = (clusteringProgress.completedInBatch + 1).coerceAtMost(total)
            SortingStrip(
                visible = true,
                processedCount = current,
                totalCount = total,
                failedCount = failedCount,
                modifier = Modifier.padding(horizontal = gutter, vertical = 4.dp)
            )
        } else if (failedCount > 0) {
            SortingStrip(
                visible = true,
                processedCount = 0,
                totalCount = failedCount,
                failedCount = failedCount,
                onReviewClick = { onIntent(InboxIntent.SelectFilter(3, null)) },
                modifier = Modifier.padding(horizontal = gutter, vertical = 4.dp)
            )
        }

        // --- FILTER PILL ROW ---
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = gutter, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterPill(
                label = stringResource(Res.string.filter_all),
                count = state.items.size,
                selected = filterMode == 0,
                onClick = { onIntent(InboxIntent.SelectFilter(0, null)) }
            )
            FilterPill(
                label = stringResource(Res.string.inbox_unsorted),
                count = unsortedCount,
                selected = filterMode == 1,
                onClick = { onIntent(InboxIntent.SelectFilter(1, null)) }
            )

            state.spaces.forEach { space ->
                val pigment = SpacePigment.forSpace(space)
                FilterPill(
                    label = space.name,
                    count = space.itemCount,
                    pigment = pigment,
                    selected = filterMode == 2 && filterSpaceId == space.id,
                    onClick = { onIntent(InboxIntent.SelectFilter(2, space.id)) }
                )
            }

            if (failedCount > 0) {
                FilterPill(
                    label = stringResource(Res.string.inbox_needs_caption),
                    count = failedCount,
                    selected = filterMode == 3,
                    onClick = { onIntent(InboxIntent.SelectFilter(3, null)) }
                )
            }
        }

        // --- BODY: ADAPTIVE GRID ---
        if (state.isLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                DotPulse(modifier = Modifier.size(36.dp))
            }
        } else if (filteredItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = gutter)
                    .padding(bottom = 84.dp + navBottom),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DotField(
                        itemCount = 0,
                        cols = 7,
                        rows = 5,
                        height = 52.dp,
                        inactiveDotColor = TangleTheme.colors.meterOff
                    )
                    Text(
                        text = stringResource(Res.string.inbox_empty_table_title),
                        style = TangleTheme.typography.headline,
                        color = TangleTheme.colors.ink,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = stringResource(Res.string.inbox_empty_table_desc),
                        style = TangleTheme.typography.body,
                        color = TangleTheme.colors.ink2,
                        textAlign = TextAlign.Center
                    )
                    TextButton(
                        onClick = { onIntent(InboxIntent.SeedDemoItems) }
                    ) {
                        Text(
                            text = stringResource(Res.string.inbox_load_sample_memories),
                            style = TangleTheme.typography.label,
                            color = TangleTheme.colors.ink
                        )
                    }
                }
            }
        } else {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Adaptive(minSize = 164.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = gutter,
                    end = gutter,
                    top = 4.dp,
                    bottom = 112.dp + navBottom
                ),
                horizontalArrangement = Arrangement.spacedBy(TangleTheme.dimens.spacing.gridGap),
                verticalArrangement = Arrangement.spacedBy(TangleTheme.dimens.spacing.gridGap)
            ) {
                items(
                    items = filteredItems,
                    key = { it.id.value },
                    contentType = { it.contentType }
                ) { item ->
                    val space = item.spaceId?.let { spacesById[it] }
                    val pigment = space?.let { SpacePigment.forSpace(it) }

                    FragmentCard(
                        item = item,
                        spaceName = space?.name,
                        pigment = pigment,
                        onClick = { onIntent(InboxIntent.OpenPreview(item.id)) },
                        onLongClick = { onItemLongPress(item.id) },
                        onWhyClick = { onItemLongPress(item.id) },
                        onEditCaption = { onIntent(InboxIntent.OpenCaptionDialog(item.id)) },
                        onMoveToSpace = { onIntent(InboxIntent.OpenMoveDialog(item.id)) },
                        onUncluster = if (item.spaceId != null) {
                            { onIntent(InboxIntent.MoveItem(item.id, null)) }
                        } else {
                            null
                        },
                        onDelete = { onIntent(InboxIntent.RequestDeleteConfirm(item.id)) },
                        modifier = Modifier.animateItem()
                    )
                }
            }
        }
    }

    // --- OVERLAYS ---
    previewTarget?.let { item ->
        MediaPreviewDialog(
            item = item,
            onDismiss = { onIntent(InboxIntent.DismissPreview) }
        )
    }

    deleteConfirmItem?.let { item ->
        AlertDialog(
            onDismissRequest = { onIntent(InboxIntent.DismissDeleteConfirm) },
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
                        onIntent(InboxIntent.DeleteItem(item.id))
                        onIntent(InboxIntent.DismissDeleteConfirm)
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
                TextButton(onClick = { onIntent(InboxIntent.DismissDeleteConfirm) }) {
                    Text(stringResource(Res.string.btn_cancel), style = TangleTheme.typography.label, color = TangleTheme.colors.ink2)
                }
            }
        )
    }

    captionTarget?.let { item ->
        AlertDialog(
            onDismissRequest = { onIntent(InboxIntent.DismissCaptionDialog) },
            containerColor = TangleTheme.colors.surface,
            shape = TangleTheme.shapes.card,
            title = { Text(stringResource(Res.string.inbox_manual_caption_title), style = TangleTheme.typography.headline, color = TangleTheme.colors.ink) },
            text = {
                OutlinedTextField(
                    value = state.captionDraft,
                    onValueChange = { onIntent(InboxIntent.UpdateCaptionDraft(it)) },
                    placeholder = { Text(stringResource(Res.string.inbox_manual_caption_placeholder)) },
                    modifier = Modifier.fillMaxWidth().height(120.dp),
                    shape = RoundedCornerShape(TangleTheme.dimens.radius.md)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onIntent(InboxIntent.CaptionItem(item.id, state.captionDraft))
                        onIntent(InboxIntent.DismissCaptionDialog)
                    },
                    enabled = state.captionDraft.isNotBlank(),
                    shape = CircleShape
                ) { Text(stringResource(Res.string.inbox_save_and_sort), style = TangleTheme.typography.label) }
            },
            dismissButton = {
                TextButton(onClick = { onIntent(InboxIntent.DismissCaptionDialog) }) {
                    Text(stringResource(Res.string.btn_cancel), style = TangleTheme.typography.label, color = TangleTheme.colors.ink2)
                }
            }
        )
    }

    moveTarget?.let { item ->
        MoveOrSplitItemDialog(
            item = item,
            spaces = state.spaces,
            newSpaceName = state.moveNewSpaceName,
            onNewSpaceNameChange = { onIntent(InboxIntent.UpdateMoveNewSpaceName(it)) },
            onDismiss = { onIntent(InboxIntent.DismissMoveDialog) },
            onMoveToSpace = { targetId ->
                onIntent(InboxIntent.MoveItem(item.id, targetId))
                onIntent(InboxIntent.DismissMoveDialog)
            },
            onSplitToNewSpace = { name ->
                onIntent(InboxIntent.SplitToNewSpace(item.id, name))
                onIntent(InboxIntent.DismissMoveDialog)
            }
        )
    }
}

@Composable
fun MoveOrSplitItemDialog(
    item: Item,
    spaces: List<Space>,
    newSpaceName: String = "",
    onNewSpaceNameChange: (String) -> Unit = {},
    onDismiss: () -> Unit,
    onMoveToSpace: (SpaceId?) -> Unit,
    onSplitToNewSpace: (String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = TangleTheme.colors.surface,
        shape = TangleTheme.shapes.card,
        title = { Text(stringResource(Res.string.inbox_move_or_split_title), style = TangleTheme.typography.headline, color = TangleTheme.colors.ink) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(TangleTheme.dimens.spacing.sm)
            ) {
                Text(stringResource(Res.string.inbox_or_split_new_space), style = TangleTheme.typography.label, color = TangleTheme.colors.ink2)
                OutlinedTextField(
                    value = newSpaceName,
                    onValueChange = onNewSpaceNameChange,
                    placeholder = { Text(stringResource(Res.string.inbox_new_space_name_placeholder)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(TangleTheme.dimens.radius.md)
                )
                Button(
                    onClick = { onSplitToNewSpace(newSpaceName) },
                    enabled = newSpaceName.isNotBlank(),
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(Res.string.inbox_create_and_move), style = TangleTheme.typography.label)
                }

                HorizontalDivider(color = TangleTheme.colors.hairline, modifier = Modifier.padding(vertical = 4.dp))

                Text(stringResource(Res.string.inbox_select_existing_space), style = TangleTheme.typography.label, color = TangleTheme.colors.ink2)
                spaces.forEach { sp ->
                    val isCurrent = item.spaceId == sp.id
                    val pigment = SpacePigment.forSpace(sp)
                    OutlinedButton(
                        onClick = { onMoveToSpace(sp.id) },
                        enabled = !isCurrent,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(TangleTheme.dimens.radius.md)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(pigment.fill)
                            )
                            Text(
                                text = if (isCurrent) "${sp.name} (Current)" else "${sp.name} · ${sp.itemCount}",
                                style = TangleTheme.typography.bodySmall
                            )
                        }
                    }
                }
                if (item.spaceId != null) {
                    TextButton(
                        onClick = { onMoveToSpace(null) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(Res.string.inbox_unsorted_remove), color = TangleTheme.colors.ink2)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.btn_cancel), style = TangleTheme.typography.label, color = TangleTheme.colors.ink2)
            }
        }
    )
}

@Preview
@Composable
fun InboxScreenPreview() {
    val sampleSpace = Space(
        id = SpaceId("sp-1"),
        name = "Machine Learning",
        createdAt = Instant.fromEpochMilliseconds(1700000000000L),
        itemCount = 2,
        isUserCreated = true
    )
    val sampleItems = listOf(
        Item(
            id = ItemId("item-1"),
            contentType = ContentType.PDF,
            rawStoragePath = "attention_paper.pdf",
            extractedText = "Attention is all you need paper notes.",
            extractionStatus = ExtractionStatus.SUCCESS,
            capturedAt = Instant.fromEpochMilliseconds(1700000000000L),
            spaceId = sampleSpace.id,
            clusterExplanation = null
        ),
        Item(
            id = ItemId("item-2"),
            contentType = ContentType.TEXT,
            rawStoragePath = "quick_idea.txt",
            extractedText = "Benchmark LiteRT-LM vs llama.cpp on M3 Max.",
            extractionStatus = ExtractionStatus.SUCCESS,
            capturedAt = Instant.fromEpochMilliseconds(1700000000000L),
            spaceId = null,
            clusterExplanation = null
        )
    )
    TangleTheme(darkTheme = false) {
        InboxScreen(
            state = InboxState(items = sampleItems, spaces = listOf(sampleSpace)),
            onIntent = {},
            onItemLongPress = {}
        )
    }
}

@Preview
@Composable
fun InboxScreenDarkPreview() {
    val sampleSpace = Space(
        id = SpaceId("sp-1"),
        name = "Japan Trip",
        createdAt = Instant.fromEpochMilliseconds(1700000000000L),
        itemCount = 3,
        isUserCreated = true
    )
    val sampleItems = listOf(
        Item(
            id = ItemId("item-1"),
            contentType = ContentType.TEXT,
            rawStoragePath = "",
            extractedText = "¥48,200 Akihabara Electronics tax-free",
            extractionStatus = ExtractionStatus.SUCCESS,
            capturedAt = Instant.fromEpochMilliseconds(1700000000000L),
            spaceId = sampleSpace.id,
            clusterExplanation = null
        )
    )
    TangleTheme(darkTheme = true) {
        InboxScreen(
            state = InboxState(items = sampleItems, spaces = listOf(sampleSpace)),
            onIntent = {},
            onItemLongPress = {}
        )
    }
}

@Preview
@Composable
fun InboxScreenEmptyPreview() {
    TangleTheme(darkTheme = false) {
        InboxScreen(
            state = InboxState(items = emptyList(), spaces = emptyList()),
            onIntent = {},
            onItemLongPress = {}
        )
    }
}

@Preview
@Composable
fun MoveOrSplitItemDialogPreview() {
    val sampleSpace = Space(
        id = SpaceId("sp-1"),
        name = "Japan Trip",
        createdAt = Instant.fromEpochMilliseconds(1700000000000L),
        itemCount = 3,
        isUserCreated = true
    )
    val sampleItem = Item(
        id = ItemId("item-1"),
        contentType = ContentType.TEXT,
        rawStoragePath = "note.txt",
        extractedText = "Flight booking details",
        extractionStatus = ExtractionStatus.SUCCESS,
        capturedAt = Instant.fromEpochMilliseconds(1700000000000L),
        spaceId = null,
        clusterExplanation = null
    )
    TangleTheme(darkTheme = false) {
        MoveOrSplitItemDialog(
            item = sampleItem,
            spaces = listOf(sampleSpace),
            onDismiss = {},
            onMoveToSpace = {},
            onSplitToNewSpace = {}
        )
    }
}
