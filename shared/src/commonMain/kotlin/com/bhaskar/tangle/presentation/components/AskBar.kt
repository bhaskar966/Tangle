package com.bhaskar.tangle.presentation.components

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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import tangle.shared.generated.resources.*
import com.bhaskar.tangle.presentation.theme.dimens
import com.bhaskar.tangle.presentation.theme.AuroraBrush
import com.bhaskar.tangle.presentation.theme.AuroraInk
import com.bhaskar.tangle.presentation.theme.AuroraInkSecondary
import com.bhaskar.tangle.presentation.theme.TangleTheme

/**
 * Aurora Ask Bar:
 * - The single aurora gradient (peach -> lilac) representing AI interaction
 * - Text and icons are fixed dark ink (#16161A) in both light and dark themes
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
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        textStyle = TangleTheme.typography.body.copy(color = AuroraInk),
        cursorBrush = SolidColor(AuroraInk),
        singleLine = false,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = {
            if (value.isNotBlank()) submitAction()
        }),
        modifier = modifier.fillMaxWidth(),
        decorationBox = { innerTextField ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(AuroraBrush)
                    .border(1.dp, Color(0x3316161A), RoundedCornerShape(20.dp))
                    .padding(horizontal = TangleTheme.dimens.spacing.md, vertical = TangleTheme.dimens.spacing.sm),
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
                            style = TangleTheme.typography.body.copy(color = AuroraInkSecondary)
                        )
                    }
                    innerTextField()
                }

                if (onVoiceClick != null && value.isBlank()) {
                    Box(
                        modifier = Modifier
                            .padding(end = TangleTheme.dimens.spacing.sm)
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Button,
                                onClick = onVoiceClick
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = TangleIcons.Mic,
                            contentDescription = stringResource(Res.string.ask_bar_voice_input),
                            tint = AuroraInk,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(AuroraInk)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            enabled = value.isNotBlank(),
                            role = Role.Button,
                            onClick = submitAction
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = TangleIcons.ArrowUp,
                        contentDescription = stringResource(Res.string.ask_bar_send),
                        tint = Color(0xFFF1F0EC),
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
