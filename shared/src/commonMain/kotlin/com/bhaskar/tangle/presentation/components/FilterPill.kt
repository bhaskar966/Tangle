package com.bhaskar.tangle.presentation.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.bhaskar.tangle.presentation.theme.SpacePigment
import com.bhaskar.tangle.presentation.theme.TangleSpring
import com.bhaskar.tangle.presentation.theme.TangleTheme
import com.bhaskar.tangle.presentation.theme.tanglePressScale

/**
 * Filter Pill:
 * - Whisper-bordered capsule for category / scope filtering
 * - Selected state = solid ink capsule ("ink is action and location")
 * - Earned color: pigment dot stays visible even when selected
 */
@Composable
fun FilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    pigment: SpacePigment? = null,
    count: Int? = null
) {
    val interactionSource = remember { MutableInteractionSource() }

    val containerColor by animateColorAsState(
        targetValue = if (selected) TangleTheme.colors.ink else TangleTheme.colors.surface,
        animationSpec = TangleSpring.ColorSort,
        label = "filterPillBg"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) TangleTheme.colors.onInk else TangleTheme.colors.ink,
        animationSpec = TangleSpring.ColorSort,
        label = "filterPillText"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) Color.Transparent else TangleTheme.colors.hairline,
        animationSpec = TangleSpring.ColorSort,
        label = "filterPillBorder"
    )

    Row(
        modifier = modifier
            .height(34.dp)
            .tanglePressScale(interactionSource, pressedScale = 0.96f)
            .clip(CircleShape)
            .background(containerColor)
            .border(0.5.dp, borderColor, CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (pigment != null) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(pigment.fill)
            )
        }

        Text(
            text = label,
            style = TangleTheme.typography.label,
            color = textColor,
            maxLines = 1
        )

        if (count != null) {
            Text(
                text = count.toString(),
                style = TangleTheme.typography.caption,
                color = if (selected) textColor.copy(alpha = 0.72f) else TangleTheme.colors.ink3
            )
        }
    }
}

@Preview
@Composable
fun FilterPillPreview() {
    TangleTheme(darkTheme = false) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterPill(label = "All", selected = true, count = 23, onClick = {})
            FilterPill(label = "Unsorted", selected = false, count = 3, onClick = {})
            FilterPill(label = "Japan Trip", selected = false, pigment = SpacePigment.TANGERINE, count = 8, onClick = {})
        }
    }
}

@Preview
@Composable
fun FilterPillDarkPreview() {
    TangleTheme(darkTheme = true) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterPill(label = "All", selected = true, count = 23, onClick = {})
            FilterPill(label = "Taxes", selected = true, pigment = SpacePigment.MUSTARD, count = 12, onClick = {})
        }
    }
}
