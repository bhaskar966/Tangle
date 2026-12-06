package com.bhaskar.tangle.presentation.models

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.bhaskar.tangle.domain.inference.InferenceBackend
import com.bhaskar.tangle.domain.inference.ModelDownloadState
import com.bhaskar.tangle.domain.inference.ModelStatus
import com.bhaskar.tangle.domain.network.PeerNetworkController
import com.bhaskar.tangle.domain.network.PeerNetworkState
import com.bhaskar.tangle.domain.network.PeerNodeInfo
import com.bhaskar.tangle.presentation.components.CircleIconButton
import com.bhaskar.tangle.presentation.components.DotMeter
import com.bhaskar.tangle.presentation.components.TangleIcons
import com.bhaskar.tangle.presentation.theme.TangleSpring
import com.bhaskar.tangle.presentation.theme.TangleTheme
import com.bhaskar.tangle.presentation.theme.dimens
import org.jetbrains.compose.resources.stringResource
import tangle.shared.generated.resources.*

/**
 * On-Device AI Models Bottom Sheet.
 * Unified 28 dp sheet chrome, DotMeter progress bars, whisper hairlines.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelSettingsSheet(
    status: ModelStatus,
    onDownloadReasoning: (String) -> Unit,
    onDeleteReasoning: () -> Unit,
    onDownloadAction: (String) -> Unit,
    onDeleteAction: () -> Unit,
    onDownloadEmbedding: (String) -> Unit,
    onDeleteEmbedding: () -> Unit,
    onDismiss: () -> Unit,
    preferredBackend: InferenceBackend = InferenceBackend.GPU,
    activeHardwareBackend: InferenceBackend? = null,
    onSelectBackend: (InferenceBackend) -> Unit = {},
    reasoningUrl: String = ModelStatus.DEFAULT_LLM_URL,
    onReasoningUrlChange: (String) -> Unit = {},
    actionUrl: String = ModelStatus.DEFAULT_ACTION_URL,
    onActionUrlChange: (String) -> Unit = {},
    embeddingUrl: String = ModelStatus.DEFAULT_EMBEDDING_URL,
    onEmbeddingUrlChange: (String) -> Unit = {},
    showCustomReasoningUrl: Boolean = false,
    onToggleCustomReasoningUrl: () -> Unit = {},
    showCustomActionUrl: Boolean = false,
    onToggleCustomActionUrl: () -> Unit = {},
    showCustomEmbeddingUrl: Boolean = false,
    onToggleCustomEmbeddingUrl: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = TangleTheme.colors.surface,
        contentColor = TangleTheme.colors.ink,
        scrimColor = if (TangleTheme.colors.isDark) Color(0x99000000) else Color(0x66141417),
        dragHandle = { BottomSheetDefaults.DragHandle(color = TangleTheme.colors.hairlineStrong) },
        modifier = modifier
    ) {
        ModelSettingsSheetContent(
            status = status,
            onDownloadReasoning = onDownloadReasoning,
            onDeleteReasoning = onDeleteReasoning,
            onDownloadAction = onDownloadAction,
            onDeleteAction = onDeleteAction,
            onDownloadEmbedding = onDownloadEmbedding,
            onDeleteEmbedding = onDeleteEmbedding,
            onDismiss = onDismiss,
            preferredBackend = preferredBackend,
            activeHardwareBackend = activeHardwareBackend,
            onSelectBackend = onSelectBackend,
            reasoningUrl = reasoningUrl,
            onReasoningUrlChange = onReasoningUrlChange,
            actionUrl = actionUrl,
            onActionUrlChange = onActionUrlChange,
            embeddingUrl = embeddingUrl,
            onEmbeddingUrlChange = onEmbeddingUrlChange,
            showCustomReasoningUrl = showCustomReasoningUrl,
            onToggleCustomReasoningUrl = onToggleCustomReasoningUrl,
            showCustomActionUrl = showCustomActionUrl,
            onToggleCustomActionUrl = onToggleCustomActionUrl,
            showCustomEmbeddingUrl = showCustomEmbeddingUrl,
            onToggleCustomEmbeddingUrl = onToggleCustomEmbeddingUrl
        )
    }
}

@Composable
fun ModelSettingsSheetContent(
    status: ModelStatus,
    onDownloadReasoning: (String) -> Unit,
    onDeleteReasoning: () -> Unit,
    onDownloadAction: (String) -> Unit,
    onDeleteAction: () -> Unit,
    onDownloadEmbedding: (String) -> Unit,
    onDeleteEmbedding: () -> Unit,
    onDismiss: () -> Unit,
    preferredBackend: InferenceBackend = InferenceBackend.GPU,
    activeHardwareBackend: InferenceBackend? = null,
    onSelectBackend: (InferenceBackend) -> Unit = {},
    reasoningUrl: String = ModelStatus.DEFAULT_LLM_URL,
    onReasoningUrlChange: (String) -> Unit = {},
    actionUrl: String = ModelStatus.DEFAULT_ACTION_URL,
    onActionUrlChange: (String) -> Unit = {},
    embeddingUrl: String = ModelStatus.DEFAULT_EMBEDDING_URL,
    onEmbeddingUrlChange: (String) -> Unit = {},
    showCustomReasoningUrl: Boolean = false,
    onToggleCustomReasoningUrl: () -> Unit = {},
    showCustomActionUrl: Boolean = false,
    onToggleCustomActionUrl: () -> Unit = {},
    showCustomEmbeddingUrl: Boolean = false,
    onToggleCustomEmbeddingUrl: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val gutter = TangleTheme.dimens.spacing.screenGutter

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = gutter)
            .navigationBarsPadding()
            .padding(bottom = 20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = stringResource(Res.string.models_title),
                    style = TangleTheme.typography.headline,
                    color = TangleTheme.colors.ink
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(Res.string.models_subtitle),
                    style = TangleTheme.typography.caption,
                    color = TangleTheme.colors.ink2
                )
            }
            CircleIconButton(
                icon = TangleIcons.Close,
                contentDescription = stringResource(Res.string.btn_close),
                size = 36.dp,
                iconSize = 16.dp,
                containerColor = TangleTheme.colors.surfaceSunken,
                borderColor = null,
                onClick = onDismiss
            )
        }

        HorizontalDivider(
            thickness = 0.5.dp,
            color = TangleTheme.colors.hairline,
            modifier = Modifier.padding(vertical = 12.dp)
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (status.modelsDirectory.isNotBlank()) {
                val pathShape = RoundedCornerShape(12.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(pathShape)
                        .background(TangleTheme.colors.surfaceSunken)
                        .padding(12.dp)
                ) {
                    Text(
                        text = stringResource(Res.string.models_storage_path_format, status.modelsDirectory),
                        style = TangleTheme.typography.diag,
                        color = TangleTheme.colors.ink2,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            InferenceBackendSelectorCard(
                preferredBackend = preferredBackend,
                activeHardwareBackend = activeHardwareBackend,
                onSelectBackend = onSelectBackend
            )

            ModelRoleCard(
                title = stringResource(Res.string.model_reasoning_title),
                subtitle = ModelStatus.DEFAULT_LLM_FILE,
                state = status.reasoningState,
                progressPct = status.reasoningProgressPct,
                url = reasoningUrl,
                onUrlChange = onReasoningUrlChange,
                urlLabel = stringResource(Res.string.model_reasoning_label),
                downloadLabel = stringResource(Res.string.model_download_reasoning),
                reDownloadLabel = stringResource(Res.string.model_re_download),
                onDownload = { onDownloadReasoning(reasoningUrl.trim()) },
                onDelete = onDeleteReasoning,
                primaryButton = true,
                showCustomUrl = showCustomReasoningUrl,
                onToggleCustomUrl = onToggleCustomReasoningUrl
            )

            ModelRoleCard(
                title = stringResource(Res.string.model_action_title),
                subtitle = ModelStatus.DEFAULT_ACTION_FILE,
                state = status.actionState,
                progressPct = status.actionProgressPct,
                url = actionUrl,
                onUrlChange = onActionUrlChange,
                urlLabel = stringResource(Res.string.model_action_label),
                downloadLabel = stringResource(Res.string.model_download_action),
                reDownloadLabel = stringResource(Res.string.model_re_download),
                onDownload = { onDownloadAction(actionUrl.trim()) },
                onDelete = onDeleteAction,
                primaryButton = false,
                showCustomUrl = showCustomActionUrl,
                onToggleCustomUrl = onToggleCustomActionUrl
            )

            ModelRoleCard(
                title = stringResource(Res.string.model_embedding_title),
                subtitle = ModelStatus.DEFAULT_EMBEDDING_FILE,
                state = status.embeddingState,
                progressPct = status.embeddingProgressPct,
                url = embeddingUrl,
                onUrlChange = onEmbeddingUrlChange,
                urlLabel = stringResource(Res.string.model_embedding_label),
                downloadLabel = stringResource(Res.string.model_download_embedding),
                reDownloadLabel = stringResource(Res.string.model_re_download),
                onDownload = { onDownloadEmbedding(embeddingUrl.trim()) },
                onDelete = onDeleteEmbedding,
                primaryButton = false,
                showCustomUrl = showCustomEmbeddingUrl,
                onToggleCustomUrl = onToggleCustomEmbeddingUrl
            )

            status.errorMessage?.let { err ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(TangleTheme.colors.danger.copy(alpha = 0.1f))
                        .padding(12.dp)
                ) {
                    Text(
                        text = err,
                        style = TangleTheme.typography.caption,
                        color = TangleTheme.colors.danger
                    )
                }
            }
        }
    }
}

/**
 * Peer Mesh Network Bottom Sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeerMeshSheet(
    peerState: PeerNetworkState,
    onTogglePeerSync: (Boolean) -> Unit,
    onDisconnectPeer: () -> Unit = {},
    onUpdateRemoteIp: (String) -> Unit,
    onConnectPeer: () -> Unit,
    onScanPeers: () -> Unit,
    onSelectDiscoveredPeer: (PeerNodeInfo) -> Unit,
    onSyncNow: () -> Unit,
    onDismiss: () -> Unit,
    remoteIpText: String = peerState.remoteHostIp,
    showAdvanced: Boolean = false,
    onToggleAdvanced: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = TangleTheme.colors.surface,
        contentColor = TangleTheme.colors.ink,
        scrimColor = if (TangleTheme.colors.isDark) Color(0x99000000) else Color(0x66141417),
        dragHandle = { BottomSheetDefaults.DragHandle(color = TangleTheme.colors.hairlineStrong) },
        modifier = modifier
    ) {
        PeerMeshSheetContent(
            peerState = peerState,
            onTogglePeerSync = onTogglePeerSync,
            onDisconnectPeer = onDisconnectPeer,
            onUpdateRemoteIp = onUpdateRemoteIp,
            onConnectPeer = onConnectPeer,
            onScanPeers = onScanPeers,
            onSelectDiscoveredPeer = onSelectDiscoveredPeer,
            onSyncNow = onSyncNow,
            onDismiss = onDismiss,
            remoteIpText = remoteIpText,
            showAdvanced = showAdvanced,
            onToggleAdvanced = onToggleAdvanced
        )
    }
}

@Composable
fun PeerMeshSheetContent(
    peerState: PeerNetworkState,
    onTogglePeerSync: (Boolean) -> Unit,
    onDisconnectPeer: () -> Unit = {},
    onUpdateRemoteIp: (String) -> Unit,
    onConnectPeer: () -> Unit,
    onScanPeers: () -> Unit,
    onSelectDiscoveredPeer: (PeerNodeInfo) -> Unit,
    onSyncNow: () -> Unit,
    onDismiss: () -> Unit,
    remoteIpText: String = peerState.remoteHostIp,
    showAdvanced: Boolean = false,
    onToggleAdvanced: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val chevronRotation by animateFloatAsState(
        targetValue = if (showAdvanced) 180f else 0f,
        animationSpec = TangleSpring.Settle,
        label = "peerChevron"
    )
    val gutter = TangleTheme.dimens.spacing.screenGutter

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = gutter)
            .navigationBarsPadding()
            .padding(bottom = 20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = stringResource(Res.string.peer_mesh_title),
                    style = TangleTheme.typography.headline,
                    color = TangleTheme.colors.ink
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(Res.string.peer_mesh_subtitle),
                    style = TangleTheme.typography.caption,
                    color = TangleTheme.colors.ink2
                )
            }
            CircleIconButton(
                icon = TangleIcons.Close,
                contentDescription = stringResource(Res.string.btn_close),
                size = 36.dp,
                iconSize = 16.dp,
                containerColor = TangleTheme.colors.surfaceSunken,
                borderColor = null,
                onClick = onDismiss
            )
        }

        HorizontalDivider(
            thickness = 0.5.dp,
            color = TangleTheme.colors.hairline,
            modifier = Modifier.padding(vertical = 12.dp)
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            val connectedPeer = peerState.connectedPeer
            val isPeerSyncActive = peerState.serverRunning && peerState.autoSyncEnabled
            val heroActive = isPeerSyncActive || connectedPeer != null
            val cardShape = RoundedCornerShape(16.dp)

            // 1. Combined Local Peer Server & Auto-Sync Hero Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .background(
                        if (heroActive) TangleTheme.colors.success.copy(alpha = 0.08f)
                        else TangleTheme.colors.surfaceSunken
                    )
                    .border(
                        width = 0.5.dp,
                        color = if (heroActive) TangleTheme.colors.success.copy(alpha = 0.30f)
                        else TangleTheme.colors.hairline,
                        shape = cardShape
                    )
                    .padding(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f).padding(end = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isPeerSyncActive) TangleTheme.colors.success
                                            else TangleTheme.colors.ink3
                                        )
                                )
                                Text(
                                    text = stringResource(Res.string.peer_sync_master_title),
                                    style = TangleTheme.typography.title,
                                    color = TangleTheme.colors.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(TangleTheme.colors.surface)
                                        .border(
                                            width = 0.5.dp,
                                            color = if (isPeerSyncActive) TangleTheme.colors.success.copy(alpha = 0.35f)
                                            else TangleTheme.colors.hairline,
                                            shape = CircleShape
                                        )
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = stringResource(
                                            if (isPeerSyncActive) Res.string.peer_server_badge_live
                                            else Res.string.peer_server_badge_off
                                        ),
                                        style = TangleTheme.typography.diag,
                                        color = if (isPeerSyncActive) TangleTheme.colors.success
                                        else TangleTheme.colors.ink3
                                    )
                                }
                            }
                            Text(
                                text = stringResource(
                                    if (isPeerSyncActive) Res.string.peer_sync_master_desc_on
                                    else Res.string.peer_sync_master_desc_off
                                ),
                                style = TangleTheme.typography.caption,
                                color = TangleTheme.colors.ink2
                            )
                        }
                        Switch(
                            checked = isPeerSyncActive,
                            onCheckedChange = onTogglePeerSync
                        )
                    }

                    // Local device LAN endpoint strip
                    val endpointShape = RoundedCornerShape(10.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(endpointShape)
                            .background(TangleTheme.colors.surface)
                            .border(0.5.dp, TangleTheme.colors.hairline, endpointShape)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = TangleIcons.Wifi,
                                contentDescription = null,
                                tint = if (peerState.serverRunning) TangleTheme.colors.success else TangleTheme.colors.ink3,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "${peerState.localNode.deviceName} · ${peerState.localNode.platform}",
                                style = TangleTheme.typography.caption,
                                color = TangleTheme.colors.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "${peerState.localNode.ipAddress}:${peerState.localNode.port}",
                            style = TangleTheme.typography.diag,
                            color = if (peerState.serverRunning) TangleTheme.colors.success else TangleTheme.colors.ink3,
                            maxLines = 1
                        )
                    }

                    if (connectedPeer != null) {
                        HorizontalDivider(thickness = 0.5.dp, color = TangleTheme.colors.hairline)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f).padding(end = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "${connectedPeer.deviceName} (${connectedPeer.platform})",
                                        style = TangleTheme.typography.title,
                                        color = TangleTheme.colors.ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    val latencyLabel = peerState.lastPingLatencyMs?.let { "${it}ms" }
                                        ?: stringResource(Res.string.peer_online_label)
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(TangleTheme.colors.surface)
                                            .border(
                                                width = 0.5.dp,
                                                color = TangleTheme.colors.success.copy(alpha = 0.35f),
                                                shape = CircleShape
                                            )
                                            .padding(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = latencyLabel,
                                            style = TangleTheme.typography.diag,
                                            color = TangleTheme.colors.success
                                        )
                                    }
                                }
                                Text(
                                    text = stringResource(
                                        Res.string.peer_connected_counts_format,
                                        connectedPeer.spaceCount,
                                        connectedPeer.itemCount
                                    ),
                                    style = TangleTheme.typography.caption,
                                    color = TangleTheme.colors.ink2
                                )
                            }
                            Text(
                                text = stringResource(Res.string.peer_disconnect_action),
                                style = TangleTheme.typography.caption,
                                color = TangleTheme.colors.ink3,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { onDisconnectPeer() }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val syncStatusText = when {
                                peerState.isSyncing -> stringResource(Res.string.peer_syncing_with_peer)
                                !peerState.error.isNullOrBlank() -> peerState.error
                                !peerState.lastSyncSummary.isNullOrBlank() -> peerState.lastSyncSummary
                                else -> stringResource(Res.string.peer_ready_sync)
                            }
                            Text(
                                text = syncStatusText,
                                style = TangleTheme.typography.caption,
                                color = if (!peerState.error.isNullOrBlank()) TangleTheme.colors.danger else TangleTheme.colors.ink2,
                                modifier = Modifier.weight(1f).padding(end = 10.dp)
                            )
                            Button(
                                onClick = onSyncNow,
                                enabled = !peerState.isSyncing,
                                shape = CircleShape
                            ) {
                                Text(
                                    text = if (peerState.isSyncing) stringResource(Res.string.peer_syncing_action) else stringResource(Res.string.peer_sync_now),
                                    style = TangleTheme.typography.label
                                )
                            }
                        }
                    } else if (!peerState.error.isNullOrBlank()) {
                        Text(
                            text = peerState.error,
                            style = TangleTheme.typography.caption,
                            color = TangleTheme.colors.danger
                        )
                    }
                }
            }

            // 2. Nearby Devices Discovery
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(Res.string.peer_nearby_devices),
                            style = TangleTheme.typography.title,
                            color = TangleTheme.colors.ink
                        )
                        if (peerState.discoveredPeers.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(TangleTheme.colors.surfaceSunken)
                                    .border(0.5.dp, TangleTheme.colors.hairline, CircleShape)
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "${peerState.discoveredPeers.size}",
                                    style = TangleTheme.typography.diag,
                                    color = TangleTheme.colors.ink2
                                )
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = onScanPeers,
                        enabled = !peerState.isScanningPeers,
                        shape = CircleShape
                    ) {
                        Text(
                            text = if (peerState.isScanningPeers) stringResource(Res.string.peer_scanning_action) else stringResource(Res.string.peer_scan_wifi),
                            style = TangleTheme.typography.label
                        )
                    }
                }

                if (!peerState.scanStatusMessage.isNullOrBlank()) {
                    Text(
                        text = peerState.scanStatusMessage,
                        style = TangleTheme.typography.caption,
                        color = TangleTheme.colors.ink2
                    )
                }

                if (peerState.discoveredPeers.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        peerState.discoveredPeers.forEach { peer ->
                            val isConnectedToThis = connectedPeer?.deviceId == peer.deviceId
                            val peerCardShape = RoundedCornerShape(14.dp)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(peerCardShape)
                                    .background(TangleTheme.colors.surfaceSunken)
                                    .border(
                                        width = 0.5.dp,
                                        color = if (isConnectedToThis) TangleTheme.colors.success.copy(alpha = 0.35f)
                                        else TangleTheme.colors.hairline,
                                        shape = peerCardShape
                                    )
                                    .clickable(enabled = !isConnectedToThis) {
                                        onUpdateRemoteIp("${peer.ipAddress}:${peer.port}")
                                        onSelectDiscoveredPeer(peer)
                                    }
                                    .padding(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f).padding(end = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = "${peer.deviceName} (${peer.platform})",
                                            style = TangleTheme.typography.title,
                                            color = TangleTheme.colors.ink,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = stringResource(
                                                Res.string.peer_discovered_meta_format,
                                                peer.ipAddress,
                                                peer.port,
                                                peer.spaceCount,
                                                peer.itemCount
                                            ),
                                            style = TangleTheme.typography.caption,
                                            color = TangleTheme.colors.ink2
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(TangleTheme.colors.surface)
                                            .border(
                                                width = 0.5.dp,
                                                color = if (isConnectedToThis) TangleTheme.colors.success.copy(alpha = 0.35f)
                                                else TangleTheme.colors.hairline,
                                                shape = CircleShape
                                            )
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = stringResource(
                                                if (isConnectedToThis) Res.string.peer_connected_badge
                                                else Res.string.peer_connect_action
                                            ),
                                            style = TangleTheme.typography.label,
                                            color = if (isConnectedToThis) TangleTheme.colors.success else TangleTheme.colors.ink
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else if (!peerState.isScanningPeers && connectedPeer == null && peerState.scanStatusMessage.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(TangleTheme.colors.surfaceSunken)
                            .padding(14.dp)
                    ) {
                        Text(
                            text = stringResource(Res.string.peer_nearby_empty_hint),
                            style = TangleTheme.typography.caption,
                            color = TangleTheme.colors.ink2
                        )
                    }
                }
            }

            // 3. Manual IP Connection Disclosure
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .background(TangleTheme.colors.surfaceSunken)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleAdvanced() },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(Res.string.peer_manual_connect_toggle),
                            style = TangleTheme.typography.title,
                            color = TangleTheme.colors.ink
                        )
                        Icon(
                            imageVector = TangleIcons.ChevronDown,
                            contentDescription = if (showAdvanced) stringResource(Res.string.btn_hide) else stringResource(Res.string.btn_show),
                            tint = TangleTheme.colors.ink2,
                            modifier = Modifier
                                .size(18.dp)
                                .rotate(chevronRotation)
                        )
                    }

                    if (showAdvanced) {
                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(thickness = 0.5.dp, color = TangleTheme.colors.hairline)
                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = remoteIpText,
                                onValueChange = onUpdateRemoteIp,
                                label = { Text(stringResource(Res.string.peer_manual_ip_label_format, peerState.remotePort)) },
                                placeholder = { Text(stringResource(Res.string.peer_manual_ip_placeholder)) },
                                singleLine = true,
                                shape = RoundedCornerShape(TangleTheme.dimens.radius.md),
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = onConnectPeer,
                                enabled = remoteIpText.isNotBlank() && !peerState.isConnecting,
                                shape = CircleShape
                            ) {
                                Text(
                                    text = if (peerState.isConnecting) "…" else stringResource(Res.string.peer_connect_action),
                                    style = TangleTheme.typography.label
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InferenceBackendSelectorCard(
    preferredBackend: InferenceBackend,
    activeHardwareBackend: InferenceBackend?,
    onSelectBackend: (InferenceBackend) -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(TangleTheme.colors.surfaceSunken)
            .padding(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(Res.string.model_backend_title),
                    style = TangleTheme.typography.title,
                    color = TangleTheme.colors.ink
                )
                val badgeLabel = if (activeHardwareBackend != null) {
                    stringResource(Res.string.model_backend_active_format, activeHardwareBackend.shortLabel)
                } else {
                    preferredBackend.shortLabel
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(TangleTheme.colors.surface)
                        .border(0.5.dp, TangleTheme.colors.hairline, CircleShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = badgeLabel,
                        style = TangleTheme.typography.caption,
                        color = if (activeHardwareBackend != null) TangleTheme.colors.success else TangleTheme.colors.ink2
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                InferenceBackend.entries.forEach { backend ->
                    val isSelected = preferredBackend == backend
                    val buttonLabel = when (backend) {
                        InferenceBackend.GPU -> stringResource(Res.string.model_backend_gpu_title)
                        InferenceBackend.CPU -> stringResource(Res.string.model_backend_cpu_title)
                    }
                    if (isSelected) {
                        Button(
                            onClick = { onSelectBackend(backend) },
                            shape = CircleShape,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = buttonLabel,
                                style = TangleTheme.typography.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        OutlinedButton(
                            onClick = { onSelectBackend(backend) },
                            shape = CircleShape,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = buttonLabel,
                                style = TangleTheme.typography.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            val selectedDesc = when (preferredBackend) {
                InferenceBackend.GPU -> stringResource(Res.string.model_backend_gpu_desc)
                InferenceBackend.CPU -> stringResource(Res.string.model_backend_cpu_desc)
            }
            Text(
                text = selectedDesc,
                style = TangleTheme.typography.caption,
                color = TangleTheme.colors.ink2
            )
        }
    }
}

@Composable
private fun ModelRoleCard(
    title: String,
    subtitle: String,
    state: ModelDownloadState,
    progressPct: Int,
    url: String,
    onUrlChange: (String) -> Unit,
    urlLabel: String,
    downloadLabel: String,
    reDownloadLabel: String,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
    primaryButton: Boolean,
    showCustomUrl: Boolean = false,
    onToggleCustomUrl: () -> Unit = {}
) {
    val shape = RoundedCornerShape(16.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(TangleTheme.colors.surfaceSunken)
            .padding(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = title,
                        style = TangleTheme.typography.title,
                        color = TangleTheme.colors.ink
                    )
                    Text(
                        text = subtitle,
                        style = TangleTheme.typography.diag,
                        color = TangleTheme.colors.ink3
                    )
                }

                val badgeText = when (state) {
                    ModelDownloadState.DOWNLOADED -> stringResource(Res.string.model_status_ready)
                    ModelDownloadState.DOWNLOADING -> "$progressPct%"
                    ModelDownloadState.FAILED -> stringResource(Res.string.model_status_failed)
                    ModelDownloadState.NOT_DOWNLOADED -> stringResource(Res.string.model_status_not_downloaded)
                }
                val badgeColor = when (state) {
                    ModelDownloadState.DOWNLOADED -> TangleTheme.colors.success
                    ModelDownloadState.FAILED -> TangleTheme.colors.danger
                    else -> TangleTheme.colors.ink2
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(TangleTheme.colors.surface)
                        .border(0.5.dp, TangleTheme.colors.hairline, CircleShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = badgeText,
                        style = TangleTheme.typography.caption,
                        color = badgeColor
                    )
                }
            }

            if (state == ModelDownloadState.DOWNLOADING) {
                DotMeter(
                    score = (progressPct / 100f).coerceIn(0f, 1f),
                    showLabel = false,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (showCustomUrl) {
                OutlinedTextField(
                    value = url,
                    onValueChange = onUrlChange,
                    label = { Text(urlLabel) },
                    singleLine = true,
                    shape = RoundedCornerShape(TangleTheme.dimens.radius.md),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (showCustomUrl) stringResource(Res.string.model_hide_custom_source) else stringResource(Res.string.model_custom_source),
                    style = TangleTheme.typography.caption,
                    color = TangleTheme.colors.ink3,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { onToggleCustomUrl() }
                        .padding(vertical = 4.dp, horizontal = 6.dp)
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state == ModelDownloadState.DOWNLOADED) {
                        OutlinedButton(
                            onClick = onDelete,
                            shape = CircleShape,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = TangleTheme.colors.danger)
                        ) {
                            Text(stringResource(Res.string.btn_delete), style = TangleTheme.typography.label)
                        }
                    }
                    val buttonLabel = when (state) {
                        ModelDownloadState.DOWNLOADED -> reDownloadLabel
                        ModelDownloadState.DOWNLOADING -> stringResource(Res.string.model_downloading_progress)
                        else -> downloadLabel
                    }
                    val enabled = state != ModelDownloadState.DOWNLOADING && url.isNotBlank()
                    if (primaryButton) {
                        Button(
                            onClick = onDownload,
                            enabled = enabled,
                            shape = CircleShape
                        ) {
                            Text(buttonLabel, style = TangleTheme.typography.label)
                        }
                    } else {
                        OutlinedButton(
                            onClick = onDownload,
                            enabled = enabled,
                            shape = CircleShape
                        ) {
                            Text(buttonLabel, style = TangleTheme.typography.label)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Backward-compatible entry point delegating to ModelSettingsSheet.
 */
