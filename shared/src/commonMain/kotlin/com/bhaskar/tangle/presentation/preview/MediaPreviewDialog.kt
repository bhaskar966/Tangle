package com.bhaskar.tangle.presentation.preview

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.platform.MediaPreviewData
import com.bhaskar.tangle.domain.platform.ThumbnailBitmapCache
import com.bhaskar.tangle.domain.platform.decodeImageBitmap
import com.bhaskar.tangle.domain.platform.loadMediaPreview
import com.bhaskar.tangle.domain.platform.thumbnailCacheKeyForItem
import com.bhaskar.tangle.presentation.components.DotPulse
import com.bhaskar.tangle.presentation.components.TangleIcons
import com.bhaskar.tangle.presentation.theme.TangleTheme
import com.bhaskar.tangle.presentation.theme.dimens
import com.bhaskar.tangle.presentation.util.createClipEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import tangle.shared.generated.resources.Res
import tangle.shared.generated.resources.btn_close
import tangle.shared.generated.resources.preview_loading
import tangle.shared.generated.resources.preview_subtitle_format
import tangle.shared.generated.resources.preview_unavailable

/**
 * Media and Fragment Preview Bottom Sheet:
 * - 32 dp top radius sheet
 * - Displays Title, Summarized Description, Visual Preview (Image / Web og:image / PDF / Spreadsheet),
 *   and a "See Original" button to inspect the raw parsed webpage/document/OCR data.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaPreviewSheet(
    item: Item,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var preview by remember(item.id) { mutableStateOf<MediaPreviewData?>(null) }
    var preDecodedBitmap by remember(item.id) {
        mutableStateOf(ThumbnailBitmapCache.get(thumbnailCacheKeyForItem(item)))
    }
    var showLoadingFallback by remember(item.id) { mutableStateOf(false) }

    LaunchedEffect(item.id) {
        delay(150L)
        if (preview == null) {
            showLoadingFallback = true
        }
    }

    LaunchedEffect(item.id, item.rawStoragePath, item.extractedText) {
        val loaded = withContext(Dispatchers.IO) {
            loadMediaPreview(item)
        }
        val decoded = preDecodedBitmap ?: loaded.imageBytes?.let { bytes ->
            withContext(Dispatchers.Default) {
                decodeImageBitmap(bytes)
            }
        }
        preDecodedBitmap = decoded
        preview = loaded
    }

    if (preview != null || showLoadingFallback) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
            containerColor = TangleTheme.colors.surface,
            contentColor = TangleTheme.colors.ink,
            scrimColor = if (TangleTheme.colors.isDark) Color(0x99000000) else Color(0x6616161A),
            dragHandle = { BottomSheetDefaults.DragHandle(color = TangleTheme.colors.hairline) },
            modifier = modifier
        ) {
            MediaPreviewContent(
                preview = preview,
                preDecodedBitmap = preDecodedBitmap,
                fallbackContentType = item.contentType.name,
                onDismiss = onDismiss
            )
        }
    }
}

/**
 * Compatibility entry-point delegating to MediaPreviewSheet.
 */
@Composable
fun MediaPreviewDialog(
    item: Item,
    onDismiss: () -> Unit
) {
    MediaPreviewSheet(
        item = item,
        onDismiss = onDismiss
    )
}

