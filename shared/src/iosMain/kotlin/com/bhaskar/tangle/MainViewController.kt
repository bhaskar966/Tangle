package com.bhaskar.tangle

import androidx.compose.ui.window.ComposeUIViewController
import com.bhaskar.tangle.domain.platform.IosFileIngestor
import org.koin.mp.KoinPlatform
import platform.Foundation.NSURL

fun MainViewController() = ComposeUIViewController {
    App()
}

fun handleIncomingIosUrl(url: NSURL) {
    runCatching {
        val fileIngestor = KoinPlatform.getKoin().get<IosFileIngestor>()
        fileIngestor.ingestExternalUrl(url)
    }
}