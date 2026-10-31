package com.bhaskar.tangle.presentation.spaces

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.tools.SpaceAction
import com.bhaskar.tangle.domain.tools.SpaceActionType
import com.bhaskar.tangle.presentation.inbox.InboxItemCard
import com.bhaskar.tangle.presentation.preview.MediaPreviewDialog

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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
    val clipboardManager = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("${state.space?.name ?: "Space"} (${state.items.size})") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Text("←")
                    }
                },
                actions = {
                    Button(onClick = onChat, modifier = Modifier.padding(end = 8.dp)) {
                        Text("💬 Scoped Chat")
                    }
                }
            )
        },
        modifier = modifier
    ) { padding ->
        if (state.isLoading) {
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (state.items.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("No items in this space.")
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (state.suggestedActions.isNotEmpty() || state.isActionsLoading) {
                    item(key = "smart_actions_header") {
                        SmartActionsBanner(
                            actions = state.suggestedActions,
                            isLoading = state.isActionsLoading,
                            onActionClick = { action ->
                                if (action.actionType == SpaceActionType.COPY_VALUE) {
                                    clipboardManager.setText(AnnotatedString(action.payload))
                                } else if (action.actionType == SpaceActionType.OPEN_LINK) {
                                    runCatching { uriHandler.openUri(action.payload) }
                                }
                                onIntent(SpaceDetailIntent.ExecuteAction(action))
                            },
                            onRefresh = { onIntent(SpaceDetailIntent.RefreshActions) }
                        )
                    }
                }

                items(state.items, key = { it.id.value }) { item ->
                    InboxItemCard(
                        item = item,
                        spaceName = state.space?.name,
                        onLongPress = { onItemLongPress(item.id) },
                        onExplain = { onItemLongPress(item.id) },
                        onPreview = { previewTarget = item },
                        onMove = { onItemUncluster(item.id) },
                        onDelete = { onItemDelete(item.id) }
                    )
                }
            }
        }
    }

    previewTarget?.let { item ->
        MediaPreviewDialog(
            item = item,
            onDismiss = { previewTarget = null }
        )
    }

    state.selectedAction?.let { action ->
        AlertDialog(
            onDismissRequest = { onIntent(SpaceDetailIntent.DismissSelectedAction) },
            title = { Text("⚡ ${action.label}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(action.payload, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = action.reasoning,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        clipboardManager.setText(AnnotatedString(action.payload))
                        onIntent(SpaceDetailIntent.DismissSelectedAction)
                    }
                ) {
                    Text("Copy Value")
                }
            },
            dismissButton = {
                TextButton(onClick = { onIntent(SpaceDetailIntent.DismissSelectedAction) }) {
                    Text("Close")
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SmartActionsBanner(
    actions: List<SpaceAction>,
    isLoading: Boolean,
    onActionClick: (SpaceAction) -> Unit,
    onRefresh: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "⚡ Smart Actions (FunctionGemma)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp
                        )
                    }
                }
                TextButton(
                    onClick = onRefresh,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text("Refresh", style = MaterialTheme.typography.labelSmall)
                }
            }

            if (actions.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    actions.forEach { action ->
                        val icon = when (action.actionType) {
                            SpaceActionType.COPY_VALUE -> "📋"
                            SpaceActionType.SUM_EXPENSES -> "💰"
                            SpaceActionType.REMINDER -> "⏰"
                            SpaceActionType.OPEN_LINK -> "🔗"
                            SpaceActionType.SUMMARY_NOTE -> "📝"
                        }
                        ElevatedAssistChip(
                            onClick = { onActionClick(action) },
                            label = { Text("$icon ${action.label}") }
                        )
                    }
                }
            }
        }
    }
}
