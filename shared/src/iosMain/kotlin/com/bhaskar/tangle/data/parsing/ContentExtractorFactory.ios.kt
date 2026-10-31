package com.bhaskar.tangle.data.parsing

import com.bhaskar.tangle.domain.model.ContentType

class IosContentExtractorFactory : ContentExtractorFactory {
    private val textExtractor = TextExtractor()

    override fun getExtractor(contentType: ContentType): ContentExtractor? {
        return when (contentType) {
            ContentType.TEXT -> textExtractor
            else -> null
        }
    }
}

actual fun createContentExtractorFactory(): ContentExtractorFactory = IosContentExtractorFactory()
