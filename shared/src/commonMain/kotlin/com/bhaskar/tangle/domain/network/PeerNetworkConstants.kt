package com.bhaskar.tangle.domain.network

object PeerNetworkConstants {
    const val DEFAULT_PORT = 8462
    const val FALLBACK_PORT = 8463
    const val DEFAULT_HOST = "0.0.0.0"

    // REST API Routes
    const val ROUTE_PEER_INFO = "/api/v1/peer/info"
    const val ROUTE_HEALTH = "/api/v1/health"
    const val ROUTE_AI_GENERATE = "/api/v1/ai/generate"
    const val ROUTE_GENERATE_LEGACY = "/api/v1/generate"
    const val ROUTE_AI_EMBED = "/api/v1/ai/embed"
    const val ROUTE_EMBED_LEGACY = "/api/v1/embed"
    const val ROUTE_SYNC_SNAPSHOT = "/api/v1/sync/snapshot"
    const val ROUTE_SYNC_MERGE = "/api/v1/sync/merge"
    const val ROUTE_SYNC_FILE = "/api/v1/sync/file/{fileName}"
    const val ROUTE_SYNC_FILE_PREFIX = "/api/v1/sync/file/"

    // Feature Flags
    const val SHOW_PEER_MESH_UI = false

    // Network Timeouts & Limits
    const val TIMEOUT_PROBE_MS = 1_500L
    const val TIMEOUT_SYNC_MS = 10_000L
    const val TIMEOUT_INFERENCE_MS = 60_000L
    const val MAX_CONCURRENT_PROBES = 16
}
