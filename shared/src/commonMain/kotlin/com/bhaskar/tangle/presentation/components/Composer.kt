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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.bhaskar.tangle.presentation.theme.TangleSpring
import com.bhaskar.tangle.presentation.theme.TangleTheme

enum class ComposerMode {
    DROP,
    ASK
}

/**
 * Dual "Drop or Ask" Capsule:
 * - Drop Mode: Like WhatsApp Saved Messages ("Drop a note, link, receipt, or thought…")
 * - Ask Mode: 1-Tap Recall right from Home ("Ask AI across all memories…")
 * - Paperclip/attach file on left, sleek mode chips, and primary action on right.
 */
@Composable
fun Composer(
    value: String,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    onPickFile: (() -> Unit)? = null,
    onAskSubmit: ((String) -> Unit)? = null
) {
    var activeMode by remember { mutableStateOf(ComposerMode.DROP) }

    val defaultDropPlaceholder = stringResource(Res.string.composer_drop_placeholder)
    val defaultAskPlaceholder = stringResource(Res.string.composer_ask_placeholder)
    val effectivePlaceholder = placeholder ?: if (activeMode == ComposerMode.DROP) {
        defaultDropPlaceholder
    } else {
        defaultAskPlaceholder
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(TangleTheme.colors.surfaceSunken)
            .border(1.dp, TangleTheme.colors.hairline, RoundedCornerShape(20.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(TangleTheme.dimens.spacing.sm)
    ) {
        // --- TOP ROW: INPUT FIELD & ACTIONS ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Paperclip/Attach icon (in Drop mode)
            if (onPickFile != null && activeMode == ComposerMode.DROP) {
                Box(
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(TangleTheme.colors.surface)
                        .border(1.dp, TangleTheme.colors.hairline, CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Button,
                            onClick = onPickFile
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = TangleIcons.Plus,
                        contentDescription = stringResource(Res.string.composer_attach_file),
                        tint = TangleTheme.colors.ink2,
                        modifier = Modifier.size(TangleTheme.dimens.icon.sm)
                    )
                }
            }
            if (activeMode == ComposerMode.ASK) {
                Box(
                    modifier = Modifier
                        .padding(end = 10.dp)
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(TangleTheme.colors.ink)
                        .border(1.dp, TangleTheme.colors.hairline, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = TangleIcons.Search,
                        contentDescription = stringResource(Res.string.composer_ask_ai),
                        tint = TangleTheme.colors.onInk,
                        modifier = Modifier.size(TangleTheme.dimens.icon.sm)
                    )
                }
            }

            // Text input field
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

            // Primary Action Button (Send / Ask)
            AnimatedVisibility(
                visible = value.isNotBlank(),
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut()
            ) {
                Box(
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(TangleTheme.colors.ink)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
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

        // --- BOTTOM ROW: DUAL MODE SWITCH & HELPER PILLS ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Mode selector capsule
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(TangleTheme.colors.surface)
                    .border(1.dp, TangleTheme.colors.hairline, CircleShape)
                    .padding(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                // Drop mode pill
                val isDrop = activeMode == ComposerMode.DROP
                val dropBg by animateColorAsState(
                    targetValue = if (isDrop) TangleTheme.colors.ink else Color.Transparent,
                    animationSpec = TangleSpring.ColorSnappy,
                    label = "dropPillBg"
                )
                val dropColor by animateColorAsState(
                    targetValue = if (isDrop) TangleTheme.colors.onInk else TangleTheme.colors.ink2,
                    animationSpec = TangleSpring.ColorSnappy,
                    label = "dropPillColor"
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(dropBg)
                        .clickable { activeMode = ComposerMode.DROP }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(Res.string.composer_mode_drop),
                        style = TangleTheme.typography.label,
                        color = dropColor
                    )
                }

                // Ask mode pill
                val isAsk = activeMode == ComposerMode.ASK
                val askBg by animateColorAsState(
                    targetValue = if (isAsk) TangleTheme.colors.ink else Color.Transparent,
                    animationSpec = TangleSpring.ColorSnappy,
                    label = "askPillBg"
                )
                val askColor by animateColorAsState(
                    targetValue = if (isAsk) TangleTheme.colors.onInk else TangleTheme.colors.ink2,
                    animationSpec = TangleSpring.ColorSnappy,
                    label = "askPillColor"
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(askBg)
                        .clickable { activeMode = ComposerMode.ASK }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(Res.string.composer_mode_ask),
                        style = TangleTheme.typography.label,
                        color = askColor
                    )
                }
            }

            // Helper text / hint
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
