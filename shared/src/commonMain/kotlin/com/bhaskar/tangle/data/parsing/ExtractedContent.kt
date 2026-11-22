package com.bhaskar.tangle.data.parsing

import kotlin.time.Instant

data class ExtractedContent(
    val text: String?,
    val detectedEntities: List<String>,
    val detectedTimestamp: Instant?
)

private val DATE_REGEX = Regex("""\b(\d{4}-\d{2}-\d{2}|\d{1,2}/\d{1,2}/\d{2,4}|(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]* \d{1,2}(?:, \d{4})?)\b""", RegexOption.IGNORE_CASE)
private val ENTITY_REGEX = Regex("""\b([A-Z]{2,}|[A-Z][a-z]{2,}(?:\s+[A-Z][a-z]{2,})*)\b""")
private val STOP_ENTITIES = setOf(
    "The", "This", "That", "With", "From", "Note", "Date", "Total", "Item", "File", "True", "False",
    "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
    "Confirmation", "Arrival", "Booking", "Receipt", "Invoice", "Airline",
    "Confidential", "Document", "Confidential Document", "Page", "Billing", "Statement",
    "Billing Statement", "Summary", "Report", "Notice", "Guide", "Manual", "Section", "Table",
    "Customer", "Account", "Amount", "Status", "Department", "Employee", "Category", "Exam",
    "Panel", "Patient", "Clinic", "Store", "Order", "Service", "Payment", "Flight", "Hotel",
    "Train", "Ticket", "Pass", "Problem Statement", "Requirements", "Objective", "Milestones",
    "Overview", "Work Performed", "Service Record"
)

fun extractSignalsFromText(text: String): List<String> {
    val dates = DATE_REGEX.findAll(text).map { "Date: ${it.value}" }.distinct().take(3)
    val entities = ENTITY_REGEX.findAll(text)
        .map { it.value.trim() }
        .filter { candidate ->
            candidate !in STOP_ENTITIES &&
                candidate.length in 3..36 &&
                STOP_ENTITIES.none { stop -> candidate.equals(stop, ignoreCase = true) }
        }
        .distinct()
        .take(6)
        .map { "Entity: $it" }
    return (dates + entities).toList()
}

/**
 * Structural normalization for PDF and OCR extracted text:
 * 1. Joins hyphenated line breaks where a word is split across lines (e.g. "quantiza-\ntion").
 * 2. Strips repeated running page watermark/footer lines (e.g. "Confidential Document | Page 1").
 * 3. Promotes the first mixed-case document heading above an ALL-CAPS running header banner so
 *    displayTitle and space naming see the real document title on line 1 while keeping all text.
 */
fun normalizeExtractedDocumentText(rawText: String): String {
    if (rawText.isBlank()) return rawText

    val rawLines = rawText.lines()
    val dehyphenatedLines = mutableListOf<String>()
    var i = 0
    while (i < rawLines.size) {
        var current = rawLines[i].trim()
        while (
            current.endsWith("-") &&
            current.length >= 3 &&
            current[current.length - 2].isLetter() &&
            i + 1 < rawLines.size
        ) {
            val nextTrimmed = rawLines[i + 1].trim()
            val firstWordEnd = nextTrimmed.indexOfFirst { it.isWhitespace() }.let { if (it == -1) nextTrimmed.length else it }
            val firstWord = nextTrimmed.substring(0, firstWordEnd)
            if (firstWord.isNotEmpty() && firstWord[0].isLowerCase()) {
                val remainder = nextTrimmed.substring(firstWordEnd).trimStart()
                current = current.dropLast(1) + firstWord + (if (remainder.isNotEmpty()) " $remainder" else "")
                i++
            } else {
                break
            }
        }
        dehyphenatedLines.add(current)
        i++
    }

    val lineCounts = mutableMapOf<String, Int>()
    for (line in dehyphenatedLines) {
        if (line.isNotBlank()) {
            lineCounts[line] = (lineCounts[line] ?: 0) + 1
        }
    }

    val filtered = dehyphenatedLines.filterIndexed { idx, line ->
        if (line.isBlank()) return@filterIndexed true
        val lower = line.lowercase()
        val isWatermarkPageLine =
            (lower.startsWith("confidential document") && lower.contains("page ")) ||
                (lower.startsWith("page ") && lower.drop(5).trim().all { it.isDigit() || it == '/' || it == 'o' || it == 'f' || it == ' ' })
        if (isWatermarkPageLine) return@filterIndexed false
        // Drop duplicate running headers after their first appearance
        val count = lineCounts[line] ?: 1
        if (count >= 2 && idx > 2 && line.length <= 72 && dehyphenatedLines.subList(0, idx).contains(line)) {
            return@filterIndexed false
        }
        true
    }.toMutableList()

    val nonBlankIndices = filtered.indices.filter { filtered[it].isNotBlank() }
    if (nonBlankIndices.size >= 2) {
        val firstIdx = nonBlankIndices[0]
        val secondIdx = nonBlankIndices[1]
        val firstLine = filtered[firstIdx]
        val secondLine = filtered[secondIdx]
        val firstLetters = firstLine.filter { it.isLetter() }
        val secondLetters = secondLine.filter { it.isLetter() }
        val firstIsAllCapsBanner = firstLetters.length >= 4 &&
            firstLetters.all { it.isUpperCase() } &&
            (firstLine.contains('|') || firstLine.length <= 42)
        val secondHasLower = secondLetters.any { it.isLowerCase() } && secondLine.length in 6..80
        if (firstIsAllCapsBanner && secondHasLower) {
            filtered[firstIdx] = secondLine
            filtered[secondIdx] = firstLine
        }
    }

    return filtered.joinToString("\n").trim()
}
