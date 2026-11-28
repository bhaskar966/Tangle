package com.bhaskar.tangle.data.parsing

import com.bhaskar.tangle.domain.model.ContentType
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.request
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.utils.io.readBuffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.io.readByteArray

class WebLinkExtractor(
    private val htmlFetcher: (suspend (String) -> String?)? = null,
    private val imageFetcher: (suspend (String) -> ByteArray?)? = null,
    private val contentSynthesizer: (suspend (ParsedWebPage) -> Pair<String, String>?)? = null
) {
    suspend fun enrichTextIfContainsUrl(rawText: String): String {
        val trimmed = rawText.trim()
        if (trimmed.isBlank() || trimmed.contains("\nSource URL: ")) {
            return trimmed
        }
        val urls = withContext(Dispatchers.Default) {
            WebLinkParser.extractUrls(trimmed)
        }
        if (urls.isEmpty()) {
            return trimmed
        }
        val primaryUrl = urls.first()
        val fetchedHtml = withContext(Dispatchers.IO) {
            runCatching {
                val customFetcher = htmlFetcher
                if (customFetcher != null) {
                    customFetcher(primaryUrl)
                } else {
                    fetchHtmlWithKtor(primaryUrl)
                }
            }.getOrNull()
        }

        val baseParsedPage = withContext(Dispatchers.Default) {
            if (!fetchedHtml.isNullOrBlank()) {
                WebLinkParser.parseHtml(primaryUrl, fetchedHtml)
            } else {
                WebLinkParser.buildFallbackFromUrl(primaryUrl)
            }
        }

        val synthesizer = contentSynthesizer
        val parsedPage = if (synthesizer != null) {
            runCatching {
                val aiPair = synthesizer.invoke(baseParsedPage)
                if (aiPair != null) {
                    val (aiTitle, aiSummary) = aiPair
                    baseParsedPage.copy(
                        title = aiTitle.takeIf { it.isNotBlank() } ?: baseParsedPage.title,
                        summary = aiSummary.takeIf { it.isNotBlank() } ?: baseParsedPage.summary
                    )
                } else {
                    baseParsedPage
                }
            }.getOrDefault(baseParsedPage)
        } else {
            baseParsedPage
        }

        val localThumbPath = if (!parsedPage.thumbnailLocalPath.isNullOrBlank()) {
            parsedPage.thumbnailLocalPath
        } else if (!parsedPage.imageUrl.isNullOrBlank() && htmlFetcher == null) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val imgUrl = parsedPage.imageUrl
                    val bytes = imageFetcher?.invoke(imgUrl) ?: fetchImageBytesWithKtor(imgUrl)
                    if (bytes != null && bytes.size >= 128) {
                        val ext = guessImageExtension(imgUrl)
                        writeBytesToNewFile(bytes, ext)
                    } else {
                        null
                    }
                }.getOrNull()
            }
        } else if (!parsedPage.imageUrl.isNullOrBlank() && imageFetcher != null) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val imgUrl = parsedPage.imageUrl
                    val bytes = imageFetcher.invoke(imgUrl)
                    if (bytes != null && bytes.size >= 128) {
                        val ext = guessImageExtension(imgUrl)
                        writeBytesToNewFile(bytes, ext)
                    } else {
                        null
                    }
                }.getOrNull()
            }
        } else {
            null
        }

        return withContext(Dispatchers.Default) {
            val pageWithThumb = if (localThumbPath != null) {
                parsedPage.copy(thumbnailLocalPath = localThumbPath)
            } else {
                parsedPage
            }
            WebLinkParser.formatEnrichedText(pageWithThumb, userNote = trimmed)
        }
    }

    suspend fun extractFromText(rawText: String): ExtractedContent {
        val enriched = enrichTextIfContainsUrl(rawText)
        val signals = withContext(Dispatchers.Default) {
            if (enriched.isNotBlank()) extractSignalsFromText(enriched) else emptyList()
        }
        return ExtractedContent(enriched.ifBlank { null }, signals, null)
    }

    private fun guessImageExtension(imageUrl: String): String {
        val clean = imageUrl.substringBefore('?').substringBefore('#').lowercase()
        return when {
            clean.endsWith(".png") -> "png"
            clean.endsWith(".webp") -> "webp"
            clean.endsWith(".gif") -> "gif"
            else -> "jpg"
        }
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 8_000L
        private const val REQUEST_TIMEOUT_MS = 12_000L
        private const val MAX_HTML_CHARS = 3_000_000
        private const val MAX_IMAGE_BYTES = 2_500_000L
        private const val MAX_CSV_SAMPLE_BYTES = 524_288L
        private const val MAX_PDF_BYTES = 25_000_000L
        private const val BROWSER_USER_AGENT =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_4) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.4 Safari/605.1.15"
        private const val REDDIT_API_USER_AGENT =
            "android:com.bhaskar.tangle:v1.0.0 (by /u/tangle_app)"
        private const val SOCIAL_PREVIEW_BOT_USER_AGENT =
            "Mozilla/5.0 (compatible; Discordbot/2.0; +https://discordapp.com)"

        private fun buildRedditJsonCandidateUrls(url: String): List<String> {
            val base = url.substringBefore('?').substringBefore('#').trimEnd('/')
            val path = base
                .substringAfter("reddit.com/", missingDelimiterValue = "")
                .trimStart('/')
            if (path.isBlank()) return emptyList()
            val cleanPath = path.removeSuffix(".json")
            return listOf(
                "https://www.reddit.com/$cleanPath.json?raw_json=1&sr_detail=1",
                "https://old.reddit.com/$cleanPath.json?raw_json=1&sr_detail=1",
                "https://api.reddit.com/$cleanPath?raw_json=1&sr_detail=1"
            )
        }

        private suspend fun fetchRedditContent(client: HttpClient, url: String): String? {
            // 1. Resolve short/share links like reddit.com/r/.../s/... or redd.it/... if needed
            val targetUrl = if (url.contains("/s/") || WebLinkParser.extractDomain(url) == "redd.it") {
                runCatching {
                    val resp = client.get(url) {
                        header(HttpHeaders.UserAgent, REDDIT_API_USER_AGENT)
                    }
                    resp.request.url.toString()
                }.getOrDefault(url)
            } else {
                url
            }

            // 2. Try Reddit's structured JSON endpoints with a clean unique app User-Agent
            val jsonCandidateUrls = buildRedditJsonCandidateUrls(targetUrl)
            for (jsonUrl in jsonCandidateUrls) {
                for (ua in listOf("TangleApp/1.0", REDDIT_API_USER_AGENT, BROWSER_USER_AGENT)) {
                    val jsonResponse = runCatching {
                        client.get(jsonUrl) {
                            header(HttpHeaders.UserAgent, ua)
                            header(HttpHeaders.Accept, "application/json,text/plain;q=0.9,*/*;q=0.8")
                        }
                    }.getOrNull()

                    if (jsonResponse != null && jsonResponse.status.isSuccess()) {
                        val body = jsonResponse.bodyAsText().take(MAX_HTML_CHARS)
                        val trimmed = body.trimStart()
                        if ((trimmed.startsWith("[") || trimmed.startsWith("{")) && trimmed.contains("\"title\"")) {
                            return body
                        }
                    }
                }
            }

            // 3. Try Reddit oEmbed endpoint for guaranteed post title & author
            val oembedUrl = "https://www.reddit.com/oembed?url=$targetUrl"
            val oembedBody = runCatching {
                val resp = client.get(oembedUrl) {
                    header(HttpHeaders.UserAgent, "TangleApp/1.0")
                    header(HttpHeaders.Accept, "application/json")
                }
                if (resp.status.isSuccess()) resp.bodyAsText() else null
            }.getOrNull()

            // 4. Also check social preview HTML solely to extract any og:image / preview.redd.it / external-preview.redd.it URL
            val previewImageUrl = runCatching {
                val resp = client.get(targetUrl) {
                    header(HttpHeaders.UserAgent, SOCIAL_PREVIEW_BOT_USER_AGENT)
                    header(HttpHeaders.Accept, "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                }
                if (resp.status.isSuccess()) {
                    val html = resp.bodyAsText().take(200_000)
                    WebLinkParser.extractRedditPreviewImageFromHtml(html)
                } else {
                    null
                }
            }.getOrNull()

            if (!oembedBody.isNullOrBlank() && oembedBody.trimStart().startsWith("{")) {
                return if (!previewImageUrl.isNullOrBlank() && !oembedBody.contains("thumbnail_url")) {
                    // Inject preview image URL into the oEmbed JSON object
                    oembedBody.trimEnd().removeSuffix("}") + ",\"thumbnail_url\":\"$previewImageUrl\"}"
                } else {
                    oembedBody
                }
            }

            // 5. Fallback to old.reddit.com with standard browser UA
            val oldUrl = targetUrl
                .replace("://www.reddit.com/", "://old.reddit.com/")
                .replace("://reddit.com/", "://old.reddit.com/")
            val oldResp = runCatching {
                client.get(oldUrl) {
                    header(HttpHeaders.UserAgent, BROWSER_USER_AGENT)
                    header(HttpHeaders.Accept, "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                }
            }.getOrNull()
            if (oldResp != null && oldResp.status.isSuccess()) {
                val html = oldResp.bodyAsText().take(MAX_HTML_CHARS)
                if (!html.contains("<title>Welcome to Reddit</title>", ignoreCase = true) &&
                    !html.contains("<title>Blocked</title>", ignoreCase = true)
                ) {
                    return html
                }
            }
            return null
        }

        private suspend fun downloadAndExtractRemoteFile(
            client: HttpClient,
            targetUrl: String,
            ext: String,
            existingResponse: HttpResponse? = null
        ): String? {
            val isTabularText = ext == "csv" || ext == "tsv"
            val bytes: ByteArray? = if (existingResponse != null) {
                val maxBytes = if (isTabularText) MAX_CSV_SAMPLE_BYTES else MAX_PDF_BYTES
                runCatching {
                    existingResponse.bodyAsChannel().readBuffer(maxBytes).readByteArray()
                }.getOrNull()
            } else if (isTabularText) {
                // Try streaming/range-fetching first; if the server rejects Range or cannot stream, fallback to standard download
                val rangeBytes = runCatching {
                    val resp = client.get(targetUrl) {
                        header(HttpHeaders.UserAgent, BROWSER_USER_AGENT)
                        header(HttpHeaders.Range, "bytes=0-${MAX_CSV_SAMPLE_BYTES - 1}")
                        header(HttpHeaders.Accept, "text/csv,text/tab-separated-values,text/plain,*/*;q=0.8")
                    }
                    if (resp.status.isSuccess()) {
                        resp.bodyAsChannel().readBuffer(MAX_CSV_SAMPLE_BYTES).readByteArray()
                    } else {
                        null
                    }
                }.getOrNull()
                if (rangeBytes != null && rangeBytes.isNotEmpty()) {
                    rangeBytes
                } else {
                    runCatching {
                        val fullResp = client.get(targetUrl) {
                            header(HttpHeaders.UserAgent, BROWSER_USER_AGENT)
                            header(HttpHeaders.Accept, "*/*")
                        }
                        if (fullResp.status.isSuccess()) {
                            fullResp.bodyAsChannel().readBuffer(MAX_PDF_BYTES).readByteArray()
                        } else {
                            null
                        }
                    }.getOrNull()
                }
            } else {
                // Binary files (PDF, DOCX, XLSX, Images) cannot be range-truncated; download full file bytes to disk
                runCatching {
                    val resp = client.get(targetUrl) {
                        header(HttpHeaders.UserAgent, BROWSER_USER_AGENT)
                        header(HttpHeaders.Accept, "*/*")
                    }
                    if (resp.status.isSuccess()) {
                        resp.bodyAsChannel().readBuffer(MAX_PDF_BYTES).readByteArray()
                    } else {
                        null
                    }
                }.getOrNull()
            }

            if (bytes == null || bytes.isEmpty()) return null

            val localFilePath = runCatching { writeBytesToNewFile(bytes, ext) }.getOrNull()
            val extractorFactory = runCatching { createContentExtractorFactory() }.getOrNull()

            return when (ext) {
                "pdf" -> {
                    try {
                        val extracted = if (localFilePath != null && extractorFactory != null) {
                            runCatching {
                                extractorFactory.getExtractor(ContentType.PDF)
                                    ?.extract(localFilePath, ContentType.PDF)
                                    ?.text
                            }.getOrNull()
                        } else {
                            null
                        } ?: extractPdfTextFromBytes(bytes)
                        WebLinkParser.RAW_PDF_MARKER + extracted.orEmpty()
                    } finally {
                        if (localFilePath != null) deleteLocalFile(localFilePath)
                    }
                }

                "docx" -> {
                    try {
                        val extracted = if (localFilePath != null && extractorFactory != null) {
                            runCatching {
                                extractorFactory.getExtractor(ContentType.DOCX)
                                    ?.extract(localFilePath, ContentType.DOCX)
                                    ?.text
                            }.getOrNull()
                        } else {
                            null
                        }
                        WebLinkParser.RAW_DOCX_MARKER + extracted.orEmpty()
                    } finally {
                        if (localFilePath != null) deleteLocalFile(localFilePath)
                    }
                }

                "xlsx" -> {
                    try {
                        val extracted = if (localFilePath != null && extractorFactory != null) {
                            runCatching {
                                extractorFactory.getExtractor(ContentType.DOCX)
                                    ?.extract(localFilePath, ContentType.DOCX)
                                    ?.text
                            }.getOrNull()
                        } else {
                            null
                        }
                        WebLinkParser.RAW_XLSX_MARKER + extracted.orEmpty()
                    } finally {
                        if (localFilePath != null) deleteLocalFile(localFilePath)
                    }
                }

                "csv", "tsv" -> {
                    try {
                        val rawSample = bytes.decodeToString()
                        if (rawSample.trimStart().startsWith("<!DOCTYPE", ignoreCase = true) ||
                            rawSample.trimStart().startsWith("<html", ignoreCase = true)
                        ) {
                            null
                        } else {
                            WebLinkParser.RAW_CSV_MARKER + rawSample
                        }
                    } finally {
                        if (localFilePath != null) deleteLocalFile(localFilePath)
                    }
                }

                "png", "jpg", "jpeg", "webp", "gif", "bmp" -> {
                    val ocrText = if (localFilePath != null && extractorFactory != null) {
                        runCatching {
                            extractorFactory.getExtractor(ContentType.IMAGE)
                                ?.extract(localFilePath, ContentType.IMAGE)
                                ?.text
                        }.getOrNull()
                    } else {
                        null
                    }
                    WebLinkParser.RAW_IMAGE_MARKER + localFilePath.orEmpty() + "\n" + ocrText.orEmpty()
                }

                else -> {
                    if (localFilePath != null) deleteLocalFile(localFilePath)
                    null
                }
            }
        }

        suspend fun fetchHtmlWithKtor(url: String): String? = withContext(Dispatchers.IO) {
            val client = HttpClient {
                followRedirects = true
                install(HttpTimeout) {
                    connectTimeoutMillis = CONNECT_TIMEOUT_MS
                    requestTimeoutMillis = REQUEST_TIMEOUT_MS
                    socketTimeoutMillis = REQUEST_TIMEOUT_MS
                }
            }
            try {
                val targetUrl = WebLinkParser.toRawDocumentUrlIfApplicable(url)

                val urlDetectedExt = WebLinkParser.detectRemoteFileExtension(targetUrl)
                    ?: WebLinkParser.detectRemoteFileExtension(url)
                if (urlDetectedExt != null) {
                    val extractedFilePayload = downloadAndExtractRemoteFile(
                        client = client,
                        targetUrl = targetUrl,
                        ext = urlDetectedExt
                    )
                    if (!extractedFilePayload.isNullOrBlank()) {
                        return@withContext extractedFilePayload
                    }
                }

                if (WebLinkParser.isRedditDomain(url)) {
                    val redditResult = fetchRedditContent(client, url)
                    if (!redditResult.isNullOrBlank()) {
                        return@withContext redditResult
                    }
                }

                // Try standard browser UA first, then fallback to social preview bot UA if blocked (e.g. Cloudflare 403 on Unsplash)
                for (ua in listOf(BROWSER_USER_AGENT, SOCIAL_PREVIEW_BOT_USER_AGENT)) {
                    val response = runCatching {
                        client.get(targetUrl) {
                            header(HttpHeaders.UserAgent, ua)
                            header(HttpHeaders.Accept, "text/html,application/xhtml+xml,application/xml;q=0.9,text/plain;q=0.8,*/*;q=0.7")
                            header(HttpHeaders.AcceptLanguage, "en-US,en;q=0.9")
                        }
                    }.getOrNull() ?: continue

                    if (!response.status.isSuccess()) {
                        continue
                    }
                    val contentTypeHeader = response.contentType()?.toString()?.lowercase().orEmpty()
                    val contentDispositionHeader = response.headers[HttpHeaders.ContentDisposition].orEmpty()
                    val headerDetectedExt = WebLinkParser.detectRemoteFileExtension(
                        url = targetUrl,
                        contentTypeHeader = contentTypeHeader,
                        contentDispositionHeader = contentDispositionHeader
                    )
                    if (headerDetectedExt != null) {
                        val extractedFilePayload = downloadAndExtractRemoteFile(
                            client = client,
                            targetUrl = targetUrl,
                            ext = headerDetectedExt,
                            existingResponse = response
                        )
                        if (!extractedFilePayload.isNullOrBlank()) {
                            return@withContext extractedFilePayload
                        }
                    }
                    val isNonHtmlBinary = contentTypeHeader.startsWith("video/") ||
                        contentTypeHeader.startsWith("audio/") ||
                        contentTypeHeader.contains("application/zip")
                    if (isNonHtmlBinary) {
                        return@withContext null
                    }
                    val bodyText = response.bodyAsText().take(MAX_HTML_CHARS)
                    if (bodyText.isNotBlank() &&
                        !bodyText.contains("<title>Just a moment...</title>", ignoreCase = true) &&
                        !bodyText.contains("<title>Attention Required!", ignoreCase = true)
                    ) {
                        return@withContext bodyText
                    }
                }

                // Fallback to universal oEmbed for sites like Unsplash if direct HTML was blocked
                if (WebLinkParser.extractDomain(url).contains("unsplash.com")) {
                    val oembedResp = runCatching {
                        client.get("https://api.unsplash.com/oembed?url=$url") {
                            header(HttpHeaders.UserAgent, SOCIAL_PREVIEW_BOT_USER_AGENT)
                            header(HttpHeaders.Accept, "application/json")
                        }
                    }.getOrNull()
                    if (oembedResp != null && oembedResp.status.isSuccess()) {
                        return@withContext oembedResp.bodyAsText().take(MAX_HTML_CHARS)
                    }
                }
                null
            } catch (_: Throwable) {
                null
            } finally {
                client.close()
            }
        }

        suspend fun fetchImageBytesWithKtor(imageUrl: String): ByteArray? = withContext(Dispatchers.IO) {
            val client = HttpClient {
                followRedirects = true
                install(HttpTimeout) {
                    connectTimeoutMillis = CONNECT_TIMEOUT_MS
                    requestTimeoutMillis = REQUEST_TIMEOUT_MS
                    socketTimeoutMillis = REQUEST_TIMEOUT_MS
                }
            }
            try {
                val response = client.get(imageUrl) {
                    header(HttpHeaders.UserAgent, BROWSER_USER_AGENT)
                    header(HttpHeaders.Accept, "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
                }
                if (!response.status.isSuccess()) {
                    return@withContext null
                }
                val channel = response.bodyAsChannel()
                val packet = channel.readBuffer(MAX_IMAGE_BYTES)
                packet.readByteArray().takeIf { it.isNotEmpty() }
            } catch (_: Throwable) {
                null
            } finally {
                client.close()
            }
        }
    }
}
