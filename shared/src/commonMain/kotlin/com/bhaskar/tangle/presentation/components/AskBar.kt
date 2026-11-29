package com.bhaskar.tangle.presentation.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.bhaskar.tangle.presentation.theme.TangleSpring
import com.bhaskar.tangle.presentation.theme.TangleTheme
import com.bhaskar.tangle.presentation.theme.dimens
import com.bhaskar.tangle.presentation.theme.tanglePressScale
import org.jetbrains.compose.resources.stringResource
import tangle.shared.generated.resources.Res
import tangle.shared.generated.resources.ask_bar_placeholder
import tangle.shared.generated.resources.ask_bar_send
import tangle.shared.generated.resources.ask_bar_voice_input

/**
 * Refined Ask Bar:
 * - Elevated neutral capsule with a subtle peach-to-lilac AI gradient rim
 * - High-contrast ink typography in both light and dark modes (no full-bleed rainbow glare)
 */
@Composable
fun AskBar(
    value: String,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit = {},
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    onVoiceClick: (() -> Unit)? = null,
    onSend: (() -> Unit)? = null
) {
    val defaultPlaceholder = stringResource(Res.string.ask_bar_placeholder)
    val effectivePlaceholder = placeholder ?: defaultPlaceholder
    val submitAction = onSend ?: onSubmit
    val hasText = value.isNotBlank()

    val shape = RoundedCornerShape(24.dp)
    val shadowColor = if (TangleTheme.colors.isDark) Color.Black.copy(alpha = 0.45f) else Color(0x16141417)

    val sendBg by animateColorAsState(
        targetValue = if (hasText) TangleTheme.colors.ink else TangleTheme.colors.surfaceSunken,
        animationSpec = TangleSpring.ColorSort,
        label = "askSendBg"
    )
    val sendIconTint by animateColorAsState(
        targetValue = if (hasText) TangleTheme.colors.onInk else TangleTheme.colors.ink3,
        animationSpec = TangleSpring.ColorSort,
        label = "askSendTint"
    )

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        textStyle = TangleTheme.typography.body.copy(color = TangleTheme.colors.ink),
        cursorBrush = SolidColor(TangleTheme.colors.ink),
        singleLine = false,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = {
            if (hasText) submitAction()
        }),
        modifier = modifier.fillMaxWidth(),
        decorationBox = { innerTextField ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 54.dp)
                    .shadow(elevation = 6.dp, shape = shape, ambientColor = shadowColor, spotColor = shadowColor)
                    .clip(shape)
                    .background(TangleTheme.colors.surfaceElevated)
                    .border(1.dp, TangleTheme.colors.askRimBrush, shape)
                    .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = TangleTheme.dimens.spacing.sm),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (value.isEmpty()) {
                        Text(
                            text = effectivePlaceholder,
                            style = TangleTheme.typography.body,
                            color = TangleTheme.colors.ink3
                        )
                    }
                    innerTextField()
                }

                if (onVoiceClick != null && value.isBlank()) {
                    val voiceInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .size(36.dp)
                            .tanglePressScale(voiceInteraction, pressedScale = 0.92f)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = voiceInteraction,
                                indication = null,
                                role = Role.Button,
                                onClick = onVoiceClick
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = TangleIcons.Mic,
                            contentDescription = stringResource(Res.string.ask_bar_voice_input),
                            tint = TangleTheme.colors.ink2,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                val sendInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .then(
                            if (hasText) Modifier.tanglePressScale(sendInteraction, pressedScale = 0.92f)
                            else Modifier
                        )
                        .clip(CircleShape)
                        .background(sendBg)
                        .clickable(
                            interactionSource = sendInteraction,
                            indication = null,
                            enabled = hasText,
                            role = Role.Button,
                            onClick = submitAction
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = TangleIcons.ArrowUp,
                        contentDescription = stringResource(Res.string.ask_bar_send),
                        tint = sendIconTint,
                        modifier = Modifier.size(TangleTheme.dimens.icon.sm)
                    )
                }
            }
        }
    )
}

@Preview
@Composable
fun AskBarPreview() {
    TangleTheme(darkTheme = false) {
        AskBar(
            value = "",
            onValueChange = {},
            onSubmit = {},
            placeholder = "Ask about Japan Trip…"
        )
    }
}

@Preview
@Composable
fun AskBarFilledDarkPreview() {
    TangleTheme(darkTheme = true) {
        AskBar(
            value = "What time is the flight?",
            onValueChange = {},
            onSubmit = {},
            placeholder = "Ask about Japan Trip…"
        )
    }
}

@Preview
@Composable
fun AskBarWithVoicePreview() {
    TangleTheme(darkTheme = false) {
        AskBar(
            value = "",
            onValueChange = {},
            onSubmit = {},
            onVoiceClick = {},
            placeholder = "Ask about Japan Trip…"
        )
    }
}
