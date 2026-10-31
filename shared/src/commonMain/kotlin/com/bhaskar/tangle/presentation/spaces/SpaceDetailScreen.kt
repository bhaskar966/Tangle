package com.bhaskar.tangle.presentation.spaces

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.presentation.inbox.InboxItemCard
import com.bhaskar.tangle.presentation.preview.MediaPreviewDialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpaceDetailScreen(
    state: SpaceDetailState,
    onBack: () -> Unit,
    onChat: () -> Unit,
    onItemLongPress: (ItemId) -> Unit,
    onItemUncluster: (ItemId) -> Unit = {},
    onItemDelete: (ItemId) -> Unit,
    modifier: Modifier = Modifier
) {
    var previewTarget by remember { mutableStateOf<Item?>(null) }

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
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = androidx.compose.ui.Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (state.items.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = androidx.compose.ui.Alignment.Center) {
                Text("No items in this space.")
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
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
}