@Composable
fun MediaPreviewContent(
    preview: MediaPreviewData?,
    fallbackContentType: String = "DOCUMENT",
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    preDecodedBitmap: ImageBitmap? = null
) {
    val uriHandler = LocalUriHandler.current
    val clipboard = LocalClipboard.current
    val coroutineScope = rememberCoroutineScope()
    var showOriginalData by remember(preview?.title) { mutableStateOf(false) }
    var copiedFeedback by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = TangleTheme.dimens.spacing.xl)
            .padding(bottom = TangleTheme.dimens.spacing.xl)
    ) {
        // --- HEADER ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = preview?.title ?: stringResource(Res.string.preview_loading),
                    style = TangleTheme.typography.headline.copy(fontWeight = FontWeight.SemiBold),
                    color = TangleTheme.colors.ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(Res.string.preview_subtitle_format, preview?.subtitle ?: fallbackContentType),
                    style = TangleTheme.typography.caption,
                    color = TangleTheme.colors.ink2
                )
            }
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.btn_close), style = TangleTheme.typography.label, color = TangleTheme.colors.ink)
            }
        }

        HorizontalDivider(
            thickness = 1.dp,
            color = TangleTheme.colors.hairline,
            modifier = Modifier.padding(vertical = TangleTheme.dimens.spacing.md)
        )

        // --- BODY ---
        val current = preview
        if (current == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp),
                contentAlignment = Alignment.Center
            ) {
                DotPulse(modifier = Modifier.size(36.dp))
            }
        } else {
            var bitmap by remember(current.imageBytes, preDecodedBitmap) {
                mutableStateOf(preDecodedBitmap)
            }
            LaunchedEffect(current.imageBytes, preDecodedBitmap) {
                if (bitmap == null && current.imageBytes != null) {
                    bitmap = withContext(Dispatchers.Default) {
                        decodeImageBitmap(current.imageBytes)
                    }
                }
            }
            val loadedBitmap = bitmap
            val summaryText = current.summaryDescription?.takeIf { it.isNotBlank() }
                ?: current.textContent?.lines()?.take(3)?.joinToString(" ")?.takeIf { it.isNotBlank() }
            val rawOriginalText = current.originalData?.takeIf { it.isNotBlank() }
                ?: current.textContent?.takeIf { it.isNotBlank() }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(TangleTheme.dimens.spacing.md)
            ) {
                // 1. Visual Preview Well (Image, Fetched Web og:image, or Rendered PDF Page)
                if (loadedBitmap != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(TangleTheme.dimens.radius.lg))
                            .background(TangleTheme.colors.surfaceSunken)
                            .border(1.dp, TangleTheme.colors.hairline, RoundedCornerShape(TangleTheme.dimens.radius.lg))
                            .padding(TangleTheme.dimens.spacing.md),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = loadedBitmap,
                            contentDescription = current.title,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 280.dp)
                                .clip(RoundedCornerShape(TangleTheme.dimens.radius.sm))
                        )
                    }
                }

                // 2. Summarized Description / Overview Card (Always shown when available)
                if (!summaryText.isNullOrBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(TangleTheme.colors.surfaceSunken)
                            .border(1.dp, TangleTheme.colors.hairline, RoundedCornerShape(16.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Summary & Description",
                            style = TangleTheme.typography.label.copy(fontWeight = FontWeight.SemiBold),
                            color = TangleTheme.colors.ink2
                        )
                        SelectionContainer {
                            Text(
                                text = summaryText,
                                style = TangleTheme.typography.body,
                                color = TangleTheme.colors.ink
                            )
                        }

                        if (current.signals.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                current.signals.forEach { (label, detail) ->
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(TangleTheme.colors.surface)
                                            .border(0.5.dp, TangleTheme.colors.hairline, RoundedCornerShape(8.dp))
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = "$label: $detail",
                                            style = TangleTheme.typography.caption,
                                            color = TangleTheme.colors.ink2
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. Table preview for spreadsheets / CSVs
                if (current.tableRows.isNotEmpty()) {
                    ReadOnlyTablePreview(rows = current.tableRows)
                }

                // 4. Action Row: "See Original" (Parsed Data) + "Open Webpage" (for links)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!rawOriginalText.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (showOriginalData) TangleTheme.colors.ink else TangleTheme.colors.surfaceSunken)
                                .border(1.dp, TangleTheme.colors.hairline, CircleShape)
                                .clickable { showOriginalData = !showOriginalData }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = TangleIcons.FileText,
                                    contentDescription = null,
                                    tint = if (showOriginalData) TangleTheme.colors.onInk else TangleTheme.colors.ink,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (showOriginalData) "Hide Original Data" else "See Original",
                                    style = TangleTheme.typography.label,
                                    color = if (showOriginalData) TangleTheme.colors.onInk else TangleTheme.colors.ink
                                )
                            }
                        }
                    }

                    if (!current.sourceUrl.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(TangleTheme.colors.surfaceSunken)
                                .border(1.dp, TangleTheme.colors.hairline, CircleShape)
                                .clickable { runCatching { uriHandler.openUri(current.sourceUrl) } }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = TangleIcons.ExternalLink,
                                    contentDescription = "Open Original Link",
                                    tint = TangleTheme.colors.accentPrimary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Open Webpage",
                                    style = TangleTheme.typography.label,
                                    color = TangleTheme.colors.ink
                                )
                            }
                        }
                    }
                }

                // 5. Expandable "See Original" Parsed Data Inspector
                AnimatedVisibility(visible = showOriginalData && !rawOriginalText.isNullOrBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(TangleTheme.dimens.radius.lg))
                            .background(TangleTheme.colors.surfaceSunken)
                            .border(1.dp, TangleTheme.colors.hairline, RoundedCornerShape(TangleTheme.dimens.radius.lg))
                            .padding(TangleTheme.dimens.spacing.md),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Original Parsed Data",
                                style = TangleTheme.typography.label.copy(fontWeight = FontWeight.SemiBold),
                                color = TangleTheme.colors.ink2
                            )
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(TangleTheme.colors.surface)
                                    .border(0.5.dp, TangleTheme.colors.hairline, CircleShape)
                                    .clickable {
                                        val toCopy = rawOriginalText.orEmpty()
                                        coroutineScope.launch {
                                            clipboard.setClipEntry(createClipEntry(toCopy))
                                            copiedFeedback = true
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = if (copiedFeedback) "Copied" else "Copy Raw",
                                    style = TangleTheme.typography.caption,
                                    color = TangleTheme.colors.ink
                                )
                            }
                        }

                        val originalText = rawOriginalText.orEmpty()
                        if (originalText.length <= 4_000) {
                            SelectionContainer {
                                Text(
                                    text = originalText,
                                    style = TangleTheme.typography.bodySmall.copy(
                                        fontFamily = FontFamily.Monospace
                                    ),
                                    color = TangleTheme.colors.ink
                                )
                            }
                        } else {
                            val chunks = remember(originalText) { splitIntoDisplayChunks(originalText) }
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 360.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                items(chunks) { chunk ->
                                    SelectionContainer {
                                        Text(
                                            text = chunk,
                                            style = TangleTheme.typography.bodySmall.copy(
                                                fontFamily = FontFamily.Monospace
                                            ),
                                            color = TangleTheme.colors.ink
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (loadedBitmap == null && current.tableRows.isEmpty() && summaryText.isNullOrBlank() && rawOriginalText.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = TangleTheme.dimens.spacing.xxl),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(Res.string.preview_unavailable),
                            style = TangleTheme.typography.body,
                            color = TangleTheme.colors.ink2
                        )
                    }
                }
            }
        }
    }
}