@Composable
fun ModelSettingsDialog(
    status: ModelStatus,
    onDownloadReasoning: (String) -> Unit,
    onDeleteReasoning: () -> Unit,
    onDownloadAction: (String) -> Unit,
    onDeleteAction: () -> Unit,
    onDownloadEmbedding: (String) -> Unit,
    onDeleteEmbedding: () -> Unit,
    peerState: PeerNetworkState = PeerNetworkState(localNode = PeerNetworkController.defaultLocalNodeInfo()),
    onTogglePeerServer: (Boolean) -> Unit = {},
    onToggleHostAi: (Boolean) -> Unit = {},
    onUpdateRemoteIp: (String) -> Unit = {},
    onConnectPeer: () -> Unit = {},
    onScanPeers: () -> Unit = {},
    onSelectDiscoveredPeer: (PeerNodeInfo) -> Unit = {},
    onToggleUseRemoteAi: (Boolean) -> Unit = {},
    onToggleAutoSync: (Boolean) -> Unit = {},
    onSyncNow: () -> Unit = {},
    onDismiss: () -> Unit
) {
    ModelSettingsSheet(
        status = status,
        onDownloadReasoning = onDownloadReasoning,
        onDeleteReasoning = onDeleteReasoning,
        onDownloadAction = onDownloadAction,
        onDeleteAction = onDeleteAction,
        onDownloadEmbedding = onDownloadEmbedding,
        onDeleteEmbedding = onDeleteEmbedding,
        onDismiss = onDismiss
    )
}

