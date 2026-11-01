package com.bhaskar.tangle.presentation.models

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import com.bhaskar.tangle.domain.inference.LanConnectionState
import com.bhaskar.tangle.domain.inference.ModelDownloadState
import com.bhaskar.tangle.domain.inference.ModelStatus

@Composable
fun ModelSettingsDialog(
    status: ModelStatus,
    onDownloadReasoning: (String) -> Unit,
    onDeleteReasoning: () -> Unit,
    onDownloadAction: (String) -> Unit,
    onDeleteAction: () -> Unit,
    onDownloadEmbedding: (String) -> Unit,
    onDeleteEmbedding: () -> Unit,
    lanState: LanConnectionState = LanConnectionState(),
    isDesktopServerSupported: Boolean = false,
    onToggleDesktopServer: (Boolean) -> Unit = {},
    onToggleRemoteLan: (Boolean) -> Unit = {},
    onUpdateRemoteIp: (String) -> Unit = {},
    onPingRemoteHost: () -> Unit = {},
    onDismiss: () -> Unit
) {
    var reasoningUrl by remember { mutableStateOf(ModelStatus.DEFAULT_LLM_URL) }
    var actionUrl by remember { mutableStateOf(ModelStatus.DEFAULT_ACTION_URL) }
    var embUrl by remember { mutableStateOf(ModelStatus.DEFAULT_EMBEDDING_URL) }
    var remoteIpText by remember(lanState.remoteHostIp) { mutableStateOf(lanState.remoteHostIp) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("On-Device AI Models (3-Model Cascade)") },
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

                Text("Local Network (LAN) AI Bridge", style = MaterialTheme.typography.titleSmall)

                if (isDesktopServerSupported) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Host LAN AI Server (Port ${lanState.remotePort})",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = if (lanState.desktopServerRunning) {
                                    "Active at http://${lanState.desktopLocalIp}:${lanState.remotePort}"
                                } else {
                                    "Expose desktop LiteRT-LM models to mobile devices on LAN"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (lanState.desktopServerRunning) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        Switch(
                            checked = lanState.desktopServerRunning,
                            onCheckedChange = onToggleDesktopServer
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Use Remote Desktop LAN Host", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Route prompts & embeddings to PC over LAN, with automatic on-device fallback",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = lanState.remoteEnabled,
                        onCheckedChange = { enabled ->
                            onUpdateRemoteIp(remoteIpText)
                            onToggleRemoteLan(enabled)
                        }
                    )
                }

                OutlinedTextField(
                    value = remoteIpText,
                    onValueChange = {
                        remoteIpText = it
                        onUpdateRemoteIp(it)
                    },
                    label = { Text("Desktop Host LAN IP (Port ${lanState.remotePort})") },
                    placeholder = { Text("e.g. 192.168.1.42") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val hostInfo = lanState.connectedHostInfo
                    val statusLabel = when {
                        hostInfo != null && lanState.lastPingLatencyMs != null ->
                            "Connected to ${hostInfo.hostName} • ${lanState.lastPingLatencyMs}ms"
                        !lanState.connectionError.isNullOrBlank() ->
                            "Fallback: On-Device (${lanState.connectionError})"
                        lanState.remoteEnabled && remoteIpText.isNotBlank() ->
                            "Target: http://${remoteIpText.trim()}:${lanState.remotePort}"
                        else -> "Fallback: On-Device"
                    }
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (hostInfo != null) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = {
                            onUpdateRemoteIp(remoteIpText)
                            onPingRemoteHost()
                        },
                        enabled = remoteIpText.isNotBlank()
                    ) {
                        Text("Test Ping")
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
