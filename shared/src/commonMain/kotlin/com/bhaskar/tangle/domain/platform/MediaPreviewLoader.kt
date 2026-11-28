package com.bhaskar.tangle.domain.platform

import androidx.compose.ui.graphics.ImageBitmap
import com.bhaskar.tangle.data.parsing.WebLinkExtractor
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.displayDescription
import com.bhaskar.tangle.domain.model.displayTitle
import com.bhaskar.tangle.domain.model.documentBadgeLabel
import com.bhaskar.tangle.domain.model.isDocumentSheet
import com.bhaskar.tangle.domain.model.isSpreadsheet
import com.bhaskar.tangle.domain.model.sourceUri
import com.bhaskar.tangle.domain.model.structuredWebContent
import com.bhaskar.tangle.domain.model.thumbnailLocalPath
import com.bhaskar.tangle.domain.model.thumbnailRemoteUrl
import com.bhaskar.tangle.domain.network.readLocalItemFileBytes
import com.bhaskar.tangle.domain.network.writeSharedItemFileBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class MediaPreviewData(
    val title: String,
    val subtitle: String,
    val imageBytes: ByteArray? = null,
    val tableRows: List<List<String>> = emptyList(),
    val textContent: String? = null,
    val summaryDescription: String? = null,
    val originalData: String? = null,
    val sourceUrl: String? = null,
    val signals: List<Pair<String, String>> = emptyList()
)

expect suspend fun loadMediaPreview(item: Item): MediaPreviewData

expect fun decodeImageBitmap(bytes: ByteArray): ImageBitmap?

/**
 * Bounded KMP-safe in-memory cache for decoded card thumbnails.
 * Uses copy-on-write snapshot publication so Composable reads are synchronous and lock-free.
 */
object ThumbnailBitmapCache {
    private const val MAX_ENTRIES = 120
    private val mutex = Mutex()
    private val lru = LinkedHashMap<String, ImageBitmap>()
    private val snapshot = MutableStateFlow<Map<String, ImageBitmap>>(emptyMap())

    fun get(key: String?): ImageBitmap? {
        if (key == null) return null
        return snapshot.value[key]
    }

    suspend fun put(key: String, bitmap: ImageBitmap) {
        mutex.withLock {
            lru.remove(key)
            lru[key] = bitmap
            if (lru.size > MAX_ENTRIES) {
                val eldestKey = lru.keys.firstOrNull()
                if (eldestKey != null) {
                    lru.remove(eldestKey)
                }
            }
            snapshot.value = lru.toMap()
        }
    }
}

fun thumbnailCacheKeyForItem(item: Item): String? {
    val localPath = item.thumbnailLocalPath?.takeIf { it.isNotBlank() }
    val remoteUrl = item.thumbnailRemoteUrl?.takeIf { it.isNotBlank() }
    val sourceKey = localPath ?: remoteUrl ?: return null
    return "${item.id.value}:$sourceKey"
}

private fun diskThumbFileNameForUrl(url: String): String {
    return "web_thumb_${url.hashCode().toUInt()}.jpg"
}

suspend fun loadThumbnailBitmapForItem(item: Item): ImageBitmap? {
    val key = thumbnailCacheKeyForItem(item) ?: return null
    ThumbnailBitmapCache.get(key)?.let { return it }

    val rawBytes = withContext(Dispatchers.IO) {
        val localPath = item.thumbnailLocalPath?.takeIf { it.isNotBlank() }
        val localBytes = localPath?.let { readLocalItemFileBytes(it) }
        if (localBytes != null && localBytes.isNotEmpty()) {
            return@withContext localBytes
        }

        val remoteUrl = item.thumbnailRemoteUrl?.takeIf { it.isNotBlank() }
        if (remoteUrl != null) {
            val diskFileName = diskThumbFileNameForUrl(remoteUrl)
            val cachedDiskBytes = readLocalItemFileBytes(diskFileName)
            if (cachedDiskBytes != null && cachedDiskBytes.isNotEmpty()) {
                return@withContext cachedDiskBytes
            }

            val fetched = WebLinkExtractor.fetchImageBytesWithKtor(remoteUrl)
            if (fetched != null && fetched.isNotEmpty()) {
                writeSharedItemFileBytes(diskFileName, fetched)
                return@withContext fetched
            }
        }

        runCatching { loadMediaPreview(item) }.getOrNull()?.imageBytes
    } ?: return null

    val decoded = withContext(Dispatchers.Default) {
        decodeImageBitmap(rawBytes)
    } ?: return null

    ThumbnailBitmapCache.put(key, decoded)
    return decoded
}

