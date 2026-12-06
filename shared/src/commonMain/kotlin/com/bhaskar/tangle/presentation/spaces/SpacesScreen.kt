package com.bhaskar.tangle.presentation.spaces

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.bhaskar.tangle.domain.model.Space
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.network.PeerNetworkConstants
import com.bhaskar.tangle.presentation.components.CircleIconButton
import com.bhaskar.tangle.presentation.components.DotField
import com.bhaskar.tangle.presentation.components.DotPulse
import com.bhaskar.tangle.presentation.components.SpaceTile
import com.bhaskar.tangle.presentation.components.TangleIcons
import com.bhaskar.tangle.presentation.theme.SpacePigment
import com.bhaskar.tangle.presentation.theme.TangleTheme
import com.bhaskar.tangle.presentation.theme.dimens
import org.jetbrains.compose.resources.stringResource
import tangle.shared.generated.resources.*
import kotlin.time.Instant

/**
 * Spaces Screen: "Color-block Bento":
 * - Strict 20 dp horizontal gutter
 * - Header: Display title "Spaces" + baseline tabular count + primary ink Plus button
 * - Adaptive bento grid: Hero tile spanning full row + Compact tiles
 */
@Composable
fun SpacesScreen(
    state: SpacesState,
    onIntent: (SpacesIntent) -> Unit,
    onOpenModelDownload: () -> Unit = {},
    onOpenPeerMesh: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val renameTarget = remember(state.renameTargetId, state.spaces) {
        state.renameTargetId?.let { id -> state.spaces.firstOrNull { it.id == id } }
    }
    val mergeSource = remember(state.mergeSourceId, state.spaces) {
        state.mergeSourceId?.let { id -> state.spaces.firstOrNull { it.id == id } }
    }
    val gutter = TangleTheme.dimens.spacing.screenGutter
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(TangleTheme.colors.canvas)
    ) {
        // --- HEADER ---
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = gutter, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(Res.string.spaces_title),
                    style = TangleTheme.typography.display,
                    color = TangleTheme.colors.ink
                )
                if (state.spaces.isNotEmpty()) {
                    Text(
                        text = state.spaces.size.toString(),
                        style = TangleTheme.typography.numeralCompact,
                        color = TangleTheme.colors.ink3,
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                }
            }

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
                    onClick = onOpenModelDownload
                )
                CircleIconButton(
                    icon = TangleIcons.Plus,
                    contentDescription = stringResource(Res.string.spaces_new_button),
                    containerColor = TangleTheme.colors.ink,
                    contentColor = TangleTheme.colors.onInk,
                    borderColor = null,
                    onClick = { onIntent(SpacesIntent.OpenCreateDialog) }
                )
            }
        }

        // --- BODY ---
        if (state.isLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                DotPulse(modifier = Modifier.size(36.dp))
            }
        } else if (state.spaces.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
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
                        text = stringResource(Res.string.spaces_empty_woven_title),
                        style = TangleTheme.typography.headline,
                        color = TangleTheme.colors.ink,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = stringResource(Res.string.spaces_empty_woven_desc),
                        style = TangleTheme.typography.body,
                        color = TangleTheme.colors.ink2,
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = { onIntent(SpacesIntent.OpenCreateDialog) },
                        shape = CircleShape,
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        Text(stringResource(Res.string.spaces_create_first), style = TangleTheme.typography.label)
                    }
                }
            }
        } else {
            val heroSpace = state.spaces.first()
            val remainingSpaces = state.spaces.drop(1)

            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 164.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = gutter,
                    end = gutter,
                    top = 4.dp,
                    bottom = 112.dp + navBottom
                ),
                horizontalArrangement = Arrangement.spacedBy(TangleTheme.dimens.spacing.gridGap),
                verticalArrangement = Arrangement.spacedBy(TangleTheme.dimens.spacing.gridGap)
            ) {
                item(span = { GridItemSpan(maxLineSpan) }, key = heroSpace.id.value) {
                    val pigment = SpacePigment.forSpace(heroSpace)
                    SpaceTile.Hero(
                        space = heroSpace,
                        pigment = pigment,
                        metaLine = stringResource(Res.string.spaces_hero_meta_format, heroSpace.itemCount),
                        onClick = { onIntent(SpacesIntent.OpenSpace(heroSpace.id)) },
                        modifier = Modifier.animateItem()
                    )
                }

                items(remainingSpaces, key = { it.id.value }) { space ->
                    val pigment = SpacePigment.forSpace(space)
                    val metaLabel = if (space.itemCount == 1) "1 item" else "${space.itemCount} items"
                    SpaceTile.Compact(
                        space = space,
                        pigment = pigment,
                        metaLine = metaLabel,
                        onClick = { onIntent(SpacesIntent.OpenSpace(space.id)) },
                        modifier = Modifier.animateItem()
                    )
                }
            }
        }
    }

    // --- CREATE DIALOG ---
    if (state.showCreateDialog) {
        AlertDialog(
            onDismissRequest = { onIntent(SpacesIntent.DismissCreateDialog) },
            containerColor = TangleTheme.colors.surface,
            shape = TangleTheme.shapes.card,
            title = { Text(stringResource(Res.string.space_create_title), style = TangleTheme.typography.headline, color = TangleTheme.colors.ink) },
            text = {
                OutlinedTextField(
                    value = state.createSpaceDraft,
                    onValueChange = { onIntent(SpacesIntent.UpdateCreateDraft(it)) },
                    placeholder = { Text(stringResource(Res.string.spaces_space_name_placeholder)) },
                    singleLine = true,
                    shape = RoundedCornerShape(TangleTheme.dimens.radius.md),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onIntent(SpacesIntent.CreateSpace(state.createSpaceDraft))
                        onIntent(SpacesIntent.DismissCreateDialog)
                    },
                    enabled = state.createSpaceDraft.isNotBlank(),
                    shape = CircleShape
                ) { Text(stringResource(Res.string.space_create_confirm), style = TangleTheme.typography.label) }
            },
            dismissButton = {
                TextButton(onClick = { onIntent(SpacesIntent.DismissCreateDialog) }) {
                    Text(stringResource(Res.string.btn_cancel), style = TangleTheme.typography.label, color = TangleTheme.colors.ink2)
                }
            }
        )
    }

    // --- RENAME DIALOG ---
    renameTarget?.let { space ->
        AlertDialog(
            onDismissRequest = { onIntent(SpacesIntent.DismissRenameDialog) },
            containerColor = TangleTheme.colors.surface,
            shape = TangleTheme.shapes.card,
            title = { Text(stringResource(Res.string.spaces_rename_title), style = TangleTheme.typography.headline, color = TangleTheme.colors.ink) },
            text = {
                OutlinedTextField(
                    value = state.renameDraft,
                    onValueChange = { onIntent(SpacesIntent.UpdateRenameDraft(it)) },
                    singleLine = true,
                    shape = RoundedCornerShape(TangleTheme.dimens.radius.md),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onIntent(SpacesIntent.RenameSpace(space.id, state.renameDraft))
                        onIntent(SpacesIntent.DismissRenameDialog)
                    },
                    enabled = state.renameDraft.isNotBlank(),
                    shape = CircleShape
                ) { Text(stringResource(Res.string.btn_save), style = TangleTheme.typography.label) }
            },
            dismissButton = {
                TextButton(onClick = { onIntent(SpacesIntent.DismissRenameDialog) }) {
                    Text(stringResource(Res.string.btn_cancel), style = TangleTheme.typography.label, color = TangleTheme.colors.ink2)
                }
            }
        )
    }

    // --- MERGE DIALOG ---
    mergeSource?.let { source ->
        val candidates = state.spaces.filter { it.id != source.id }
        AlertDialog(
            onDismissRequest = { onIntent(SpacesIntent.DismissMergeDialog) },
            containerColor = TangleTheme.colors.surface,
            shape = TangleTheme.shapes.card,
            title = { Text(stringResource(Res.string.spaces_merge_target_title, source.name), style = TangleTheme.typography.headline, color = TangleTheme.colors.ink) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(TangleTheme.dimens.spacing.sm)) {
                    Text(stringResource(Res.string.spaces_select_target_space), style = TangleTheme.typography.label, color = TangleTheme.colors.ink2)
                    candidates.forEach { target ->
                        Button(
                            onClick = {
                                onIntent(SpacesIntent.MergeSpace(source.id, target.id))
                                onIntent(SpacesIntent.DismissMergeDialog)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(TangleTheme.dimens.radius.md)
                        ) {
                            Text(stringResource(Res.string.spaces_target_item_count_format, target.name, target.itemCount), style = TangleTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { onIntent(SpacesIntent.DismissMergeDialog) }) {
                    Text(stringResource(Res.string.btn_cancel), style = TangleTheme.typography.label, color = TangleTheme.colors.ink2)
                }
            }
        )
    }
}

@Preview
@Composable
fun SpacesScreenPreview() {
    val sampleSpaces = listOf(
        Space(
            id = SpaceId("sp-1"),
            name = "Japan Trip",
            createdAt = Instant.fromEpochMilliseconds(1700000000000L),
            itemCount = 8,
            isUserCreated = true
        ),
        Space(
            id = SpaceId("sp-2"),
            name = "Taxes 2026",
            createdAt = Instant.fromEpochMilliseconds(1700000000000L),
            itemCount = 12,
            isUserCreated = true
        ),
        Space(
            id = SpaceId("sp-3"),
            name = "Home",
            createdAt = Instant.fromEpochMilliseconds(1700000000000L),
            itemCount = 4,
            isUserCreated = false
        )
    )
    TangleTheme(darkTheme = false) {
        SpacesScreen(
            state = SpacesState(spaces = sampleSpaces),
            onIntent = {}
        )
    }
}

@Preview
@Composable
fun SpacesScreenDarkPreview() {
    val sampleSpaces = listOf(
        Space(
            id = SpaceId("sp-1"),
            name = "Japan Trip",
            createdAt = Instant.fromEpochMilliseconds(1700000000000L),
            itemCount = 8,
            isUserCreated = true
        ),
        Space(
            id = SpaceId("sp-2"),
            name = "Taxes 2026",
            createdAt = Instant.fromEpochMilliseconds(1700000000000L),
            itemCount = 12,
            isUserCreated = true
        )
    )
    TangleTheme(darkTheme = true) {
        SpacesScreen(
            state = SpacesState(spaces = sampleSpaces),
            onIntent = {}
        )
    }
}

@Preview
@Composable
fun SpacesScreenEmptyPreview() {
    TangleTheme(darkTheme = false) {
        SpacesScreen(
            state = SpacesState(spaces = emptyList()),
            onIntent = {}
        )
    }
}
