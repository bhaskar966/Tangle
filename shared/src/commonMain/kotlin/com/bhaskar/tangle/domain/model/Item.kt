package com.bhaskar.tangle.domain.model

import com.bhaskar.tangle.data.parsing.StructuredWebItemContent
import com.bhaskar.tangle.data.parsing.WebLinkParser
import com.bhaskar.tangle.domain.tools.SpaceAction
import com.bhaskar.tangle.domain.tools.SpaceActionType
import kotlin.time.Instant

data class Item(
    val id: ItemId,
    val contentType: ContentType,
    val rawStoragePath: String,
    val extractedText: String?,
    val extractionStatus: ExtractionStatus,
    val capturedAt: Instant,
    val spaceId: SpaceId?,
    val clusterExplanation: ClusterExplanation?
) {
    // Cache derived display/parsing fields per Item instance so scrolling lists never re-parse strings on UI frames.
    internal val presentation: ItemPresentation by lazy(LazyThreadSafetyMode.PUBLICATION) {
        computeItemPresentation()
    }
}

internal class ItemPresentation(
    val caption: String?,
    val sourceUri: String?,
    val webDomain: String?,
    val structuredWebContent: StructuredWebItemContent?,
    val thumbnailLocalPath: String?,
    val thumbnailRemoteUrl: String?,
    val isSpreadsheet: Boolean,
    val isDocumentSheet: Boolean,
    val documentBadgeLabel: String,
    val cleanFileNameOrNull: String?,
    val displayTitle: String,
    val displayDescription: String,
    val detectedAmount: String?,
    val spreadsheetPreviewCells: List<List<String>>,
    val documentPreviewLines: List<String>
)

private val UUID_FILE_REGEX = Regex(
    """^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}(\.[a-zA-Z0-9]+)?$"""
)
private val GENERATED_FILE_PREFIX_REGEX = Regex(
    """^(note|clip|clipboard|capture|shared|web_thumb|item|art|red|med|rcp|pdf|img|sht|not)[_-]\d+.*$""",
    RegexOption.IGNORE_CASE
)
private val CURRENCY_MATCH_REGEX = Regex("""[¥$€₹£]\s*[\d,]+(?:\.\d{1,2})?""")

