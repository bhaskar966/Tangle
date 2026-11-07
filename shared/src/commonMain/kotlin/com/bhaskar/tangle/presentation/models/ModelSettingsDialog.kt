package com.bhaskar.tangle.presentation.models

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.bhaskar.tangle.domain.inference.ModelDownloadState
import com.bhaskar.tangle.domain.inference.ModelStatus
import com.bhaskar.tangle.domain.network.PeerNetworkController
import com.bhaskar.tangle.domain.network.PeerNetworkState
import com.bhaskar.tangle.domain.network.PeerNodeInfo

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
    var reasoningUrl by remember { mutableStateOf(ModelStatus.DEFAULT_LLM_URL) }
    var actionUrl by remember { mutableStateOf(ModelStatus.DEFAULT_ACTION_URL) }
    var embUrl by remember { mutableStateOf(ModelStatus.DEFAULT_EMBEDDING_URL) }
    var remoteIpText by remember(peerState.remoteHostIp) { mutableStateOf(peerState.remoteHostIp) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Models & Peer Mesh Network") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "Models are downloaded on demand only when you click Download below (never auto-downloaded or bundled). Only one LLM resides in RAM at a time.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (status.modelsDirectory.isNotBlank()) {
                    Text(
                        "Path: ${status.modelsDirectory}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }

                HorizontalDivider()

                ModelRoleSection(
                    title = "1. Reasoning LLM (${ModelStatus.DEFAULT_LLM_FILE})",
                    state = status.reasoningState,
                    progressPct = status.reasoningProgressPct,
                    url = reasoningUrl,
                    onUrlChange = { reasoningUrl = it },
                    urlLabel = "Reasoning Model URL",
                    downloadLabel = "Download Reasoning LLM",
                    reDownloadLabel = "Re-Download Reasoning",
                    onDownload = { onDownloadReasoning(reasoningUrl.trim()) },
                    onDelete = onDeleteReasoning,
                    primaryButton = true
                )

                HorizontalDivider()

                ModelRoleSection(
                    title = "2. Action LLM (FunctionGemma 270M — ${ModelStatus.DEFAULT_ACTION_FILE})",
                    state = status.actionState,
                    progressPct = status.actionProgressPct,
                    url = actionUrl,
                    onUrlChange = { actionUrl = it },
                    urlLabel = "Action Model URL",
                    downloadLabel = "Download Action LLM",
                    reDownloadLabel = "Re-Download Action",
                    onDownload = { onDownloadAction(actionUrl.trim()) },
                    onDelete = onDeleteAction,
                    primaryButton = false
                )

                HorizontalDivider()

                ModelRoleSection(
                    title = "3. Embedding Model (${ModelStatus.DEFAULT_EMBEDDING_FILE})",
                    state = status.embeddingState,
                    progressPct = status.embeddingProgressPct,
                    url = embUrl,
                    onUrlChange = { embUrl = it },
                    urlLabel = "Embedding Model URL",
                    downloadLabel = "Download Embedding Model",
                    reDownloadLabel = "Re-Download Embedding",
                    onDownload = { onDownloadEmbedding(embUrl.trim()) },
                    onDelete = onDeleteEmbedding,
                    primaryButton = false
                )

                HorizontalDivider()

                Text("Models & Peer Mesh Network (P2P Wi-Fi)", style = MaterialTheme.typography.titleSmall)

                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "This Device: ${peerState.localNode.deviceName} • ${peerState.localNode.platform}",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Text(
                            text = "LAN Endpoint: ${peerState.localNode.ipAddress}:${peerState.localNode.port}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // Switch 1: Start Local Peer Server (Port 8462)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Start Local Peer Server (Port ${peerState.localNode.port})",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = if (peerState.serverRunning) {
                                "Listening on http://${peerState.localNode.ipAddress}:${peerState.localNode.port}"
                            } else {
                                "Enable incoming P2P sync & peer connections on this device"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (peerState.serverRunning) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    Switch(
                        checked = peerState.serverRunning,
                        onCheckedChange = onTogglePeerServer
                    )
                }

                // Switch 2: Share My AI Models with Other Devices
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Share My AI Models with Other Devices",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            "Allow other devices on Wi-Fi to run LLM & Embedding tasks on this device",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = peerState.isHostingAiEnabled,
                        onCheckedChange = onToggleHostAi
                    )
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Connect to Peer Device", style = MaterialTheme.typography.labelLarge)
                    OutlinedButton(
                        onClick = onScanPeers,
                        enabled = !peerState.isScanningPeers
                    ) {
                        Text(
                            if (peerState.isScanningPeers) {
                                "Scanning Wi-Fi..."
                            } else {
                                "📡 Scan Wi-Fi for Devices"
                            }
                        )
                    }
                }

                if (peerState.discoveredPeers.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Discovered Peers (Tap to Connect & Sync):",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        peerState.discoveredPeers.forEach { peer ->
                            Card(
                                onClick = {
                                    remoteIpText = peer.ipAddress
                                    onSelectDiscoveredPeer(peer)
                                },
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "${peer.deviceName} (${peer.platform} • ${peer.ipAddress})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    val aiBadge = if (peer.isHostingAi) "AI Host Ready" else "Sync Peer"
                                    Text(
                                        text = "$aiBadge • ${peer.spaceCount} Spaces • ${peer.itemCount} Items",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = remoteIpText,
                        onValueChange = {
                            remoteIpText = it
                            onUpdateRemoteIp(it)
                        },
                        label = { Text("Peer LAN IP (Port ${peerState.remotePort})") },
                        placeholder = { Text("e.g. 192.168.1.42") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            onUpdateRemoteIp(remoteIpText)
                            onConnectPeer()
                        },
                        enabled = remoteIpText.isNotBlank()
                    ) {
                        Text("Connect Peer")
                    }
                }

                val connectedPeer = peerState.connectedPeer
                if (connectedPeer != null) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val latencyLabel = peerState.lastPingLatencyMs?.let { "${it}ms" } ?: "online"
                            Text(
                                text = "Connected to ${connectedPeer.deviceName} • ${connectedPeer.platform} • $latencyLabel",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Workspace: ${connectedPeer.spaceCount} Spaces, ${connectedPeer.itemCount} Items • AI Host: ${if (connectedPeer.isHostingAi) "Yes" else "No"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Toggle 1: Use Peer's AI Models (Remote Inference)
                val peerCanHostAi = connectedPeer?.isHostingAi == true
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Use Peer's AI Models (Remote Inference)",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = when {
                                connectedPeer == null -> "Connect to a peer hosting AI models to enable remote inference"
                                !connectedPeer.isHostingAi -> "${connectedPeer.deviceName} is not currently sharing AI models"
                                else -> "Route Reasoning, Action & Embedding tasks to ${connectedPeer.deviceName}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = peerState.useRemoteAi,
                        onCheckedChange = onToggleUseRemoteAi,
                        enabled = peerCanHostAi
                    )
                }

                // Toggle 2: Auto-Sync Spaces & Items + Sync Now button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Auto-Sync Spaces & Items",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = peerState.lastSyncSummary
                                ?: "Bidirectionally sync Spaces, Items, vectors, chats & files over Wi-Fi",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (peerState.lastSyncSummary != null) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    Switch(
                        checked = peerState.autoSyncEnabled,
                        onCheckedChange = onToggleAutoSync
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val syncStatusText = when {
                        peerState.isSyncing -> "Syncing with peer…"
                        !peerState.error.isNullOrBlank() -> peerState.error
                        !peerState.lastSyncSummary.isNullOrBlank() -> peerState.lastSyncSummary
                        else -> "Ready for P2P sync"
                    }
                    Text(
                        text = syncStatusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (!peerState.error.isNullOrBlank()) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = onSyncNow,
                        enabled = !peerState.isSyncing && (connectedPeer != null || remoteIpText.isNotBlank())
                    ) {
                        Text(if (peerState.isSyncing) "Syncing..." else "🔄 Sync Now")
                    }
                }

                status.errorMessage?.let { err ->
                    Text(
                        text = "Error: $err",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun ModelRoleSection(
    title: String,
    state: ModelDownloadState,
    progressPct: Int,
    url: String,
    onUrlChange: (String) -> Unit,
    urlLabel: String,
    downloadLabel: String,
    reDownloadLabel: String,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
    primaryButton: Boolean
) {
    Text(title, style = MaterialTheme.typography.titleSmall)
    Text(
        "Status: ${state.name}" +
            if (state == ModelDownloadState.DOWNLOADING) " ($progressPct%)" else "",
        style = MaterialTheme.typography.labelMedium,
        color = when (state) {
            ModelDownloadState.DOWNLOADED -> MaterialTheme.colorScheme.primary
            ModelDownloadState.FAILED -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.onSurface
        }
    )
    if (state == ModelDownloadState.DOWNLOADING) {
        LinearProgressIndicator(
            progress = { progressPct / 100f },
            modifier = Modifier.fillMaxWidth()
        )
    }
    OutlinedTextField(
        value = url,
        onValueChange = onUrlChange,
        label = { Text(urlLabel) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
    ) {
        if (state == ModelDownloadState.DOWNLOADED) {
            OutlinedButton(
                onClick = onDelete,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) {
                Text("Delete Model")
            }
        }
        val buttonLabel = when (state) {
            ModelDownloadState.DOWNLOADED -> reDownloadLabel
            ModelDownloadState.DOWNLOADING -> "Downloading..."
            else -> downloadLabel
        }
        val enabled = state != ModelDownloadState.DOWNLOADING && url.isNotBlank()
        if (primaryButton) {
            Button(onClick = onDownload, enabled = enabled) {
                Text(buttonLabel)
            }
        } else {
            OutlinedButton(onClick = onDownload, enabled = enabled) {
                Text(buttonLabel)
            }
        }
    }
}
