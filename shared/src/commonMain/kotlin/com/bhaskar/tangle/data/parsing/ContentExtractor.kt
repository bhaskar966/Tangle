package com.bhaskar.tangle.data.parsing

import com.bhaskar.tangle.domain.model.ContentType

interface ContentExtractor {
    suspend fun extract(rawPath: String, contentType: ContentType): ExtractedContent
}
