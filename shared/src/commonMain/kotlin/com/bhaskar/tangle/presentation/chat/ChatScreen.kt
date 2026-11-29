package com.bhaskar.tangle.presentation.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.bhaskar.tangle.domain.model.GLOBAL_SPACE_NAME
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.Space
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.presentation.components.AskBar
import com.bhaskar.tangle.presentation.components.DotField
import com.bhaskar.tangle.presentation.components.DotPulse
import com.bhaskar.tangle.presentation.components.TangleIcons
import com.bhaskar.tangle.presentation.preview.MediaPreviewDialog
import com.bhaskar.tangle.presentation.theme.InkOnFill
import com.bhaskar.tangle.presentation.theme.SpacePigment
import com.bhaskar.tangle.presentation.theme.TangleTheme
import com.bhaskar.tangle.presentation.theme.dimens
import com.bhaskar.tangle.presentation.theme.tanglePressScale
import com.bhaskar.tangle.presentation.util.createClipEntry
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import tangle.shared.generated.resources.*

/**
 * Ask: Scoped & Global Chat Screen:
 * - User message: Right-aligned asymmetric pill (tonal in dark mode, Space fill in light mode)
 * - AI message: Unboxed editorial prose directly on canvas (620 dp max reading measure)
 * - Referenced Memory Cards with high-contrast dark/light Space badges
 * - Elevated AskBar with subtle gradient rim
 */
