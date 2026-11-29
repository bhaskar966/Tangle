package com.bhaskar.tangle.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.model.ExtractionStatus
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.detectedAmount
import com.bhaskar.tangle.domain.model.documentBadgeLabel
import com.bhaskar.tangle.domain.model.documentPreviewLines
import com.bhaskar.tangle.domain.model.isDocumentSheet
import com.bhaskar.tangle.domain.model.isSpreadsheet
import com.bhaskar.tangle.domain.model.sourceUri
import com.bhaskar.tangle.domain.model.spreadsheetPreviewCells
import com.bhaskar.tangle.domain.model.webDomain
import com.bhaskar.tangle.domain.platform.ThumbnailBitmapCache
import com.bhaskar.tangle.domain.platform.loadThumbnailBitmapForItem
import com.bhaskar.tangle.domain.platform.thumbnailCacheKeyForItem
import com.bhaskar.tangle.domain.util.getCurrentInstant
import com.bhaskar.tangle.presentation.theme.TangleTheme

private val THUMB_INNER_SHAPE = RoundedCornerShape(10.dp)
private val THUMB_BADGE_BG = Color(0xA6141417)
private val THUMB_BADGE_BORDER = Color.White.copy(alpha = 0.14f)

/**
 * Universal Content-Aware Thumbnail for Item Cards:
 * - Uses TangleTheme.typography tokens throughout (zero hardcoded system styles)
 * - Clean tonal layering (`surface` paper inside `surfaceSunken` well, zero border soup)
 * - Authentic domain/document headers (no fake OS window dots)
 */
