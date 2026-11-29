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
import com.bhaskar.tangle.presentation.theme.tanglePressScale
import kotlin.time.Instant

/**
 * Color-block Bento Space Tiles:
 * - Hero Tile: full-span, 176 dp, full pigment fill, 18x4 dot field, tabular numeral count
 * - Compact Tile: 1 column wide, 148 dp, 9x4 dot field, tonal dark mode treatment with razor-thin edge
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
        val shape = RoundedCornerShape(22.dp)
        val interactionSource = remember { MutableInteractionSource() }

        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(176.dp)
                .tanglePressScale(interactionSource, pressedScale = 0.98f)
                .clip(shape)
                .background(pigment.fill)
                .clickable(
                    interactionSource = interactionSource,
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
                DotField(
                    itemCount = space.itemCount,
                    cols = 18,
                    rows = 4,
                    height = 42.dp,
                    activeDotColor = InkOnFill,
                    inactiveDotColor = InkOnFill.copy(alpha = 0.16f)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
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
        val shape = RoundedCornerShape(22.dp)
        val interactionSource = remember { MutableInteractionSource() }

        val bgColor = if (isDark) pigment.darkTonalBg else pigment.fill
        val titleColor = if (isDark) pigment.fill else InkOnFill
        val dotColor = if (isDark) pigment.fill else InkOnFill
        val numeralColor = if (isDark) pigment.fill else InkOnFill
        val subColor = if (isDark) TangleTheme.colors.ink2 else InkOnFill2

        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(148.dp)
                .tanglePressScale(interactionSource, pressedScale = 0.975f)
                .clip(shape)
                .background(bgColor)
                .then(
                    if (isDark) Modifier.border(0.5.dp, pigment.fill.copy(alpha = 0.18f), shape)
                    else Modifier
                )
                .clickable(
                    interactionSource = interactionSource,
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
                DotField(
                    itemCount = space.itemCount,
                    cols = 9,
                    rows = 4,
                    height = 36.dp,
                    activeDotColor = dotColor,
                    inactiveDotColor = dotColor.copy(alpha = 0.16f)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = space.name,
                            style = TangleTheme.typography.title,
                            color = titleColor,
                            maxLines = 2,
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
            metaLine = "8 items",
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
            metaLine = "12 items",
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
            metaLine = "5 items",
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
            metaLine = "14 items",
            onClick = {}
        )
    }
}
