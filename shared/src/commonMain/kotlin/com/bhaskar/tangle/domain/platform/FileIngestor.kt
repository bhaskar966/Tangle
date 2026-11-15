package com.bhaskar.tangle.domain.platform

interface FileIngestor {
    val isSupported: Boolean
    fun pickFile()
}
