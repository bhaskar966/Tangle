package com.bhaskar.tangle.presentation.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.bhaskar.tangle.domain.model.Space
import com.bhaskar.tangle.domain.model.SpaceId

// ============================================================================
// Tangle Neutrals: Archival Paper and Obsidian Basalt
// ============================================================================

// Light Palette (Warm Archival Paper)
val LightCanvas = Color(0xFFF4F3EF)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceElevated = Color(0xFFFFFFFF)
val LightSurfaceSunken = Color(0xFFECEAE4)
val LightHairline = Color(0x1416161A) // 8% whisper hairline for calm structure
val LightHairlineStrong = Color(0x2616161A) // 15% interactive input / focus border
val LightInk = Color(0xFF141417) // Primary text & action fill
val LightInk2 = Color(0xFF52535B) // Secondary text
val LightInk3 = Color(0xFF6E6F78) // Timestamps, hints (neutral surfaces only)
val LightOnInk = Color(0xFFF6F5F2) // Text on ink action fill
val LightMeterOff = Color(0xFF91929A) // Inactive dots in meter (>= 3:1 non-text)
val LightDanger = Color(0xFFB92B22) // Delete, failed
val LightSuccess = Color(0xFF226B31) // Synced, done
val LightWarning = Color(0xFFB36212) // Caution

// Dark Palette (Obsidian Basalt)
val DarkCanvas = Color(0xFF0C0C0E)
val DarkSurface = Color(0xFF161619)
val DarkSurfaceElevated = Color(0xFF1E1E22)
val DarkSurfaceSunken = Color(0xFF202025)
val DarkHairline = Color(0x16FFFFFF) // 9% whisper hairline for OLED calm
val DarkHairlineStrong = Color(0x2BFFFFFF) // 17% interactive input / focus border
val DarkInk = Color(0xFFF3F2EE) // Primary text & action fill
val DarkInk2 = Color(0xFFA2A3AB) // Secondary text
val DarkInk3 = Color(0xFF7D7E87) // Timestamps, hints (neutral surfaces only)
val DarkOnInk = Color(0xFF121215) // Text on ink action fill
val DarkMeterOff = Color(0xFF5A5B63) // Inactive dots in meter (>= 3:1 non-text)
val DarkDanger = Color(0xFFF87168) // Delete, failed
val DarkSuccess = Color(0xFF68CC78) // Synced, done
val DarkWarning = Color(0xFFE59B43) // Caution

// Text on Pigment Fills (Fixed across themes)
val InkOnFill = Color(0xFF16161A) // Min 7:1 on any fill
val InkOnFill2 = Color(0xCC16161A) // 80% opacity, min 5:1 on any fill

// Aurora & Ask Rim (AI Only — calm gradient rim instead of full-bleed rainbow)
val AuroraColors = listOf(Color(0xFFE7C2B4), Color(0xFFC8BFEA), Color(0xFFB4CAEC))
val AuroraBrush = Brush.horizontalGradient(AuroraColors)
val AskRimLightBrush = Brush.horizontalGradient(AuroraColors)
val AskRimDarkBrush = Brush.horizontalGradient(
    listOf(Color(0x66E7C2B4), Color(0x66C8BFEA), Color(0x66B4CAEC))
)
val AuroraInk = Color(0xFF141417)
val AuroraInkSecondary = Color(0xCC141417)

// ============================================================================
// Tangle Pigments: Space Identity ("Color is Earned")
// ============================================================================

