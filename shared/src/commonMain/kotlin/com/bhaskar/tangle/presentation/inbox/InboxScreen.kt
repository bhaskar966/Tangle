package com.bhaskar.tangle.presentation.inbox

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.bhaskar.tangle.domain.inference.ModelDownloadState
import com.bhaskar.tangle.domain.inference.ModelStatus
import com.bhaskar.tangle.domain.model.ExtractionStatus
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.Space
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.platform.DocumentPreviewParser
import com.bhaskar.tangle.domain.usecase.ClusteringProgress
import com.bhaskar.tangle.presentation.preview.MediaPreviewDialog

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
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
    modifier: Modifier = Modifier
) {
    var showAddNoteDialog by remember { mutableStateOf(false) }
    var previewTarget by remember { mutableStateOf<Item?>(null) }
    var captionTarget by remember { mutableStateOf<Item?>(null) }
    var moveTarget by remember { mutableStateOf<Item?>(null) }
    var filterMode by remember { mutableStateOf(0) } // 0=All, 1=Unsorted, 2=Clustered, 3=Failed

    val spaceNameById = remember(state.spaces) { state.spaces.associate { it.id to it.name } }
    val filteredItems = remember(state.items, filterMode) {
        when (filterMode) {
            1 -> state.items.filter { it.spaceId == null }
            2 -> state.items.filter { it.spaceId != null }
            3 -> state.items.filter { it.extractionStatus == ExtractionStatus.FAILED }
            else -> state.items
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Button(onClick = { showAddNoteDialog = true }) {
                Text("+ Add Note")
            }
            if (onPickFile != null) {
                OutlinedButton(onClick = onPickFile) {
                    Text("Import File")
                }
            }
            FilledTonalButton(onClick = { onIntent(InboxIntent.SeedDemoItems) }) {
                Text("✨ Load Demo Dataset (8 Items)")
            }
            OutlinedButton(onClick = { onIntent(InboxIntent.AddSampleItems) }) {
                Text("Load Samples")
            }
            if (state.items.isNotEmpty()) {
                OutlinedButton(
                    onClick = { onIntent(InboxIntent.ReclusterAll) },
                    enabled = !clusteringProgress.isClustering
                ) {
                    Text("Re-cluster All")
                }
            }
            OutlinedButton(onClick = onOpenModelDownload) {
                Text(
                    when (modelStatus.llmState) {
                        ModelDownloadState.DOWNLOADED -> "AI Model: Ready"
                        ModelDownloadState.DOWNLOADING -> "Downloading (${modelStatus.llmProgressPct}%)"
                        ModelDownloadState.FAILED -> "AI Model: Retry"
                        ModelDownloadState.NOT_DOWNLOADED -> "Download AI Model"
                    }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(selected = filterMode == 0, onClick = { filterMode = 0 }, label = { Text("All (${state.items.size})") })
            FilterChip(selected = filterMode == 1, onClick = { filterMode = 1 }, label = { Text("Unsorted (${state.items.count { it.spaceId == null }})") })
            FilterChip(selected = filterMode == 2, onClick = { filterMode = 2 }, label = { Text("Clustered (${state.items.count { it.spaceId != null }})") })
            val failedCount = state.items.count { it.extractionStatus == ExtractionStatus.FAILED }
            if (failedCount > 0) {
                FilterChip(selected = filterMode == 3, onClick = { filterMode = 3 }, label = { Text("Needs Caption ($failedCount)") })
            }
        }

        if (state.isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (filteredItems.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Text("No items in this view.", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Click 'Load Demo Dataset (8 Items)' to immediately test extraction, embeddings, hybrid clustering, and explainability.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(onClick = { onIntent(InboxIntent.SeedDemoItems) }) {
                        Text("✨ Load Demo Dataset (8 Items)")
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredItems, key = { it.id.value }) { item ->
                    val isItemClustering = item.id == clusteringProgress.activeItemId ||
                        item.id in clusteringProgress.queuedItemIds ||
                        (item.extractionStatus == ExtractionStatus.PENDING) ||
                        (item.extractionStatus == ExtractionStatus.SUCCESS && item.spaceId == null && item.clusterExplanation == null)
                    InboxItemCard(
                        item = item,
                        spaceName = item.spaceId?.let { spaceNameById[it] },
                        isClustering = isItemClustering,
                        onLongPress = { onItemLongPress(item.id) },
                        onExplain = { onItemLongPress(item.id) },
                        onPreview = { previewTarget = item },
                        onMove = { moveTarget = item },
                        onCaption = { captionTarget = item },
                        onOpenSpace = { item.spaceId?.let(onOpenSpace) },
                        onDelete = { onIntent(InboxIntent.DeleteItem(item.id)) }
                    )
                }
            }
        }
    }

    if (showAddNoteDialog) {
        var noteText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddNoteDialog = false },
            title = { Text("Add Note / Fragment") },
            text = {
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    placeholder = { Text("Paste receipt, flight info, note, JSON, or markdown...") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onIntent(InboxIntent.AddNote(noteText))
                        showAddNoteDialog = false
                    },
                    enabled = noteText.isNotBlank()
                ) { Text("Capture & Cluster") }
            },
            dismissButton = {
                TextButton(onClick = { showAddNoteDialog = false }) { Text("Cancel") }
            }
        )
    }

    captionTarget?.let { item ->
        var caption by remember(item) { mutableStateOf(item.extractedText.orEmpty()) }
        AlertDialog(
            onDismissRequest = { captionTarget = null },
            title = { Text("Manual Caption / Edit Text") },
            text = {
                OutlinedTextField(
                    value = caption,
                    onValueChange = { caption = it },
                    placeholder = { Text("Enter caption or extracted text for this item...") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onIntent(InboxIntent.CaptionItem(item.id, caption))
                        captionTarget = null
                    },
                    enabled = caption.isNotBlank()
                ) { Text("Save & Re-Cluster") }
            },
            dismissButton = {
                TextButton(onClick = { captionTarget = null }) { Text("Cancel") }
            }
        )
    }

    previewTarget?.let { item ->
        MediaPreviewDialog(
            item = item,
            onDismiss = { previewTarget = null }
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
        title = { Text("Manual Override: Move or Split Item") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Select an existing Space:", style = MaterialTheme.typography.labelMedium)
                spaces.forEach { sp ->
                    OutlinedButton(
                        onClick = { onMoveToSpace(sp.id) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Move to: ${sp.name} (${sp.itemCount})")
                    }
                }
                if (item.spaceId != null) {
                    TextButton(
                        onClick = { onMoveToSpace(null) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Un-cluster (Move back to Unsorted)")
                    }
                }
                HorizontalDivider()
                Text("Or split into a new Space:", style = MaterialTheme.typography.labelMedium)
                OutlinedTextField(
                    value = newSpaceName,
                    onValueChange = { newSpaceName = it },
                    placeholder = { Text("New Space name...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSplitToNewSpace(newSpaceName) },
                enabled = newSpaceName.isNotBlank()
            ) { Text("Split to New Space") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun InboxItemCard(
    item: Item,
    spaceName: String? = null,
    isClustering: Boolean = false,
    onLongPress: () -> Unit,
    onExplain: () -> Unit = onLongPress,
    onPreview: (() -> Unit)? = null,
    onMove: (() -> Unit)? = null,
    onCaption: (() -> Unit)? = null,
    onOpenSpace: (() -> Unit)? = null,
    onDelete: () -> Unit
) {
    val fileName = DocumentPreviewParser.displayFileName(item.rawStoragePath)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = { (onPreview ?: onCaption)?.invoke() },
                onLongClick = onLongPress
            )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "${item.contentType.name} • $fileName",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = item.extractionStatus.name,
                    style = MaterialTheme.typography.labelSmall,
                    color = when (item.extractionStatus) {
                        ExtractionStatus.SUCCESS -> MaterialTheme.colorScheme.primary
                        ExtractionStatus.FAILED -> MaterialTheme.colorScheme.error
                        ExtractionStatus.PENDING -> MaterialTheme.colorScheme.secondary
                    }
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = item.extractedText ?: if (item.extractionStatus == ExtractionStatus.FAILED) {
                    "Unprocessed / No text extracted — tap 'Caption' to add manual description."
                } else {
                    "Processing..."
                },
                maxLines = 4,
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (item.spaceId != null) {
                    AssistChip(
                        onClick = { onOpenSpace?.invoke() },
                        label = { Text("🗂️ ${spaceName ?: "Assigned Space"}") }
                    )
                } else if (isClustering) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(12.dp),
                            strokeWidth = 2.dp
                        )
                        Text(
                            "Clustering…",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                } else {
                    Text("Unsorted", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                }
                item.clusterExplanation?.let { exp ->
                    val scorePct = exp.similarityScore?.let { " ${(it * 100).toInt()}%" }.orEmpty()
                    AssistChip(
                        onClick = onExplain,
                        label = { Text("Why: ${exp.decisionMethod.name}$scorePct") }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                if (onPreview != null) {
                    TextButton(onClick = onPreview) { Text("Preview") }
                }
                if (item.clusterExplanation != null) {
                    TextButton(onClick = onExplain) { Text("Why Cluster?") }
                }
                if (onCaption != null) {
                    TextButton(onClick = onCaption) {
                        Text(if (item.extractionStatus == ExtractionStatus.FAILED) "Add Caption" else "Edit")
                    }
                }
                if (onMove != null) {
                    TextButton(onClick = onMove) { Text("Move / Override") }
                }
                TextButton(onClick = onDelete) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
