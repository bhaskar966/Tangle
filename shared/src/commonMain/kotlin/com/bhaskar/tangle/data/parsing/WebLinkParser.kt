package com.bhaskar.tangle.data.parsing

import com.bhaskar.tangle.domain.platform.DocumentPreviewParser
import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Document
import com.fleeksoft.ksoup.nodes.Element
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class ParsedWebPage(
    val url: String,
    val domain: String,
    val siteName: String,
    val title: String,
    val description: String?,
    val readableText: String,
    val imageUrl: String? = null,
    val summary: String = buildSummaryText(description, readableText, title),
    val thumbnailLocalPath: String? = null
)

data class StructuredWebItemContent(
    val title: String,
    val siteName: String,
    val domain: String,
    val summary: String,
    val originalContent: String,
    val sourceUrl: String,
    val thumbnailPath: String? = null,
    val thumbnailUrl: String? = null,
    val userNote: String? = null
)

private fun buildSummaryText(description: String?, readableText: String, title: String): String {
    val cleanDesc = description?.trim()?.takeIf { it.isNotBlank() && !it.equals(title, ignoreCase = true) }
    val bodySentences = readableText
        .lineSequence()
        .map { it.trim() }
        .filter { line ->
            line.length > 25 &&
                !line.equals(title, ignoreCase = true) &&
                !line.startsWith("Keywords:", ignoreCase = true) &&
                (cleanDesc == null || !line.startsWith(cleanDesc.take(35), ignoreCase = true))
        }
        .take(3)
        .joinToString(" ")
        .trim()

    return when {
        !cleanDesc.isNullOrBlank() && bodySentences.isNotBlank() -> {
            if (cleanDesc.length >= 160) cleanDesc else "$cleanDesc $bodySentences".take(360).trim()
        }
        !cleanDesc.isNullOrBlank() -> cleanDesc
        bodySentences.isNotBlank() -> bodySentences.take(360).trim()
        else -> readableText.lineSequence().firstOrNull { it.isNotBlank() }?.take(240)?.trim() ?: title
    }
}

object WebLinkParser {
    internal const val RAW_PDF_MARKER = "__TANGLE_PDF__\n"
    internal const val RAW_DOCX_MARKER = "__TANGLE_DOCX__\n"
    internal const val RAW_XLSX_MARKER = "__TANGLE_XLSX__\n"
    internal const val RAW_CSV_MARKER = "__TANGLE_CSV__\n"
    internal const val RAW_IMAGE_MARKER = "__TANGLE_IMAGE__\n"
    internal const val MAX_READABLE_CHARS = 250_000

    private val URL_REGEX = Regex("""(?:https?://|www\.)[^\s<>"]+""", RegexOption.IGNORE_CASE)
    private val HORIZONTAL_WHITESPACE_REGEX = Regex("""[ \t\r\u00A0]+""")
    private val MULTI_NEWLINE_REGEX = Regex("""\n{3,}""")
    private val SLUG_SPLIT_REGEX = Regex("""[/\-_+.~%]+""")
    private val NON_CONTENT_SELECTOR =
        "script, style, svg, noscript, template, iframe, nav, footer, aside, form, button, select, option, canvas, dialog, menu"
    private val BLOCK_TEXT_SELECTOR =
        "h1, h2, h3, h4, h5, h6, p, li, blockquote, pre, tr, dd, dt, figcaption, div.comment, div.subreddit, article, [itemprop=description], [itemprop=articleBody]"

    private val GENERIC_SHELL_TITLES = setOf(
        "reddit",
        "welcome to reddit",
        "reddit - dive into anything",
        "blocked",
        "just a moment...",
        "attention required!",
        "google play"
    )