private fun splitIntoDisplayChunks(text: String, targetChunkSize: Int = 2_000): List<String> {
    if (text.length <= targetChunkSize) return listOf(text)
    val chunks = mutableListOf<String>()
    var start = 0
    while (start < text.length) {
        val tentativeEnd = (start + targetChunkSize).coerceAtMost(text.length)
        if (tentativeEnd >= text.length) {
            chunks.add(text.substring(start))
            break
        }
        val newlineIdx = text.lastIndexOf('\n', startIndex = tentativeEnd)
        val splitEnd = if (newlineIdx > start + (targetChunkSize / 2)) newlineIdx + 1 else tentativeEnd
        chunks.add(text.substring(start, splitEnd).trimEnd('\n'))
        start = splitEnd
    }
    return chunks
}

@Composable
private fun ReadOnlyTablePreview(rows: List<List<String>>) {
    val colCount = rows.maxOfOrNull { it.size } ?: 0
    if (colCount == 0) return

    val displayRows = remember(rows) { rows.take(60) }
    val borderColor = TangleTheme.colors.hairline
    val headerBg = TangleTheme.colors.surfaceSunken
    val zebraBg = TangleTheme.colors.surfaceSunken.copy(alpha = 0.45f)
    val defaultBg = TangleTheme.colors.surface

    Column(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .border(1.dp, borderColor, RoundedCornerShape(12.dp))
                .clip(RoundedCornerShape(12.dp))
        ) {
            displayRows.forEachIndexed { rowIdx, row ->
                val isHeader = rowIdx == 0
                Row(
                    modifier = Modifier.background(
                        when {
                            isHeader -> headerBg
                            rowIdx % 2 == 1 -> zebraBg
                            else -> defaultBg
                        }
                    )
                ) {
                    for (colIdx in 0 until colCount) {
                        val cellValue = row.getOrNull(colIdx).orEmpty()
                        Box(
                            modifier = Modifier
                                .widthIn(min = 110.dp, max = 240.dp)
                                .border(0.5.dp, borderColor)
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            SelectionContainer {
                                Text(
                                    text = cellValue,
                                    style = if (isHeader) {
                                        TangleTheme.typography.label.copy(fontWeight = FontWeight.Bold)
                                    } else {
                                        TangleTheme.typography.bodySmall
                                    },
                                    color = TangleTheme.colors.ink,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
        if (rows.size > 60) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Showing first 60 of ${rows.size} rows • Tap See Original for full data",
                style = TangleTheme.typography.caption,
                color = TangleTheme.colors.ink2
            )
        }
    }
}

@Preview
@Composable
fun MediaPreviewTextPreview() {
    val samplePreview = MediaPreviewData(
        title = "Tangle System Architecture",
        subtitle = "Markdown Document",
        summaryDescription = "Overview of Tangle's local-first storage, FunctionGemma smart action generation, and semantic clustering via LiteRT embeddings.",
        originalData = "# Tangle System Architecture\n\n- On-device local-first storage\n- FunctionGemma smart action generation\n- Semantic clustering via LiteRT embeddings",
        textContent = "# Tangle System Architecture\n\n- On-device local-first storage\n- FunctionGemma smart action generation\n- Semantic clustering via LiteRT embeddings"
    )
    TangleTheme(darkTheme = false) {
        Surface(
            color = TangleTheme.colors.surface,
            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
        ) {
            MediaPreviewContent(
                preview = samplePreview,
                onDismiss = {}
            )
        }
    }
}

@Preview
@Composable
fun MediaPreviewTablePreview() {
    val samplePreview = MediaPreviewData(
        title = "quarterly_budget.csv",
        subtitle = "Spreadsheet Table",
        summaryDescription = "Columns: Category, Q1 Allocation, Q2 Allocation — Compute: $12,000, Hardware: $8,500",
        tableRows = listOf(
            listOf("Category", "Q1 Allocation", "Q2 Allocation", "Status"),
            listOf("Compute", "$12,000", "$14,500", "Approved"),
            listOf("Hardware", "$8,500", "$6,000", "Pending"),
            listOf("Tooling", "$2,100", "$2,100", "Active")
        )
    )
    TangleTheme(darkTheme = false) {
        Surface(
            color = TangleTheme.colors.surface,
            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
        ) {
            MediaPreviewContent(
                preview = samplePreview,
                onDismiss = {}
            )
        }
    }
}

@Preview
@Composable
fun MediaPreviewDarkPreview() {
    val samplePreview = MediaPreviewData(
        title = "quant_benchmarks.json",
        subtitle = "JSON Raw Extract",
        summaryDescription = "Gemma-2-2B-IT int4 quantization benchmark reaching 42.6 tokens/second.",
        originalData = "{\n  \"model\": \"Gemma-2-2B-IT\",\n  \"quantization\": \"int4\",\n  \"tokens_per_second\": 42.6\n}",
        textContent = "{\n  \"model\": \"Gemma-2-2B-IT\",\n  \"quantization\": \"int4\",\n  \"tokens_per_second\": 42.6\n}"
    )
    TangleTheme(darkTheme = true) {
        Surface(
            color = TangleTheme.colors.surface,
            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
        ) {
            MediaPreviewContent(
                preview = samplePreview,
                onDismiss = {}
            )
        }
    }
}

@Preview
@Composable
fun MediaPreviewLoadingPreview() {
    TangleTheme(darkTheme = false) {
        Surface(
            color = TangleTheme.colors.surface,
            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
        ) {
            MediaPreviewContent(
                preview = null,
                onDismiss = {}
            )
        }
    }
}