enum class SpacePigment(
    val displayName: String,
    val fill: Color,
    val deep: Color,
    val darkTonalBg: Color
) {
    MUSTARD("Mustard", Color(0xFFE8B84B), Color(0xFF7D5200), Color(0xFF2A2418)),
    TANGERINE("Tangerine", Color(0xFFEB8562), Color(0xFF9A3D1C), Color(0xFF2B1F1B)),
    LEAF("Leaf", Color(0xFFA7CC78), Color(0xFF3B6312), Color(0xFF1F261A)),
    SKY("Sky", Color(0xFF9CC0EC), Color(0xFF224E94), Color(0xFF1C222D)),
    LILAC("Lilac", Color(0xFFC2B5EE), Color(0xFF5238A3), Color(0xFF23202E)),
    ROSE("Rose", Color(0xFFECB4C4), Color(0xFF962D52), Color(0xFF2B1F24)),
    MINT("Mint", Color(0xFF88CBB7), Color(0xFF1B6350), Color(0xFF1A2724));

    fun tint(isDark: Boolean): Color = if (isDark) darkTonalBg else fill.copy(alpha = 0.2f)
    fun dotActive(isDark: Boolean): Color = if (isDark) fill else deep
    fun fg(isDark: Boolean): Color = if (isDark) fill else deep

    companion object {
        val SLATE: SpacePigment get() = SKY
        // Deterministic tie-break creation order:
        // Tangerine, Sky, Mustard, Lilac, Leaf, Rose, Mint
        val DEFAULT_ORDER = listOf(TANGERINE, SKY, MUSTARD, LILAC, LEAF, ROSE, MINT)

        fun forSpace(spaceId: String, name: String = ""): SpacePigment {
            val key = if (name.isNotBlank()) name else spaceId
            val hash = kotlin.math.abs(key.hashCode())
            return DEFAULT_ORDER[hash % DEFAULT_ORDER.size]
        }

        fun forSpace(space: Space): SpacePigment =
            forSpace(space.id.value, space.name)

        fun forSpaceId(spaceId: SpaceId, name: String = ""): SpacePigment =
            forSpace(spaceId.value, name)

        fun fromName(name: String?): SpacePigment {
            if (name == null) return TANGERINE
            return entries.firstOrNull { it.name.equals(name, ignoreCase = true) || it.displayName.equals(name, ignoreCase = true) }
                ?: forSpace(name)
        }
    }
}

// ============================================================================
// COMPOSITION LOCAL & COLOR SCHEME CONTRACT
// ============================================================================

@Immutable
data class TangleColorScheme(
    val isDark: Boolean,
    val canvas: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceSunken: Color,
    val hairline: Color,
    val hairlineStrong: Color,
    val ink: Color,
    val ink2: Color,
    val ink3: Color,
    val onInk: Color,
    val meterOff: Color,
    val danger: Color,
    val success: Color,
    val inkOnFill: Color = InkOnFill,
    val inkOnFill2: Color = InkOnFill2,
    val auroraBrush: Brush = AuroraBrush,
    val askRimBrush: Brush = AskRimLightBrush,
    val auroraInk: Color = AuroraInk,
    val auroraInkSecondary: Color = AuroraInkSecondary,
    // Compatibility aliases with v3
    val background: Color = canvas,
    val surfaceSubtle: Color = surfaceSunken,
    val borderSubtle: Color = hairline,
    val borderStrong: Color = hairlineStrong,
    val textPrimary: Color = ink,
    val textSecondary: Color = ink2,
    val textTertiary: Color = ink3,
    val accentPrimary: Color = ink,
    val accentOnPrimary: Color = onInk,
    val accentSubtle: Color = surfaceSunken,
    val accentBorder: Color = hairline,
    val warning: Color = LightWarning
)

val LightTangleColors = TangleColorScheme(
    isDark = false,
    canvas = LightCanvas,
    surface = LightSurface,
    surfaceElevated = LightSurfaceElevated,
    surfaceSunken = LightSurfaceSunken,
    hairline = LightHairline,
    hairlineStrong = LightHairlineStrong,
    ink = LightInk,
    ink2 = LightInk2,
    ink3 = LightInk3,
    onInk = LightOnInk,
    meterOff = LightMeterOff,
    danger = LightDanger,
    success = LightSuccess,
    askRimBrush = AskRimLightBrush,
    warning = LightWarning
)

val DarkTangleColors = TangleColorScheme(
    isDark = true,
    canvas = DarkCanvas,
    surface = DarkSurface,
    surfaceElevated = DarkSurfaceElevated,
    surfaceSunken = DarkSurfaceSunken,
    hairline = DarkHairline,
    hairlineStrong = DarkHairlineStrong,
    ink = DarkInk,
    ink2 = DarkInk2,
    ink3 = DarkInk3,
    onInk = DarkOnInk,
    meterOff = DarkMeterOff,
    danger = DarkDanger,
    success = DarkSuccess,
    askRimBrush = AskRimDarkBrush,
    warning = DarkWarning
)

val LocalTangleColors = staticCompositionLocalOf { LightTangleColors }
