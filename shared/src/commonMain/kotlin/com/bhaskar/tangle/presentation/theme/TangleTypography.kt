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
import org.jetbrains.compose.resources.Font
import tangle.shared.generated.resources.Res
import tangle.shared.generated.resources.geist_mono_medium
import tangle.shared.generated.resources.geist_mono_regular
import tangle.shared.generated.resources.hanken_grotesk_light
import tangle.shared.generated.resources.hanken_grotesk_medium
import tangle.shared.generated.resources.hanken_grotesk_regular
import tangle.shared.generated.resources.hanken_grotesk_semibold

/**
 * Tangle Typography Hierarchy:
 * - Hanken Grotesk (bundled static weights) for all UI, display, numerals, and reading prose
 * - Geist Mono (bundled static weights) for diagnostics, file tags, and technical metadata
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
    val hankenLight = Font(Res.font.hanken_grotesk_light, FontWeight.Light)
    val hankenRegular = Font(Res.font.hanken_grotesk_regular, FontWeight.Normal)
    val hankenMedium = Font(Res.font.hanken_grotesk_medium, FontWeight.Medium)
    val hankenSemiBold = Font(Res.font.hanken_grotesk_semibold, FontWeight.SemiBold)
    val hankenBold = Font(Res.font.hanken_grotesk_semibold, FontWeight.Bold)
    val geistRegular = Font(Res.font.geist_mono_regular, FontWeight.Normal)
    val geistMedium = Font(Res.font.geist_mono_medium, FontWeight.Medium)

    val hankenGrotesk = remember(hankenLight, hankenRegular, hankenMedium, hankenSemiBold, hankenBold) {
        FontFamily(hankenLight, hankenRegular, hankenMedium, hankenSemiBold, hankenBold)
    }
    val geistMono = remember(geistRegular, geistMedium) {
        FontFamily(geistRegular, geistMedium)
    }

    return remember(isDark, hankenGrotesk, geistMono) {
        TangleTypographyTokens(
            display = TextStyle(
                fontFamily = hankenGrotesk,
                fontWeight = if (isDark) FontWeight.Normal else FontWeight.Light,
                fontSize = 34.sp,
                lineHeight = 38.sp,
                letterSpacing = (-0.9).sp
            ),
            numeral = TextStyle(
                fontFamily = hankenGrotesk,
                fontWeight = FontWeight.Light,
                fontSize = 36.sp,
                lineHeight = 38.sp,
                letterSpacing = (-1.0).sp,
                fontFeatureSettings = "tnum"
            ),
            numeralCompact = TextStyle(
                fontFamily = hankenGrotesk,
                fontWeight = FontWeight.Light,
                fontSize = 26.sp,
                lineHeight = 28.sp,
                letterSpacing = (-0.6).sp,
                fontFeatureSettings = "tnum"
            ),
            numeralSans = TextStyle(
                fontFamily = hankenGrotesk,
                fontWeight = FontWeight.Medium,
                fontSize = 20.sp,
                lineHeight = 24.sp,
                letterSpacing = (-0.4).sp,
                fontFeatureSettings = "tnum"
            ),
            headline = TextStyle(
                fontFamily = hankenGrotesk,
                fontWeight = FontWeight.Medium,
                fontSize = 20.sp,
                lineHeight = 26.sp,
                letterSpacing = (-0.35).sp
            ),
            title = TextStyle(
                fontFamily = hankenGrotesk,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                letterSpacing = (-0.15).sp
            ),
            body = TextStyle(
                fontFamily = hankenGrotesk,
                fontWeight = FontWeight.Normal,
                fontSize = 15.sp,
                lineHeight = 23.sp,
                letterSpacing = 0.sp
            ),
            bodySmall = TextStyle(
                fontFamily = hankenGrotesk,
                fontWeight = FontWeight.Normal,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                letterSpacing = 0.sp
            ),
            label = TextStyle(
                fontFamily = hankenGrotesk,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
                lineHeight = 16.sp,
                letterSpacing = 0.sp
            ),
            caption = TextStyle(
                fontFamily = hankenGrotesk,
                fontWeight = FontWeight.Normal,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                letterSpacing = 0.1.sp,
                fontFeatureSettings = "tnum"
            ),
            diag = TextStyle(
                fontFamily = geistMono,
                fontWeight = FontWeight.Normal,
                fontSize = 11.5.sp,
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
        display = TextStyle(fontSize = 34.sp),
        numeral = TextStyle(fontSize = 36.sp),
        numeralCompact = TextStyle(fontSize = 26.sp),
        numeralSans = TextStyle(fontSize = 20.sp),
        headline = TextStyle(fontSize = 20.sp),
        title = TextStyle(fontSize = 15.sp),
        body = TextStyle(fontSize = 15.sp),
        bodySmall = TextStyle(fontSize = 13.sp),
        label = TextStyle(fontSize = 13.sp),
        caption = TextStyle(fontSize = 12.sp),
        diag = TextStyle(fontSize = 11.5.sp)
    )
}
