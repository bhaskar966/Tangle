package com.bhaskar.tangle.domain

import com.bhaskar.tangle.domain.platform.DocumentPreviewParser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DocumentPreviewParserTest {

    @Test
    fun `displayFileName strips UUID prefix and keeps original filename`() {
        val rawPath = "/Users/test/.tangle/items/550e8400-e29b-41d4-a716-446655440000_Q3_Budget.xlsx"
        assertEquals("Q3_Budget.xlsx", DocumentPreviewParser.displayFileName(rawPath))
    }

    @Test
    fun `parseDocxXml extracts readable paragraphs and table tabs`() {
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
    fun `parseXlsxXml resolves sharedStrings and inline numbers into rows`() {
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
    fun `parseCsvOrTsv splits rows and strips quotes`() {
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
}
