package com.bhaskar.tangle.presentation.spaces

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.bhaskar.tangle.domain.model.Space

@Composable
fun SpacesScreen(
    state: SpacesState,
    onIntent: (SpacesIntent) -> Unit,
    modifier: Modifier = Modifier
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<Space?>(null) }
    var mergeSource by remember { mutableStateOf<Space?>(null) }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Spaces (${state.spaces.size})", style = MaterialTheme.typography.titleMedium)
            Button(onClick = { showCreateDialog = true }) {
                Text("+ New Space")
            }
        }

        if (state.isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (state.spaces.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No spaces created yet. Add items in Inbox or create a Space.")
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.spaces, key = { it.id.value }) { space ->
                    SpaceCard(
                        space = space,
                        canMerge = state.spaces.size > 1,
                        onClick = { onIntent(SpacesIntent.OpenSpace(space.id)) },
                        onRename = { renameTarget = space },
                        onMerge = { mergeSource = space },
                        onDelete = { onIntent(SpacesIntent.DeleteSpace(space.id)) }
                    )
                }
            }
        }
    }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Create Space") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = { Text("Space name (e.g. Japan Trip)") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onIntent(SpacesIntent.CreateSpace(name))
                        showCreateDialog = false
                    },
                    enabled = name.isNotBlank()
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
            }
        )
    }

    renameTarget?.let { space ->
        var newName by remember(space) { mutableStateOf(space.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Space") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onIntent(SpacesIntent.RenameSpace(space.id, newName))
                        renameTarget = null
                    },
                    enabled = newName.isNotBlank()
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    mergeSource?.let { source ->
        val others = state.spaces.filter { it.id != source.id }
        AlertDialog(
            onDismissRequest = { mergeSource = null },
            title = { Text("Merge '${source.name}' into:") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    others.forEach { target ->
                        OutlinedButton(
                            onClick = {
                                onIntent(SpacesIntent.MergeSpace(source.id, target.id))
                                mergeSource = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("${target.name} (${target.itemCount} items)")
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { mergeSource = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun SpaceCard(
    space: Space,
    canMerge: Boolean,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onMerge: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = space.name, style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = "${space.itemCount} items", style = MaterialTheme.typography.bodySmall)
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onRename) { Text("Rename") }
                if (canMerge) {
                    TextButton(onClick = onMerge) { Text("Merge") }
                }
                TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}