@Preview
@Composable
fun ModelSettingsDialogPreview() {
    val sampleStatus = ModelStatus(
        reasoningState = ModelDownloadState.DOWNLOADED,
        actionState = ModelDownloadState.NOT_DOWNLOADED,
        embeddingState = ModelDownloadState.DOWNLOADED,
        modelsDirectory = "/data/user/0/com.bhaskar.tangle/files/models"
    )
    TangleTheme(darkTheme = false) {
        Surface(
            color = TangleTheme.colors.surface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            ModelSettingsSheetContent(
                status = sampleStatus,
                onDownloadReasoning = {},
                onDeleteReasoning = {},
                onDownloadAction = {},
                onDeleteAction = {},
                onDownloadEmbedding = {},
                onDeleteEmbedding = {},
                onDismiss = {}
            )
        }
    }
}

@Preview
@Composable
fun ModelSettingsDialogDarkPreview() {
    val sampleStatus = ModelStatus(
        reasoningState = ModelDownloadState.DOWNLOADING,
        reasoningProgressPct = 45,
        actionState = ModelDownloadState.NOT_DOWNLOADED,
        embeddingState = ModelDownloadState.NOT_DOWNLOADED
    )
    TangleTheme(darkTheme = true) {
        Surface(
            color = TangleTheme.colors.surface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            ModelSettingsSheetContent(
                status = sampleStatus,
                onDownloadReasoning = {},
                onDeleteReasoning = {},
                onDownloadAction = {},
                onDeleteAction = {},
                onDownloadEmbedding = {},
                onDeleteEmbedding = {},
                onDismiss = {}
            )
        }
    }
}