@Composable
fun ChatScreen(
    state: ChatState,
    onIntent: (ChatIntent) -> Unit,
    modifier: Modifier = Modifier,
    spaceName: String = "Space",
    pigment: SpacePigment = SpacePigment.TANGERINE,
    onItemClick: ((Item) -> Unit)? = null,
    onSpaceClick: ((SpaceId) -> Unit)? = null
) {
    val previewItem = remember(state.previewItemId, state.messages, state.referencedItems) {
        state.previewItemId?.let { id ->
            state.referencedItems.firstOrNull { it.id == id }
                ?: state.messages.asSequence().flatMap { it.attachedItems.asSequence() }.firstOrNull { it.id == id }
        }
    }
    val clipboard = LocalClipboard.current
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val isImeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val isDark = TangleTheme.colors.isDark
    val gutter = TangleTheme.dimens.spacing.screenGutter

    LaunchedEffect(state.initialPrompt) {
        state.initialPrompt?.let { prompt ->
            if (prompt.isNotBlank() && state.messages.isEmpty() && !state.isThinking) {
                onIntent(ChatIntent.SendMessage(prompt))
            }
        }
    }

    LaunchedEffect(
        state.messages.size,
        state.messages.lastOrNull()?.id,
        state.messages.lastOrNull()?.text?.length ?: 0,
        state.isThinking,
        isImeVisible
    ) {
        if (state.messages.isNotEmpty() || state.isThinking) {
            val targetIndex = (state.messages.size + (if (state.isThinking) 1 else 0) - 1).coerceAtLeast(0)
            listState.animateScrollToItem(targetIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(TangleTheme.colors.canvas)
            .imePadding()
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (state.messages.isEmpty() && !state.isThinking) {
                // --- EMPTY STATE QUICK-STARTERS ---
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = gutter, vertical = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier.widthIn(max = 460.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        DotField(
                            itemCount = 8,
                            cols = 8,
                            rows = 3,
                            height = 34.dp,
                            activeDotColor = pigment.fill,
                            inactiveDotColor = TangleTheme.colors.meterOff
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = if (state.isGlobalChat) {
                                stringResource(Res.string.chat_ask_across_format, GLOBAL_SPACE_NAME)
                            } else {
                                stringResource(Res.string.chat_ask_about_format, spaceName)
                            },
                            style = TangleTheme.typography.headline,
                            color = TangleTheme.colors.ink,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = if (state.isGlobalChat) {
                                stringResource(Res.string.chat_desc_global)
                            } else {
                                stringResource(Res.string.chat_desc_space)
                            },
                            style = TangleTheme.typography.body,
                            color = TangleTheme.colors.ink2,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 6.dp, bottom = 22.dp)
                        )

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val starters = if (state.isGlobalChat) {
                                listOf(
                                    stringResource(Res.string.chat_starter_flights),
                                    stringResource(Res.string.chat_starter_receipts),
                                    stringResource(Res.string.chat_starter_active_notes)
                                )
                            } else {
                                listOf(
                                    stringResource(Res.string.chat_starter_summarize),
                                    stringResource(Res.string.chat_starter_dates_numbers),
                                    stringResource(Res.string.chat_starter_action_items)
                                )
                            }
                            starters.forEach { prompt ->
                                val starterInteraction = remember { MutableInteractionSource() }
                                val starterShape = RoundedCornerShape(16.dp)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .tanglePressScale(starterInteraction, pressedScale = 0.98f)
                                        .clip(starterShape)
                                        .background(TangleTheme.colors.surface)
                                        .border(0.5.dp, TangleTheme.colors.hairline, starterShape)
                                        .clickable(
                                            interactionSource = starterInteraction,
                                            indication = null,
                                            onClick = { onIntent(ChatIntent.SendMessage(prompt)) }
                                        )
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = prompt,
                                        style = TangleTheme.typography.body,
                                        color = TangleTheme.colors.ink,
                                        modifier = Modifier.weight(1f).padding(end = 10.dp)
                                    )
                                    Icon(
                                        imageVector = TangleIcons.ArrowUpRight,
                                        contentDescription = null,
                                        tint = pigment.fg(isDark),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // --- CONVERSATION STREAM ---
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = gutter),
                    contentPadding = PaddingValues(top = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    items(state.messages) { message ->
                        if (message.isFromUser) {
                            val bubbleShape = RoundedCornerShape(
                                topStart = 20.dp,
                                topEnd = 20.dp,
                                bottomStart = 20.dp,
                                bottomEnd = 6.dp
                            )
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                Box(
                                    modifier = Modifier
                                        .widthIn(max = 320.dp)
                                        .clip(bubbleShape)
                                        .background(if (isDark) pigment.darkTonalBg else pigment.fill)
                                        .then(
                                            if (isDark) {
                                                Modifier.border(0.75.dp, pigment.fill.copy(alpha = 0.25f), bubbleShape)
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .padding(horizontal = 16.dp, vertical = 11.dp)
                                ) {
                                    Text(
                                        text = message.text,
                                        style = TangleTheme.typography.body,
                                        color = if (isDark) TangleTheme.colors.ink else InkOnFill
                                    )
                                }
                            }
                        } else {
                            val isLatestAssistant = message == state.messages.lastOrNull { !it.isFromUser }
                            val attached = if (message.attachedItems.isNotEmpty()) {
                                message.attachedItems
                            } else if (isLatestAssistant) {
                                state.referencedItems
                            } else {
                                emptyList()
                            }
                            var copiedRecently by remember(message.id) { mutableStateOf(false) }
                            LaunchedEffect(copiedRecently) {
                                if (copiedRecently) {
                                    delay(1600L)
                                    copiedRecently = false
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 620.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // Trace line
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(pigment.fill)
                                    )
                                    Text(
                                        text = if (state.isGlobalChat) {
                                            stringResource(Res.string.chat_grounded_trace_format, GLOBAL_SPACE_NAME)
                                        } else {
                                            stringResource(Res.string.chat_grounded_trace_format, spaceName)
                                        },
                                        style = TangleTheme.typography.caption,
                                        color = TangleTheme.colors.ink3
                                    )
                                }

                                SelectionContainer {
                                    Text(
                                        text = message.text,
                                        style = TangleTheme.typography.body,
                                        color = TangleTheme.colors.ink
                                    )
                                }

                                // Referenced Memory Cards
                                if (attached.isNotEmpty()) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = stringResource(Res.string.chat_referenced_memories),
                                            style = TangleTheme.typography.caption,
                                            color = TangleTheme.colors.ink3
                                        )
                                        LazyRow(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            contentPadding = PaddingValues(vertical = 2.dp)
                                        ) {
                                            items(attached) { refItem ->
                                                ReferencedItemCard(
                                                    item = refItem,
                                                    spacesById = state.spacesById,
                                                    onClick = {
                                                        if (onItemClick != null) {
                                                            onItemClick(refItem)
                                                        } else {
                                                            onIntent(ChatIntent.OpenPreview(refItem.id))
                                                        }
                                                    },
                                                    onSpaceClick = onSpaceClick
                                                )
                                            }
                                        }
                                    }
                                }

                                // Copy response action
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable {
                                            coroutineScope.launch {
                                                clipboard.setClipEntry(createClipEntry(message.text))
                                                copiedRecently = true
                                            }
                                        }
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = if (copiedRecently) TangleIcons.Check else TangleIcons.Copy,
                                        contentDescription = stringResource(Res.string.chat_copy_response),
                                        tint = if (copiedRecently) TangleTheme.colors.success else TangleTheme.colors.ink3,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    if (copiedRecently) {
                                        Text(
                                            text = stringResource(Res.string.btn_copied),
                                            style = TangleTheme.typography.caption,
                                            color = TangleTheme.colors.success
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (state.isThinking) {
                        item {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(vertical = 6.dp)
                            ) {
                                DotPulse(modifier = Modifier.size(18.dp))
                                Text(
                                    text = stringResource(Res.string.chat_synthesizing),
                                    style = TangleTheme.typography.caption,
                                    color = TangleTheme.colors.ink2
                                )
                            }
                        }
                    }
                }
            }
        }

        // --- ASK BAR ---
        AskBar(
            value = state.inputText,
            onValueChange = { onIntent(ChatIntent.UpdateInputText(it)) },
            onSend = {
                if (state.inputText.isNotBlank()) {
                    onIntent(ChatIntent.SendMessage(state.inputText.trim()))
                }
            },
            placeholder = if (state.isGlobalChat) {
                stringResource(Res.string.chat_ask_across_input_format, GLOBAL_SPACE_NAME)
            } else {
                stringResource(Res.string.chat_ask_about_input_format, spaceName)
            },
            modifier = Modifier
                .padding(horizontal = gutter, vertical = 10.dp)
        )
    }

    previewItem?.let { item ->
        MediaPreviewDialog(
            item = item,
            onDismiss = { onIntent(ChatIntent.DismissPreview) }
        )
    }
}

@Composable
private fun ReferencedItemCard(
    item: Item,
    spacesById: Map<String, Space>,
    onClick: () -> Unit,
    onSpaceClick: ((SpaceId) -> Unit)?,
    modifier: Modifier = Modifier
) {
    val isDark = TangleTheme.colors.isDark
    val space = item.spaceId?.let { spacesById[it.value] }
    val spaceName = space?.name ?: GLOBAL_SPACE_NAME
    val pigment = space?.let { SpacePigment.forSpace(it) }
        ?: item.spaceId?.let { SpacePigment.forSpaceId(it) }
        ?: SpacePigment.TANGERINE

    val defaultSavedMemory = stringResource(Res.string.chat_saved_memory)
    val displayTitle = remember(item, defaultSavedMemory) {
        val firstLine = item.extractedText?.lines()?.firstOrNull { it.isNotBlank() }?.trim()
        if (!firstLine.isNullOrBlank()) {
            firstLine.take(45)
        } else {
            val fileName = item.rawStoragePath.substringAfterLast('/').substringAfterLast('\\').trim()
            if (fileName.isNotBlank()) fileName.take(45) else defaultSavedMemory
        }
    }

    val displaySnippet = remember(item) {
        val text = item.extractedText?.trim()
        if (!text.isNullOrBlank()) {
            text.replace(Regex("\\s+"), " ").take(90)
        } else {
            item.contentType.name
        }
    }

    val interactionSource = remember { MutableInteractionSource() }
    val cardShape = RoundedCornerShape(16.dp)

    Box(
        modifier = modifier
            .width(204.dp)
            .tanglePressScale(interactionSource, pressedScale = 0.975f)
            .clip(cardShape)
            .background(TangleTheme.colors.surface)
            .border(0.5.dp, TangleTheme.colors.hairline, cardShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(12.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .clip(CircleShape)
                    .then(
                        if (item.spaceId != null && onSpaceClick != null) {
                            Modifier.clickable { onSpaceClick(item.spaceId) }
                        } else {
                            Modifier
                        }
                    )
                    .background(pigment.tint(isDark))
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(pigment.fill)
                )
                Text(
                    text = spaceName,
                    style = TangleTheme.typography.caption,
                    color = pigment.fg(isDark),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Text(
                text = displayTitle,
                style = TangleTheme.typography.title,
                color = TangleTheme.colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = displaySnippet,
                style = TangleTheme.typography.caption,
                color = TangleTheme.colors.ink2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Preview
@Composable
fun ChatScreenPreview() {
    val sampleMessages = listOf(
        ChatMessage("What time is my flight to San Francisco?", isFromUser = true),
        ChatMessage("Your flight NH008 departs Narita (NRT) at 17:00 on Nov 18, Terminal 1.", isFromUser = false)
    )
    TangleTheme(darkTheme = false) {
        ChatScreen(
            state = ChatState(messages = sampleMessages),
            onIntent = {},
            spaceName = "Japan Trip",
            pigment = SpacePigment.TANGERINE
        )
    }
}

@Preview
@Composable
fun ChatScreenDarkPreview() {
    val sampleMessages = listOf(
        ChatMessage("Summarize my expenses in Tokyo", isFromUser = true),
        ChatMessage("You have one receipt for ¥48,200 at Akihabara Electronics.", isFromUser = false)
    )
    TangleTheme(darkTheme = true) {
        ChatScreen(
            state = ChatState(messages = sampleMessages),
            onIntent = {},
            spaceName = "Japan Trip",
            pigment = SpacePigment.SKY
        )
    }
}

@Preview
@Composable
fun ChatScreenEmptyPreview() {
    TangleTheme(darkTheme = false) {
        ChatScreen(
            state = ChatState(messages = emptyList()),
            onIntent = {},
            spaceName = "Japan Trip",
            pigment = SpacePigment.LILAC
        )
    }
}
