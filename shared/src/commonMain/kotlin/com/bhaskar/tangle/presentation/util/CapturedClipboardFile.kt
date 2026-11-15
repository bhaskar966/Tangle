package com.bhaskar.tangle.presentation.util

import com.bhaskar.tangle.domain.model.ContentType

data class CapturedClipboardFile(
    val localPath: String,
    val contentType: ContentType,
    val displayName: String
)
