package com.bhaskar.tangle.presentation.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

@Immutable
data class TangleShapes(
    val sheet: Shape = RoundedCornerShape(28.dp),
    val tile: Shape = RoundedCornerShape(22.dp),
    val card: Shape = RoundedCornerShape(20.dp),
    val inner: Shape = RoundedCornerShape(14.dp),
    val capsule: Shape = CircleShape,
    val circle: Shape = CircleShape
)

val LocalTangleShapes = staticCompositionLocalOf { TangleShapes() }

@Composable
fun TangleTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val tangleColors = if (darkTheme) DarkTangleColors else LightTangleColors
    val tokens = rememberTangleTypographyTokens(darkTheme)
    val shapes = TangleShapes()
    val dimens = TangleDimens()

    // Material Design Theme Bridge
    val m3ColorScheme = if (darkTheme) {
        darkColorScheme(
            primary = tangleColors.ink,
            onPrimary = tangleColors.onInk,
            primaryContainer = tangleColors.surfaceSunken,
            onPrimaryContainer = tangleColors.ink,
            secondary = tangleColors.ink2,
            onSecondary = tangleColors.surface,
            secondaryContainer = tangleColors.surfaceSunken,
            onSecondaryContainer = tangleColors.ink,
            tertiary = tangleColors.hairlineStrong,
            background = tangleColors.canvas,
            onBackground = tangleColors.ink,
            surface = tangleColors.surface,
            onSurface = tangleColors.ink,
            surfaceVariant = tangleColors.surfaceSunken,
            onSurfaceVariant = tangleColors.ink2,
            surfaceContainerHigh = tangleColors.surfaceElevated,
            outline = tangleColors.hairlineStrong,
            outlineVariant = tangleColors.hairline,
            error = tangleColors.danger,
            onError = DarkCanvas
        )
    } else {
        lightColorScheme(
            primary = tangleColors.ink,
            onPrimary = tangleColors.onInk,
            primaryContainer = tangleColors.surfaceSunken,
            onPrimaryContainer = tangleColors.ink,
            secondary = tangleColors.ink2,
            onSecondary = tangleColors.surface,
            secondaryContainer = tangleColors.surfaceSunken,
            onSecondaryContainer = tangleColors.ink,
            tertiary = tangleColors.hairlineStrong,
            background = tangleColors.canvas,
            onBackground = tangleColors.ink,
            surface = tangleColors.surface,
            onSurface = tangleColors.ink,
            surfaceVariant = tangleColors.surfaceSunken,
            onSurfaceVariant = tangleColors.ink2,
            surfaceContainerHigh = tangleColors.surfaceElevated,
            outline = tangleColors.hairlineStrong,
            outlineVariant = tangleColors.hairline,
            error = tangleColors.danger,
            onError = LightCanvas
        )
    }

    CompositionLocalProvider(
        LocalTangleColors provides tangleColors,
        LocalTangleTypography provides tokens,
        LocalTangleShapes provides shapes,
        LocalTangleDimens provides dimens
    ) {
        MaterialTheme(
            colorScheme = m3ColorScheme,
            typography = tokens.toMaterial3(),
            content = content
        )
    }
}

object TangleTheme {
    val colors: TangleColorScheme
        @Composable
        @ReadOnlyComposable
        get() = LocalTangleColors.current

    val typography: TangleTypographyTokens
        @Composable
        @ReadOnlyComposable
        get() = LocalTangleTypography.current

    val shapes: TangleShapes
        @Composable
        @ReadOnlyComposable
        get() = LocalTangleShapes.current
}