private fun Item.computeItemPresentation(): ItemPresentation {
    val captionValue = extractedText
        ?.lineSequence()
        ?.map { it.trim() }
        ?.firstOrNull { it.isNotBlank() }

    val sourceLineUrl = extractedText
        ?.lineSequence()
        ?.map { it.trim() }
        ?.firstOrNull { it.startsWith("Source URL:", ignoreCase = true) }
        ?.substringAfter(':')
        ?.trim()
        ?.takeIf { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }

    val sourceUriValue = sourceLineUrl
        ?: WebLinkParser.extractUrls(extractedText.orEmpty()).firstOrNull()
        ?: WebLinkParser.extractUrls(rawStoragePath).firstOrNull()

    val webDomainValue = sourceUriValue
        ?.let { WebLinkParser.extractDomain(it) }
        ?.takeIf { it.isNotBlank() }

    val structuredWebValue = if (sourceUriValue != null) {
        WebLinkParser.parseEnrichedWebText(extractedText, rawStoragePath)
    } else {
        null
    }

    val thumbnailLocalPathValue = when {
        contentType == ContentType.IMAGE && rawStoragePath.isNotBlank() -> rawStoragePath
        else -> structuredWebValue?.thumbnailPath
    }
    val thumbnailRemoteUrlValue = structuredWebValue?.thumbnailUrl

    val lowerPath = rawStoragePath.lowercase()
    val lowerUriPath = sourceUriValue?.let { WebLinkParser.cleanDecodedUrlPath(it).lowercase() }.orEmpty()

    val isSpreadsheetValue = when {
        lowerPath.endsWith(".xlsx") || lowerPath.endsWith(".csv") || lowerPath.endsWith(".tsv") -> true
        lowerUriPath.endsWith(".xlsx") || lowerUriPath.endsWith(".csv") || lowerUriPath.endsWith(".tsv") -> true
        else -> {
            val bodyText = structuredWebValue?.originalContent ?: extractedText.orEmpty()
            bodyText.lineSequence().take(10).count { it.contains(" | ") } >= 2
        }
    }

    val isDocumentSheetValue = !isSpreadsheetValue && (
        contentType == ContentType.PDF ||
            contentType == ContentType.DOCX ||
            lowerPath.endsWith(".pdf") ||
            lowerPath.endsWith(".docx") ||
            lowerUriPath.endsWith(".pdf") ||
            lowerUriPath.endsWith(".docx")
        )

    val documentBadgeLabelValue = when {
        contentType == ContentType.PDF || lowerPath.endsWith(".pdf") || lowerUriPath.endsWith(".pdf") -> "PDF"
        contentType == ContentType.DOCX || lowerPath.endsWith(".docx") || lowerUriPath.endsWith(".docx") -> "DOCX"
        else -> contentType.name
    }

    val cleanFileNameValue = computeCleanFileName()
    val spreadsheetCellsValue = computeSpreadsheetPreviewCells(structuredWebValue)
    val displayTitleValue = computeDisplayTitle(structuredWebValue, cleanFileNameValue, isSpreadsheetValue)
    val displayDescriptionValue = computeDisplayDescription(
        structuredWeb = structuredWebValue,
        isSheet = isSpreadsheetValue,
        cells = spreadsheetCellsValue,
        title = displayTitleValue
    )
    val detectedAmountValue = extractedText?.let { CURRENCY_MATCH_REGEX.find(it)?.value }
    val documentLinesValue = computeDocumentPreviewLines(
        structuredWeb = structuredWebValue,
        title = displayTitleValue,
        description = displayDescriptionValue
    )

    return ItemPresentation(
        caption = captionValue,
        sourceUri = sourceUriValue,
        webDomain = webDomainValue,
        structuredWebContent = structuredWebValue,
        thumbnailLocalPath = thumbnailLocalPathValue,
        thumbnailRemoteUrl = thumbnailRemoteUrlValue,
        isSpreadsheet = isSpreadsheetValue,
        isDocumentSheet = isDocumentSheetValue,
        documentBadgeLabel = documentBadgeLabelValue,
        cleanFileNameOrNull = cleanFileNameValue,
        displayTitle = displayTitleValue,
        displayDescription = displayDescriptionValue,
        detectedAmount = detectedAmountValue,
        spreadsheetPreviewCells = spreadsheetCellsValue,
        documentPreviewLines = documentLinesValue
    )
}

private fun Item.computeCleanFileName(): String? {
    val lastSegment = rawStoragePath.substringAfterLast('/').substringAfterLast('\\').trim()
    if (lastSegment.isBlank() || lastSegment.startsWith("http://", ignoreCase = true) || lastSegment.startsWith("https://", ignoreCase = true)) {
        return null
    }
    val strippedUuid = if (lastSegment.contains('_') && lastSegment.substringBefore('_').length >= 32) {
        lastSegment.substringAfter('_')
    } else {
        lastSegment
    }
    if (UUID_FILE_REGEX.matches(strippedUuid) || GENERATED_FILE_PREFIX_REGEX.matches(strippedUuid)) {
        return null
    }
    return strippedUuid.ifBlank { null }
}

private fun Item.computeDisplayTitle(
    structuredWeb: StructuredWebItemContent?,
    cleanFileName: String?,
    isSheet: Boolean
): String {
    structuredWeb?.let { web ->
        if (web.title.isNotBlank()) return WebLinkParser.shortenWebHeadline(web.title, maxChars = 78)
    }

    val firstLine = extractedText
        ?.lineSequence()
        ?.map { it.trim().trimStart('#', '*', '-', '•').trim() }
        ?.firstOrNull {
            it.isNotBlank() &&
                !it.startsWith("Source URL:", ignoreCase = true) &&
                !it.startsWith("Thumbnail Path:", ignoreCase = true) &&
                !it.startsWith("Thumbnail URL:", ignoreCase = true) &&
                !it.startsWith("Summary:", ignoreCase = true)
        }

    if (isSheet && cleanFileName != null) {
        return cleanFileName.take(76)
    }

    if (!firstLine.isNullOrBlank()) {
        // If first line is a pipe-delimited spreadsheet header, prefer file name or "Spreadsheet — <headers>"
        if (isSheet && firstLine.contains(" | ")) {
            val cols = firstLine.split('|').map { it.trim() }.filter { it.isNotBlank() }.take(3).joinToString(", ")
            return (cleanFileName ?: "Spreadsheet ($cols)").take(76)
        }
        // Extract concise title if first line is a long paragraph
        val colonIdx = firstLine.indexOf(':')
        val sentenceEndIdx = firstLine.indexOf(". ")
        return when {
            firstLine.length <= 76 -> firstLine
            colonIdx in 8..58 -> firstLine.substring(0, colonIdx).trim()
            sentenceEndIdx in 8..72 -> firstLine.substring(0, sentenceEndIdx).trim()
            else -> WebLinkParser.shortenWebHeadline(firstLine, maxChars = 76)
        }
    }

    if (cleanFileName != null) {
        return cleanFileName.take(76)
    }

    return when (contentType) {
        ContentType.IMAGE -> "Captured Image"
        ContentType.PDF -> "PDF Document"
        ContentType.DOCX -> if (isSheet) "Spreadsheet Table" else "Word Document"
        ContentType.TEXT -> "Saved Note"
        ContentType.UNKNOWN -> "Captured File"
    }
}

