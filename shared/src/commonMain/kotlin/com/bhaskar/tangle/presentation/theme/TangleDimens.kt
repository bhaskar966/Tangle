package com.bhaskar.tangle.presentation.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Immutable
data class TangleSpacing(
    val none: Dp = 0.dp,
    val xxs: Dp = 2.dp,
    val xs: Dp = 4.dp,
    val sm: Dp = 6.dp,
    val md: Dp = 8.dp,
    val mdLg: Dp = 10.dp,
    val lg: Dp = 12.dp,
    val mdXl: Dp = 14.dp,
    val xl: Dp = 16.dp,
    val xxl: Dp = 20.dp,
    val xxxl: Dp = 24.dp,
    val huge: Dp = 32.dp,
    val massive: Dp = 40.dp,
    val jumbo: Dp = 48.dp,
    val extraJumbo: Dp = 64.dp,
    val screenGutter: Dp = 20.dp,
    val gridGap: Dp = 12.dp,
    val cardPadding: Dp = 14.dp
)

@Immutable
data class TangleCornerRadius(
    val none: Dp = 0.dp,
    val xs: Dp = 4.dp,
    val sm: Dp = 8.dp,
    val md: Dp = 12.dp,
    val lg: Dp = 16.dp,
    val xl: Dp = 20.dp,
    val xxl: Dp = 24.dp,
    val sheet: Dp = 32.dp,
    val full: Dp = 100.dp
)

@Immutable
data class TangleIconSizes(
    val xs: Dp = 12.dp,
    val sm: Dp = 16.dp,
    val md: Dp = 20.dp,
    val lg: Dp = 24.dp,
    val xl: Dp = 32.dp,
    val xxl: Dp = 40.dp,
    val touchTarget: Dp = 44.dp,
    val touchTargetLarge: Dp = 48.dp
)

@Immutable
data class TangleStrokeWidth(
    val hairline: Dp = 0.5.dp,
    val thin: Dp = 1.dp,
    val thick: Dp = 2.dp,
    val heavy: Dp = 3.dp
)

@Immutable
data class TangleElevations(
    val none: Dp = 0.dp,
    val low: Dp = 2.dp,
    val medium: Dp = 4.dp,
    val high: Dp = 8.dp
)

@Immutable
data class TangleAlphas(
    val ghost: Float = 0.03f,
    val subtle: Float = 0.06f,
    val soft: Float = 0.10f,
    val faint: Float = 0.15f,
    val medium: Float = 0.25f,
    val muted: Float = 0.40f,
    val secondary: Float = 0.60f,
    val focused: Float = 0.75f,
    val primary: Float = 0.85f,
    val opaque: Float = 1.0f
)

@Immutable
data class TangleComponentSizes(
    val dockHeight: Dp = 64.dp,
    val dockPillHeight: Dp = 56.dp,
    val askBarHeight: Dp = 52.dp,
    val buttonHeight: Dp = 48.dp,
    val cardMinHeight: Dp = 80.dp,
    val thumbnailSmall: Dp = 48.dp,
    val thumbnailMedium: Dp = 64.dp,
    val thumbnailLarge: Dp = 96.dp,
    val dialogMaxHeight: Dp = 520.dp,
    val sheetMaxHeight: Dp = 600.dp,
    val confidenceBarHeight: Dp = 6.dp,
    val dotPulseSize: Dp = 8.dp,
    val dotMeterWidth: Dp = 48.dp
)

@Immutable
data class TangleDimens(
    val spacing: TangleSpacing = TangleSpacing(),
    val radius: TangleCornerRadius = TangleCornerRadius(),
    val icon: TangleIconSizes = TangleIconSizes(),
    val stroke: TangleStrokeWidth = TangleStrokeWidth(),
    val elevation: TangleElevations = TangleElevations(),
    val alpha: TangleAlphas = TangleAlphas(),
    val component: TangleComponentSizes = TangleComponentSizes()
)

val LocalTangleDimens = staticCompositionLocalOf { TangleDimens() }

val TangleTheme.dimens: TangleDimens
    @Composable
    @ReadOnlyComposable
    get() = LocalTangleDimens.current
