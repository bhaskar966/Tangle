package com.bhaskar.tangle.domain.network

import kotlinx.serialization.Serializable

@Serializable
data class PeerNodeInfo(
    val deviceId: String,
    val deviceName: String,
    val platform: String, // "Android", "Desktop", "iOS"
    val ipAddress: String,
    val port: Int = PeerNetworkConstants.DEFAULT_PORT,
    val isHostingAi: Boolean,
    val reasoningReady: Boolean,
    val actionReady: Boolean,
    val embeddingReady: Boolean,
    val itemCount: Int,
    val spaceCount: Int
)

data class PeerNetworkState(
    val localNode: PeerNodeInfo,
    val serverRunning: Boolean = false,
    val isHostingAiEnabled: Boolean = false,
    val autoSyncEnabled: Boolean = false,
    val connectedPeer: PeerNodeInfo? = null,
    val discoveredPeers: List<PeerNodeInfo> = emptyList(),
    val isScanningPeers: Boolean = false,
    val isConnecting: Boolean = false,
    val scanStatusMessage: String? = null,
    val remoteHostIp: String = "",
    val remotePort: Int = 8462,
    val useRemoteAi: Boolean = false,
    val isSyncing: Boolean = false,
    val lastSyncSummary: String? = null,
    val lastPingLatencyMs: Long? = null,
    val error: String? = null
)

@Serializable
data class SyncMatchedSignalDto(
    val label: String,
    val detail: String
)

@Serializable
data class SyncSpaceDto(
    val id: String,
    val name: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long = createdAtEpochMs,
    val itemCount: Int = 0,
    val isUserCreated: Boolean = false
)

@Serializable
data class SyncItemDto(
    val id: String,
    val contentType: String,
    val rawStoragePath: String,
    val sharedFileName: String? = null,
    val extractedText: String?,
    val extractionStatus: String,
    val capturedAtEpochMs: Long,
    val spaceId: String?,
    val similarityScore: Float? = null,
    val decisionMethod: String? = null,
    val matchedSignals: List<SyncMatchedSignalDto> = emptyList(),
    val embedding: List<Float>? = null
)

@Serializable
data class SyncChatMessageDto(
    val id: String,
    val spaceId: String,
    val text: String,
    val isUser: Boolean,
    val createdAt: Long
)

@Serializable
data class SyncPayload(
    val sourceNode: PeerNodeInfo? = null,
    val spaces: List<SyncSpaceDto> = emptyList(),
    val items: List<SyncItemDto> = emptyList(),
    val chatMessages: List<SyncChatMessageDto> = emptyList()
)

@Serializable
data class SyncMergeResponse(
    val mergedSpaces: Int,
    val mergedItems: Int,
    val mergedChats: Int,
    val totalSpaces: Int,
    val totalItems: Int
)