private fun Item.computeDisplayDescription(
    structuredWeb: StructuredWebItemContent?,
    isSheet: Boolean,
    cells: List<List<String>>,
    title: String
): String {
    structuredWeb?.let { web ->
        return web.summary.ifBlank { web.originalContent.take(180) }
    }

    if (isSheet && cells.isNotEmpty()) {
        val headerSummary = cells.first().joinToString(", ")
        val sampleData = cells.drop(1).flatten().filter { it.isNotBlank() }.take(4).joinToString(" · ")
        return if (sampleData.isNotBlank()) {
            "Columns: $headerSummary — $sampleData"
        } else {
            "Spreadsheet table: $headerSummary"
        }
    }

    val rawLines = extractedText
        ?.lineSequence()
        ?.map { it.trim() }
        ?.filter {
            it.isNotBlank() &&
                !it.startsWith("Source URL:", ignoreCase = true) &&
                !it.startsWith("Thumbnail Path:", ignoreCase = true) &&
                !it.startsWith("Thumbnail URL:", ignoreCase = true)
        }
        ?.toList()
        .orEmpty()

    if (rawLines.isEmpty()) {
        return when (extractionStatus) {
            ExtractionStatus.FAILED -> "Couldn't extract text automatically. Tap to add a caption or inspect."
            ExtractionStatus.PENDING -> "Extracting and indexing content on-device…"
            ExtractionStatus.SUCCESS -> "Tap to inspect full item details."
        }
    }

    val cleanTitle = title.removeSuffix("…")
    if (rawLines.size >= 2) {
        val rest = rawLines.drop(1).joinToString(" ").trim()
        if (rest.isNotBlank()) return rest
    }

    val single = rawLines.first()
    val afterTitle = if (single.startsWith(cleanTitle, ignoreCase = true) && single.length > cleanTitle.length + 2) {
        single.substring(cleanTitle.length).trimStart(':', '-', '—', '.', ' ').trim()
    } else {
        ""
    }
    if (afterTitle.isNotBlank()) {
        return afterTitle
    }

    val signalSummary = clusterExplanation?.visibleProvenanceSignals()
        ?.takeIf { it.isNotEmpty() }
        ?.joinToString(" • ") { "${it.label}: ${it.detail}" }

    return signalSummary ?: single
}

private fun Item.computeSpreadsheetPreviewCells(structuredWeb: StructuredWebItemContent?): List<List<String>> {
    val text = (structuredWeb?.originalContent ?: extractedText)?.trim().orEmpty()
    if (text.isNotBlank()) {
        val allLines = text.lineSequence()
            .map { it.trim() }
            .filter {
                it.isNotBlank() &&
                    !it.startsWith("Source URL:", ignoreCase = true) &&
                    !it.startsWith("Summary:", ignoreCase = true) &&
                    !it.startsWith("Note:", ignoreCase = true) &&
                    !it.startsWith("Thumbnail Path:", ignoreCase = true) &&
                    !it.startsWith("Thumbnail URL:", ignoreCase = true)
            }
            .toList()
        val candidateLines = if (allLines.count { it.contains(" | ") } >= 2) {
            allLines.filter { it.contains(" | ") }
        } else {
            allLines
        }
        val rows = candidateLines
            .take(4)
            .map { line ->
                val delimiter = when {
                    line.contains(" | ") -> "|"
                    line.contains('\t') -> "\t"
                    line.contains(',') -> ","
                    else -> "|"
                }
                line.split(delimiter)
                    .map { cell -> cell.trim().removeSurrounding("\"") }
                    .filter { it.isNotBlank() }
                    .take(3)
            }
            .filter { it.isNotEmpty() }
            .toList()
        if (rows.size >= 2) {
            return rows
        }
    }
    return listOf(
        listOf("Column A", "Column B", "Value"),
        listOf("Row 1", "Data", "—"),
        listOf("Row 2", "Data", "—")
    )
}

