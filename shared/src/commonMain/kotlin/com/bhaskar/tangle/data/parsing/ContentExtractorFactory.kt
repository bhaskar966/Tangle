package com.bhaskar.tangle.data.parsing

import com.bhaskar.tangle.domain.model.ContentType

interface ContentExtractorFactory {
    fun getExtractor(contentType: ContentType): ContentExtractor?
}

expect fun createContentExtractorFactory(): ContentExtractorFactory
