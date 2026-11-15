package com.bhaskar.tangle.domain.inference

import com.bhaskar.tangle.domain.network.PeerNetworkConstants

interface DesktopLanServerBridge {
    val localIpAddress: String
    val isRunning: Boolean
    fun start(port: Int = PeerNetworkConstants.DEFAULT_PORT): Boolean
    fun stop()
}
