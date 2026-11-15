package com.bhaskar.tangle.presentation.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.bhaskar.tangle.domain.model.Space
import com.bhaskar.tangle.domain.model.SpaceId

// ============================================================================
// Tangle Neutrals: Paper and Ink
// ============================================================================

// Light Palette (Warm Archival Paper)
val LightCanvas = Color(0xFFF1F0EC)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceSunken = Color(0xFFE7E5E0)
val LightHairline = Color(0xFFC9C6BE) // 1dp structural divider/card edge
val LightInk = Color(0xFF16161A) // Primary text & action fill (15.8:1 on canvas)
val LightInk2 = Color(0xFF4E4F57) // Secondary text (7.14:1 on canvas)
val LightInk3 = Color(0xFF63646C) // Timestamps, hints (>= 4.67 on canvas)
val LightOnInk = Color(0xFFF1F0EC) // Text on ink action fill
val LightMeterOff = Color(0xFF8E8F96) // Inactive dots in meter (3.22:1 on surface)
val LightDanger = Color(0xFFB42318) // Delete, failed (>= 5.22:1)
val LightSuccess = Color(0xFF256B2A) // Synced, done (>= 5.19:1)

// Dark Palette (Deep Basalt)
val DarkCanvas = Color(0xFF0E0E10)
val DarkSurface = Color(0xFF19191C)
val DarkSurfaceSunken = Color(0xFF232327)
val DarkHairline = Color(0xFF3A3A40)
val DarkInk = Color(0xFFF1F0EC) // Primary text & action fill (16.9:1 on canvas)
val DarkInk2 = Color(0xFFAEAFB6) // Secondary text (8.82:1 on canvas)
val DarkInk3 = Color(0xFF8A8B93) // Timestamps, hints (>= 4.62 on canvas)
val DarkOnInk = Color(0xFF16161A) // Text on ink action fill
val DarkMeterOff = Color(0xFF6E6F77) // Inactive dots in meter (3.51:1 on surface)
val DarkDanger = Color(0xFFF97066) // Delete, failed (>= 5.62:1)
val DarkSuccess = Color(0xFF6CCB76) // Synced, done (>= 7.79:1)

// Text on Pigment Fills (Fixed across themes)
val InkOnFill = Color(0xFF16161A) // Min 7.01:1 on any fill
val InkOnFill2 = Color(0xCC16161A) // 80% opacity, min 5.03:1 on any fill

// Aurora Gradient (AI Only)
val AuroraColors = listOf(Color(0xFFF6CFC6), Color(0xFFD8CFF5), Color(0xFFC9D6F5))
val AuroraBrush = Brush.horizontalGradient(AuroraColors)
val AuroraInk = Color(0xFF16161A) // Fixed dark ink on aurora across both themes (>= 10.4:1)
val AuroraInkSecondary = Color(0xCC16161A) // 80% dark ink on aurora (>= 7.41:1)

// ============================================================================
// Tangle Pigments: Space Identity ("Color is Earned")
// ============================================================================

enum class SpacePigment(
    val displayName: String,
    val fill: Color,
    val deep: Color,
    val darkTonalBg: Color
) {
    MUSTARD("Mustard", Color(0xFFEDB740), Color(0xFF8A5A00), Color(0xFF3B3222)),
    TANGERINE("Tangerine", Color(0xFFF0845A), Color(0xFFA3401A), Color(0xFF3B2A26)),
    LEAF("Leaf", Color(0xFFAFD67A), Color(0xFF3F6B12), Color(0xFF31372B)),
    SKY("Sky", Color(0xFFA6C4F2), Color(0xFF25549E), Color(0xFF30343E)),
    LILAC("Lilac", Color(0xFFCDBEF4), Color(0xFF5B3FB0), Color(0xFF36333F)),
    ROSE("Rose", Color(0xFFF4BCCB), Color(0xFFA3325A), Color(0xFF3C3338)),
    MINT("Mint", Color(0xFF8FD3BF), Color(0xFF1F6B58), Color(0xFF2C3736));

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
    val surfaceSunken: Color,
    val hairline: Color,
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
    val auroraInk: Color = AuroraInk,
    val auroraInkSecondary: Color = AuroraInkSecondary,
    // Compatibility aliases with v3
    val background: Color = canvas,
    val surfaceSubtle: Color = surfaceSunken,
    val borderSubtle: Color = hairline,
    val borderStrong: Color = hairline,
    val textPrimary: Color = ink,
    val textSecondary: Color = ink2,
    val textTertiary: Color = ink3,
    val accentPrimary: Color = ink,
    val accentOnPrimary: Color = onInk,
    val accentSubtle: Color = surfaceSunken,
    val accentBorder: Color = hairline,
    val warning: Color = Color(0xFFC76F1D)
)

val LightTangleColors = TangleColorScheme(
    isDark = false,
    canvas = LightCanvas,
    surface = LightSurface,
    surfaceSunken = LightSurfaceSunken,
    hairline = LightHairline,
    ink = LightInk,
    ink2 = LightInk2,
    ink3 = LightInk3,
    onInk = LightOnInk,
    meterOff = LightMeterOff,
    danger = LightDanger,
    success = LightSuccess
)

val DarkTangleColors = TangleColorScheme(
    isDark = true,
    canvas = DarkCanvas,
    surface = DarkSurface,
    surfaceSunken = DarkSurfaceSunken,
    hairline = DarkHairline,
    ink = DarkInk,
    ink2 = DarkInk2,
    ink3 = DarkInk3,
    onInk = DarkOnInk,
    meterOff = DarkMeterOff,
    danger = DarkDanger,
    success = DarkSuccess
)

val LocalTangleColors = staticCompositionLocalOf { LightTangleColors }
