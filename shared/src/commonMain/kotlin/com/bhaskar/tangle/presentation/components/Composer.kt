package com.bhaskar.tangle.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import tangle.shared.generated.resources.composer_across_all_memories
import tangle.shared.generated.resources.composer_ask_ai
import tangle.shared.generated.resources.composer_ask_placeholder
import tangle.shared.generated.resources.composer_attach_file
import tangle.shared.generated.resources.composer_drop_placeholder
import tangle.shared.generated.resources.composer_mode_ask
import tangle.shared.generated.resources.composer_mode_drop
import tangle.shared.generated.resources.composer_save_note
import tangle.shared.generated.resources.composer_saved_instantly

enum class ComposerMode {
    DROP,
    ASK
}

/**
 * Dual "Drop or Ask" Capsule:
 * - Elevated paper card with whisper hairline and soft shadow
 * - Drop Mode: instant capture with paperclip attach action
 * - Ask Mode: 1-tap recall across all saved memories
 */
@Composable
fun Composer(
    value: String,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
    activeMode: ComposerMode = ComposerMode.DROP,
    onModeChange: (ComposerMode) -> Unit = {},
    placeholder: String? = null,
    onPickFile: (() -> Unit)? = null,
    onAskSubmit: ((String) -> Unit)? = null
) {

    val defaultDropPlaceholder = stringResource(Res.string.composer_drop_placeholder)
    val defaultAskPlaceholder = stringResource(Res.string.composer_ask_placeholder)
    val effectivePlaceholder = placeholder ?: if (activeMode == ComposerMode.DROP) {
        defaultDropPlaceholder
    } else {
        defaultAskPlaceholder
    }

    val shape = RoundedCornerShape(22.dp)
    val shadowColor = if (TangleTheme.colors.isDark) Color.Black.copy(alpha = 0.35f) else Color(0x12141417)
    val borderBrush = if (activeMode == ComposerMode.ASK) {
        TangleTheme.colors.askRimBrush
    } else {
        SolidColor(TangleTheme.colors.hairline)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(elevation = 2.dp, shape = shape, ambientColor = shadowColor, spotColor = shadowColor)
            .clip(shape)
            .background(TangleTheme.colors.surface)
            .border(if (activeMode == ComposerMode.ASK) 1.dp else 0.5.dp, borderBrush, shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // --- TOP ROW: INPUT FIELD & ACTIONS ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onPickFile != null && activeMode == ComposerMode.DROP) {
                val attachInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .padding(end = 10.dp)
                        .size(34.dp)
                        .tanglePressScale(attachInteraction, pressedScale = 0.92f)
                        .clip(CircleShape)
                        .background(TangleTheme.colors.surfaceSunken)
                        .clickable(
                            interactionSource = attachInteraction,
                            indication = null,
                            role = Role.Button,
                            onClick = onPickFile
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = TangleIcons.Paperclip,
                        contentDescription = stringResource(Res.string.composer_attach_file),
                        tint = TangleTheme.colors.ink2,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            if (activeMode == ComposerMode.ASK) {
                Box(
                    modifier = Modifier
                        .padding(end = 10.dp)
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(TangleTheme.colors.surfaceSunken),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = TangleIcons.Ask,
                        contentDescription = stringResource(Res.string.composer_ask_ai),
                        tint = TangleTheme.colors.ink,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (value.isEmpty()) {
                    Text(
                        text = effectivePlaceholder,
                        style = TangleTheme.typography.body,
                        color = TangleTheme.colors.ink3
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    textStyle = TangleTheme.typography.body.copy(color = TangleTheme.colors.ink),
                    cursorBrush = SolidColor(TangleTheme.colors.ink),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        if (value.isNotBlank()) {
                            if (activeMode == ComposerMode.ASK && onAskSubmit != null) {
                                onAskSubmit(value)
                            } else {
                                onSubmit()
                            }
                        }
                    }),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            AnimatedVisibility(
                visible = value.isNotBlank(),
                enter = fadeIn() + scaleIn(initialScale = 0.85f),
                exit = fadeOut() + scaleOut(targetScale = 0.85f)
            ) {
                val sendInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .size(34.dp)
                        .tanglePressScale(sendInteraction, pressedScale = 0.92f)
                        .clip(CircleShape)
                        .background(TangleTheme.colors.ink)
                        .clickable(
                            interactionSource = sendInteraction,
                            indication = null,
                            role = Role.Button,
                            onClick = {
                                if (activeMode == ComposerMode.ASK && onAskSubmit != null) {
                                    onAskSubmit(value)
                                } else {
                                    onSubmit()
                                }
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = TangleIcons.ArrowUp,
                        contentDescription = if (activeMode == ComposerMode.ASK) {
                            stringResource(Res.string.composer_ask_ai)
                        } else {
                            stringResource(Res.string.composer_save_note)
                        },
                        tint = TangleTheme.colors.onInk,
                        modifier = Modifier.size(TangleTheme.dimens.icon.sm)
                    )
                }
            }
        }

        // --- BOTTOM ROW: SEGMENTED MODE SWITCH & QUIET HINT ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(TangleTheme.colors.surfaceSunken)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                ComposerModePill(
                    label = stringResource(Res.string.composer_mode_drop),
                    selected = activeMode == ComposerMode.DROP,
                    onClick = { onModeChange(ComposerMode.DROP) }
                )
                ComposerModePill(
                    label = stringResource(Res.string.composer_mode_ask),
                    selected = activeMode == ComposerMode.ASK,
                    onClick = { onModeChange(ComposerMode.ASK) }
                )
            }

            Text(
                text = if (activeMode == ComposerMode.DROP) {
                    stringResource(Res.string.composer_saved_instantly)
                } else {
                    stringResource(Res.string.composer_across_all_memories)
                },
                style = TangleTheme.typography.caption,
                color = TangleTheme.colors.ink3
            )
        }
    }
}

@Composable
private fun ComposerModePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val bg by animateColorAsState(
        targetValue = if (selected) TangleTheme.colors.ink else Color.Transparent,
        animationSpec = TangleSpring.ColorSort,
        label = "modePillBg"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) TangleTheme.colors.onInk else TangleTheme.colors.ink2,
        animationSpec = TangleSpring.ColorSort,
        label = "modePillColor"
    )

    Box(
        modifier = Modifier
            .tanglePressScale(interactionSource, pressedScale = 0.95f)
            .clip(CircleShape)
            .background(bg)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = TangleTheme.typography.label,
            color = textColor
        )
    }
}

@Preview
@Composable
fun ComposerEmptyPreview() {
    TangleTheme(darkTheme = false) {
        Composer(
            value = "",
            onValueChange = {},
            onSubmit = {}
        )
    }
}

@Preview
@Composable
fun ComposerFilledPreview() {
    TangleTheme(darkTheme = true) {
        Composer(
            value = "Hotel reservation at Krakow Grand Hotel",
            onValueChange = {},
            onSubmit = {}
        )
    }
}

@Preview
@Composable
fun ComposerWithFileAttachmentPreview() {
    TangleTheme(darkTheme = false) {
        Composer(
            value = "",
            onValueChange = {},
            onSubmit = {},
            onPickFile = {}
        )
    }
}
