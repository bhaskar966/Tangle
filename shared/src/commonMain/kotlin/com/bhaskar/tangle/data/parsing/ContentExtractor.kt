package com.bhaskar.tangle.data.parsing

import com.bhaskar.tangle.domain.model.ContentType
import kotlinx.datetime.Instant

interface ContentExtractor {
    suspend fun extract(rawPath: String, contentType: ContentType): ExtractedContent
}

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
    "Confirmation", "Arrival", "Booking", "Receipt", "Invoice", "Airline"
)

fun extractSignalsFromText(text: String): List<String> {
    val dates = DATE_REGEX.findAll(text).map { "Date: ${it.value}" }.distinct().take(3)
    val entities = ENTITY_REGEX.findAll(text)
        .map { it.value.trim() }
        .filter { it !in STOP_ENTITIES && it.length >= 3 }
        .distinct()
        .take(6)
        .map { "Entity: $it" }
    return (dates + entities).toList()
}