private fun Item.computeDocumentPreviewLines(
    structuredWeb: StructuredWebItemContent?,
    title: String,
    description: String
): List<String> {
    val text = structuredWeb?.originalContent ?: extractedText.orEmpty()
    val lines = text.lineSequence()
        .map { it.trim() }
        .filter {
            it.isNotBlank() &&
                !it.startsWith("Source URL:", ignoreCase = true) &&
                !it.startsWith("Thumbnail Path:", ignoreCase = true) &&
                !it.startsWith("Thumbnail URL:", ignoreCase = true)
        }
        .flatMap { line ->
            if (line.length <= 48) {
                sequenceOf(line)
            } else {
                line.chunked(46).asSequence()
            }
        }
        .take(5)
        .toList()

    return if (lines.isNotEmpty()) {
        lines
    } else {
        listOf(title, description).filter { it.isNotBlank() }
    }
}

val Item.caption: String?
    get() = presentation.caption

val Item.sourceUri: String?
    get() = presentation.sourceUri

val Item.webDomain: String?
    get() = presentation.webDomain

val Item.structuredWebContent: StructuredWebItemContent?
    get() = presentation.structuredWebContent

val Item.thumbnailLocalPath: String?
    get() = presentation.thumbnailLocalPath

val Item.thumbnailRemoteUrl: String?
    get() = presentation.thumbnailRemoteUrl

val Item.isSpreadsheet: Boolean
    get() = presentation.isSpreadsheet

val Item.isDocumentSheet: Boolean
    get() = presentation.isDocumentSheet

val Item.documentBadgeLabel: String
    get() = presentation.documentBadgeLabel

val Item.cleanFileNameOrNull: String?
    get() = presentation.cleanFileNameOrNull

val Item.displayTitle: String
    get() = presentation.displayTitle

val Item.displayDescription: String
    get() = presentation.displayDescription

val Item.detectedAmount: String?
    get() = presentation.detectedAmount

val Item.spreadsheetPreviewCells: List<List<String>>
    get() = presentation.spreadsheetPreviewCells

val Item.documentPreviewLines: List<String>
    get() = presentation.documentPreviewLines

/**
 * Task-specific views that strip internal metadata (Thumbnail Path, Thumbnail URL, and duplicated
 * [Site] Title headers) before feeding text to embeddings, space naming, or grounded chat.
 */
fun Item.toCleanBodyLines(): List<String> {
    val web = structuredWebContent
    if (web != null) {
        return buildList {
            if (!web.userNote.isNullOrBlank()) add("Note: ${web.userNote}")
            if (web.summary.isNotBlank()) add("Summary: ${web.summary}")
            for (line in web.originalContent.lineSequence()) {
                val t = line.trim()
                if (t.isNotBlank() &&
                    !t.equals(web.title, ignoreCase = true) &&
                    !t.equals(web.summary, ignoreCase = true)
                ) {
                    add(t)
                }
            }
            if (web.sourceUrl.isNotBlank()) {
                add("Source URL: ${web.sourceUrl}")
            }
        }
    }
    return extractedText
        .orEmpty()
        .lineSequence()
        .map { it.trim() }
        .filter { line ->
            line.isNotBlank() &&
                !line.startsWith("Thumbnail Path:", ignoreCase = true) &&
                !line.startsWith("Thumbnail URL:", ignoreCase = true)
        }
        .toList()
}

