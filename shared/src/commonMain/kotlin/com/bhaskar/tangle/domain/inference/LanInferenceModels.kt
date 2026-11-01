package com.bhaskar.tangle.domain.inference

import kotlinx.serialization.Serializable

@Serializable
data class LanGenerateRequest(
    val prompt: String,
    val role: String = ModelRole.REASONING.name
)

@Serializable
data class LanGenerateResponse(
    val text: String,
    val roleUsed: String,
    val durationMs: Long
)

@Serializable
data class LanEmbedRequest(
    val text: String
)

@Serializable
data class LanEmbedResponse(
    val embedding: List<Float>,
    val dimensions: Int
)

@Serializable
data class LanHealthResponse(
    val hostName: String,
    val localIp: String,
    val port: Int,
    val reasoningReady: Boolean,
    val actionReady: Boolean,
    val embeddingReady: Boolean
)

data class LanConnectionState(
    val remoteEnabled: Boolean = false,
    val remoteHostIp: String = "",
    val remotePort: Int = 8462,
    val lastPingLatencyMs: Long? = null,
    val connectedHostInfo: LanHealthResponse? = null,
    val connectionError: String? = null,
    val desktopServerRunning: Boolean = false,
    val desktopLocalIp: String = "127.0.0.1"
)
