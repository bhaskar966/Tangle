package com.bhaskar.tangle.presentation.search

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.model.ExtractionStatus
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.Space
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.model.displayDescription
import com.bhaskar.tangle.domain.model.displayTitle
import com.bhaskar.tangle.domain.network.PeerNetworkConstants
import com.bhaskar.tangle.domain.search.SearchMatchResult
import com.bhaskar.tangle.presentation.components.CircleIconButton
import com.bhaskar.tangle.presentation.components.DotField
import com.bhaskar.tangle.presentation.components.FilterPill
import com.bhaskar.tangle.presentation.components.ItemContentThumbnail
import com.bhaskar.tangle.presentation.components.ShortcutTicket
import com.bhaskar.tangle.presentation.components.TangleIcons
import com.bhaskar.tangle.presentation.preview.MediaPreviewDialog
import com.bhaskar.tangle.presentation.theme.SpacePigment
import com.bhaskar.tangle.presentation.theme.TangleTheme
import com.bhaskar.tangle.presentation.theme.dimens
import com.bhaskar.tangle.presentation.theme.tanglePressScale
import com.bhaskar.tangle.presentation.util.createClipEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.jetbrains.compose.resources.stringResource
import tangle.shared.generated.resources.*
import kotlin.time.Instant

/**
 * Search and Recall Primary Hub:
 * - Strict 20 dp horizontal gutter
 * - Elevated 52 dp search capsule with crisp Close button
 * - Zero emojis or dingbats; vector icons and whisper hairlines throughout
 */
