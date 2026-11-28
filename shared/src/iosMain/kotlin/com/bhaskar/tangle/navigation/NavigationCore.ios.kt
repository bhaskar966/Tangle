package com.bhaskar.tangle.navigation

import androidx.compose.runtime.Composable

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    // shortcut: iOS uses top-bar back buttons; upgrade if UINavigationController swipe-back is added.
}
