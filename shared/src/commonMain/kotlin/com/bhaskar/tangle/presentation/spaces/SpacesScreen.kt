package com.bhaskar.tangle.presentation.spaces

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import tangle.shared.generated.resources.*
import com.bhaskar.tangle.presentation.theme.dimens
import com.bhaskar.tangle.domain.model.Space
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.presentation.components.CircleIconButton
import com.bhaskar.tangle.presentation.components.DotField
import com.bhaskar.tangle.presentation.components.DotPulse
import com.bhaskar.tangle.presentation.components.SpaceTile
import com.bhaskar.tangle.presentation.components.TangleIcons
import com.bhaskar.tangle.presentation.theme.SpacePigment
import com.bhaskar.tangle.presentation.theme.TangleTheme
import kotlin.time.Instant

/**
 * Spaces Screen: "Color-block Bento":
 * - Header: Display title "Spaces" + Doto numeral count + circular (＋) New Space button
 * - Bento layout:
 *   - Hero tile (2 cols, 176 dp): most recently updated Space in full pigment fill
 *   - Compact tiles (1 col, 148 dp): 8x4 dot field, tonal background in dark mode
 * - Deterministic row-by-row dot fields computed from item counts
 */
@Composable
fun SpacesScreen(
    state: SpacesState,
    onIntent: (SpacesIntent) -> Unit,
    onOpenModelDownload: () -> Unit = {},
    onOpenPeerMesh: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<Space?>(null) }
    var mergeSource by remember { mutableStateOf<Space?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(TangleTheme.colors.canvas)
    ) {
        // --- HEADER ---
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = TangleTheme.dimens.spacing.lg, vertical = TangleTheme.dimens.spacing.md),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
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
                        style = TangleTheme.typography.numeral,
                        color = TangleTheme.colors.ink2
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(TangleTheme.dimens.spacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircleIconButton(
                    icon = TangleIcons.Wifi,
                    contentDescription = stringResource(Res.string.peer_mesh_title),
                    onClick = onOpenPeerMesh
                )
                CircleIconButton(
                    icon = TangleIcons.Cpu,
                    contentDescription = stringResource(Res.string.models_title),
                    onClick = onOpenModelDownload
                )
                CircleIconButton(
                    icon = TangleIcons.Plus,
                    contentDescription = stringResource(Res.string.spaces_new_button),
                    onClick = { showCreateDialog = true }
                )
            }
        }

        // --- BODY ---
        if (state.isLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                DotPulse(modifier = Modifier.size(TangleTheme.dimens.component.buttonHeight))
            }
        } else if (state.spaces.isEmpty()) {
            // Empty state
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(TangleTheme.dimens.spacing.xxl),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(TangleTheme.dimens.spacing.md),
                    modifier = Modifier.padding(bottom = TangleTheme.dimens.spacing.xxxl)
                ) {
                    DotField(
                        itemCount = 0,
                        cols = 7,
                        rows = 5,
                        height = 60.dp,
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
                        onClick = { showCreateDialog = true },
                        shape = CircleShape
                    ) {
                        Text(stringResource(Res.string.spaces_create_first), style = TangleTheme.typography.label)
                    }
                }
            }
        } else {
            // Bento Grid
            val heroSpace = state.spaces.first()
            val remainingSpaces = state.spaces.drop(1)

            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = TangleTheme.dimens.spacing.lg,
                    end = TangleTheme.dimens.spacing.lg,
                    top = TangleTheme.dimens.spacing.sm,
                    bottom = 120.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(TangleTheme.dimens.spacing.md),
                verticalArrangement = Arrangement.spacedBy(TangleTheme.dimens.spacing.md)
            ) {
                // Hero Space: 2 columns wide (176 dp)
                item(span = { GridItemSpan(2) }, key = heroSpace.id.value) {
                    val pigment = SpacePigment.forSpace(heroSpace)
                    SpaceTile.Hero(
                        space = heroSpace,
                        pigment = pigment,
                        metaLine = stringResource(Res.string.spaces_hero_meta_format, heroSpace.itemCount),
                        onClick = { onIntent(SpacesIntent.OpenSpace(heroSpace.id)) }
                    )
                }

                // Remaining Spaces: 1 column wide (148 dp) compact bento tiles
                items(remainingSpaces, key = { it.id.value }) { space ->
                    val pigment = SpacePigment.forSpace(space)
                    SpaceTile.Compact(
                        space = space,
                        pigment = pigment,
                        metaLine = stringResource(Res.string.spaces_updated_recently),
                        onClick = { onIntent(SpacesIntent.OpenSpace(space.id)) }
                    )
                }
            }
        }
    }

    // --- CREATE DIALOG ---
    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text(stringResource(Res.string.space_create_title), style = TangleTheme.typography.title) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = { Text(stringResource(Res.string.spaces_space_name_placeholder)) },
                    singleLine = true,
                    shape = RoundedCornerShape(TangleTheme.dimens.radius.md),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onIntent(SpacesIntent.CreateSpace(name))
                        showCreateDialog = false
                    },
                    enabled = name.isNotBlank(),
                    shape = CircleShape
                ) { Text(stringResource(Res.string.space_create_confirm), style = TangleTheme.typography.label) }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text(stringResource(Res.string.btn_cancel), style = TangleTheme.typography.label) }
            }
        )
    }

    // --- RENAME DIALOG ---
    renameTarget?.let { space ->
        var newName by remember(space) { mutableStateOf(space.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(stringResource(Res.string.spaces_rename_title), style = TangleTheme.typography.title) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    shape = RoundedCornerShape(TangleTheme.dimens.radius.md),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onIntent(SpacesIntent.RenameSpace(space.id, newName))
                        renameTarget = null
                    },
                    enabled = newName.isNotBlank(),
                    shape = CircleShape
                ) { Text(stringResource(Res.string.btn_save), style = TangleTheme.typography.label) }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text(stringResource(Res.string.btn_cancel), style = TangleTheme.typography.label) }
            }
        )
    }

    // --- MERGE DIALOG ---
    mergeSource?.let { source ->
        val candidates = state.spaces.filter { it.id != source.id }
        AlertDialog(
            onDismissRequest = { mergeSource = null },
            title = { Text(stringResource(Res.string.spaces_merge_target_title, source.name), style = TangleTheme.typography.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(TangleTheme.dimens.spacing.sm)) {
                    Text(stringResource(Res.string.spaces_select_target_space), style = TangleTheme.typography.label)
                    candidates.forEach { target ->
                        Button(
                            onClick = {
                                onIntent(SpacesIntent.MergeSpace(source.id, target.id))
                                mergeSource = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(TangleTheme.dimens.radius.md)
                        ) {
                            Text(stringResource(Res.string.spaces_target_item_count_format, target.name, target.itemCount), style = TangleTheme.typography.body)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { mergeSource = null }) { Text(stringResource(Res.string.btn_cancel), style = TangleTheme.typography.label) }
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
