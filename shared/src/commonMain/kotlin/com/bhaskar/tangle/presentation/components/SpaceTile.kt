package com.bhaskar.tangle.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.bhaskar.tangle.domain.model.Space
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.presentation.theme.InkOnFill
import com.bhaskar.tangle.presentation.theme.InkOnFill2
import com.bhaskar.tangle.presentation.theme.SpacePigment
import com.bhaskar.tangle.presentation.theme.TangleTheme
import kotlin.time.Instant

/**
 * Color-block Bento Space Tiles:
 * - Hero Tile: 2 columns wide, 176 dp, full pigment fill, 16x4 dot field
 * - Compact Tile: 1 column wide, 148 dp, 8x4 dot field, tonal background in dark mode
 */
object SpaceTile {

    @Composable
    fun Hero(
        space: Space,
        pigment: SpacePigment,
        metaLine: String,
        onClick: () -> Unit,
        modifier: Modifier = Modifier
    ) {
        val shape = RoundedCornerShape(24.dp)

        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(176.dp)
                .clip(shape)
                .background(pigment.fill)
                .border(1.dp, Color(0x2216161A), shape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onClick
                )
                .padding(20.dp)
        ) {
            Column(
                modifier = Modifier.matchParentSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // 16x4 Dot Field
                DotField(
                    itemCount = space.itemCount,
                    cols = 16,
                    rows = 4,
                    height = 42.dp,
                    activeDotColor = InkOnFill,
                    inactiveDotColor = InkOnFill.copy(alpha = 0.12f)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = space.name,
                            style = TangleTheme.typography.headline,
                            color = InkOnFill,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = metaLine,
                            style = TangleTheme.typography.caption,
                            color = InkOnFill2,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Text(
                        text = space.itemCount.toString(),
                        style = TangleTheme.typography.numeral,
                        color = InkOnFill,
                        modifier = Modifier.padding(start = 12.dp)
                    )
                }
            }
        }
    }

    @Composable
    fun Compact(
        space: Space,
        pigment: SpacePigment,
        metaLine: String,
        onClick: () -> Unit,
        modifier: Modifier = Modifier
    ) {
        val isDark = TangleTheme.colors.isDark
        val shape = RoundedCornerShape(24.dp)

        val bgColor = if (isDark) pigment.darkTonalBg else pigment.fill
        val titleColor = if (isDark) pigment.fill else InkOnFill
        val dotColor = if (isDark) pigment.fill else InkOnFill
        val numeralColor = if (isDark) pigment.fill else InkOnFill
        val subColor = if (isDark) TangleTheme.colors.ink2 else InkOnFill2

        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(148.dp)
                .clip(shape)
                .background(bgColor)
                .border(1.dp, if (isDark) Color.Transparent else Color(0x2216161A), shape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onClick
                )
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier.matchParentSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // 8x4 Dot Field
                DotField(
                    itemCount = space.itemCount,
                    cols = 8,
                    rows = 4,
                    height = 36.dp,
                    activeDotColor = dotColor,
                    inactiveDotColor = dotColor.copy(alpha = 0.12f)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = space.name,
                            style = TangleTheme.typography.title,
                            color = titleColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = metaLine,
                            style = TangleTheme.typography.caption,
                            color = subColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Text(
                        text = space.itemCount.toString(),
                        style = TangleTheme.typography.numeralCompact,
                        color = numeralColor,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }
        }
    }
}

@Preview
@Composable
fun SpaceTileHeroPreview() {
    TangleTheme(darkTheme = false) {
        SpaceTile.Hero(
            space = Space(SpaceId("1"), "Japan Trip", Instant.fromEpochMilliseconds(1700000000000L), 8),
            pigment = SpacePigment.TANGERINE,
            metaLine = "Updated 2h ago · 3 PDFs, 2 receipts",
            onClick = {}
        )
    }
}

@Preview
@Composable
fun SpaceTileCompactDarkPreview() {
    TangleTheme(darkTheme = true) {
        SpaceTile.Compact(
            space = Space(SpaceId("2"), "Taxes 2026", Instant.fromEpochMilliseconds(1700000000000L), 12),
            pigment = SpacePigment.MUSTARD,
            metaLine = "Updated Mon · 12 items",
            onClick = {}
        )
    }
}

@Preview
@Composable
fun SpaceTileCompactLightPreview() {
    TangleTheme(darkTheme = false) {
        SpaceTile.Compact(
            space = Space(SpaceId("3"), "Architecture", Instant.fromEpochMilliseconds(1700000000000L), 5),
            pigment = SpacePigment.LEAF,
            metaLine = "Updated yesterday · 5 items",
            onClick = {}
        )
    }
}

@Preview
@Composable
fun SpaceTileHeroDarkPreview() {
    TangleTheme(darkTheme = true) {
        SpaceTile.Hero(
            space = Space(SpaceId("4"), "Deep Research", Instant.fromEpochMilliseconds(1700000000000L), 14),
            pigment = SpacePigment.LILAC,
            metaLine = "Updated 1h ago · 14 items",
            onClick = {}
        )
    }
}
