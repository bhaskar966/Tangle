package com.bhaskar.tangle.presentation.search

sealed interface SearchEffect {
    data class CopyToClipboard(val text: String) : SearchEffect
    data class OpenUrl(val url: String) : SearchEffect
    data class ShowToast(val message: String) : SearchEffect
}
