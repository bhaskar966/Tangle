package com.bhaskar.tangle.presentation.search

enum class SearchTypeFilter(val displayName: String) {
    ALL("All"),
    IMAGES("Images"),
    PDFS("PDFs"),
    NOTES("Notes"),
    RECEIPTS("Receipts");

    companion object {
        val DEFAULT = ALL
    }
}
