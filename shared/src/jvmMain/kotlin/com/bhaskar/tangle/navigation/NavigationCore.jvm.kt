package com.bhaskar.tangle.navigation

import androidx.compose.runtime.Composable

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    // shortcut: Desktop uses top-bar back buttons; no OS-level back gesture handler needed.
}
