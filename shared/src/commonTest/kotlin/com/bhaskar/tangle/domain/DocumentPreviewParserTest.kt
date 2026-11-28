package com.bhaskar.tangle.domain

import com.bhaskar.tangle.data.parsing.WebLinkExtractor
import com.bhaskar.tangle.data.parsing.WebLinkParser
import com.bhaskar.tangle.data.tools.SuggestSpaceActionsToolImpl
import com.bhaskar.tangle.domain.inference.BaseOnDeviceInferenceClient
import com.bhaskar.tangle.domain.inference.InferenceResult
import com.bhaskar.tangle.domain.model.AgentToolSpec
import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.model.ExtractionStatus
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.caption
import com.bhaskar.tangle.domain.model.displayDescription
import com.bhaskar.tangle.domain.model.displayTitle
import com.bhaskar.tangle.domain.model.documentBadgeLabel
import com.bhaskar.tangle.domain.model.documentPreviewLines
import com.bhaskar.tangle.domain.model.isDocumentSheet
import com.bhaskar.tangle.domain.model.isSpreadsheet
import com.bhaskar.tangle.domain.model.sourceUri
import com.bhaskar.tangle.domain.model.spreadsheetPreviewCells
import com.bhaskar.tangle.domain.model.structuredWebContent
import com.bhaskar.tangle.domain.model.webDomain
import com.bhaskar.tangle.domain.platform.DocumentPreviewParser
import com.bhaskar.tangle.domain.search.FullDatabaseSearchMatcher
import com.bhaskar.tangle.domain.tools.SpaceActionType
import com.bhaskar.tangle.domain.tools.SuggestSpaceActionsInput
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class DocumentPreviewParserTest {

    @Test
    fun displayFileNameStripsUuidPrefix() {
        val rawPath = "/Users/test/.tangle/items/550e8400-e29b-41d4-a716-446655440000_Q3_Budget.xlsx"
        assertEquals("Q3_Budget.xlsx", DocumentPreviewParser.displayFileName(rawPath))
    }

    @Test
    fun parseDocxXmlExtractsParagraphsAndTables() {
        val xml = """
            <w:document>
              <w:body>
                <w:p><w:r><w:t>Project Proposal &amp; Scope</w:t></w:r></w:p>
                <w:p><w:r><w:t>Phase 1: Architecture</w:t></w:r></w:p>
              </w:body>
            </w:document>
        """.trimIndent()
        val parsed = DocumentPreviewParser.parseDocxXml(xml)
        assertTrue(parsed.contains("Project Proposal & Scope"))
        assertTrue(parsed.contains("Phase 1: Architecture"))
    }

    @Test
    fun parseXlsxXmlResolvesSharedStringsIntoRows() {
        val sharedStrings = """
            <sst>
              <si><t>Expense</t></si>
              <si><t>Amount</t></si>
              <si><t>Tokyo Flight</t></si>
            </sst>
        """.trimIndent()
        val sheetXml = """
            <worksheet>
              <sheetData>
                <row r="1">
                  <c r="A1" t="s"><v>0</v></c>
                  <c r="B1" t="s"><v>1</v></c>
                </row>
                <row r="2">
                  <c r="A2" t="s"><v>2</v></c>
                  <c r="B2"><v>850.50</v></c>
                </row>
              </sheetData>
            </worksheet>
        """.trimIndent()

        val rows = DocumentPreviewParser.parseXlsxXml(sharedStrings, sheetXml)
        assertEquals(2, rows.size)
        assertEquals(listOf("Expense", "Amount"), rows[0])
        assertEquals(listOf("Tokyo Flight", "850.50"), rows[1])
    }

    @Test
    fun parseCsvOrTsvSplitsRowsAndStripsQuotes() {
        val csv = """
            "Service","Cost"
            "EC2","$42.10"
            "S3","$8.05"
        """.trimIndent()
        val rows = DocumentPreviewParser.parseCsvOrTsv(csv, ',')
        assertEquals(3, rows.size)
        assertEquals(listOf("Service", "Cost"), rows[0])
        assertEquals(listOf("EC2", "$42.10"), rows[1])
    }

    @Test
    fun parseHtmlExtractsMetadataAndCleanBody() {
        val sampleHtml = """
            <!DOCTYPE html>
            <html>
            <head>
                <title>Fallback Browser Title</title>
                <meta property="og:title" content="Kotlin Multiplatform Documentation &amp; Guide" />
                <meta property="og:site_name" content="JetBrains" />
                <meta name="description" content="Official guide to sharing Kotlin code across Android, iOS, and Desktop." />
                <style>.hidden { display: none; } body { font-family: sans-serif; }</style>
                <script>console.log("tracking_secret_token_999");</script>
            </head>
            <body>
                <header><nav>Top Navigation Menu</nav></header>
                <article>
                    <h1>Getting Started with KMP</h1>
                    <p>Share business logic across mobile &amp; desktop targets using pure Kotlin.</p>
                    <p>Supports Coroutines, Ktor HTTP client, and SQLDelight/Room persistence.</p>
                </article>
                <footer>Copyright 2026</footer>
            </body>
            </html>
        """.trimIndent()

        val parsed = WebLinkParser.parseHtml(
            url = "https://kotlinlang.org/docs/multiplatform.html",
            html = sampleHtml
        )

        assertEquals("kotlinlang.org", parsed.domain)
        assertEquals("JetBrains", parsed.siteName)
        assertEquals("Kotlin Multiplatform Documentation & Guide", parsed.title)
        assertEquals(
            "Official guide to sharing Kotlin code across Android, iOS, and Desktop.",
            parsed.description
        )
        assertTrue(parsed.readableText.contains("Getting Started with KMP"))
        assertTrue(parsed.readableText.contains("Share business logic across mobile & desktop targets"))
        assertFalse(parsed.readableText.contains("tracking_secret_token_999"))
        assertFalse(parsed.readableText.contains("font-family"))
        assertFalse(parsed.readableText.contains("Top Navigation Menu"))
    }

    @Test
    fun buildFallbackFromUrlExtractsDomainAndSlug() {
        val fallback = WebLinkParser.buildFallbackFromUrl(
            "https://www.github.com/google-ai-edge/litert-lm/releases/tag/v1.2_beta"
        )

        assertEquals("github.com", fallback.domain)
        assertTrue(fallback.title.contains("Github", ignoreCase = true))
        assertTrue(fallback.title.contains("Google", ignoreCase = true))
        assertTrue(fallback.title.contains("Litert", ignoreCase = true))
        assertTrue(fallback.readableText.contains("litert", ignoreCase = true))
    }

    @Test
    fun textItemWithUrlUnfurlsMetadataAndIndexesBody() = runBlocking {
        val fakeExtractor = WebLinkExtractor(
            htmlFetcher = { url ->
                """
                <html>
                <head>
                    <meta property="og:title" content="Shinkansen SmartEX Bullet Train Booking" />
                    <meta property="og:site_name" content="JR Central" />
                    <meta property="og:description" content="Reserve Nozomi bullet train seats from Tokyo to Kyoto." />
                </head>
                <body>
                    <main>
                        <p>Boarding pass QR codes and IC card linkage for Tokaido Shinkansen.</p>
                    </main>
                </body>
                </html>
                """.trimIndent().takeIf { url.contains("smart-ex.jp") }
            }
        )

        val enrichedText = fakeExtractor.enrichTextIfContainsUrl(
            "Book train here https://smart-ex.jp/en/reservation/index.html"
        )

        val item = Item(
            id = ItemId("web-item-1"),
            contentType = ContentType.TEXT,
            rawStoragePath = "link_capture.txt",
            extractedText = enrichedText,
            extractionStatus = ExtractionStatus.SUCCESS,
            capturedAt = Instant.fromEpochMilliseconds(1700000000000L),
            spaceId = null,
            clusterExplanation = null
        )

        assertEquals("Shinkansen SmartEX Bullet Train Booking — JR Central", item.caption)
        assertEquals("https://smart-ex.jp/en/reservation/index.html", item.sourceUri)
        assertEquals("smart-ex.jp", item.webDomain)

        val searchMatch = FullDatabaseSearchMatcher.match(
            item = item,
            space = null,
            query = "Tokaido Nozomi"
        )
        assertTrue(searchMatch != null)
        assertEquals(item.id, searchMatch.item.id)

        val unavailableClient = object : BaseOnDeviceInferenceClient() {
            override val isAvailable: Boolean = false
            override suspend fun runTask(prompt: String, availableTools: List<AgentToolSpec>): InferenceResult =
                InferenceResult.Unavailable("Offline")
        }
        val actionsTool = SuggestSpaceActionsToolImpl(unavailableClient)
        val actionsOut = actionsTool.execute(
            SuggestSpaceActionsInput(
                spaceName = "Japan Rail",
                itemSnippets = listOf(enrichedText)
            )
        )
        val openLinkAction = actionsOut.actions.firstOrNull { it.actionType == SpaceActionType.OPEN_LINK }
        assertTrue(openLinkAction != null, "Expected OPEN_LINK action for unfurled URL")
        assertEquals("Open on smart-ex.jp", openLinkAction.label)
        assertEquals("https://smart-ex.jp/en/reservation/index.html", openLinkAction.payload)
    }

    @Test
    fun parseHtmlHandlesLargeScriptBlocks() {
        val hugeScript = "var blob = \"" + "x".repeat(60_000) + "\";"
        val html = """
            <html>
            <head>
                <meta property="og:title" content="Pixel Bookmarks — Visual Link Organizer" />
                <meta property="og:description" content="Organize links, articles, and bookmarks with visual cards." />
                <meta property="og:image" content="/assets/preview_banner.png" />
                <script>$hugeScript</script>
            </head>
            <body>
                <main>
                    <p>Save any web page with automatic thumbnail extraction and smart categorization.</p>
                </main>
            </body>
            </html>
        """.trimIndent()

        val parsed = WebLinkParser.parseHtml(
            url = "https://play.google.com/store/apps/details?id=com.psh.pixel_bookmarks",
            html = html
        )

        assertEquals("Pixel Bookmarks — Visual Link Organizer", parsed.title)
        assertEquals("https://play.google.com/assets/preview_banner.png", parsed.imageUrl)
        assertTrue(parsed.summary.contains("Organize links, articles, and bookmarks"))
        assertTrue(parsed.readableText.contains("automatic thumbnail extraction"))

        val enriched = WebLinkParser.formatEnrichedText(parsed)
        val item = Item(
            id = ItemId("item-uuid-test"),
            contentType = ContentType.TEXT,
            rawStoragePath = "/storage/items/d8a92b10-4c11-4f9e-8b3a-192837465000.txt",
            extractedText = enriched,
            extractionStatus = ExtractionStatus.SUCCESS,
            capturedAt = Instant.fromEpochMilliseconds(1700000000000L),
            spaceId = null,
            clusterExplanation = null
        )

        assertFalse(item.displayTitle.contains("d8a92b10"))
        assertTrue(item.displayTitle.contains("Pixel Bookmarks"))
        assertTrue(item.displayDescription.contains("Organize links"))
        assertEquals("https://play.google.com/assets/preview_banner.png", item.structuredWebContent?.thumbnailUrl)
    }

    @Test
    fun spreadsheetPreviewExtractsTablePoints() {
        val sheetItem = Item(
            id = ItemId("sheet-1"),
            contentType = ContentType.DOCX,
            rawStoragePath = "/items/f47ac10b-58cc-4372-a567-0e02b2c3d479_quarterly_budget.xlsx",
            extractedText = "Category | Q1 | Q2\nCompute | $12,000 | $14,500\nStorage | $3,200 | $3,800",
            extractionStatus = ExtractionStatus.SUCCESS,
            capturedAt = Instant.fromEpochMilliseconds(1700000000000L),
            spaceId = null,
            clusterExplanation = null
        )

        assertEquals("quarterly_budget.xlsx", sheetItem.displayTitle)
        assertEquals(3, sheetItem.spreadsheetPreviewCells.size)
        assertEquals(listOf("Category", "Q1", "Q2"), sheetItem.spreadsheetPreviewCells[0])
        assertTrue(sheetItem.displayDescription.contains("Compute"))
    }

    @Test
    fun extractsContentFromLiveWebPages() = runBlocking {
        val extractor = WebLinkExtractor()
        val urls = listOf(
            "PLAY" to "https://play.google.com/store/apps/details?id=net.thematica.app&hl=en_IN",
            "REDDIT_IMG" to "https://www.reddit.com/r/CricketShitpost/comments/1xwoi4o/outjerked_by_indiancricket/",
            "REDDIT_VID" to "https://www.reddit.com/r/interestingasfuck/comments/1xw67gt/dutch_people_dressed_as_zwarte_piet_during/",
            "UNSPLASH" to "https://unsplash.com/photos/chrome-sphere-with-falling-liquid-droplets-N3T-RwglbwY",
            "REDDIT_TEXT" to "https://www.reddit.com/r/webdev/comments/z01c7j/is_there_anyway_to_host_markdown_files_online/",
            "LIPSUM" to "https://www.lipsum.com/"
        )

        for ((label, url) in urls) {
            val enriched = extractor.enrichTextIfContainsUrl(url)
            val structured = WebLinkParser.parseEnrichedWebText(enriched)
            assertNotNull(structured, "Expected structured web content for $label")
            assertTrue(structured.title.isNotBlank(), "Expected non-blank title for $label")
            assertFalse(structured.title.equals("Reddit", ignoreCase = true), "Expected specific title for $label, got ${structured.title}")
            assertFalse(structured.title.equals("Welcome to Reddit", ignoreCase = true), "Expected non-wall title for $label")
            assertTrue(structured.summary.isNotBlank(), "Expected non-blank summary for $label")
            assertTrue(structured.originalContent.isNotBlank(), "Expected non-blank originalContent for $label")
            assertFalse(structured.originalContent.contains("<script", ignoreCase = true), "No raw <script> tags allowed in $label")
            assertFalse(structured.originalContent.contains("<style", ignoreCase = true), "No raw <style> tags allowed in $label")
            assertFalse(structured.originalContent.contains("<div", ignoreCase = true), "No raw <div> tags allowed in $label")
            assertFalse(structured.originalContent.contains("body,html{", ignoreCase = true), "No raw CSS allowed in $label")
            assertEquals(url, structured.sourceUrl)

            // When online, verify specific live fields were extracted cleanly
            if (!structured.originalContent.startsWith("Keywords:")) {
                when (label) {
                    "PLAY" -> {
                        assertTrue(structured.title.contains("Thematica", ignoreCase = true))
                        assertTrue(structured.summary.contains("Wallpaper", ignoreCase = true))
                        assertNotNull(structured.thumbnailUrl)
                    }
                    "REDDIT_IMG" -> {
                        assertTrue(structured.title.contains("Outjerked by indiancricket", ignoreCase = true))
                        assertTrue(structured.siteName.contains("CricketShitpost", ignoreCase = true))
                        assertNotNull(structured.thumbnailUrl)
                    }
                    "REDDIT_VID" -> {
                        assertTrue(structured.title.contains("Dutch people dressed as Zwarte Piet", ignoreCase = true))
                        assertTrue(structured.siteName.contains("interestingasfuck", ignoreCase = true))
                        assertNotNull(structured.thumbnailUrl)
                    }
                    "UNSPLASH" -> {
                        assertTrue(structured.title.contains("Unsplash", ignoreCase = true) || structured.summary.contains("chrome sphere", ignoreCase = true))
                        assertNotNull(structured.thumbnailUrl)
                    }
                    "REDDIT_TEXT" -> {
                        assertTrue(structured.title.contains("Is there anyway to host Markdown files online", ignoreCase = true))
                        assertTrue(structured.siteName.contains("webdev", ignoreCase = true))
                    }
                    "LIPSUM" -> {
                        assertTrue(structured.title.contains("Lorem Ipsum", ignoreCase = true))
                        assertTrue(structured.originalContent.contains("standard dummy text", ignoreCase = true))
                        assertFalse(structured.originalContent.contains("&agrave;"))
                    }
                }
            }
        }
    }

    @Test
    fun webLinkExtractorSynthesizesPageContent() = runBlocking {
        val rawHtmlWithJsAndCss = """
            <!DOCTYPE html>
            <html>
            <head>
                <title>Generic Title</title>
                <style>.VUoKZ{display:none;position:absolute} body,html{height:100%}</style>
                <script nonce="abc">window.__DATA__ = {"secret": 123};</script>
                <meta property="og:image" content="https://example.com/cover.jpg" />
            </head>
            <body>
                <article>
                    <h1>Self-Hosting Markdown Guides</h1>
                    <p>You can host markdown files for free using GitHub Pages, MkDocs, Docusaurus, or Obsidian Publish.</p>
                </article>
            </body>
            </html>
        """.trimIndent()

        var capturedCleanTextForAi = ""
        val extractor = WebLinkExtractor(
            htmlFetcher = { rawHtmlWithJsAndCss },
            imageFetcher = { null },
            contentSynthesizer = { cleanPage ->
                capturedCleanTextForAi = cleanPage.readableText
                "AI Title: Hosting Markdown Online" to "AI Summary: A guide comparing GitHub Pages, MkDocs, and Obsidian Publish for hosting markdown files."
            }
        )

        val enriched = extractor.enrichTextIfContainsUrl("https://example.com/markdown-hosting")
        val structured = WebLinkParser.parseEnrichedWebText(enriched)
        assertNotNull(structured)
        assertFalse(capturedCleanTextForAi.contains(".VUoKZ"))
        assertFalse(capturedCleanTextForAi.contains("window.__DATA__"))
        assertFalse(capturedCleanTextForAi.contains("<article>"))
        assertTrue(capturedCleanTextForAi.contains("GitHub Pages"))
        assertTrue(structured.title.contains("AI Title: Hosting Markdown Online"))
        assertEquals(
            "AI Summary: A guide comparing GitHub Pages, MkDocs, and Obsidian Publish for hosting markdown files.",
            structured.summary
        )
    }

    @Test
    fun extractsDocumentAndCsvBytesFromLiveUrls() = runBlocking {
        val extractor = WebLinkExtractor()

        val pdfUrl = "https://www.who.int/docs/default-source/coronaviruse/risk-comms-updates/update-28-covid-19-what-we-know.pdf"
        val csvUrl = "https://github.com/owid/covid-19-data/blob/master/public%2Fdata%2Fowid-covid-data.csv"

        assertEquals(
            "https://raw.githubusercontent.com/owid/covid-19-data/master/public/data/owid-covid-data.csv",
            WebLinkParser.toRawDocumentUrlIfApplicable(csvUrl)
        )
        assertTrue(WebLinkParser.isPdfUrl(pdfUrl))
        assertTrue(WebLinkParser.isCsvOrTsvUrl(csvUrl))

        // 1. Test Remote WHO PDF Link
        val enrichedPdf = extractor.enrichTextIfContainsUrl(pdfUrl)
        val structuredPdf = WebLinkParser.parseEnrichedWebText(enrichedPdf)
        assertNotNull(structuredPdf)
        val pdfItem = Item(
            id = ItemId("who-pdf-1"),
            contentType = ContentType.TEXT,
            rawStoragePath = "who_pdf_link.txt",
            extractedText = enrichedPdf,
            extractionStatus = ExtractionStatus.SUCCESS,
            capturedAt = Instant.fromEpochMilliseconds(1700000000000L),
            spaceId = null,
            clusterExplanation = null
        )
        assertTrue(pdfItem.isDocumentSheet, "PDF link item should be recognized as a document sheet")
        assertFalse(pdfItem.isSpreadsheet, "PDF link item should not be marked as a spreadsheet")
        assertEquals("PDF", pdfItem.documentBadgeLabel)
        assertTrue(pdfItem.displayTitle.isNotBlank())
        assertTrue(pdfItem.displayDescription.isNotBlank())
        assertTrue(pdfItem.documentPreviewLines.isNotEmpty())
        if (!structuredPdf.originalContent.startsWith("Keywords:")) {
            assertTrue(
                structuredPdf.originalContent.contains("COVID-19", ignoreCase = true) ||
                    structuredPdf.title.contains("COVID-19", ignoreCase = true),
                "Expected WHO PDF content to mention COVID-19, got: ${structuredPdf.originalContent.take(200)}"
            )
        }

        // 2. Test Remote GitHub CSV Link
        val enrichedCsv = extractor.enrichTextIfContainsUrl(csvUrl)
        val structuredCsv = WebLinkParser.parseEnrichedWebText(enrichedCsv)
        assertNotNull(structuredCsv)
        val csvItem = Item(
            id = ItemId("owid-csv-1"),
            contentType = ContentType.TEXT,
            rawStoragePath = "owid_csv_link.txt",
            extractedText = enrichedCsv,
            extractionStatus = ExtractionStatus.SUCCESS,
            capturedAt = Instant.fromEpochMilliseconds(1700000000000L),
            spaceId = null,
            clusterExplanation = null
        )
        assertTrue(csvItem.isSpreadsheet, "CSV link item should be recognized as a spreadsheet")
        assertFalse(csvItem.isDocumentSheet, "CSV link item should not be marked as a PDF/DOCX document sheet")
        assertTrue(csvItem.displayTitle.contains("owid-covid-data.csv", ignoreCase = true))
        if (!structuredCsv.originalContent.startsWith("Keywords:")) {
            assertTrue(structuredCsv.summary.contains("iso_code", ignoreCase = true))
            val cells = csvItem.spreadsheetPreviewCells
            assertTrue(cells.size >= 3, "Expected at least 3 rows in spreadsheetPreviewCells, got ${cells.size}")
            assertEquals(listOf("iso_code", "continent", "location"), cells[0])
            assertTrue(
                cells.drop(1).flatten().any { it.contains("Afghanistan", ignoreCase = true) || it.contains("AFG", ignoreCase = true) },
                "Expected real OWID data rows in spreadsheetPreviewCells, got: $cells"
            )
        }

        // 3. Verify remote DOCX, XLSX, PDF, CSV, and attachment header detection & parsing
        assertEquals(
            "xlsx",
            WebLinkParser.detectRemoteFileExtension(
                url = "https://example.com/download?id=99",
                contentTypeHeader = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            )
        )
        assertEquals(
            "docx",
            WebLinkParser.detectRemoteFileExtension(
                url = "https://example.com/export",
                contentDispositionHeader = "attachment; filename=\"Project_Spec.docx\""
            )
        )

        val xlsxPage = WebLinkParser.parseHtml(
            url = "https://example.com/files/Q4_Financials.xlsx",
            html = "__TANGLE_XLSX__\nRegion | Revenue | Growth\nAPAC | $4.2M | 18%\nEMEA | $3.1M | 12%"
        )
        val xlsxItem = Item(
            id = ItemId("xlsx-remote-1"),
            contentType = ContentType.TEXT,
            rawStoragePath = "remote_xlsx.txt",
            extractedText = WebLinkParser.formatEnrichedText(xlsxPage),
            extractionStatus = ExtractionStatus.SUCCESS,
            capturedAt = Instant.fromEpochMilliseconds(1700000000000L),
            spaceId = null,
            clusterExplanation = null
        )
        assertTrue(xlsxItem.isSpreadsheet)
        assertEquals(listOf("Region", "Revenue", "Growth"), xlsxItem.spreadsheetPreviewCells[0])
        assertEquals(listOf("APAC", "$4.2M", "18%"), xlsxItem.spreadsheetPreviewCells[1])
    }

    @Test
    fun parseHtmlPreservesLongWebpageContentPast4000Chars() {
        val paragraphs = (1..40).joinToString("\n") { idx ->
            "<p>Paragraph $idx: " + "Detailed technical documentation section content ".repeat(8) + "MARKER_$idx.</p>"
        }
        val html = """
            <html>
            <head><title>Comprehensive Long Docs</title></head>
            <body>
                <main>
                    <h1>Long Documentation Guide</h1>
                    $paragraphs
                </main>
            </body>
            </html>
        """.trimIndent()

        val parsed = WebLinkParser.parseHtml("https://example.com/long-docs", html)
        assertTrue(parsed.readableText.length > 12_000, "Expected > 12,000 chars, got ${parsed.readableText.length}")
        assertTrue(parsed.readableText.contains("MARKER_1."))
        assertTrue(parsed.readableText.contains("MARKER_20."))
        assertTrue(parsed.readableText.contains("MARKER_40."))

        val enriched = WebLinkParser.formatEnrichedText(parsed)
        val roundTripped = WebLinkParser.parseEnrichedWebText(enriched)
        assertNotNull(roundTripped)
        assertTrue(roundTripped.originalContent.contains("MARKER_1."))
        assertTrue(roundTripped.originalContent.contains("MARKER_20."))
        assertTrue(roundTripped.originalContent.contains("MARKER_40."))
    }

    @Test
    fun parsePdfContentPreservesLongDocumentPast4000Chars() {
        val longPdfText = (1..60).joinToString("\n") { idx ->
            "Section $idx: " + "Long form document analysis and specifications ".repeat(6) + "PDF_END_$idx"
        }
        val parsed = WebLinkParser.parsePdfContent(
            url = "https://example.com/specs/architecture.pdf",
            rawPdfText = longPdfText,
            extensionLabel = "PDF"
        )
        assertTrue(parsed.readableText.length > 12_000, "Expected > 12,000 chars, got ${parsed.readableText.length}")
        assertTrue(parsed.readableText.contains("PDF_END_1"))
        assertTrue(parsed.readableText.contains("PDF_END_30"))
        assertTrue(parsed.readableText.contains("PDF_END_60"))
    }

    @Test
    fun parseHtmlPreservesMultipleArticleElementsWithoutMain() {
        val html = """
            <html>
            <head><title>Multi Article Feed</title></head>
            <body>
                <article>
                    <h2>First Article</h2>
                    <p>This is the complete first article with enough body text to pass threshold checks easily.</p>
                </article>
                <article>
                    <h2>Second Article</h2>
                    <p>This is the complete second article with important details at the bottom of the page.</p>
                </article>
            </body>
            </html>
        """.trimIndent()

        val parsed = WebLinkParser.parseHtml("https://example.com/feed", html)
        assertTrue(parsed.readableText.contains("First Article"))
        assertTrue(parsed.readableText.contains("Second Article"))
        assertTrue(parsed.readableText.contains("important details at the bottom"))
    }

    @Test
    fun truncateAtBoundarySlicesCleanlyWithNotice() {
        val input = "First line of text.\nSecond line with several words here.\nThird line that goes past the limit."
        val truncated = WebLinkParser.truncateAtBoundary(input, maxChars = 55)
        assertTrue(truncated.contains("First line of text."))
        assertTrue(truncated.contains("[Content truncated at 55 characters]"))
        assertFalse(truncated.contains("Third line"))
        // Should slice cleanly at newline or word boundary, not mid-word
        val prefix = truncated.substringBefore("\n\n[Content truncated")
        assertTrue(prefix == "First line of text." || prefix.endsWith("words") || prefix.endsWith("several") || prefix.endsWith("here."))

        val shortInput = "Short text"
        assertEquals(shortInput, WebLinkParser.truncateAtBoundary(shortInput, maxChars = 55))
    }
}