    private val jsonParser = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun extractUrls(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        return URL_REGEX.findAll(text)
            .map { match ->
                val trimmed = match.value.trimEnd('.', ',', ';', ':', ')', ']', '}', '\'', '"')
                if (trimmed.startsWith("www.", ignoreCase = true)) {
                    "https://$trimmed"
                } else {
                    trimmed
                }
            }
            .filter { it.length > 8 && (it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)) }
            .distinct()
            .toList()
    }

    fun extractDomain(url: String): String {
        val withoutScheme = url.trim()
            .removePrefix("https://")
            .removePrefix("HTTPS://")
            .removePrefix("http://")
            .removePrefix("HTTP://")
        val hostPort = withoutScheme
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
            .substringBefore(':')
            .lowercase()
        return hostPort.removePrefix("www.").trim()
    }

    fun resolveUrl(baseUrl: String, candidate: String?): String? {
        val raw = candidate?.trim()?.takeIf { it.isNotBlank() && !it.startsWith("data:", ignoreCase = true) } ?: return null
        if (raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true)) {
            return raw
        }
        val scheme = if (baseUrl.startsWith("http://", ignoreCase = true)) "http" else "https"
        if (raw.startsWith("//")) {
            return "$scheme:$raw"
        }
        val withoutScheme = baseUrl.trim()
            .removePrefix("https://")
            .removePrefix("HTTPS://")
            .removePrefix("http://")
            .removePrefix("HTTP://")
        val host = withoutScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        if (host.isBlank()) return null
        return if (raw.startsWith("/")) {
            "$scheme://$host$raw"
        } else {
            "$scheme://$host/$raw"
        }
    }

    fun decodePercentEncoded(value: String): String {
        if (!value.contains('%')) return value
        val out = ByteArray(value.length)
        var outIdx = 0
        var i = 0
        while (i < value.length) {
            val ch = value[i]
            if (ch == '%' && i + 2 < value.length) {
                val hex = value.substring(i + 1, i + 3)
                val byteVal = hex.toIntOrNull(16)
                if (byteVal != null) {
                    out[outIdx++] = byteVal.toByte()
                    i += 3
                    continue
                }
            }
            val encoded = ch.toString().encodeToByteArray()
            for (b in encoded) {
                if (outIdx < out.size) {
                    out[outIdx++] = b
                }
            }
            i++
        }
        return out.decodeToString(0, outIdx)
    }

    fun cleanDecodedUrlPath(url: String): String {
        val withoutQuery = url.trim().substringBefore('?').substringBefore('#')
        return decodePercentEncoded(withoutQuery).trimEnd('/')
    }

    fun isPdfUrl(url: String): Boolean {
        return cleanDecodedUrlPath(url).lowercase().endsWith(".pdf")
    }

    fun isCsvOrTsvUrl(url: String): Boolean {
        val lower = cleanDecodedUrlPath(url).lowercase()
        return lower.endsWith(".csv") || lower.endsWith(".tsv")
    }

    fun detectRemoteFileExtension(
        url: String,
        contentTypeHeader: String = "",
        contentDispositionHeader: String = ""
    ): String? {
        val dispositionFile = Regex("""filename\*?=(?:UTF-8'')?["']?([^"';\r\n]+)["']?""", RegexOption.IGNORE_CASE)
            .find(contentDispositionHeader)
            ?.groupValues
            ?.getOrNull(1)
            ?.let { decodePercentEncoded(it).trim() }
        val dispExt = dispositionFile?.substringAfterLast('.', "")?.lowercase()
        if (dispExt in setOf("pdf", "docx", "xlsx", "csv", "tsv", "png", "jpg", "jpeg", "webp")) {
            return dispExt
        }

        val ct = contentTypeHeader.lowercase()
        when {
            ct.contains("application/pdf") -> return "pdf"
            ct.contains("wordprocessingml") || ct.contains("application/msword") -> return "docx"
            ct.contains("spreadsheetml") || ct.contains("application/vnd.ms-excel") -> return "xlsx"
            ct.contains("text/csv") || ct.contains("application/csv") -> return "csv"
            ct.contains("text/tab-separated-values") -> return "tsv"
            ct.startsWith("image/png") -> return "png"
            ct.startsWith("image/webp") -> return "webp"
            ct.startsWith("image/gif") -> return "gif"
            ct.startsWith("image/") -> return "jpg"
        }

        val pathExt = cleanDecodedUrlPath(url).substringAfterLast('.', "").lowercase()
        if (pathExt in setOf("pdf", "docx", "xlsx", "csv", "tsv", "png", "jpg", "jpeg", "webp")) {
            return pathExt
        }
        return null
    }

    fun toRawDocumentUrlIfApplicable(url: String): String {
        val domain = extractDomain(url)
        val withoutFragment = url.trim().substringBefore('#')
        val pathPart = withoutFragment
            .removePrefix("https://")
            .removePrefix("HTTPS://")
            .removePrefix("http://")
            .removePrefix("HTTP://")
            .substringAfter('/', missingDelimiterValue = "")
            .substringBefore('?')

        if (domain == "github.com") {
            val decodedPath = decodePercentEncoded(pathPart)
            val lowerPath = decodedPath.lowercase()
            val isRawCandidate = lowerPath.endsWith(".csv") ||
                lowerPath.endsWith(".tsv") ||
                lowerPath.endsWith(".pdf") ||
                lowerPath.endsWith(".xlsx") ||
                lowerPath.endsWith(".docx") ||
                lowerPath.endsWith(".png") ||
                lowerPath.endsWith(".jpg") ||
                lowerPath.endsWith(".jpeg") ||
                lowerPath.endsWith(".webp") ||
                lowerPath.endsWith(".txt") ||
                lowerPath.endsWith(".md")
            if (isRawCandidate) {
                if (decodedPath.contains("/blob/")) {
                    val repoPart = decodedPath.substringBefore("/blob/").trim('/')
                    val branchAndFile = decodedPath.substringAfter("/blob/").trimStart('/')
                    if (repoPart.isNotBlank() && branchAndFile.isNotBlank()) {
                        return "https://raw.githubusercontent.com/$repoPart/$branchAndFile"
                    }
                } else if (decodedPath.contains("/raw/")) {
                    val repoPart = decodedPath.substringBefore("/raw/").trim('/')
                    val branchAndFile = decodedPath.substringAfter("/raw/").trimStart('/')
                    if (repoPart.isNotBlank() && branchAndFile.isNotBlank()) {
                        return "https://raw.githubusercontent.com/$repoPart/$branchAndFile"
                    }
                }
            }
        } else if (domain == "gitlab.com" && pathPart.contains("/-/blob/")) {
            val decodedPath = decodePercentEncoded(pathPart)
            return "https://gitlab.com/${decodedPath.replace("/-/blob/", "/-/raw/")}"
        } else if (domain.endsWith("dropbox.com") && url.contains("dl=0")) {
            return url.replace("dl=0", "dl=1")
        }
        return url
    }

    fun parsePdfContent(url: String, rawPdfText: String?, extensionLabel: String = "PDF"): ParsedWebPage {
        val decodedPath = cleanDecodedUrlPath(url)
        val defaultExt = extensionLabel.lowercase()
        val fileName = decodedPath.substringAfterLast('/').ifBlank { "document.$defaultExt" }
        val domain = extractDomain(url).ifBlank { "web" }
        val humanizedFileTitle = fileName
            .replace(Regex("\\.(pdf|docx|doc)$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("[_\\-]+"), " ")
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .joinToString(" ") { word ->
                when {
                    word.equals("covid", ignoreCase = true) -> "COVID"
                    word.equals("who", ignoreCase = true) -> "WHO"
                    word.equals("pdf", ignoreCase = true) -> "PDF"
                    else -> word.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase() else ch.toString() }
                }
            }
            .replace("COVID 19", "COVID-19")
            .ifBlank { fileName }

        val cleanLines = rawPdfText.orEmpty()
            .lineSequence()
            .map { it.normalizeInline() }
            .filter { line ->
                line.isNotBlank() &&
                    !line.matches(Regex("^\\d{1,4}$")) &&
                    !line.matches(Regex("^Page \\d+( of \\d+)?$", RegexOption.IGNORE_CASE))
            }
            .distinct()
            .toList()

        if (cleanLines.isEmpty()) {
            val fallbackSummary = "$extensionLabel document ($fileName) from $domain."
            return ParsedWebPage(
                url = url,
                domain = domain,
                siteName = domain,
                title = humanizedFileTitle,
                description = null,
                readableText = humanizedFileTitle,
                imageUrl = null,
                summary = fallbackSummary
            )
        }

        val candidateHeading = cleanLines.take(8).firstOrNull { line ->
            line.length in 10..110 &&
                line.count { it.isLetter() } >= 6 &&
                !line.startsWith("http://", ignoreCase = true) &&
                !line.startsWith("https://", ignoreCase = true)
        }

        val resolvedTitle = when {
            candidateHeading == null -> humanizedFileTitle
            candidateHeading.length < 24 && !humanizedFileTitle.contains(candidateHeading, ignoreCase = true) ->
                "$humanizedFileTitle — $candidateHeading"
            else -> candidateHeading
        }

        val bodyText = truncateAtBoundary(cleanLines.joinToString("\n"))
        val summaryLines = cleanLines
            .filter { line ->
                line.length >= 25 &&
                    !line.equals(resolvedTitle, ignoreCase = true) &&
                    !line.equals(candidateHeading, ignoreCase = true)
            }
            .take(3)
            .joinToString(" ")
            .take(340)
            .trim()
            .ifBlank { cleanLines.take(3).joinToString(" ").take(280).trim() }

        return ParsedWebPage(
            url = url,
            domain = domain,
            siteName = domain,
            title = resolvedTitle,
            description = null,
            readableText = bodyText,
            imageUrl = null,
            summary = summaryLines.ifBlank { "$extensionLabel document ($fileName) from $domain." }
        )
    }

    fun parseCsvContent(url: String, rawCsvText: String, extensionLabel: String = "CSV"): ParsedWebPage {
        val decodedPath = cleanDecodedUrlPath(url)
        val defaultExt = extensionLabel.lowercase()
        val fileName = decodedPath.substringAfterLast('/').ifBlank { "dataset.$defaultExt" }
        val domain = extractDomain(url).ifBlank { "web" }

        val cleanCsv = if (rawCsvText.length >= 64_000 && !rawCsvText.endsWith('\n') && rawCsvText.count { it == '\n' } >= 3) {
            rawCsvText.substringBeforeLast('\n')
        } else {
            rawCsvText
        }

        val firstLine = cleanCsv.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
        val delimiter = when {
            firstLine.contains(" | ") -> '|'
            decodedPath.lowercase().endsWith(".tsv") || firstLine.count { it == '\t' } > firstLine.count { it == ',' } -> '\t'
            else -> ','
        }

        val rows = DocumentPreviewParser.parseCsvOrTsv(
            text = cleanCsv,
            delimiter = delimiter,
            maxRows = 200,
            maxCols = 24
        )
        if (rows.isEmpty()) {
            return buildFallbackFromUrl(url)
        }

        val siteName = if (domain == "github.com" || domain == "raw.githubusercontent.com") {
            val segments = decodedPath
                .removePrefix("https://")
                .removePrefix("http://")
                .substringAfter('/')
                .split('/')
                .filter { it.isNotBlank() }
            if (segments.size >= 2) "${segments[0]}/${segments[1]}" else domain
        } else {
            domain
        }

        val headerRow = rows.first()
        val totalColumns = DocumentPreviewParser.parseCsvOrTsv(
            text = firstLine,
            delimiter = delimiter,
            maxRows = 1,
            maxCols = 250
        ).firstOrNull()?.size ?: headerRow.size

        val sampleEntities = rows.drop(1)
            .mapNotNull { row ->
                row.firstOrNull { cell ->
                    cell.length >= 4 && cell.any { ch -> ch.isLetter() }
                } ?: row.firstOrNull { it.isNotBlank() }
            }
            .distinct()
            .take(3)

        val headerPreview = headerRow.filter { it.isNotBlank() }.take(6).joinToString(", ")
        val summary = buildString {
            append("$extensionLabel dataset ($fileName) with $totalColumns columns: $headerPreview.")
            if (sampleEntities.isNotEmpty()) {
                append(" Sample records include ${sampleEntities.joinToString(", ")}.")
            }
        }

        val formattedTable = truncateAtBoundary(DocumentPreviewParser.formatTableAsText(rows))

        return ParsedWebPage(
            url = url,
            domain = domain,
            siteName = siteName,
            title = fileName,
            description = null,
            readableText = formattedTable,
            imageUrl = null,
            summary = summary
        )
    }

    private fun parseImageFileContent(url: String, payload: String): ParsedWebPage {
        val localPath = payload.substringBefore('\n').trim().takeIf { it.isNotBlank() }
        val ocrText = payload.substringAfter('\n', "").trim()
        val decodedPath = cleanDecodedUrlPath(url)
        val fileName = decodedPath.substringAfterLast('/').ifBlank { "image.jpg" }
        val domain = extractDomain(url).ifBlank { "web" }
        val firstOcrLine = ocrText.lineSequence().map { it.normalizeInline() }.firstOrNull { it.length in 4..80 }
        val title = firstOcrLine ?: fileName
        val summary = ocrText.takeIf { it.isNotBlank() }?.take(280) ?: "Image ($fileName) from $domain"
        return ParsedWebPage(
            url = url,
            domain = domain,
            siteName = domain,
            title = title,
            description = summary,
            readableText = ocrText.ifBlank { title },
            imageUrl = url,
            summary = summary,
            thumbnailLocalPath = localPath
        )
    }

    fun parseHtml(url: String, html: String): ParsedWebPage {
        val fallback = buildFallbackFromUrl(url)
        if (html.isBlank()) {
            return if (isPdfUrl(url)) parsePdfContent(url, null) else fallback
        }

        if (html.startsWith(RAW_PDF_MARKER)) {
            return parsePdfContent(url, html.removePrefix(RAW_PDF_MARKER), "PDF")
        }
        if (html.startsWith(RAW_DOCX_MARKER)) {
            return parsePdfContent(url, html.removePrefix(RAW_DOCX_MARKER), "DOCX")
        }
        if (html.startsWith(RAW_XLSX_MARKER)) {
            return parseCsvContent(url, html.removePrefix(RAW_XLSX_MARKER), "XLSX")
        }
        if (html.startsWith(RAW_CSV_MARKER)) {
            return parseCsvContent(url, html.removePrefix(RAW_CSV_MARKER), "CSV")
        }
        if (html.startsWith(RAW_IMAGE_MARKER)) {
            return parseImageFileContent(url, html.removePrefix(RAW_IMAGE_MARKER))
        }

        val trimmed = html.trimStart()
        if (isPdfUrl(url) && !trimmed.startsWith("<")) {
            return parsePdfContent(url, trimmed)
        }
        if (isCsvOrTsvUrl(url) && !trimmed.startsWith("<!DOCTYPE", ignoreCase = true) && !trimmed.startsWith("<html", ignoreCase = true)) {
            return parseCsvContent(url, trimmed)
        }
        if (trimmed.startsWith("[") || trimmed.startsWith("{")) {
            parseStructuredApiJson(url, trimmed)?.let { return it }
        }

        return runCatching {
            val doc: Document = Ksoup.parse(html = html, baseUri = url)

            // 1. Extract structured JSON-LD fields from <script type="application/ld+json"> before removing scripts
            val jsonLdFields = extractJsonLdFromDocument(doc)

            // 2. Extract Meta & Link tags via Ksoup CSS selectors
            val metaTitle = selectFirstMetaContent(
                doc,
                "meta[property=og:title]",
                "meta[name=og:title]",
                "meta[name=twitter:title]",
                "meta[property=twitter:title]",
                "meta[itemprop=name]"
            )
            val metaDescription = selectFirstMetaContent(
                doc,
                "meta[property=og:description]",
                "meta[name=og:description]",
                "meta[name=twitter:description]",
                "meta[property=twitter:description]",
                "meta[name=description]",
                "meta[itemprop=description]"
            )
            val metaSiteName = selectFirstMetaContent(
                doc,
                "meta[property=og:site_name]",
                "meta[name=application-name]"
            )
            val metaImage = selectFirstMetaContent(
                doc,
                "meta[property=og:image]",
                "meta[property=og:image:secure_url]",
                "meta[name=twitter:image]",
                "meta[property=twitter:image]",
                "meta[name=twitter:image:src]",
                "meta[itemprop=image]"
            )
            val linkImage = doc.select("link[rel*=image_src], link[rel*=apple-touch-icon]")
                .firstOrNull { it.attr("href").isNotBlank() }
                ?.let { it.absUrl("href").ifBlank { it.attr("href") } }

            // 3. Remove all non-content DOM nodes (<script>, <style>, <svg>, <nav>, <footer>, etc.)
            doc.select(NON_CONTENT_SELECTOR).remove()

            val firstH1 = doc.selectFirst("h1")?.text()?.normalizeInline()
            val docTitle = doc.title().normalizeInline()

            val rawTitle = listOfNotNull(
                metaTitle,
                jsonLdFields["headline"],
                jsonLdFields["name"],
                docTitle,
                firstH1
            ).map { it.normalizeInline() }
                .firstOrNull { it.isNotBlank() && it.lowercase() !in GENERIC_SHELL_TITLES }
                ?: fallback.title

            val itempropDesc = doc.selectFirst("[itemprop=description]")?.let { extractFormattedElementText(it) }
            val cleanDescription = listOfNotNull(
                metaDescription,
                jsonLdFields["description"],
                itempropDesc
            ).map { it.normalizeInline() }
                .firstOrNull { it.isNotBlank() }

            val domain = fallback.domain
            val siteName = metaSiteName?.normalizeInline()?.takeIf { it.isNotBlank() }
                ?: domain.ifBlank { "Web" }

            // 4. Find best thumbnail/image URL (OpenGraph -> Twitter -> JSON-LD -> <link> -> first content <img>)
            val firstContentImg = extractFirstContentImageFromDom(doc, url)
            val candidateImage = metaImage
                ?: jsonLdFields["image"]
                ?: linkImage
                ?: firstContentImg
            val resolvedImageUrl = resolveUrl(url, candidateImage)

            // 5. Generalized Readability-style main content extraction via Ksoup DOM tree
            val bodyExtract = extractReadableBodyFromDom(doc, itempropDesc)
            val jsonLdBody = (jsonLdFields["articleBody"] ?: jsonLdFields["text"]).orEmpty().trim()
            val readableText = when {
                bodyExtract.length >= 60 && jsonLdBody.isNotBlank() && !bodyExtract.contains(jsonLdBody.take(40)) ->
                    "$bodyExtract\n\n$jsonLdBody"
                bodyExtract.length >= 60 -> bodyExtract
                jsonLdBody.isNotBlank() -> listOf(bodyExtract, jsonLdBody).filter { it.isNotBlank() }.joinToString("\n\n")
                bodyExtract.isNotBlank() && bodyExtract.lowercase() !in GENERIC_SHELL_TITLES -> bodyExtract
                else -> cleanDescription ?: fallback.readableText
            }.let { truncateAtBoundary(it) }

            val summary = buildSummaryText(cleanDescription, readableText, rawTitle)

            ParsedWebPage(
                url = url,
                domain = domain,
                siteName = siteName,
                title = rawTitle,
                description = cleanDescription,
                readableText = readableText,
                imageUrl = resolvedImageUrl,
                summary = summary
            )
        }.getOrElse { fallback }
    }

    private fun selectFirstMetaContent(doc: Document, vararg selectors: String): String? {
        for (selector in selectors) {
            val content = doc.selectFirst(selector)?.attr("content")?.trim()
            if (!content.isNullOrBlank()) {
                return content
            }
        }
        return null
    }

    private fun extractFirstContentImageFromDom(doc: Document, baseUrl: String): String? {
        val images = doc.select("article img, main img, [role=main] img, body img")
        for (img in images) {
            val rawSrc = img.absUrl("src")
                .ifBlank { img.attr("src") }
                .ifBlank { img.attr("data-src") }
                .trim()
            if (rawSrc.isBlank() ||
                rawSrc.startsWith("data:", ignoreCase = true) ||
                rawSrc.contains("pixel", ignoreCase = true) ||
                rawSrc.contains("spacer", ignoreCase = true) ||
                rawSrc.contains("avatar", ignoreCase = true) ||
                rawSrc.contains("favicon", ignoreCase = true) ||
                rawSrc.endsWith(".svg", ignoreCase = true)
            ) {
                continue
            }
            val width = img.attr("width").toIntOrNull()
            val height = img.attr("height").toIntOrNull()
            if ((width != null && width in 1..48) || (height != null && height in 1..48)) {
                continue
            }
            return resolveUrl(baseUrl, rawSrc)
        }
        return null
    }

    private fun extractReadableBodyFromDom(doc: Document, itempropDescription: String?): String {
        val body = doc.body()
        // Only remove <header> if the remaining body still has substantial text
        val headers = body.select("header")
        val bodyTextLength = body.text().length
        val headerTextLength = headers.text().length
        if (bodyTextLength - headerTextLength >= 100) {
            headers.remove()
        }

        // Generalized Readability container selection:
        // Score semantic containers by non-link text volume + paragraph count so <main> wrapping
        // both <article> and sibling <section class="comments"> wins over an isolated <article>.
        val articleElements = body.select("article")
        val semanticCandidates = listOfNotNull(
            body.selectFirst("main"),
            body.selectFirst("[role=main]"),
            body.selectFirst("[itemprop=articleBody]"),
            articleElements.singleOrNull()
        ).distinct()
        val bestRoot = semanticCandidates
            .filter { it.text().trim().length >= 80 }
            .maxByOrNull { candidate ->
                val totalChars = candidate.text().trim().length
                val linkChars = candidate.select("a").text().length
                val blockCount = candidate.select("p, li, h2, h3, tr, div.comment").size
                (totalChars - linkChars).coerceAtLeast(0) + (blockCount * 40)
            } ?: body

        val lines = mutableListOf<String>()
        if (!itempropDescription.isNullOrBlank()) {
            lines.add(itempropDescription.trim())
        }

        val blockElements = bestRoot.select(BLOCK_TEXT_SELECTOR)
        if (blockElements.isNotEmpty()) {
            for (el in blockElements) {
                // Avoid duplicating parent container text when child <p> or <li> elements exist inside it
                if (el.select("p, li, h1, h2, h3, h4, h5, h6, blockquote, div").isNotEmpty() &&
                    el.tagName() !in setOf("p", "li", "h1", "h2", "h3", "h4", "h5", "h6", "blockquote", "figcaption")
                ) {
                    continue
                }
                val text = extractFormattedElementText(el)
                if (text.isNotBlank() && !isNoiseLine(text)) {
                    if (lines.lastOrNull() != text) {
                        lines.add(text)
                    }
                }
            }
        }

        val assembled = lines.joinToString("\n\n").trim()
        val finalBody = if (assembled.length >= 120) {
            assembled
        } else {
            val fullRootText = extractFormattedElementText(bestRoot)
            if (fullRootText.length > assembled.length) fullRootText else assembled
        }

        return truncateAtBoundary(MULTI_NEWLINE_REGEX.replace(finalBody, "\n\n").trim())
    }

    private fun extractFormattedElementText(element: Element): String {
        val clone = element.clone()
        clone.select("br").append("\\n")
        clone.select("p, div, li, h1, h2, h3, h4, h5, h6, tr, blockquote").prepend("\\n")
        val raw = clone.text().replace("\\n", "\n")
        return raw.lineSequence()
            .map { it.normalizeInline() }
            .filter { it.isNotBlank() && !isNoiseLine(it) }
            .distinct()
            .joinToString("\n")
    }

    private fun isNoiseLine(line: String): Boolean {
        if (line.all { it == '–' || it == '—' || it == '-' || it.isWhitespace() }) return true
        if (line.contains('{') && line.contains('}') && (line.contains(':') || line.startsWith('.') || line.startsWith('@'))) {
            return true
        }
        return false
    }

    private fun extractJsonLdFromDocument(doc: Document): Map<String, String> {
        val result = mutableMapOf<String, String>()
        for (script in doc.select("script[type*=ld+json]")) {
            val rawJson = script.data().ifBlank { script.html() }.trim()
            if (rawJson.isBlank()) continue
            runCatching {
                val element = jsonParser.parseToJsonElement(rawJson)
                collectJsonLdFields(element, result)
            }
        }
        return result
    }

    private fun collectJsonLdFields(element: JsonElement, out: MutableMap<String, String>) {
        when (element) {
            is JsonArray -> element.forEach { collectJsonLdFields(it, out) }
            is JsonObject -> {
                for ((key, value) in element) {
                    when (key) {
                        "headline", "name", "description", "articleBody", "text" -> {
                            val str = (value as? JsonPrimitive)?.contentOrNull?.normalizeInline()
                            if (!str.isNullOrBlank() && key !in out) {
                                out[key] = str
                            }
                        }
                        "image", "thumbnailUrl" -> {
                            val imgUrl = extractUrlFromJsonElement(value)
                            if (!imgUrl.isNullOrBlank() && "image" !in out) {
                                out["image"] = imgUrl
                            }
                        }
                        else -> collectJsonLdFields(value, out)
                    }
                }
            }
            else -> Unit
        }
    }

    private fun extractUrlFromJsonElement(element: JsonElement): String? = when (element) {
        is JsonPrimitive -> element.contentOrNull?.trim()?.takeIf { it.startsWith("http", ignoreCase = true) }
        is JsonArray -> element.firstNotNullOfOrNull { extractUrlFromJsonElement(it) }
        is JsonObject -> (element["url"] ?: element["contentUrl"])?.let { extractUrlFromJsonElement(it) }
    }

    fun isRedditDomain(domainOrUrl: String): Boolean {
        val d = extractDomain(domainOrUrl)
        return d == "reddit.com" || d.endsWith(".reddit.com") || d == "redd.it"
    }

    fun extractRedditPreviewImageFromHtml(html: String): String? = runCatching {
        val doc = Ksoup.parse(html)
        val raw = selectFirstMetaContent(
            doc,
            "meta[property=og:image]",
            "meta[name=twitter:image]",
            "meta[name=twitter:image:src]"
        )
        raw?.trim()?.takeIf {
            it.startsWith("http", ignoreCase = true) && !it.contains("favicon", ignoreCase = true)
        }
    }.getOrNull()

    private fun parseStructuredApiJson(url: String, jsonText: String): ParsedWebPage? = runCatching {
        val rootElement = jsonParser.parseToJsonElement(jsonText)

        // Case 1: Standard oEmbed JSON object (used by Reddit, Unsplash, YouTube, Vimeo, etc.)
        if (rootElement is JsonObject && rootElement.containsKey("title") && !rootElement.containsKey("data")) {
            val rawTitle = rootElement["title"]?.jsonPrimitive?.contentOrNull?.normalizeInline()
                ?.takeIf { it.isNotBlank() } ?: return null
            val authorName = rootElement["author_name"]?.jsonPrimitive?.contentOrNull?.normalizeInline()
            val providerName = rootElement["provider_name"]?.jsonPrimitive?.contentOrNull?.normalizeInline()
            val htmlSnippet = rootElement["html"]?.jsonPrimitive?.contentOrNull
                ?.let { Ksoup.parseBodyFragment(it).text().normalizeInline() }
                .orEmpty()
            val thumbUrl = (rootElement["thumbnail_url"]?.jsonPrimitive?.contentOrNull
                ?: rootElement["url"]?.jsonPrimitive?.contentOrNull)
                ?.trim()
                ?.takeIf { it.startsWith("http", ignoreCase = true) }

            val domain = extractDomain(url).ifBlank { "web" }
            val subFromUrl = url.substringAfter("/r/", "").substringBefore('/').takeIf { it.isNotBlank() }?.let { "r/$it" }
            val siteName = subFromUrl ?: providerName?.takeIf { it.isNotBlank() } ?: domain
            val formattedTitle = if (subFromUrl != null && !rawTitle.contains(subFromUrl, ignoreCase = true)) {
                "$rawTitle ($subFromUrl)"
            } else {
                rawTitle
            }
            val desc = htmlSnippet.ifBlank {
                buildString {
                    append(rawTitle)
                    if (!authorName.isNullOrBlank()) append(" — by $authorName")
                    if (siteName.isNotBlank()) append(" on $siteName")
                }
            }
            val body = buildString {
                append(siteName)
                if (!authorName.isNullOrBlank()) append(" • $authorName")
                append("\n")
                append(rawTitle)
                if (htmlSnippet.isNotBlank() && htmlSnippet != rawTitle) {
                    append("\n\n")
                    append(htmlSnippet)
                }
            }.trim()

            return ParsedWebPage(
                url = url,
                domain = domain,
                siteName = siteName,
                title = formattedTitle,
                description = desc.take(280),
                readableText = body,
                imageUrl = thumbUrl,
                summary = buildSummaryText(desc, body, rawTitle)
            )
        }

        // Case 2: Reddit Listing JSON ([postListing, commentsListing])
        val listings = when (rootElement) {
            is JsonArray -> rootElement
            is JsonObject -> JsonArray(listOf(rootElement))
            else -> return null
        }
        val postListing = listings.firstOrNull()?.jsonObject ?: return null
        val postChildren = postListing["data"]?.jsonObject?.get("children")?.jsonArray ?: return null
        val postData = postChildren.firstOrNull()?.jsonObject?.get("data")?.jsonObject ?: return null

        val rawTitle = postData["title"]?.jsonPrimitive?.contentOrNull?.normalizeInline()
            ?.takeIf { it.isNotBlank() } ?: return null
        val subreddit = postData["subreddit_name_prefixed"]?.jsonPrimitive?.contentOrNull
            ?: postData["subreddit"]?.jsonPrimitive?.contentOrNull?.let { "r/$it" }
            ?: "Reddit"
        val author = postData["author"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        val selftext = postData["selftext"]?.jsonPrimitive?.contentOrNull
            ?.let { Ksoup.parseBodyFragment(it).text().trim() }
            .orEmpty()
        val externalUrl = postData["url_overridden_by_dest"]?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() && !it.contains("reddit.com") }

        val previewUrl = runCatching {
            val images = postData["preview"]?.jsonObject?.get("images")?.jsonArray
            val firstImage = images?.firstOrNull()?.jsonObject
            val sourceUrl = firstImage?.get("source")?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
            sourceUrl?.let { decodeHtmlEntities(it) }
        }.getOrNull()

        val mediaMetaThumbUrl = runCatching {
            val mediaMeta = postData["media_metadata"]?.jsonObject
            val firstEntry = mediaMeta?.values?.firstOrNull()?.jsonObject
            val sObj = firstEntry?.get("s")?.jsonObject
            val uVal = sObj?.get("u")?.jsonPrimitive?.contentOrNull
                ?: sObj?.get("gif")?.jsonPrimitive?.contentOrNull
            uVal?.let { decodeHtmlEntities(it) }
        }.getOrNull()

        val directImageDest = postData["url_overridden_by_dest"]?.jsonPrimitive?.contentOrNull
            ?.let { decodeHtmlEntities(it) }
            ?.takeIf {
                it.contains("i.redd.it", ignoreCase = true) ||
                    it.contains("preview.redd.it", ignoreCase = true) ||
                    it.endsWith(".jpg", ignoreCase = true) ||
                    it.endsWith(".jpeg", ignoreCase = true) ||
                    it.endsWith(".png", ignoreCase = true) ||
                    it.endsWith(".webp", ignoreCase = true) ||
                    it.endsWith(".gif", ignoreCase = true)
            }

        val thumbnailCandidate = postData["thumbnail"]?.jsonPrimitive?.contentOrNull
            ?.let { decodeHtmlEntities(it) }
            ?.takeIf { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }

        val srIconCandidate = runCatching {
            val srDetail = postData["sr_detail"]?.jsonObject
            (srDetail?.get("community_icon")?.jsonPrimitive?.contentOrNull
                ?: srDetail?.get("icon_img")?.jsonPrimitive?.contentOrNull
                ?: srDetail?.get("header_img")?.jsonPrimitive?.contentOrNull)
                ?.let { decodeHtmlEntities(it) }
                ?.takeIf { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }
        }.getOrNull()

        val imageUrl = previewUrl ?: mediaMetaThumbUrl ?: directImageDest ?: thumbnailCandidate ?: srIconCandidate

        val topComments = mutableListOf<String>()
        if (listings.size > 1) {
            val commentsChildren = listings[1].jsonObject["data"]?.jsonObject?.get("children")?.jsonArray
            if (commentsChildren != null) {
                for (child in commentsChildren) {
                    val cData = child.jsonObject["data"]?.jsonObject ?: continue
                    val cAuthor = cData["author"]?.jsonPrimitive?.contentOrNull ?: continue
                    val cBody = cData["body"]?.jsonPrimitive?.contentOrNull
                        ?.let { Ksoup.parseBodyFragment(it).text().trim() }
                        ?.takeIf { it.isNotBlank() && it != "[deleted]" && it != "[removed]" }
                        ?: continue
                    topComments.add("u/$cAuthor: $cBody")
                    if (topComments.size >= 15) break
                }
            }
        }

        val description = when {
            selftext.isNotBlank() -> selftext.lineSequence().take(3).joinToString(" ").take(280).trim()
            topComments.isNotEmpty() -> topComments.first().take(280).trim()
            else -> "$subreddit post${if (author != null) " by u/$author" else ""}: $rawTitle"
        }

        val readableBody = buildString {
            append(subreddit)
            if (author != null) append(" • Posted by u/$author")
            append("\n")
            append(rawTitle)
            if (selftext.isNotBlank()) {
                append("\n\n")
                append(selftext)
            }
            if (!externalUrl.isNullOrBlank()) {
                append("\n\nLinked URL: ")
                append(externalUrl)
            }
            if (topComments.isNotEmpty()) {
                append("\n\nTop Comments:\n")
                append(topComments.joinToString("\n\n"))
            }
        }.trim().let { truncateAtBoundary(it) }

        val summary = buildSummaryText(description, readableBody, rawTitle)

        ParsedWebPage(
            url = url,
            domain = "reddit.com",
            siteName = subreddit,
            title = "$rawTitle ($subreddit)",
            description = description,
            readableText = readableBody,
            imageUrl = imageUrl,
            summary = summary
        )
    }.getOrNull()

    fun buildFallbackFromUrl(url: String): ParsedWebPage {
        val domain = extractDomain(url).ifBlank { "web" }
        val withoutScheme = url.trim()
            .removePrefix("https://")
            .removePrefix("HTTPS://")
            .removePrefix("http://")
            .removePrefix("HTTP://")
        val pathAndQuery = withoutScheme.substringAfter('/', missingDelimiterValue = "")
            .substringBefore('#')

        val rawSegments = pathAndQuery
            .replace('?', '/')
            .replace('&', '/')
            .replace('=', ' ')
            .split(SLUG_SPLIT_REGEX)
            .map { it.trim() }
            .filter { token ->
                token.length >= 2 &&
                    !token.equals("html", ignoreCase = true) &&
                    !token.equals("htm", ignoreCase = true) &&
                    !token.equals("php", ignoreCase = true) &&
                    !token.equals("aspx", ignoreCase = true) &&
                    !token.equals("index", ignoreCase = true) &&
                    !token.all { ch -> ch.isDigit() }
            }

        val domainLabel = domain.substringBefore('.')
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }

        val slugWords = rawSegments.joinToString(" ") { token ->
            token.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase() else ch.toString() }
        }.trim()

        val title = if (slugWords.isNotBlank()) {
            "$domainLabel — $slugWords"
        } else {
            "$domainLabel Web Link ($domain)"
        }

        val keywords = (listOf(domain, domainLabel) + rawSegments)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" ")

        val description = if (slugWords.isNotBlank()) {
            "Web link from $domain: $slugWords"
        } else {
            "Saved web link from $domain"
        }

        return ParsedWebPage(
            url = url,
            domain = domain,
            siteName = domain,
            title = title,
            description = description,
            readableText = "Keywords: $keywords",
            imageUrl = null,
            summary = description
        )
    }

    fun formatEnrichedText(page: ParsedWebPage, userNote: String? = null): String {
        val cleanNote = userNote
            ?.replace(page.url, "")
            ?.trim()
            ?.takeIf { it.isNotBlank() }

        val rawHeadline = if (
            page.siteName.isNotBlank() &&
            !page.title.contains(page.siteName, ignoreCase = true) &&
            !page.siteName.equals(page.domain, ignoreCase = true) &&
            (page.title.length + page.siteName.length + 3) <= 78
        ) {
            "${page.title} — ${page.siteName}"
        } else {
            page.title
        }
        val headline = shortenWebHeadline(rawHeadline)

        return buildString {
            append(headline)
            append("\n")
            append("[${page.siteName.ifBlank { page.domain }}] ${page.title}")
            if (!cleanNote.isNullOrBlank()) {
                append("\nNote: ")
                append(cleanNote)
            }
            if (page.summary.isNotBlank()) {
                append("\nSummary: ")
                append(page.summary.replace(Regex("""\s*\n\s*"""), " ").trim())
            }
            if (!page.description.isNullOrBlank() &&
                !page.readableText.startsWith(page.description) &&
                page.description != page.summary
            ) {
                append("\n")
                append(page.description.replace(Regex("""\s*\n\s*"""), " ").trim())
            }
            if (!page.thumbnailLocalPath.isNullOrBlank()) {
                append("\nThumbnail Path: ")
                append(page.thumbnailLocalPath)
            }
            if (!page.imageUrl.isNullOrBlank()) {
                append("\nThumbnail URL: ")
                append(page.imageUrl)
            }
            if (page.readableText.isNotBlank()) {
                append("\n")
                append(page.readableText)
            }
            append("\nSource URL: ")
            append(page.url)
        }.trim()
    }

    fun parseEnrichedWebText(extractedText: String?, rawStoragePath: String = ""): StructuredWebItemContent? {
        val text = extractedText?.trim().orEmpty()
        val sourceUrl = extractUrls(text).lastOrNull()
            ?: extractUrls(rawStoragePath).firstOrNull()
            ?: return null

        val domain = extractDomain(sourceUrl).ifBlank { "web" }
        val lines = text.lines().map { it.trim() }.filter { it.isNotBlank() }
        if (lines.isEmpty()) {
            val fallback = buildFallbackFromUrl(sourceUrl)
            return StructuredWebItemContent(
                title = fallback.title,
                siteName = fallback.siteName,
                domain = fallback.domain,
                summary = fallback.summary,
                originalContent = fallback.readableText,
                sourceUrl = sourceUrl
            )
        }

        if (lines.size == 1 && (lines[0].startsWith("http://", ignoreCase = true) || lines[0].startsWith("https://", ignoreCase = true))) {
            val fallback = buildFallbackFromUrl(sourceUrl)
            return StructuredWebItemContent(
                title = fallback.title,
                siteName = fallback.siteName,
                domain = fallback.domain,
                summary = fallback.summary,
                originalContent = sourceUrl,
                sourceUrl = sourceUrl
            )
        }

        val title = lines.first().takeIf {
            !it.startsWith("http://", ignoreCase = true) && !it.startsWith("https://", ignoreCase = true)
        } ?: buildFallbackFromUrl(sourceUrl).title

        var siteName = domain
        var summary: String? = null
        var thumbnailPath: String? = null
        var thumbnailUrl: String? = null
        var userNote: String? = null
        val contentLines = mutableListOf<String>()

        for ((idx, line) in lines.withIndex()) {
            if (idx == 0) continue
            when {
                line.startsWith("[") && line.contains("]") && idx == 1 -> {
                    siteName = line.substringAfter('[').substringBefore(']').trim().ifBlank { domain }
                }
                line.startsWith("Summary:", ignoreCase = true) -> {
                    summary = line.substringAfter(':').trim().takeIf { it.isNotBlank() }
                }
                line.startsWith("Note:", ignoreCase = true) -> {
                    userNote = line.substringAfter(':').trim().takeIf { it.isNotBlank() }
                }
                line.startsWith("Thumbnail Path:", ignoreCase = true) -> {
                    thumbnailPath = line.substringAfter(':').trim().takeIf { it.isNotBlank() }
                }
                line.startsWith("Thumbnail URL:", ignoreCase = true) -> {
                    thumbnailUrl = line.substringAfter(':').trim().takeIf { it.isNotBlank() }
                }
                line.startsWith("Source URL:", ignoreCase = true) -> {
                    // skip marker line
                }
                else -> {
                    contentLines.add(line)
                }
            }
        }

        val originalBody = contentLines.joinToString("\n").trim().ifBlank {
            summary ?: sourceUrl
        }
        val effectiveSummary = summary
            ?: contentLines.firstOrNull { !it.startsWith("Keywords:", ignoreCase = true) }
            ?: userNote
            ?: "Saved web page from $domain"

        return StructuredWebItemContent(
            title = title,
            siteName = siteName,
            domain = domain,
            summary = effectiveSummary,
            originalContent = originalBody,
            sourceUrl = sourceUrl,
            thumbnailPath = thumbnailPath,
            thumbnailUrl = thumbnailUrl,
            userNote = userNote
        )
    }

    internal fun truncateAtBoundary(text: String, maxChars: Int = MAX_READABLE_CHARS): String {
        if (maxChars <= 0) return ""
        if (text.length <= maxChars) return text
        val searchStart = (maxChars - 500).coerceAtLeast(0)
        val lastNewline = text.lastIndexOf('\n', startIndex = maxChars - 1)
        val cutIdx = if (lastNewline >= searchStart) {
            lastNewline
        } else {
            val lastSpace = text.lastIndexOf(' ', startIndex = maxChars - 1)
            if (lastSpace >= searchStart) lastSpace else maxChars
        }
        val sliced = text.substring(0, cutIdx).trimEnd()
        return "$sliced\n\n[Content truncated at $maxChars characters]"
    }

    internal fun shortenWebHeadline(raw: String, maxChars: Int = 78): String {
        val trimmed = raw.trim()
        if (trimmed.length <= maxChars) return trimmed
        // Strip trailing " (r/subreddit)" or " — Site" first if present
        if (trimmed.endsWith(")") && trimmed.contains(" (r/")) {
            val withoutSub = trimmed.substringBeforeLast(" (r/").trim()
            if (withoutSub.length in 4..maxChars) return withoutSub
        }
        if (trimmed.contains(" — ")) {
            val withoutSite = trimmed.substringBeforeLast(" — ").trim()
            if (withoutSite.length in 4..maxChars) return withoutSite
        }
        if (trimmed.contains(" - ")) {
            val withoutSite = trimmed.substringBeforeLast(" - ").trim()
            if (withoutSite.length in 12..maxChars) return withoutSite
        }
        val slice = trimmed.take(maxChars - 1)
        val lastSpace = slice.lastIndexOf(' ')
        val cut = if (lastSpace >= 24) slice.substring(0, lastSpace) else slice
        return cut.trimEnd(',', ';', ':', '-', '—', ' ') + "…"
    }

    internal fun decodeHtmlEntities(input: String): String {
        if (!input.contains('&')) return input
        return Ksoup.parseBodyFragment(input).text()
    }

    private fun String.normalizeInline(): String {
        return replace(HORIZONTAL_WHITESPACE_REGEX, " ").trim()
    }
}
