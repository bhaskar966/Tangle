package com.bhaskar.tangle.domain

import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.model.ExtractionStatus
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.Space
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.search.FullDatabaseSearchMatcher
import com.bhaskar.tangle.presentation.search.SearchTypeFilter
import com.bhaskar.tangle.presentation.search.SearchViewModel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class SearchMatcherAndRankingTest {

    private val now = Instant.fromEpochMilliseconds(1700000000000L)

    private fun space(id: String, name: String, count: Int = 1) = Space(
        id = SpaceId(id),
        name = name,
        createdAt = now,
        itemCount = count,
        isUserCreated = true
    )

    private fun item(
        id: String,
        spaceId: SpaceId? = null,
        type: ContentType = ContentType.TEXT,
        path: String = "$id.txt",
        text: String? = null
    ) = Item(
        id = ItemId(id),
        contentType = type,
        rawStoragePath = path,
        extractedText = text,
        extractionStatus = ExtractionStatus.SUCCESS,
        capturedAt = now,
        spaceId = spaceId,
        clusterExplanation = null
    )

    @Test
    fun directItemMatchesOutrankSpaceNameOnlyMatches() {
        val travelSpace = space("sp-travel", "Kyoto Notes", count = 2)
        val recipesSpace = space("sp-recipes", "Recipes", count = 1)
        val spacesById = mapOf(travelSpace.id to travelSpace, recipesSpace.id to recipesSpace)

        val matchedBySpaceOnly = item(
            id = "item-space-only",
            spaceId = travelSpace.id,
            text = "Reserve bicycle near Arashiyama station"
        )
        val matchedByBody = item(
            id = "item-body",
            spaceId = recipesSpace.id,
            text = "Matcha Dessert Guide\nFound at a quiet Kyoto tearoom in Gion"
        )
        val matchedByTitle = item(
            id = "item-title",
            spaceId = recipesSpace.id,
            text = "Kyoto Rail Pass\n7-day voucher details"
        )

        val results = SearchViewModel.computeFilteredResults(
            items = listOf(matchedBySpaceOnly, matchedByBody, matchedByTitle),
            spacesById = spacesById,
            query = "Kyoto",
            selectedTypeFilter = SearchTypeFilter.ALL
        )

        assertEquals(3, results.size)
        assertEquals(
            listOf(ItemId("item-title"), ItemId("item-body"), ItemId("item-space-only")),
            results.map { it.item.id }
        )
        assertTrue(results[0].score > results[1].score)
        assertTrue(results[1].score > results[2].score)
        assertTrue(results[2].matchedFieldLabel.startsWith("Space:"))
    }

    @Test
    fun matchSpaceCoversExactPrefixSubstringMultiTokenAndExcludesUnrelated() {
        val travel = space("sp-1", "Japan Trip 2026")

        val exact = FullDatabaseSearchMatcher.matchSpace(travel, "Japan Trip 2026")
        val prefix = FullDatabaseSearchMatcher.matchSpace(travel, "Japan")
        val substring = FullDatabaseSearchMatcher.matchSpace(travel, "Trip")
        val multiToken = FullDatabaseSearchMatcher.matchSpace(travel, "2026 japan")
        val unrelated = FullDatabaseSearchMatcher.matchSpace(travel, "tax")

        assertNotNull(exact)
        assertNotNull(prefix)
        assertNotNull(substring)
        assertNotNull(multiToken)
        assertNull(unrelated)

        assertTrue(exact.score > prefix.score)
        assertTrue(prefix.score > substring.score)
        assertTrue(substring.score > multiToken.score)
    }

    @Test
    fun computeFilteredSpacesReturnsMatchesOnlyOnAllFilterAndNonBlankQuery() {
        val spJapan = space("sp-1", "Japan Trip", count = 4)
        val spTax = space("sp-2", "Tax Invoices", count = 2)
        val spWork = space("sp-3", "Japan Work Notes", count = 1)
        val spaces = listOf(spJapan, spTax, spWork)

        val allMatches = SearchViewModel.computeFilteredSpaces(spaces, "Japan", SearchTypeFilter.ALL)
        assertEquals(listOf(SpaceId("sp-1"), SpaceId("sp-3")), allMatches.map { it.space.id })

        val blankQuery = SearchViewModel.computeFilteredSpaces(spaces, "   ", SearchTypeFilter.ALL)
        assertTrue(blankQuery.isEmpty())

        val typeFiltered = SearchViewModel.computeFilteredSpaces(spaces, "Japan", SearchTypeFilter.PDFS)
        assertTrue(typeFiltered.isEmpty())
    }
}