suspend fun enrichMediaPreviewForItem(
    item: Item,
    base: MediaPreviewData,
    readLocalBytes: (String) -> ByteArray?
): MediaPreviewData {
    val signals = item.clusterExplanation?.matchedSignals?.map { it.label to it.detail }.orEmpty()
    val web = item.structuredWebContent
    if (web != null) {
        val localThumbBytes = web.thumbnailPath?.let { readLocalBytes(it) }
        val diskThumbBytes = web.thumbnailUrl?.let { readLocalBytes(diskThumbFileNameForUrl(it)) }
        val thumbBytes = localThumbBytes
            ?: base.imageBytes
            ?: diskThumbBytes
            ?: web.thumbnailUrl?.let { url ->
                WebLinkExtractor.fetchImageBytesWithKtor(url)?.also { fetched ->
                    if (fetched.isNotEmpty()) {
                        writeSharedItemFileBytes(diskThumbFileNameForUrl(url), fetched)
                    }
                }
            }

        val summary = buildString {
            append(web.summary)
            if (!web.userNote.isNullOrBlank() && !web.summary.contains(web.userNote)) {
                append("\n\nUser Note: ")
                append(web.userNote)
            }
        }.trim()

        val originalWebDump = buildString {
            append("Source URL: ${web.sourceUrl}\n")
            append("Site: ${web.siteName} (${web.domain})\n")
            append("Title: ${web.title}\n")
            if (!web.userNote.isNullOrBlank()) {
                append("User Note: ${web.userNote}\n")
            }
            append("\n--- Parsed Webpage Data ---\n")
            append(web.originalContent)
        }.trim()

        val webTableRows = if (item.isSpreadsheet && web.originalContent.contains(" | ")) {
            val pipeLines = web.originalContent
                .lineSequence()
                .filter { it.contains(" | ") }
                .joinToString("\n")
            DocumentPreviewParser.parseCsvOrTsv(pipeLines, '|')
        } else {
            base.tableRows
        }

        val resolvedSubtitle = when {
            item.isSpreadsheet -> "CSV DATASET • ${web.domain}"
            item.isDocumentSheet -> "${item.documentBadgeLabel} DOCUMENT • ${web.domain}"
            else -> "WEB LINK • ${web.domain}"
        }

        return base.copy(
            title = web.title,
            subtitle = resolvedSubtitle,
            imageBytes = thumbBytes,
            tableRows = webTableRows,
            textContent = if (webTableRows.isNotEmpty()) null else web.originalContent,
            summaryDescription = summary,
            originalData = originalWebDump,
            sourceUrl = web.sourceUrl,
            signals = signals
        )
    }

    val resolvedTitle = item.displayTitle.ifBlank { base.title }
    val resolvedSummary = base.summaryDescription ?: item.displayDescription
    val resolvedOriginal = base.originalData
        ?: base.textContent
        ?: (if (base.tableRows.isNotEmpty()) DocumentPreviewParser.formatTableAsText(base.tableRows) else null)
        ?: item.extractedText

    return base.copy(
        title = resolvedTitle,
        summaryDescription = resolvedSummary,
        originalData = resolvedOriginal,
        sourceUrl = item.sourceUri,
        signals = signals
    )
}


object DocumentPreviewParser {

    fun displayFileName(rawStoragePath: String): String {
        val lastSegment = rawStoragePath.substringAfterLast('/').substringAfterLast('\\')
        val afterUuid = if (lastSegment.contains('_') && lastSegment.substringBefore('_').length >= 32) {
            lastSegment.substringAfter('_')
        } else {
            lastSegment
        }
        return afterUuid.ifBlank { lastSegment }
    }

    fun parseDocxXml(documentXml: String): String {
        return documentXml
            .replace("</w:p>", "\n")
            .replace("</w:tr>", "\n")
            .replace("</w:tc>", "\t")
            .replace(Regex("<[^>]+>"), "")
            .decodeXmlEntities()
            .lines()
            .map { it.trimEnd() }
            .joinToString("\n")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }

