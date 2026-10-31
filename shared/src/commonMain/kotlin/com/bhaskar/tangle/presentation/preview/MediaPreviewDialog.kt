package com.bhaskar.tangle.presentation.preview

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.platform.MediaPreviewData
import com.bhaskar.tangle.domain.platform.decodeImageBitmap
import com.bhaskar.tangle.domain.platform.loadMediaPreview

@Composable
fun MediaPreviewDialog(
    item: Item,
    onDismiss: () -> Unit
) {
    var preview by remember(item.id) { mutableStateOf<MediaPreviewData?>(null) }

    LaunchedEffect(item.id, item.rawStoragePath, item.extractedText) {
        preview = loadMediaPreview(item)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.85f),
            shape = RoundedCornerShape(16.dp),
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = preview?.title ?: "Loading preview…",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${preview?.subtitle ?: item.contentType.name} • Read-Only Preview",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = onDismiss) {
                        Text("Close")
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                // Body
                val current = preview
                if (current == null) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else {
                    val bitmap = remember(current.imageBytes) {
                        current.imageBytes?.let { decodeImageBitmap(it) }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (bitmap != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 180.dp, max = 460.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                                    .padding(8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    bitmap = bitmap,
                                    contentDescription = current.title,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        if (current.tableRows.isNotEmpty()) {
                            ReadOnlyTablePreview(rows = current.tableRows)
                        }

                        if (!current.textContent.isNullOrBlank()) {
                            if (bitmap != null) {
                                Text(
                                    text = "Extracted Text",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            ) {
                                SelectionContainer {
                                    Text(
                                        text = current.textContent,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontFamily = FontFamily.Monospace
                                        ),
                                        modifier = Modifier.padding(14.dp)
                                    )
                                }
                            }
                        } else if (bitmap == null && current.tableRows.isEmpty()) {
                            Text(
                                text = "No previewable content found for this file.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadOnlyTablePreview(rows: List<List<String>>) {
    val colCount = rows.maxOfOrNull { it.size } ?: 0
    if (colCount == 0) return

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
            .clip(RoundedCornerShape(8.dp))
    ) {
        rows.forEachIndexed { rowIdx, row ->
            val isHeader = rowIdx == 0
            Row(
                modifier = Modifier.background(
                    when {
                        isHeader -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
                        rowIdx % 2 == 1 -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                        else -> MaterialTheme.colorScheme.surface
                    }
                )
            ) {
                for (colIdx in 0 until colCount) {
                    val cellValue = row.getOrNull(colIdx).orEmpty()
                    Box(
                        modifier = Modifier
                            .widthIn(min = 110.dp, max = 240.dp)
                            .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        SelectionContainer {
                            Text(
                                text = cellValue,
                                style = if (isHeader) {
                                    MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                                } else {
                                    MaterialTheme.typography.bodySmall
                                },
                                maxLines = 3
                            )
                        }
                    }
                }
            }
        }
    }
}
