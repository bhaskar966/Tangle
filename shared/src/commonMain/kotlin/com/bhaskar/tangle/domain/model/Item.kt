package com.bhaskar.tangle.domain.model

import com.bhaskar.tangle.data.parsing.StructuredWebItemContent
import com.bhaskar.tangle.data.parsing.WebLinkParser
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
    """^(note|clip|clipboard|capture|shared|web_thumb|item)[_-]\d+.*$""",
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
        if (web.title.isNotBlank()) return web.title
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
        return cleanFileName
    }

    if (!firstLine.isNullOrBlank()) {
        // If first line is a pipe-delimited spreadsheet header, prefer file name or "Spreadsheet — <headers>"
        if (isSheet && firstLine.contains(" | ")) {
            val cols = firstLine.split('|').map { it.trim() }.filter { it.isNotBlank() }.take(3).joinToString(", ")
            return cleanFileName ?: "Spreadsheet ($cols)"
        }
        // Extract concise title if first line is a long paragraph
        val colonIdx = firstLine.indexOf(':')
        val sentenceEndIdx = firstLine.indexOf(". ")
        return when {
            firstLine.length <= 68 -> firstLine
            colonIdx in 4..55 -> firstLine.substring(0, colonIdx).trim()
            sentenceEndIdx in 6..65 -> firstLine.substring(0, sentenceEndIdx).trim()
            else -> firstLine.take(64).trimEnd() + "…"
        }
    }

    if (cleanFileName != null) {
        return cleanFileName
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

    val signalSummary = clusterExplanation?.matchedSignals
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