    fun parseXlsxXml(
        sharedStringsXml: String?,
        sheetXml: String,
        maxRows: Int = 200,
        maxCols: Int = 24
    ): List<List<String>> {
        val sharedStrings = if (!sharedStringsXml.isNullOrBlank()) {
            Regex("<si>([\\s\\S]*?)</si>")
                .findAll(sharedStringsXml)
                .map { siMatch ->
                    Regex("<t[^>]*>([\\s\\S]*?)</t>")
                        .findAll(siMatch.groupValues[1])
                        .joinToString("") { it.groupValues[1].decodeXmlEntities() }
                }
                .toList()
        } else {
            emptyList()
        }

        val rows = mutableListOf<List<String>>()
        val rowRegex = Regex("<row[^>]*>([\\s\\S]*?)</row>")
        val cellRegex = Regex("<c([^>]*)>([\\s\\S]*?)</c>")
        val typeRegex = Regex("\\bt=\"([^\"]+)\"")
        val refRegex = Regex("\\br=\"([A-Z]+)\\d+\"")
        val valRegex = Regex("<v[^>]*>([\\s\\S]*?)</v>")
        val inlineTextRegex = Regex("<t[^>]*>([\\s\\S]*?)</t>")

        for (rowMatch in rowRegex.findAll(sheetXml)) {
            if (rows.size >= maxRows) break
            val rowBody = rowMatch.groupValues[1]
            val cellsByCol = mutableMapOf<Int, String>()
            var nextColIdx = 0

            for (cellMatch in cellRegex.findAll(rowBody)) {
                val attrs = cellMatch.groupValues[1]
                val cellBody = cellMatch.groupValues[2]
                val colIdx = refRegex.find(attrs)?.groupValues?.get(1)?.let { colLettersToIndex(it) } ?: nextColIdx
                nextColIdx = colIdx + 1
                if (colIdx >= maxCols) continue

                val cellType = typeRegex.find(attrs)?.groupValues?.get(1).orEmpty()
                val rawVal = valRegex.find(cellBody)?.groupValues?.get(1)?.decodeXmlEntities().orEmpty()
                val value = when (cellType) {
                    "s" -> rawVal.toIntOrNull()?.let { sharedStrings.getOrNull(it) } ?: rawVal
                    "inlineStr" -> inlineTextRegex.findAll(cellBody).joinToString("") { it.groupValues[1].decodeXmlEntities() }
                    "b" -> if (rawVal == "1") "TRUE" else if (rawVal == "0") "FALSE" else rawVal
                    else -> rawVal
                }.trim()

                if (value.isNotEmpty()) {
                    cellsByCol[colIdx] = value
                }
            }

            if (cellsByCol.isNotEmpty()) {
                val maxCol = (cellsByCol.keys.maxOrNull() ?: 0).coerceAtMost(maxCols - 1)
                val rowList = (0..maxCol).map { cellsByCol[it].orEmpty() }
                if (rowList.any { it.isNotBlank() }) {
                    rows.add(rowList)
                }
            }
        }
        return rows
    }

    fun parseCsvOrTsv(
        text: String,
        delimiter: Char = ',',
        maxRows: Int = 200,
        maxCols: Int = 24
    ): List<List<String>> {
        return text.lineSequence()
            .filter { it.isNotBlank() }
            .take(maxRows)
            .map { line ->
                splitCsvOrTsvLine(line, delimiter, maxCols)
            }
            .filter { row -> row.any { it.isNotBlank() } }
            .toList()
    }

    private fun splitCsvOrTsvLine(line: String, delimiter: Char, maxCols: Int): List<String> {
        if (delimiter == '|') {
            return line.split('|')
                .take(maxCols)
                .map { it.trim().removeSurrounding("\"") }
        }
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == delimiter && !inQuotes -> {
                    result.add(current.toString().trim().removeSurrounding("\""))
                    current.clear()
                    if (result.size >= maxCols) return result
                }
                else -> current.append(ch)
            }
            i++
        }
        if (result.size < maxCols) {
            result.add(current.toString().trim().removeSurrounding("\""))
        }
        return result
    }

    fun formatTableAsText(rows: List<List<String>>): String {
        return rows.joinToString("\n") { row ->
            row.filter { it.isNotBlank() }.joinToString(" | ")
        }.trim()
    }

    private fun colLettersToIndex(letters: String): Int {
        var result = 0
        for (ch in letters) {
            if (ch in 'A'..'Z') {
                result = result * 26 + (ch - 'A' + 1)
            }
        }
        return (result - 1).coerceAtLeast(0)
    }

    private fun String.decodeXmlEntities(): String {
        return this
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
    }
}