@Composable
fun ItemContentThumbnail(
    item: Item,
    modifier: Modifier = Modifier,
    height: Dp = 112.dp,
    cornerRadius: Dp = 12.dp,
    showOverlayBadges: Boolean = true
) {
    val uriHandler = LocalUriHandler.current
    val webUrl = item.sourceUri
    val webDomain = item.webDomain
    val isSheet = item.isSpreadsheet
    val thumbKey = thumbnailCacheKeyForItem(item)

    var imageBitmap by remember(thumbKey) {
        mutableStateOf(ThumbnailBitmapCache.get(thumbKey))
    }

    if (thumbKey != null && imageBitmap == null) {
        LaunchedEffect(thumbKey) {
            if (imageBitmap == null) {
                imageBitmap = loadThumbnailBitmapForItem(item)
            }
        }
    }

    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(TangleTheme.colors.surfaceSunken)
            .border(0.5.dp, TangleTheme.colors.hairline, shape)
    ) {
        val currentBitmap = imageBitmap
        when {
            currentBitmap != null -> {
                Image(
                    bitmap = currentBitmap,
                    contentDescription = webDomain ?: item.contentType.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            isSheet -> {
                SpreadsheetThumbnailGrid(
                    cells = item.spreadsheetPreviewCells,
                    hasTopOverlay = showOverlayBadges
                )
            }

            item.isDocumentSheet -> {
                DocumentSheetThumbnail(
                    lines = item.documentPreviewLines,
                    badgeLabel = item.documentBadgeLabel,
                    hasTopOverlay = showOverlayBadges
                )
            }

            webUrl != null -> {
                WebPageFallbackThumbnail(
                    domain = webDomain ?: "web",
                    lines = item.documentPreviewLines,
                    hasTopOverlay = showOverlayBadges
                )
            }

            item.detectedAmount != null -> {
                ReceiptStubThumbnail(
                    amount = item.detectedAmount.orEmpty(),
                    lines = item.documentPreviewLines,
                    hasTopOverlay = showOverlayBadges
                )
            }

            else -> {
                NoteSheetThumbnail(
                    lines = item.documentPreviewLines,
                    isFailed = item.extractionStatus == ExtractionStatus.FAILED,
                    hasTopOverlay = showOverlayBadges
                )
            }
        }

        if (showOverlayBadges) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(7.dp)
                    .clip(CircleShape)
                    .background(THUMB_BADGE_BG)
                    .border(0.5.dp, THUMB_BADGE_BORDER, CircleShape)
            ) {
                if (webUrl != null) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = TangleIcons.Globe,
                            contentDescription = "Web Link",
                            tint = Color.White,
                            modifier = Modifier.size(10.dp)
                        )
                        Text(
                            text = webDomain ?: "WEB",
                            style = TangleTheme.typography.diag.copy(fontSize = 10.sp, lineHeight = 12.sp),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    val label = when {
                        isSheet -> "SHEET"
                        item.detectedAmount != null && item.contentType == ContentType.TEXT -> "RECEIPT"
                        else -> item.contentType.name
                    }
                    Text(
                        text = label,
                        style = TangleTheme.typography.diag.copy(fontSize = 10.sp, lineHeight = 12.sp),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }

            if (webUrl != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(7.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(THUMB_BADGE_BG)
                        .border(0.5.dp, THUMB_BADGE_BORDER, CircleShape)
                        .clickable { runCatching { uriHandler.openUri(webUrl) } },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = TangleIcons.ExternalLink,
                        contentDescription = "Open Webpage",
                        tint = Color.White,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SpreadsheetThumbnailGrid(
    cells: List<List<String>>,
    hasTopOverlay: Boolean
) {
    val colCount = (cells.maxOfOrNull { it.size } ?: 3).coerceIn(2, 3)
    val rows = cells.take(4)
    val rowCount = rows.size.coerceAtLeast(1)
    val hairlineColor = TangleTheme.colors.hairline
    val headerFill = TangleTheme.colors.surfaceSunken.copy(alpha = 0.7f)
    val altRowFill = TangleTheme.colors.surfaceSunken.copy(alpha = 0.3f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 8.dp, end = 8.dp, top = if (hasTopOverlay) 28.dp else 8.dp, bottom = 8.dp)
            .clip(THUMB_INNER_SHAPE)
            .background(TangleTheme.colors.surface)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val rowHeight = size.height / rowCount
            drawRect(color = headerFill, size = Size(size.width, rowHeight))
            if (rowCount > 2) {
                drawRect(
                    color = altRowFill,
                    topLeft = Offset(0f, rowHeight * 2f),
                    size = Size(size.width, rowHeight)
                )
            }
            val strokePx = 0.5.dp.toPx()
            for (r in 1 until rowCount) {
                val y = rowHeight * r
                drawLine(hairlineColor, Offset(0f, y), Offset(size.width, y), strokePx)
            }
            val colWidth = size.width / colCount
            for (c in 1 until colCount) {
                val x = colWidth * c
                drawLine(hairlineColor, Offset(x, 0f), Offset(x, size.height), strokePx)
            }
        }

        val cellHeaderStyle = TangleTheme.typography.diag.copy(
            fontSize = 10.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.Medium
        )
        val cellBodyStyle = TangleTheme.typography.diag.copy(
            fontSize = 10.sp,
            lineHeight = 12.sp
        )

        Column(modifier = Modifier.fillMaxSize()) {
            rows.forEachIndexed { rowIdx, row ->
                val isHeader = rowIdx == 0
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (colIdx in 0 until colCount) {
                        val value = row.getOrNull(colIdx).orEmpty().ifBlank { "—" }
                        Text(
                            text = value,
                            style = if (isHeader) cellHeaderStyle else cellBodyStyle,
                            color = if (isHeader) TangleTheme.colors.ink else TangleTheme.colors.ink2,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 5.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DocumentSheetThumbnail(
    lines: List<String>,
    badgeLabel: String,
    hasTopOverlay: Boolean = false
) {
    val bodyText = remember(lines) { lines.take(4).joinToString("\n") }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = 10.dp,
                end = 10.dp,
                top = if (hasTopOverlay) 28.dp else 8.dp,
                bottom = 8.dp
            )
            .clip(THUMB_INNER_SHAPE)
            .background(TangleTheme.colors.surface)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.38f)
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(TangleTheme.colors.ink.copy(alpha = 0.18f))
            )
            Text(
                text = badgeLabel,
                style = TangleTheme.typography.diag.copy(fontSize = 10.sp, lineHeight = 12.sp),
                color = TangleTheme.colors.ink3
            )
        }
        HorizontalDivider(thickness = 0.5.dp, color = TangleTheme.colors.hairline)
        Text(
            text = bodyText,
            style = TangleTheme.typography.caption.copy(fontSize = 10.5.sp, lineHeight = 13.sp),
            color = TangleTheme.colors.ink2,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun WebPageFallbackThumbnail(
    domain: String,
    lines: List<String>,
    hasTopOverlay: Boolean
) {
    val bodyText = remember(lines) { lines.take(3).joinToString("\n") }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 10.dp, end = 10.dp, top = if (hasTopOverlay) 28.dp else 8.dp, bottom = 8.dp)
            .clip(THUMB_INNER_SHAPE)
            .background(TangleTheme.colors.surface)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = TangleIcons.Globe,
                contentDescription = null,
                tint = TangleTheme.colors.ink3,
                modifier = Modifier.size(11.dp)
            )
            Text(
                text = domain,
                style = TangleTheme.typography.diag.copy(fontSize = 10.sp, lineHeight = 12.sp),
                color = TangleTheme.colors.ink3,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        HorizontalDivider(thickness = 0.5.dp, color = TangleTheme.colors.hairline)
        Text(
            text = bodyText,
            style = TangleTheme.typography.caption.copy(fontSize = 10.5.sp, lineHeight = 13.sp),
            color = TangleTheme.colors.ink2,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ReceiptStubThumbnail(
    amount: String,
    lines: List<String>,
    hasTopOverlay: Boolean
) {
    val bodyText = remember(lines) { lines.take(2).joinToString("\n") }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 10.dp, end = 10.dp, top = if (hasTopOverlay) 28.dp else 8.dp, bottom = 8.dp)
            .clip(THUMB_INNER_SHAPE)
            .background(TangleTheme.colors.surface)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = amount,
            style = TangleTheme.typography.numeralSans,
            color = TangleTheme.colors.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        HorizontalDivider(thickness = 0.5.dp, color = TangleTheme.colors.hairline)
        Text(
            text = bodyText,
            style = TangleTheme.typography.caption.copy(fontSize = 10.5.sp, lineHeight = 13.sp),
            color = TangleTheme.colors.ink2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun NoteSheetThumbnail(
    lines: List<String>,
    isFailed: Boolean,
    hasTopOverlay: Boolean
) {
    if (isFailed) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = TangleIcons.CircleAlert,
                    contentDescription = null,
                    tint = TangleTheme.colors.danger,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "Couldn't read",
                    style = TangleTheme.typography.caption,
                    color = TangleTheme.colors.danger
                )
            }
        }
    } else {
        val bodyText = remember(lines) { lines.take(4).joinToString("\n") }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 10.dp, end = 10.dp, top = if (hasTopOverlay) 28.dp else 8.dp, bottom = 8.dp)
                .clip(THUMB_INNER_SHAPE)
                .background(TangleTheme.colors.surface)
                .padding(horizontal = 9.dp, vertical = 7.dp)
        ) {
            Text(
                text = bodyText,
                style = TangleTheme.typography.caption.copy(fontSize = 10.5.sp, lineHeight = 13.5.sp),
                color = TangleTheme.colors.ink,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Preview
@Composable
fun ItemContentThumbnailDocumentPreview() {
    val sampleItem = Item(
        id = ItemId("thumb-doc-1"),
        contentType = ContentType.PDF,
        rawStoragePath = "/storage/flight_ticket.pdf",
        extractedText = "BOARDING PASS\nFlight NH008 Narita to SFO\nDate: Nov 18, 2026\nSeat: 14A Business",
        extractionStatus = ExtractionStatus.SUCCESS,
        capturedAt = getCurrentInstant(),
        spaceId = null,
        clusterExplanation = null
    )
    TangleTheme(darkTheme = false) {
        Box(modifier = Modifier.size(width = 240.dp, height = 150.dp).padding(8.dp)) {
            ItemContentThumbnail(item = sampleItem)
        }
    }
}

@Preview
@Composable
fun ItemContentThumbnailSpreadsheetPreview() {
    val sampleItem = Item(
        id = ItemId("thumb-sheet-1"),
        contentType = ContentType.TEXT,
        rawStoragePath = "/storage/quarterly_budget.xlsx",
        extractedText = "Category\tQ1\tQ2\tStatus\nCompute\t$12,000\t$14,500\tApproved\nHardware\t$8,500\t$6,000\tPending",
        extractionStatus = ExtractionStatus.SUCCESS,
        capturedAt = getCurrentInstant(),
        spaceId = null,
        clusterExplanation = null
    )
    TangleTheme(darkTheme = false) {
        Box(modifier = Modifier.size(width = 240.dp, height = 150.dp).padding(8.dp)) {
            ItemContentThumbnail(item = sampleItem)
        }
    }
}

@Preview
@Composable
fun ItemContentThumbnailWebPreview() {
    val sampleItem = Item(
        id = ItemId("thumb-web-1"),
        contentType = ContentType.TEXT,
        rawStoragePath = "/storage/web_article.txt",
        extractedText = "https://kotlinlang.org/docs/multiplatform.html\nGet started with Kotlin Multiplatform. Share business logic across Android, iOS, desktop, and web.",
        extractionStatus = ExtractionStatus.SUCCESS,
        capturedAt = getCurrentInstant(),
        spaceId = null,
        clusterExplanation = null
    )
    TangleTheme(darkTheme = false) {
        Box(modifier = Modifier.size(width = 240.dp, height = 150.dp).padding(8.dp)) {
            ItemContentThumbnail(item = sampleItem)
        }
    }
}

@Preview
@Composable
fun ItemContentThumbnailReceiptPreview() {
    val sampleItem = Item(
        id = ItemId("thumb-receipt-1"),
        contentType = ContentType.TEXT,
        rawStoragePath = "/storage/receipt.txt",
        extractedText = "Yodobashi Camera Akihabara\nTax-Free Purchase\nTotal: ¥48,200\nPayment: VISA",
        extractionStatus = ExtractionStatus.SUCCESS,
        capturedAt = getCurrentInstant(),
        spaceId = null,
        clusterExplanation = null
    )
    TangleTheme(darkTheme = false) {
        Box(modifier = Modifier.size(width = 240.dp, height = 150.dp).padding(8.dp)) {
            ItemContentThumbnail(item = sampleItem)
        }
    }
}

@Preview
@Composable
fun ItemContentThumbnailNoteDarkPreview() {
    val sampleItem = Item(
        id = ItemId("thumb-note-1"),
        contentType = ContentType.TEXT,
        rawStoragePath = "/storage/quick_note.txt",
        extractedText = "Architecture notes:\n- 3-model LiteRT residency\n- 0.6 vector + 0.4 keyword RAG\n- Deterministic FNV-1a constellation",
        extractionStatus = ExtractionStatus.SUCCESS,
        capturedAt = getCurrentInstant(),
        spaceId = null,
        clusterExplanation = null
    )
    TangleTheme(darkTheme = true) {
        Box(modifier = Modifier.size(width = 240.dp, height = 150.dp).padding(8.dp)) {
            ItemContentThumbnail(item = sampleItem)
        }
    }
}

@Preview
@Composable
fun ItemContentThumbnailNeedsCaptionPreview() {
    val sampleItem = Item(
        id = ItemId("thumb-failed-1"),
        contentType = ContentType.IMAGE,
        rawStoragePath = "/storage/scan_failed.png",
        extractedText = null,
        extractionStatus = ExtractionStatus.FAILED,
        capturedAt = getCurrentInstant(),
        spaceId = null,
        clusterExplanation = null
    )
    TangleTheme(darkTheme = false) {
        Box(modifier = Modifier.size(width = 240.dp, height = 150.dp).padding(8.dp)) {
            ItemContentThumbnail(item = sampleItem)
        }
    }
}
