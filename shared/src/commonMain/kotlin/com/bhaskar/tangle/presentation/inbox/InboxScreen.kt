package com.bhaskar.tangle.presentation.inbox

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import tangle.shared.generated.resources.*
import com.bhaskar.tangle.presentation.theme.dimens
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
import kotlin.time.Instant

/**
 * Inbox Screen: "The Sorting Table":
 * - Top: Display title "Inbox" + Wi-Fi Peer Sync + AI Cascade + Overflow menu (⋮)
 * - Dual "Drop or Ask" composer (sunken, instant capture or recall)
 * - Sorting strip with progress dots and plain language status
 * - Outline filter pills: All, Unsorted, Space pills with pigment dots
 * - 2-column masonry grid of FragmentCard variants with earned color
 * - Empty state with 7x5 dot field and "Load 8 Sample Memories" button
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
    var composerText by remember { mutableStateOf("") }

    LaunchedEffect(stagedDraftText) {
        if (!stagedDraftText.isNullOrBlank()) {
            composerText = if (composerText.isBlank()) stagedDraftText else "$composerText\n$stagedDraftText"
            onClearStagedDraft?.invoke()
        }
    }
    var previewTarget by remember { mutableStateOf<Item?>(null) }
    var captionTarget by remember { mutableStateOf<Item?>(null) }
    var moveTarget by remember { mutableStateOf<Item?>(null) }
    var deleteConfirmItem by remember { mutableStateOf<Item?>(null) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    val gridState = rememberLazyGridState()

    val filterMode = state.filterMode
    val filterSpaceId = state.filterSpaceId
    val filteredItems = state.filteredItems
    val failedCount = state.failedCount
    val unsortedCount = state.unsortedCount
    val spacesById = state.spacesById

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(TangleTheme.colors.canvas)
    ) {
        // --- TOP BAR: Display title + Peer Mesh & AI Models buttons ---
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = TangleTheme.dimens.spacing.xxl, vertical = TangleTheme.dimens.spacing.lg),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(Res.string.nav_inbox),
                style = TangleTheme.typography.display,
                color = TangleTheme.colors.ink
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(TangleTheme.dimens.spacing.md),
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
                        onClick = { showOverflowMenu = true }
                    )
                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = { showOverflowMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.inbox_load_sample_dataset), style = TangleTheme.typography.body) },
                            onClick = {
                                showOverflowMenu = false
                                onIntent(InboxIntent.SeedDemoItems)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.inbox_recluster_all), style = TangleTheme.typography.body) },
                            onClick = {
                                showOverflowMenu = false
                                onIntent(InboxIntent.ReclusterAll)
                            }
                        )
                    }
                }
            }
        }

        // --- DUAL "DROP OR ASK" COMPOSER ---
        Composer(
            value = composerText,
            onValueChange = { composerText = it },
            onSubmit = {
                if (composerText.isNotBlank()) {
                    onIntent(InboxIntent.AddNote(composerText.trim()))
                    composerText = ""
                }
            },
            onPickFile = onPickFile,
            onAskSubmit = { query ->
                composerText = ""
                onAskAI(query)
            },
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
        )

        // --- SORTING STRIP (only while sorting or reviewing failed) ---
        if (clusteringProgress.isClustering) {
            val total = clusteringProgress.totalInBatch.coerceAtLeast(1)
            val current = (clusteringProgress.completedInBatch + 1).coerceAtMost(total)
            SortingStrip(
                visible = true,
                processedCount = current,
                totalCount = total,
                failedCount = failedCount,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
            )
        } else if (failedCount > 0) {
            SortingStrip(
                visible = true,
                processedCount = 0,
                totalCount = failedCount,
                failedCount = failedCount,
                onReviewClick = { onIntent(InboxIntent.SelectFilter(3, null)) },
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
            )
        }

        // --- FILTER PILL ROW ---
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = TangleTheme.dimens.spacing.lg, vertical = TangleTheme.dimens.spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(TangleTheme.dimens.spacing.sm)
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

            // Space filter pills with earned color pigment dot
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

        // --- BODY: 2-COLUMN MASONRY GRID ---
        if (state.isLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                DotPulse(modifier = Modifier.size(TangleTheme.dimens.component.buttonHeight))
            }
        } else if (filteredItems.isEmpty()) {
            // Empty state: 7x5 field of meterOff dots + copy + "Try with sample items"
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(TangleTheme.dimens.spacing.xxl),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(TangleTheme.dimens.spacing.md),
                    modifier = Modifier.padding(bottom = TangleTheme.dimens.spacing.xxxl)
                ) {
                    DotField(
                        itemCount = 0,
                        cols = 7,
                        rows = 5,
                        height = 60.dp,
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
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = TangleTheme.dimens.spacing.lg,
                    end = TangleTheme.dimens.spacing.lg,
                    top = TangleTheme.dimens.spacing.sm,
                    bottom = 120.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(TangleTheme.dimens.spacing.md),
                verticalArrangement = Arrangement.spacedBy(TangleTheme.dimens.spacing.md)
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
                        onClick = { previewTarget = item },
                        onLongClick = { onItemLongPress(item.id) },
                        onWhyClick = { onItemLongPress(item.id) },
                        onEditCaption = { captionTarget = item },
                        onMoveToSpace = { moveTarget = item },
                        onUncluster = if (item.spaceId != null) {
                            { onIntent(InboxIntent.MoveItem(item.id, null)) }
                        } else {
                            null
                        },
                        onDelete = { deleteConfirmItem = item }
                    )
                }
            }
        }
    }

    // --- OVERLAYS: PREVIEWS & OVERRIDES ---
    previewTarget?.let { item ->
        MediaPreviewDialog(
            item = item,
            onDismiss = { previewTarget = null }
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
                        onIntent(InboxIntent.DeleteItem(item.id))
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

    captionTarget?.let { item ->
        var caption by remember(item) { mutableStateOf(item.extractedText.orEmpty()) }
        AlertDialog(
            onDismissRequest = { captionTarget = null },
            title = { Text(stringResource(Res.string.inbox_manual_caption_title), style = TangleTheme.typography.title) },
            text = {
                OutlinedTextField(
                    value = caption,
                    onValueChange = { caption = it },
                    placeholder = { Text(stringResource(Res.string.inbox_manual_caption_placeholder)) },
                    modifier = Modifier.fillMaxWidth().height(120.dp),
                    shape = RoundedCornerShape(TangleTheme.dimens.radius.lg)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onIntent(InboxIntent.CaptionItem(item.id, caption))
                        captionTarget = null
                    },
                    enabled = caption.isNotBlank(),
                    shape = CircleShape
                ) { Text(stringResource(Res.string.inbox_save_and_sort), style = TangleTheme.typography.label) }
            },
            dismissButton = {
                TextButton(onClick = { captionTarget = null }) { Text(stringResource(Res.string.btn_cancel), style = TangleTheme.typography.label) }
            }
        )
    }

    moveTarget?.let { item ->
        MoveOrSplitItemDialog(
            item = item,
            spaces = state.spaces,
            onDismiss = { moveTarget = null },
            onMoveToSpace = { targetId ->
                onIntent(InboxIntent.MoveItem(item.id, targetId))
                moveTarget = null
            },
            onSplitToNewSpace = { name ->
                onIntent(InboxIntent.SplitToNewSpace(item.id, name))
                moveTarget = null
            }
        )
    }
}

@Composable
fun MoveOrSplitItemDialog(
    item: Item,
    spaces: List<Space>,
    onDismiss: () -> Unit,
    onMoveToSpace: (SpaceId?) -> Unit,
    onSplitToNewSpace: (String) -> Unit
) {
    var newSpaceName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.inbox_move_or_split_title), style = TangleTheme.typography.title) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(TangleTheme.dimens.spacing.sm)
            ) {
                Text(stringResource(Res.string.inbox_or_split_new_space), style = TangleTheme.typography.label)
                OutlinedTextField(
                    value = newSpaceName,
                    onValueChange = { newSpaceName = it },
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

                Text(stringResource(Res.string.inbox_select_existing_space), style = TangleTheme.typography.label)
                spaces.forEach { sp ->
                    val isCurrent = item.spaceId == sp.id
                    OutlinedButton(
                        onClick = { onMoveToSpace(sp.id) },
                        enabled = !isCurrent,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(TangleTheme.dimens.radius.md)
                    ) {
                        Text(
                            text = if (isCurrent) "${sp.name} (Current)" else "${sp.name} (${sp.itemCount} items)",
                            style = TangleTheme.typography.body
                        )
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
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.btn_cancel), style = TangleTheme.typography.label) }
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
