package com.bhaskar.tangle.presentation.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Tangle Typography Hierarchy:
 * - Hanken Grotesk style (SansSerif) for UI, headings, labels, cards, and reading
 * - Doto/Numeral style (SansSerif with proportional/tabular figures) for numbers and counts
 * - Geist Mono style (Monospace) for diagnostics ("Under the hood")
 */
@Immutable
data class TangleTypographyTokens(
    val display: TextStyle,
    val numeral: TextStyle,
    val numeralCompact: TextStyle,
    val numeralSans: TextStyle,
    val headline: TextStyle,
    val title: TextStyle,
    val body: TextStyle,
    val bodySmall: TextStyle,
    val label: TextStyle,
    val caption: TextStyle,
    val diag: TextStyle
) {
    val titleLarge: TextStyle get() = headline
    val titleMedium: TextStyle get() = title
    val bodyLarge: TextStyle get() = body
    val bodyMedium: TextStyle get() = body
    val labelLarge: TextStyle get() = label
    val labelMedium: TextStyle get() = label
    val labelSmall: TextStyle get() = caption
    val headlineMedium: TextStyle get() = headline
}

@Composable
fun rememberTangleTypographyTokens(isDark: Boolean): TangleTypographyTokens {
    val sans = FontFamily.SansSerif
    val mono = FontFamily.Monospace

    return remember(isDark, sans, mono) {
        TangleTypographyTokens(
            display = TextStyle(
                fontFamily = sans,
                fontWeight = if (isDark) FontWeight.Normal else FontWeight.Light, // 400 in dark, 300 in light
                fontSize = 44.sp,
                lineHeight = 46.sp,
                letterSpacing = (-1.5).sp
            ),
            numeral = TextStyle(
                fontFamily = sans,
                fontWeight = FontWeight.SemiBold,
                fontSize = 40.sp,
                lineHeight = 40.sp,
                letterSpacing = 0.sp
            ),
            numeralCompact = TextStyle(
                fontFamily = sans,
                fontWeight = FontWeight.SemiBold,
                fontSize = 28.sp,
                lineHeight = 28.sp,
                letterSpacing = 0.sp
            ),
            numeralSans = TextStyle(
                fontFamily = sans,
                fontWeight = FontWeight.Light,
                fontSize = 40.sp,
                lineHeight = 40.sp,
                letterSpacing = (-1.0).sp
            ),
            headline = TextStyle(
                fontFamily = sans,
                fontWeight = FontWeight.Medium,
                fontSize = 24.sp,
                lineHeight = 30.sp,
                letterSpacing = (-0.5).sp
            ),
            title = TextStyle(
                fontFamily = sans,
                fontWeight = FontWeight.SemiBold,
                fontSize = 17.sp,
                lineHeight = 22.sp,
                letterSpacing = (-0.2).sp
            ),
            body = TextStyle(
                fontFamily = sans,
                fontWeight = FontWeight.Normal,
                fontSize = 16.sp,
                lineHeight = 24.sp,
                letterSpacing = 0.sp
            ),
            bodySmall = TextStyle(
                fontFamily = sans,
                fontWeight = FontWeight.Normal,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                letterSpacing = 0.sp
            ),
            label = TextStyle(
                fontFamily = sans,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
                lineHeight = 16.sp,
                letterSpacing = 0.1.sp
            ),
            caption = TextStyle(
                fontFamily = sans,
                fontWeight = FontWeight.Normal,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                letterSpacing = 0.2.sp
            ),
            diag = TextStyle(
                fontFamily = mono,
                fontWeight = FontWeight.Normal,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                letterSpacing = 0.sp
            )
        )
    }
}

fun TangleTypographyTokens.toMaterial3(): Typography {
    return Typography(
        displayLarge = display,
        headlineLarge = headline,
        headlineMedium = headline,
        titleLarge = headline,
        titleMedium = title,
        titleSmall = title,
        bodyLarge = body,
        bodyMedium = bodySmall,
        bodySmall = caption,
        labelLarge = label,
        labelMedium = label,
        labelSmall = diag
    )
}

val LocalTangleTypography = staticCompositionLocalOf {
    TangleTypographyTokens(
        display = TextStyle(fontSize = 44.sp),
        numeral = TextStyle(fontSize = 40.sp),
        numeralCompact = TextStyle(fontSize = 28.sp),
        numeralSans = TextStyle(fontSize = 40.sp),
        headline = TextStyle(fontSize = 24.sp),
        title = TextStyle(fontSize = 17.sp),
        body = TextStyle(fontSize = 16.sp),
        bodySmall = TextStyle(fontSize = 14.sp),
        label = TextStyle(fontSize = 13.sp),
        caption = TextStyle(fontSize = 12.sp),
        diag = TextStyle(fontSize = 12.sp)
    )
}