fun Item.toCleanEmbeddingView(maxChars: Int = 1600): String {
    val title = displayTitle
    val body = toCleanBodyLines()
        .filterNot { it.startsWith("Source URL:", ignoreCase = true) }
        .joinToString("\n")
    return buildString {
        if (title.isNotBlank()) {
            append(title)
            append("\n")
        }
        append(body)
    }.trim().take(maxChars)
}

fun Item.toCleanSpaceNamingView(maxChars: Int = 360): String {
    val title = displayTitle
    val desc = displayDescription
    val bodySnippet = toCleanBodyLines()
        .filter {
            !it.equals(title, ignoreCase = true) &&
                !it.startsWith("Source URL:", ignoreCase = true)
        }
        .take(4)
        .joinToString(" ")
    return buildString {
        append("Title: ").append(title)
        if (desc.isNotBlank() && !desc.equals(title, ignoreCase = true)) {
            append("\nSummary: ").append(desc.take(180))
        }
        if (bodySnippet.isNotBlank() && !bodySnippet.startsWith("Summary:", ignoreCase = true)) {
            append("\nDetails: ").append(bodySnippet.take(160))
        }
    }.trim().take(maxChars)
}

internal const val SHORTCUT_SCANNED_SIGNAL_LABEL = "_shortcut_scanned"
internal const val SHORTCUT_ACTION_SIGNAL_LABEL = "_shortcut_action"

/**
 * Deterministic fingerprint of an item's content so we know if an item was already scanned
 * for shortcuts and whether its content has changed since the last scan.
 */
fun Item.contentFingerprint(): String {
    val text = extractedText.orEmpty().trim()
    return "${text.length}:${text.hashCode().toUInt().toString(16)}"
}

/**
 * Returns true if this item has already been scanned for shortcuts at its current [contentFingerprint].
 */
fun Item.hasScannedShortcutsForCurrentContent(): Boolean {
    val currentFp = contentFingerprint()
    return clusterExplanation?.matchedSignals?.any {
        it.label == SHORTCUT_SCANNED_SIGNAL_LABEL && it.detail == currentFp
    } == true
}

/**
 * Reads the persisted item-level shortcuts from [ClusterExplanation.matchedSignals].
 */
fun Item.persistedShortcuts(): List<SpaceAction> {
    val signals = clusterExplanation?.matchedSignals ?: return emptyList()
    return signals.mapNotNull { sig ->
        if (sig.label != SHORTCUT_ACTION_SIGNAL_LABEL) return@mapNotNull null
        decodePersistedShortcutSignal(sig.detail)
    }
}

/**
 * Returns a copy of this [Item] with its scanned shortcuts persisted inside [clusterExplanation],
 * tagged with [contentFingerprint] so it will never be re-scanned unless [extractedText] changes.
 */
fun Item.withPersistedShortcuts(actions: List<SpaceAction>): Item {
    val existingExplanation = clusterExplanation ?: ClusterExplanation(
        matchedSignals = emptyList(),
        similarityScore = null,
        decisionMethod = DecisionMethod.AGENT_JUDGMENT
    )
    val visibleSignals = existingExplanation.matchedSignals.filterNot {
        it.label == SHORTCUT_SCANNED_SIGNAL_LABEL || it.label == SHORTCUT_ACTION_SIGNAL_LABEL
    }
    val shortcutSignals = buildList {
        add(MatchedSignal(SHORTCUT_SCANNED_SIGNAL_LABEL, contentFingerprint()))
        for (action in actions.take(3)) {
            add(MatchedSignal(SHORTCUT_ACTION_SIGNAL_LABEL, encodePersistedShortcutSignal(action)))
        }
    }
    return copy(
        clusterExplanation = existingExplanation.copy(
            matchedSignals = visibleSignals + shortcutSignals
        )
    )
}

/**
 * Visible provenance signals for the Cluster Explainability UI (excludes internal shortcut metadata).
 */
fun ClusterExplanation.visibleProvenanceSignals(): List<MatchedSignal> {
    return matchedSignals.filterNot {
        it.label == SHORTCUT_SCANNED_SIGNAL_LABEL || it.label == SHORTCUT_ACTION_SIGNAL_LABEL
    }
}

