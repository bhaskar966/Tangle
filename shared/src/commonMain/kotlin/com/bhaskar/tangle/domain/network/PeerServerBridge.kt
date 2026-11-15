package com.bhaskar.tangle.domain.network

interface PeerServerBridge {
    val isRunning: Boolean
    val activePort: Int
    var isHostingAiEnabled: Boolean
    suspend fun buildLocalNodeInfo(): PeerNodeInfo
    fun start(port: Int = PeerNetworkConstants.DEFAULT_PORT): Boolean
    fun stop()
}