@Composable
fun SearchScreen(
    state: SearchState,
    onIntent: (SearchIntent) -> Unit,
    effects: Flow<SearchEffect> = emptyFlow(),
    onItemClick: (Item) -> Unit,
    onSpaceClick: (SpaceId) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPeerMesh: () -> Unit = {},
    onAskQuery: (String) -> Unit = {},
    onShowToast: (String) -> Unit = {},
    stagedDraftText: String? = null,
    onClearStagedDraft: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboard.current
    val uriHandler = LocalUriHandler.current

    LaunchedEffect(stagedDraftText) {
        if (!stagedDraftText.isNullOrBlank()) {
            onIntent(SearchIntent.StageClipboardDraft(stagedDraftText))
            onClearStagedDraft?.invoke()
        }
    }

    LaunchedEffect(effects) {
        effects.collect { effect ->
            when (effect) {
                is SearchEffect.CopyToClipboard -> {
                    clipboard.setClipEntry(createClipEntry(effect.text))
                }
                is SearchEffect.OpenUrl -> {
                    runCatching { uriHandler.openUri(effect.url) }
                }
                is SearchEffect.ShowToast -> {
                    onShowToast(effect.message)
                }
            }
        }
    }

    val query = state.query
    val selectedTypeFilter = state.selectedTypeFilter
    val quickDraftText = state.quickDraftText
    val items = state.items
    val spaces = state.spaces
    val spacesById = state.spacesById
    val filteredResults = state.filteredResults
    val filteredSpaces = state.filteredSpaces
    val priorityItems = state.priorityItems
    val previewTarget = remember(state.previewTargetId, items) {
        state.previewTargetId?.let { id -> items.firstOrNull { it.id == id } }
    }
    val gutter = TangleTheme.dimens.spacing.screenGutter
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val isDark = TangleTheme.colors.isDark

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(TangleTheme.colors.canvas)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // --- HEADER ---
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = gutter, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(Res.string.nav_search),
                    style = TangleTheme.typography.display,
                    color = TangleTheme.colors.ink
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (PeerNetworkConstants.SHOW_PEER_MESH_UI) {
                        CircleIconButton(
                            icon = TangleIcons.Wifi,
                            contentDescription = stringResource(Res.string.peer_mesh_title),
                            onClick = onOpenPeerMesh
                        )
                    }
                    CircleIconButton(
                        icon = TangleIcons.Cpu,
                        contentDescription = stringResource(Res.string.models_title),
                        onClick = onOpenSettings
                    )
                }
            }

            // --- SEARCH FIELD (52 dp) ---
            val fieldShape = RoundedCornerShape(16.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = gutter)
                    .height(52.dp)
                    .clip(fieldShape)
                    .background(TangleTheme.colors.surfaceElevated)
                    .border(0.75.dp, TangleTheme.colors.hairlineStrong, fieldShape)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = TangleIcons.Search,
                        contentDescription = stringResource(Res.string.nav_search),
                        tint = TangleTheme.colors.ink3,
                        modifier = Modifier.size(18.dp)
                    )
                    BasicTextField(
                        value = query,
                        onValueChange = { onIntent(SearchIntent.UpdateQuery(it)) },
                        textStyle = TangleTheme.typography.body.copy(color = TangleTheme.colors.ink),
                        cursorBrush = SolidColor(TangleTheme.colors.ink),
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        decorationBox = { innerTextField ->
                            if (query.isEmpty()) {
                                Text(
                                    text = stringResource(Res.string.search_input_placeholder),
                                    style = TangleTheme.typography.body,
                                    color = TangleTheme.colors.ink3
                                )
                            }
                            innerTextField()
                        }
                    )
                    if (query.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(TangleTheme.colors.surfaceSunken)
                                .clickable { onIntent(SearchIntent.UpdateQuery("")) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = TangleIcons.Close,
                                contentDescription = stringResource(Res.string.btn_cancel),
                                tint = TangleTheme.colors.ink2,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            // --- INLINE QUICK NOTE DRAFT CARD ---
            AnimatedVisibility(visible = quickDraftText.isNotBlank()) {
                val draftShape = RoundedCornerShape(20.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = gutter, vertical = 8.dp)
                        .clip(draftShape)
                        .background(TangleTheme.colors.surface)
                        .border(0.5.dp, TangleTheme.colors.hairline, draftShape)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = TangleIcons.Clipboard,
                                contentDescription = null,
                                tint = TangleTheme.colors.ink2,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "From clipboard",
                                style = TangleTheme.typography.title,
                                color = TangleTheme.colors.ink
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .clickable { onIntent(SearchIntent.DismissQuickDraft) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = TangleIcons.Close,
                                contentDescription = stringResource(Res.string.btn_close),
                                tint = TangleTheme.colors.ink3,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }

                    BasicTextField(
                        value = quickDraftText,
                        onValueChange = { onIntent(SearchIntent.UpdateQuickDraft(it)) },
                        textStyle = TangleTheme.typography.body.copy(color = TangleTheme.colors.ink),
                        cursorBrush = SolidColor(TangleTheme.colors.ink),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(TangleTheme.colors.surfaceSunken)
                            .padding(12.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(TangleTheme.colors.ink)
                                .clickable { onIntent(SearchIntent.SaveQuickDraftToInbox) }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "Save to Inbox",
                                style = TangleTheme.typography.label,
                                color = TangleTheme.colors.onInk
                            )
                        }

                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(TangleTheme.colors.surface)
                                .border(0.5.dp, TangleTheme.colors.hairlineStrong, CircleShape)
                                .clickable { onIntent(SearchIntent.SearchQuickDraftText) }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "Search this",
                                style = TangleTheme.typography.label,
                                color = TangleTheme.colors.ink
                            )
                        }
                    }
                }
            }

            // --- TYPE FILTER PILLS ---
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = gutter, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SearchTypeFilter.entries.forEach { filter ->
                    val label = when (filter) {
                        SearchTypeFilter.ALL -> stringResource(Res.string.search_filter_everything)
                        SearchTypeFilter.IMAGES -> stringResource(Res.string.search_filter_images)
                        SearchTypeFilter.PDFS -> stringResource(Res.string.search_filter_pdfs)
                        SearchTypeFilter.NOTES -> stringResource(Res.string.search_filter_notes)
                        SearchTypeFilter.RECEIPTS -> stringResource(Res.string.search_filter_receipts)
                    }
                    FilterPill(
                        label = label,
                        count = null,
                        selected = selectedTypeFilter == filter,
                        onClick = { onIntent(SearchIntent.SelectTypeFilter(filter)) }
                    )
                }
            }

            // --- BODY ---
            if (query.isBlank() && selectedTypeFilter == SearchTypeFilter.ALL) {
                if (items.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(horizontal = gutter)
                            .padding(bottom = 84.dp + navBottom),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            DotField(
                                itemCount = 0,
                                cols = 7,
                                rows = 5,
                                height = 52.dp,
                                inactiveDotColor = TangleTheme.colors.meterOff
                            )
                            Text(
                                text = "Nothing to search yet",
                                style = TangleTheme.typography.headline,
                                color = TangleTheme.colors.ink,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Items you drop in Inbox become searchable across text, receipts, and PDFs.",
                                style = TangleTheme.typography.body,
                                color = TangleTheme.colors.ink2,
                                textAlign = TextAlign.Center
                            )
                            TextButton(
                                onClick = { onIntent(SearchIntent.LoadSampleData) }
                            ) {
                                Text(
                                    text = stringResource(Res.string.inbox_load_sample_memories),
                                    style = TangleTheme.typography.label,
                                    color = TangleTheme.colors.ink
                                )
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(
                            start = gutter,
                            end = gutter,
                            top = 4.dp,
                            bottom = 112.dp + navBottom
                        ),
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        // Quick Searches
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Quick searches",
                                    style = TangleTheme.typography.title,
                                    color = TangleTheme.colors.ink,
                                    modifier = Modifier.padding(bottom = 4.dp)
                                )
                                listOf("boarding pass", "tax invoices", "passport scan", "electricity bill").forEach { suggestion ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { onIntent(SearchIntent.UpdateQuery(suggestion)) }
                                            .padding(vertical = 8.dp, horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = TangleIcons.Search,
                                            contentDescription = null,
                                            tint = TangleTheme.colors.ink3,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = suggestion,
                                            style = TangleTheme.typography.body,
                                            color = TangleTheme.colors.ink2,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Icon(
                                            imageVector = TangleIcons.ChevronRight,
                                            contentDescription = null,
                                            tint = TangleTheme.colors.ink3,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Active Spaces Strip
                        if (spaces.isNotEmpty()) {
                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        text = "Spaces",
                                        style = TangleTheme.typography.title,
                                        color = TangleTheme.colors.ink
                                    )
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        items(spaces, key = { it.id.value }) { sp ->
                                            val pigment = SpacePigment.forSpace(sp)
                                            val interactionSource = remember { MutableInteractionSource() }
                                            Row(
                                                modifier = Modifier
                                                    .tanglePressScale(interactionSource, pressedScale = 0.96f)
                                                    .clip(CircleShape)
                                                    .background(TangleTheme.colors.surface)
                                                    .border(0.5.dp, TangleTheme.colors.hairline, CircleShape)
                                                    .clickable(
                                                        interactionSource = interactionSource,
                                                        indication = null,
                                                        onClick = { onSpaceClick(sp.id) }
                                                    )
                                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(7.dp)
                                                        .clip(CircleShape)
                                                        .background(pigment.fill)
                                                )
                                                Text(
                                                    text = sp.name,
                                                    style = TangleTheme.typography.label,
                                                    color = TangleTheme.colors.ink
                                                )
                                                Text(
                                                    text = sp.itemCount.toString(),
                                                    style = TangleTheme.typography.caption,
                                                    color = TangleTheme.colors.ink3
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Priority Spotlight
                        if (priorityItems.isNotEmpty()) {
                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = TangleIcons.Zap,
                                                contentDescription = null,
                                                tint = TangleTheme.colors.ink,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "Priority spotlight",
                                                style = TangleTheme.typography.title,
                                                color = TangleTheme.colors.ink
                                            )
                                        }
                                        Text(
                                            text = "${priorityItems.size} actionable",
                                            style = TangleTheme.typography.caption,
                                            color = TangleTheme.colors.ink3
                                        )
                                    }

                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        priorityItems.forEach { priorityItem ->
                                            val item = priorityItem.item
                                            val space = item.spaceId?.let { spacesById[it] }
                                            val pigment = space?.let { SpacePigment.forSpace(it) }
                                            val cardInteraction = remember { MutableInteractionSource() }
                                            val cardShape = RoundedCornerShape(20.dp)

                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .tanglePressScale(cardInteraction, pressedScale = 0.98f)
                                                    .clip(cardShape)
                                                    .background(TangleTheme.colors.surface)
                                                    .border(0.5.dp, TangleTheme.colors.hairline, cardShape)
                                                    .clickable(
                                                        interactionSource = cardInteraction,
                                                        indication = null,
                                                        onClick = { onIntent(SearchIntent.OpenPreview(item.id)) }
                                                    )
                                                    .padding(14.dp),
                                                verticalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(CircleShape)
                                                            .background(TangleTheme.colors.surfaceSunken)
                                                            .padding(horizontal = 9.dp, vertical = 3.dp)
                                                    ) {
                                                        Text(
                                                            text = priorityItem.reasonLabel,
                                                            style = TangleTheme.typography.caption,
                                                            color = TangleTheme.colors.ink2
                                                        )
                                                    }

                                                    if (space != null && pigment != null) {
                                                        Row(
                                                            modifier = Modifier
                                                                .clip(CircleShape)
                                                                .clickable { onSpaceClick(space.id) }
                                                                .background(pigment.tint(isDark))
                                                                .padding(horizontal = 8.dp, vertical = 3.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                        ) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(6.dp)
                                                                    .clip(CircleShape)
                                                                    .background(pigment.fill)
                                                            )
                                                            Text(
                                                                text = space.name,
                                                                style = TangleTheme.typography.caption,
                                                                color = pigment.fg(isDark)
                                                            )
                                                        }
                                                    }
                                                }

                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    ItemContentThumbnail(
                                                        item = item,
                                                        height = 68.dp,
                                                        cornerRadius = 10.dp,
                                                        showOverlayBadges = false,
                                                        modifier = Modifier.width(84.dp)
                                                    )

                                                    Column(
                                                        modifier = Modifier.weight(1f),
                                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        Text(
                                                            text = item.displayTitle,
                                                            style = TangleTheme.typography.title,
                                                            color = TangleTheme.colors.ink,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = item.displayDescription,
                                                            style = TangleTheme.typography.bodySmall,
                                                            color = TangleTheme.colors.ink2,
                                                            maxLines = 2,
                                                            minLines = 2,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }

                                                if (priorityItem.primaryAction != null) {
                                                    val action = priorityItem.primaryAction
                                                    ShortcutTicket(
                                                        action = action,
                                                        onClick = { onIntent(SearchIntent.ExecuteShortcutAction(action)) }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (filteredResults.isEmpty() && filteredSpaces.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = gutter)
                        .padding(bottom = 84.dp + navBottom),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(Res.string.search_no_results_title),
                            style = TangleTheme.typography.headline,
                            color = TangleTheme.colors.ink
                        )
                        Text(
                            text = stringResource(Res.string.search_no_results_desc),
                            style = TangleTheme.typography.body,
                            color = TangleTheme.colors.ink2,
                            textAlign = TextAlign.Center
                        )
                        Row(
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .clip(CircleShape)
                                .background(TangleTheme.colors.ink)
                                .clickable { onAskQuery(query) }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (query.isNotBlank()) "Ask about \"$query\"" else "Ask Tangle instead",
                                style = TangleTheme.typography.label,
                                color = TangleTheme.colors.onInk
                            )
                            Icon(
                                imageVector = TangleIcons.ArrowUpRight,
                                contentDescription = null,
                                tint = TangleTheme.colors.onInk,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(
                        start = gutter,
                        end = gutter,
                        top = 4.dp,
                        bottom = 112.dp + navBottom
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (filteredResults.isNotEmpty()) {
                        item(key = "header:items") {
                            Text(
                                text = "Items · ${filteredResults.size}",
                                style = TangleTheme.typography.title,
                                color = TangleTheme.colors.ink,
                                modifier = Modifier.padding(bottom = 2.dp)
                            )
                        }

                        items(
                            items = filteredResults,
                            key = { "item:${it.item.id.value}" },
                            contentType = { it.item.contentType }
                        ) { matchResult ->
                            val item = matchResult.item
                            val space = item.spaceId?.let { spacesById[it] }
                            val pigment = space?.let { SpacePigment.forSpace(it) }
                            val rowInteraction = remember { MutableInteractionSource() }
                            val rowShape = RoundedCornerShape(18.dp)

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .tanglePressScale(rowInteraction, pressedScale = 0.98f)
                                    .clip(rowShape)
                                    .background(TangleTheme.colors.surface)
                                    .border(0.5.dp, TangleTheme.colors.hairline, rowShape)
                                    .clickable(
                                        interactionSource = rowInteraction,
                                        indication = null,
                                        onClick = { onIntent(SearchIntent.OpenPreview(item.id)) }
                                    )
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                ItemContentThumbnail(
                                    item = item,
                                    height = 68.dp,
                                    cornerRadius = 10.dp,
                                    showOverlayBadges = false,
                                    modifier = Modifier.width(84.dp)
                                )

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = item.displayTitle,
                                            style = TangleTheme.typography.title,
                                            color = TangleTheme.colors.ink,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )

                                        Spacer(modifier = Modifier.size(8.dp))

                                        if (space != null && pigment != null) {
                                            Row(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .clickable { onSpaceClick(space.id) }
                                                    .background(pigment.tint(isDark))
                                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(6.dp)
                                                        .clip(CircleShape)
                                                        .background(pigment.fill)
                                                )
                                                Text(
                                                    text = space.name,
                                                    style = TangleTheme.typography.caption,
                                                    color = pigment.fg(isDark),
                                                    maxLines = 1
                                                )
                                            }
                                        } else {
                                            Text(
                                                text = "Unsorted",
                                                style = TangleTheme.typography.caption,
                                                color = TangleTheme.colors.ink3
                                            )
                                        }
                                    }

                                    val descriptionText = matchResult.formatSnippet(query)

                                    Text(
                                        text = descriptionText,
                                        style = TangleTheme.typography.bodySmall,
                                        color = TangleTheme.colors.ink2,
                                        maxLines = 2,
                                        minLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    if (filteredSpaces.isNotEmpty()) {
                        item(key = "header:spaces") {
                            Text(
                                text = "Spaces · ${filteredSpaces.size}",
                                style = TangleTheme.typography.title,
                                color = TangleTheme.colors.ink,
                                modifier = Modifier.padding(
                                    top = if (filteredResults.isNotEmpty()) 10.dp else 0.dp,
                                    bottom = 2.dp
                                )
                            )
                        }

                        items(
                            items = filteredSpaces,
                            key = { "space:${it.space.id.value}" }
                        ) { spaceMatch ->
                            val space = spaceMatch.space
                            val pigment = SpacePigment.forSpace(space)
                            val rowInteraction = remember { MutableInteractionSource() }
                            val rowShape = RoundedCornerShape(18.dp)
                            val countLabel = if (space.itemCount == 1) "1 item" else "${space.itemCount} items"

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .tanglePressScale(rowInteraction, pressedScale = 0.98f)
                                    .clip(rowShape)
                                    .background(TangleTheme.colors.surface)
                                    .border(0.5.dp, TangleTheme.colors.hairline, rowShape)
                                    .clickable(
                                        interactionSource = rowInteraction,
                                        indication = null,
                                        onClick = { onSpaceClick(space.id) }
                                    )
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(pigment.tint(isDark)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(pigment.fill)
                                    )
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = space.name,
                                        style = TangleTheme.typography.title,
                                        color = TangleTheme.colors.ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = countLabel,
                                        style = TangleTheme.typography.caption,
                                        color = TangleTheme.colors.ink2
                                    )
                                }

                                Icon(
                                    imageVector = TangleIcons.ChevronRight,
                                    contentDescription = null,
                                    tint = TangleTheme.colors.ink3,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    previewTarget?.let { item ->
        MediaPreviewDialog(
            item = item,
            onDismiss = { onIntent(SearchIntent.DismissPreview) }
        )
    }
}

@Preview
@Composable
fun SearchScreenPreview() {
    val sampleSpaces = listOf(
        Space(
            id = SpaceId("sp-1"),
            name = "Japan Trip",
            createdAt = Instant.fromEpochMilliseconds(1700000000000L),
            itemCount = 8,
            isUserCreated = true
        )
    )
    val sampleItems = listOf(
        Item(
            id = ItemId("item-1"),
            contentType = ContentType.PDF,
            rawStoragePath = "",
            extractedText = "BOARDING PASS NH008 Tokyo Narita to SFO PNR: KC2027X",
            extractionStatus = ExtractionStatus.SUCCESS,
            capturedAt = Instant.fromEpochMilliseconds(1700000000000L),
            spaceId = SpaceId("sp-1"),
            clusterExplanation = null
        ),
        Item(
            id = ItemId("item-2"),
            contentType = ContentType.TEXT,
            rawStoragePath = "",
            extractedText = "Receipt ¥48,200 Akihabara Electronics tax-free",
            extractionStatus = ExtractionStatus.SUCCESS,
            capturedAt = Instant.fromEpochMilliseconds(1700000000000L),
            spaceId = SpaceId("sp-1"),
            clusterExplanation = null
        )
    )
    val spacesById = sampleSpaces.associateBy { it.id }

    TangleTheme(darkTheme = false) {
        SearchScreen(
            state = SearchState(
                items = sampleItems,
                spaces = sampleSpaces,
                spacesById = spacesById,
                priorityItems = emptyList(),
                isLoading = false
            ),
            onIntent = {},
            onItemClick = {},
            onSpaceClick = {},
            onOpenSettings = {}
        )
    }
}

@Preview
@Composable
fun SearchScreenDarkPreview() {
    val sampleSpace = Space(
        id = SpaceId("sp-1"),
        name = "Tokyo Trip",
        createdAt = Instant.fromEpochMilliseconds(1700000000000L),
        itemCount = 4,
        isUserCreated = true
    )
    val sampleItem = Item(
        id = ItemId("item-1"),
        contentType = ContentType.PDF,
        rawStoragePath = "/storage/flight.pdf",
        extractedText = "BOARDING PASS NH008 Tokyo Narita to SFO",
        extractionStatus = ExtractionStatus.SUCCESS,
        capturedAt = Instant.fromEpochMilliseconds(1700000000000L),
        spaceId = sampleSpace.id,
        clusterExplanation = null
    )
    TangleTheme(darkTheme = true) {
        SearchScreen(
            state = SearchState(
                items = listOf(sampleItem),
                spaces = listOf(sampleSpace),
                spacesById = mapOf(sampleSpace.id to sampleSpace),
                priorityItems = emptyList(),
                isLoading = false
            ),
            onIntent = {},
            onItemClick = {},
            onSpaceClick = {},
            onOpenSettings = {}
        )
    }
}

@Preview
@Composable
fun SearchScreenActiveQueryPreview() {
    val sampleSpace = Space(
        id = SpaceId("sp-1"),
        name = "Tokyo Trip",
        createdAt = Instant.fromEpochMilliseconds(1700000000000L),
        itemCount = 4,
        isUserCreated = true
    )
    val sampleItem = Item(
        id = ItemId("item-1"),
        contentType = ContentType.PDF,
        rawStoragePath = "/storage/boarding_pass.pdf",
        extractedText = "BOARDING PASS NH008 Tokyo Narita to SFO PNR: KC2027X",
        extractionStatus = ExtractionStatus.SUCCESS,
        capturedAt = Instant.fromEpochMilliseconds(1700000000000L),
        spaceId = sampleSpace.id,
        clusterExplanation = null
    )
    val matchResult = SearchMatchResult(
        item = sampleItem,
        score = 100,
        matchedFieldLabel = "File",
        matchedSnippet = "boarding_pass.pdf · NH008 Tokyo Narita"
    )
    TangleTheme(darkTheme = false) {
        SearchScreen(
            state = SearchState(
                items = listOf(sampleItem),
                spaces = listOf(sampleSpace),
                spacesById = mapOf(sampleSpace.id to sampleSpace),
                query = "Tokyo",
                filteredResults = listOf(matchResult),
                priorityItems = emptyList(),
                isLoading = false
            ),
            onIntent = {},
            onItemClick = {},
            onSpaceClick = {},
            onOpenSettings = {}
        )
    }
}

@Preview
@Composable
fun SearchScreenEmptyPreview() {
    TangleTheme(darkTheme = false) {
        SearchScreen(
            state = SearchState(
                items = emptyList(),
                spaces = emptyList(),
                spacesById = emptyMap(),
                priorityItems = emptyList(),
                isLoading = false
            ),
            onIntent = {},
            onItemClick = {},
            onSpaceClick = {},
            onOpenSettings = {}
        )
    }
}