private fun encodePersistedShortcutSignal(action: SpaceAction): String {
    val safeLabel = action.label.replace("\n", " ").replace(";;", ";").replace("\t", " ").trim()
    val safePayload = action.payload.replace("\n", " ").replace(";;", ";").replace("\t", " ").trim()
    val safeReasoning = action.reasoning.replace("\n", " ").replace(";;", ";").replace("\t", " ").trim()
    return "${action.actionType.name}\t$safeLabel\t$safePayload\t$safeReasoning"
}

private fun decodePersistedShortcutSignal(encoded: String): SpaceAction? {
    val parts = encoded.split('\t')
    if (parts.size < 3) return null
    val type = SpaceActionType.entries.firstOrNull { it.name == parts[0].trim() } ?: return null
    val label = parts[1].trim().takeIf { it.isNotBlank() } ?: return null
    val payload = parts[2].trim().takeIf { it.isNotBlank() } ?: return null
    val reasoning = parts.getOrNull(3)?.trim().takeUnless { it.isNullOrBlank() }
        ?: "Persisted item shortcut"
    return SpaceAction(
        label = label,
        actionType = type,
        payload = payload,
        reasoning = reasoning
    )
}

/**
 * Extracts editable (title, description) drafts for the item edit dialog without leaking
 * internal web/thumbnail metadata lines into the user-editable fields.
 */
fun Item.extractEditableTitleAndDescription(): Pair<String, String> {
    structuredWebContent?.let { web ->
        return web.title to web.summary
    }

    val lines = extractedText
        ?.lineSequence()
        ?.map { it.trim() }
        ?.filter {
            it.isNotBlank() &&
                !it.startsWith("Source URL:", ignoreCase = true) &&
                !it.startsWith("Thumbnail Path:", ignoreCase = true) &&
                !it.startsWith("Thumbnail URL:", ignoreCase = true)
        }
        ?.toList()
        .orEmpty()

    if (lines.isEmpty()) return "" to ""

    if (lines.size >= 2) {
        val title = lines.first().trimStart('#', '*', '-', '•').trim()
        val description = lines.drop(1).joinToString("\n").trim()
        return title to description
    }

    val single = lines.first().trimStart('#', '*', '-', '•').trim()
    if (single.length <= 76) return single to ""

    val colonIdx = single.indexOf(':')
    if (colonIdx in 8..58) {
        return single.substring(0, colonIdx).trim() to single.substring(colonIdx + 1).trim()
    }

    val sentenceEndIdx = single.indexOf(". ")
    if (sentenceEndIdx in 8..72) {
        return single.substring(0, sentenceEndIdx).trim() to single.substring(sentenceEndIdx + 2).trim()
    }

    return "" to single
}

/**
 * Composes updated extractedText from separate Title and Description fields while preserving
 * structured web metadata (`Source URL`, thumbnails, site name) when editing enriched web items.
 */
fun Item.composeUpdatedExtractedText(title: String, description: String): String {
    val cleanTitle = title.trim().replace(Regex("""\s*\n\s*"""), " ")
    val cleanDescription = description.trim()

    structuredWebContent?.let { web ->
        val effectiveTitle = cleanTitle.ifBlank { web.title }
        val normalizedSummary = cleanDescription.replace(Regex("""\s*\n\s*"""), " ").trim()
        return buildString {
            append(effectiveTitle)
            append("\n")
            append("[${web.siteName.ifBlank { web.domain }}] $effectiveTitle")
            if (!web.userNote.isNullOrBlank()) {
                append("\nNote: ${web.userNote}")
            }
            if (normalizedSummary.isNotBlank()) {
                append("\nSummary: $normalizedSummary")
            }
            if (!web.thumbnailPath.isNullOrBlank()) {
                append("\nThumbnail Path: ${web.thumbnailPath}")
            }
            if (!web.thumbnailUrl.isNullOrBlank()) {
                append("\nThumbnail URL: ${web.thumbnailUrl}")
            }
            if (web.originalContent.isNotBlank() && web.originalContent != web.sourceUrl) {
                append("\n${web.originalContent}")
            }
            append("\nSource URL: ${web.sourceUrl}")
        }.trim()
    }

    return when {
        cleanTitle.isNotBlank() && cleanDescription.isNotBlank() -> "$cleanTitle\n$cleanDescription"
        cleanTitle.isNotBlank() -> cleanTitle
        cleanDescription.isNotBlank() -> cleanDescription
        else -> ""
    }
}


