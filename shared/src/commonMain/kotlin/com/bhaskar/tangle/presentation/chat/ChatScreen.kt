package com.bhaskar.tangle.presentation.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import tangle.shared.generated.resources.*
import com.bhaskar.tangle.presentation.theme.dimens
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
import com.bhaskar.tangle.presentation.util.createClipEntry
import kotlinx.coroutines.launch

/**
 * Ask: Scoped & Global Chat Screen:
 * - User message: Right-aligned pill in Space pigment fill (InkOnFill text)
 * - AI message: Unboxed prose directly on canvas (body in ink, no bubble!)
 * - Trace line: DotPulse while thinking, or "Grounded in All Memories · on device" / "Grounded in $spaceName · on device"
 * - Referenced Memory Cards: Horizontal LazyRow below assistant message with Space badge and snippet
 * - Persistent Aurora Ask bar at bottom with microphone and send
 * - Empty state with starter prompt chips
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
    var inputText by remember { mutableStateOf("") }
    var previewItem by remember { mutableStateOf<Item?>(null) }
    val clipboard = LocalClipboard.current
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(state.initialPrompt) {
        state.initialPrompt?.let { prompt ->
            if (prompt.isNotBlank() && state.messages.isEmpty() && !state.isThinking) {
                onIntent(ChatIntent.SendMessage(prompt))
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(TangleTheme.colors.canvas)
    ) {
        if (state.messages.isEmpty() && !state.isThinking) {
            // --- EMPTY STATE QUICK-STARTERS ---
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = TangleTheme.dimens.spacing.xl)
                    .padding(bottom = 120.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                DotField(
                    itemCount = 8,
                    cols = 8,
                    rows = 3,
                    height = 36.dp,
                    activeDotColor = pigment.fill,
                    inactiveDotColor = TangleTheme.colors.meterOff
                )
                Spacer(modifier = Modifier.height(TangleTheme.dimens.spacing.md))
                Text(
                    text = if (state.isGlobalChat) {
                        stringResource(Res.string.chat_ask_across_format, GLOBAL_SPACE_NAME)
                    } else {
                        stringResource(Res.string.chat_ask_about_format, spaceName)
                    },
                    style = TangleTheme.typography.headline,
                    color = TangleTheme.colors.ink
                )
                Text(
                    text = if (state.isGlobalChat) {
                        stringResource(Res.string.chat_desc_global)
                    } else {
                        stringResource(Res.string.chat_desc_space)
                    },
                    style = TangleTheme.typography.body,
                    color = TangleTheme.colors.ink2,
                    modifier = Modifier.padding(top = TangleTheme.dimens.spacing.xs, bottom = TangleTheme.dimens.spacing.xl)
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
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(TangleTheme.dimens.radius.lg))
                                .background(TangleTheme.colors.surface)
                                .border(1.dp, TangleTheme.colors.hairline, RoundedCornerShape(TangleTheme.dimens.radius.lg))
                                .clickable {
                                    onIntent(ChatIntent.SendMessage(prompt))
                                }
                                .padding(horizontal = TangleTheme.dimens.spacing.md, vertical = 14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = prompt,
                                    style = TangleTheme.typography.body,
                                    color = TangleTheme.colors.ink
                                )
                                Text(
                                    text = "➔",
                                    style = TangleTheme.typography.label,
                                    color = pigment.deep
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // --- CONVERSATION STREAM ---
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = TangleTheme.dimens.spacing.lg),
                contentPadding = PaddingValues(top = TangleTheme.dimens.spacing.md, bottom = 140.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // Top header with Clear Chat action
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (state.isGlobalChat) "All Memories (Global AI)" else spaceName,
                            style = TangleTheme.typography.title,
                            color = TangleTheme.colors.ink
                        )
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(TangleTheme.colors.surface)
                                .border(1.dp, TangleTheme.colors.hairline, CircleShape)
                                .clickable { onIntent(ChatIntent.ClearChat) }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Clear Chat",
                                style = TangleTheme.typography.caption,
                                color = TangleTheme.colors.ink2
                            )
                        }
                    }
                }

                items(state.messages) { message ->
                    if (message.isFromUser) {
                        // User message: Right-aligned pill in Space pigment fill (InkOnFill text)
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            Box(
                                modifier = Modifier
                                    .widthIn(max = 320.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(pigment.fill)
                                    .padding(horizontal = 18.dp, vertical = TangleTheme.dimens.spacing.md)
                            ) {
                                Text(
                                    text = message.text,
                                    style = TangleTheme.typography.body,
                                    color = InkOnFill
                                )
                            }
                        }
                    } else {
                        // AI message: Unboxed prose directly on canvas (body in ink, no bubble!)
                        val isLatestAssistant = message == state.messages.lastOrNull { !it.isFromUser }
                        val attached = if (message.attachedItems.isNotEmpty()) {
                            message.attachedItems
                        } else if (isLatestAssistant) {
                            state.referencedItems
                        } else {
                            emptyList()
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(TangleTheme.dimens.spacing.sm)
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
                                    color = TangleTheme.colors.ink,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )
                            }

                            // Referenced Memory Cards (retained per message)
                            if (attached.isNotEmpty()) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = stringResource(Res.string.chat_referenced_memories),
                                        style = TangleTheme.typography.caption,
                                        color = TangleTheme.colors.ink3,
                                        modifier = Modifier.padding(start = 4.dp)
                                    )
                                    LazyRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 2.dp)
                                    ) {
                                        items(attached) { refItem ->
                                            ReferencedItemCard(
                                                item = refItem,
                                                spacesById = state.spacesById,
                                                onClick = {
                                                    if (onItemClick != null) {
                                                        onItemClick(refItem)
                                                    } else {
                                                        previewItem = refItem
                                                    }
                                                },
                                                onSpaceClick = onSpaceClick
                                            )
                                        }
                                    }
                                }
                            }

                            // Copy response button
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        coroutineScope.launch {
                                            clipboard.setClipEntry(createClipEntry(message.text))
                                        }
                                    }
                                    .padding(4.dp)
                            ) {
                                Icon(
                                    imageVector = TangleIcons.Copy,
                                    contentDescription = stringResource(Res.string.chat_copy_response),
                                    tint = TangleTheme.colors.ink3,
                                    modifier = Modifier.size(TangleTheme.dimens.icon.sm)
                                )
                            }
                        }
                    }
                }

                if (state.isThinking) {
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(TangleTheme.dimens.spacing.sm),
                            modifier = Modifier.padding(vertical = TangleTheme.dimens.spacing.sm)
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

        // --- PERSISTENT AURORA ASK BAR ANCHORED AT BOTTOM ---
        AskBar(
            value = inputText,
            onValueChange = { inputText = it },
            onSend = {
                if (inputText.isNotBlank()) {
                    onIntent(ChatIntent.SendMessage(inputText.trim()))
                    inputText = ""
                }
            },
            placeholder = if (state.isGlobalChat) {
                stringResource(Res.string.chat_ask_across_input_format, GLOBAL_SPACE_NAME)
            } else {
                stringResource(Res.string.chat_ask_about_input_format, spaceName)
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
        )
    }

    previewItem?.let { item ->
        MediaPreviewDialog(
            item = item,
            onDismiss = { previewItem = null }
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

    Box(
        modifier = modifier
            .width(200.dp)
            .clip(RoundedCornerShape(TangleTheme.dimens.radius.lg))
            .background(TangleTheme.colors.surface)
            .border(1.dp, TangleTheme.colors.hairline, RoundedCornerShape(TangleTheme.dimens.radius.lg))
            .clickable(onClick = onClick)
            .padding(TangleTheme.dimens.spacing.md)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Space pill badge
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(TangleTheme.dimens.radius.sm))
                    .then(
                        if (item.spaceId != null && onSpaceClick != null) {
                            Modifier.clickable { onSpaceClick(item.spaceId) }
                        } else {
                            Modifier
                        }
                    )
                    .background(pigment.fill.copy(alpha = 0.12f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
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
                    color = pigment.deep,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Title
            Text(
                text = displayTitle,
                style = TangleTheme.typography.title,
                color = TangleTheme.colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            // Snippet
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
