package com.bhaskar.tangle

import androidx.compose.ui.window.ComposeUIViewController
import com.bhaskar.tangle.domain.platform.IosFileIngestor
import org.koin.compose.koinInject

fun MainViewController() = ComposeUIViewController {
    val fileIngestor = koinInject<IosFileIngestor>()
    App(onPickFile = if (fileIngestor.isSupported) ({ fileIngestor.pickFile() }) else null)
}