@Preview
@Composable
fun PeerMeshSheetPreview() {
    val samplePeer = PeerNodeInfo(
        deviceId = "peer-mac",
        deviceName = "Bhaskar's MacBook",
        platform = "Desktop",
        ipAddress = "192.168.1.42",
        port = 8462,
        isHostingAi = false,
        reasoningReady = false,
        actionReady = false,
        embeddingReady = false,
        itemCount = 24,
        spaceCount = 5
    )
    val samplePeerState = PeerNetworkState(
        serverRunning = true,
        autoSyncEnabled = true,
        localNode = PeerNetworkController.defaultLocalNodeInfo().copy(
            deviceName = "Pixel 9 Pro",
            platform = "Android",
            ipAddress = "192.168.1.18"
        ),
        connectedPeer = samplePeer,
        discoveredPeers = listOf(samplePeer),
        lastPingLatencyMs = 12L,
        lastSyncSummary = "Synced 5 Spaces, 24 Items"
    )
    TangleTheme(darkTheme = false) {
        Surface(
            color = TangleTheme.colors.surface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            PeerMeshSheetContent(
                peerState = samplePeerState,
                onTogglePeerSync = {},
                onDisconnectPeer = {},
                onUpdateRemoteIp = {},
                onConnectPeer = {},
                onScanPeers = {},
                onSelectDiscoveredPeer = {},
                onSyncNow = {},
                onDismiss = {}
            )
        }
    }
}

@Preview
@Composable
fun PeerMeshSheetDarkPreview() {
    val samplePeerState = PeerNetworkState(
        serverRunning = false,
        autoSyncEnabled = false,
        localNode = PeerNetworkController.defaultLocalNodeInfo()
    )
    TangleTheme(darkTheme = true) {
        Surface(
            color = TangleTheme.colors.surface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            PeerMeshSheetContent(
                peerState = samplePeerState,
                onTogglePeerSync = {},
                onDisconnectPeer = {},
                onUpdateRemoteIp = {},
                onConnectPeer = {},
                onScanPeers = {},
                onSelectDiscoveredPeer = {},
                onSyncNow = {},
                onDismiss = {},
                showAdvanced = true
            )
        }
    }
}
