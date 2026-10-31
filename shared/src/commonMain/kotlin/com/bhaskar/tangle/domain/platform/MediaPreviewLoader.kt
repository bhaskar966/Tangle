package com.bhaskar.tangle.domain.platform

import androidx.compose.ui.graphics.ImageBitmap
import com.bhaskar.tangle.domain.model.Item

data class MediaPreviewData(
    val title: String,
    val subtitle: String,
    val imageBytes: ByteArray? = null,
    val tableRows: List<List<String>> = emptyList(),
    val textContent: String? = null
)

expect suspend fun loadMediaPreview(item: Item): MediaPreviewData

expect fun decodeImageBitmap(bytes: ByteArray): ImageBitmap?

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
        maxRows: Int = 60,
        maxCols: Int = 12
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
        maxRows: Int = 60,
        maxCols: Int = 12
    ): List<List<String>> {
        return text.lineSequence()
            .filter { it.isNotBlank() }
            .take(maxRows)
            .map { line ->
                line.split(delimiter)
                    .take(maxCols)
                    .map { it.trim().removeSurrounding("\"") }
            }
            .filter { row -> row.any { it.isNotBlank() } }
            .toList()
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
