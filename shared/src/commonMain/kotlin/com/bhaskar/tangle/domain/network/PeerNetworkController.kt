package com.bhaskar.tangle.domain.network

import com.bhaskar.tangle.data.network.KtorPeerNetworkTransport
import com.bhaskar.tangle.data.network.PeerNetworkTransport
import com.bhaskar.tangle.domain.inference.createLanHttpClient
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

class PeerNetworkController(
    private val httpClient: HttpClient = createLanHttpClient(),
    private val serverBridge: PeerServerBridge? = null,
    private val syncEngine: PeerSyncEngine? = null,
    internal val transport: PeerNetworkTransport = KtorPeerNetworkTransport(httpClient),
    initialLocalNode: PeerNodeInfo = defaultLocalNodeInfo()
) {
    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _state = MutableStateFlow(
        PeerNetworkState(
            localNode = initialLocalNode,
            serverRunning = serverBridge?.isRunning == true,
            isHostingAiEnabled = serverBridge?.isHostingAiEnabled == true
        )
    )
    val state: StateFlow<PeerNetworkState> = _state.asStateFlow()

    suspend fun refreshLocalNodeInfo() {
        val updatedLocal = serverBridge?.buildLocalNodeInfo() ?: _state.value.localNode.copy(
            isHostingAi = _state.value.isHostingAiEnabled
        )
        _state.update {
            it.copy(
                localNode = updatedLocal,
                serverRunning = serverBridge?.isRunning == true,
                isHostingAiEnabled = serverBridge?.isHostingAiEnabled == true
            )
        }
    }

    fun setServerRunning(enabled: Boolean) {
        val bridge = serverBridge
        if (bridge == null) {
            _state.update { it.copy(serverRunning = enabled) }
            return
        }
        if (enabled) {
            val port = _state.value.localNode.port
            val started = bridge.start(port)
            _state.update {
                it.copy(
                    serverRunning = started,
                    error = if (!started) "Could not bind port $port" else null
                )
            }
            backgroundScope.launch { refreshLocalNodeInfo() }
        } else {
            bridge.isHostingAiEnabled = false
            bridge.stop()
            _state.update {
                it.copy(
                    serverRunning = false,
                    isHostingAiEnabled = false,
                    localNode = it.localNode.copy(isHostingAi = false)
                )
            }
        }
    }

    fun setHostingAiEnabled(enabled: Boolean) {
        val bridge = serverBridge
        if (bridge != null) {
            if (enabled && !bridge.isRunning) {
                bridge.start(_state.value.localNode.port)
            }
            bridge.isHostingAiEnabled = enabled
        }
        _state.update {
            it.copy(
                serverRunning = if (enabled) (bridge?.isRunning ?: true) else it.serverRunning,
                isHostingAiEnabled = enabled,
                localNode = it.localNode.copy(isHostingAi = enabled)
            )
        }
    }

    fun updateRemoteEndpoint(ip: String, port: Int = 8462) {
        _state.update {
            it.copy(
                remoteHostIp = ip.trim(),
                remotePort = port.coerceIn(1, 65535),
                error = null
            )
        }
    }

    fun setUseRemoteAi(enabled: Boolean) {
        _state.update { state ->
            val peerCanHost = state.connectedPeer?.isHostingAi != false
            state.copy(
                useRemoteAi = enabled && peerCanHost,
                error = if (enabled && !peerCanHost) "Connected peer is not sharing AI models" else null
            )
        }
    }

    fun setAutoSyncEnabled(enabled: Boolean) {
        _state.update { it.copy(autoSyncEnabled = enabled) }
    }

    fun disconnectPeer() {
        _state.update {
            it.copy(
                connectedPeer = null,
                useRemoteAi = false,
                lastPingLatencyMs = null,
                error = null
            )
        }
    }

    suspend fun connectToPeer(autoTriggerSync: Boolean = true): Result<PeerNodeInfo> {
        val current = _state.value
        val host = current.remoteHostIp.trim()
        if (host.isBlank()) {
            val err = IllegalArgumentException("Peer IP address is blank")
            _state.update {
                it.copy(
                    connectedPeer = null,
                    lastPingLatencyMs = null,
                    error = err.message
                )
            }
            return Result.failure(err)
        }

        val mark = TimeSource.Monotonic.markNow()
        return runCatching {
            withTimeout(5_000L.milliseconds) {
                transport.getPeerInfo(host, current.remotePort)
            }
        }.onSuccess { peerInfo ->
            val latencyMs = mark.elapsedNow().inWholeMilliseconds.coerceAtLeast(1L)
            _state.update {
                it.copy(
                    connectedPeer = peerInfo,
                    lastPingLatencyMs = latencyMs,
                    useRemoteAi = if (peerInfo.isHostingAi) it.useRemoteAi else false,
                    error = null
                )
            }
            if (autoTriggerSync && _state.value.autoSyncEnabled && syncEngine != null) {
                syncWithConnectedPeer()
            }
        }.onFailure { error ->
            _state.update {
                it.copy(
                    connectedPeer = null,
                    useRemoteAi = false,
                    lastPingLatencyMs = null,
                    error = error.message ?: "Unable to connect to $host:${current.remotePort}"
                )
            }
        }
    }

    suspend fun syncWithConnectedPeer(): Result<SyncMergeResponse> {
        val engine = syncEngine ?: return Result.failure(IllegalStateException("PeerSyncEngine not configured"))
        val current = _state.value
        val host = (current.connectedPeer?.ipAddress?.takeIf { it.isNotBlank() && it != "127.0.0.1" } ?: current.remoteHostIp).trim()
        val port = current.connectedPeer?.port ?: current.remotePort
        if (host.isBlank()) {
            return Result.failure(IllegalArgumentException("No connected peer host IP"))
        }

        _state.update { it.copy(isSyncing = true, error = null) }
        return runCatching {
            val peerBaseUrl = "http://$host:$port"
            val remoteSnapshot = transport.fetchSnapshot(host, port)
            val localMergeResult = engine.mergeSnapshot(remoteSnapshot, peerBaseUrl)
            val updatedLocalNode = serverBridge?.buildLocalNodeInfo() ?: _state.value.localNode.copy(
                itemCount = localMergeResult.totalItems,
                spaceCount = localMergeResult.totalSpaces
            )
            val localSnapshot = engine.buildLocalSnapshot(updatedLocalNode)
            val remoteMergeResult = transport.pushMerge(host, port, localSnapshot)
            val finalSpaces = maxOf(localMergeResult.totalSpaces, remoteMergeResult.totalSpaces)
            val finalItems = maxOf(localMergeResult.totalItems, remoteMergeResult.totalItems)
            localMergeResult.copy(
                totalSpaces = finalSpaces,
                totalItems = finalItems
            )
        }.onSuccess { result ->
            _state.update {
                it.copy(
                    isSyncing = false,
                    lastSyncSummary = "Synced ${result.totalSpaces} Spaces, ${result.totalItems} Items",
                    error = null
                )
            }
        }.onFailure { err ->
            _state.update {
                it.copy(
                    isSyncing = false,
                    error = "Sync failed: ${err.message ?: "Network error"}"
                )
            }
        }
    }

    fun triggerAutoSyncIfEnabled() {
        val current = _state.value
        if (!current.autoSyncEnabled) return
        if (current.connectedPeer == null && current.remoteHostIp.isBlank()) return
        if (syncEngine == null) return
        backgroundScope.launch {
            syncWithConnectedPeer()
        }
    }

    suspend fun scanForNearbyPeers(): List<PeerNodeInfo> {
        val current = _state.value
        val localNode = current.localNode
        val localIp = localNode.ipAddress.trim()
        val subnetPrefix = extractPrivateSubnetPrefix(localIp)
        if (subnetPrefix == null) {
            _state.update {
                it.copy(
                    isScanningPeers = false,
                    discoveredPeers = emptyList(),
                    error = "Local IP ($localIp) is not on a private /24 Wi-Fi subnet"
                )
            }
            return emptyList()
        }

        _state.update { it.copy(isScanningPeers = true, error = null) }
        val semaphore = Semaphore(32)
        val probePort = current.remotePort

        val discovered = coroutineScope {
            (1..254).map { hostOctet ->
                val candidateIp = "$subnetPrefix$hostOctet"
                async {
                    if (candidateIp == localIp) return@async null
                    semaphore.withPermit {
                        runCatching {
                            withTimeout(300L.milliseconds) {
                                transport.getPeerInfo(candidateIp, probePort)
                            }
                        }.getOrNull()?.takeIf { peer ->
                            peer.deviceId != localNode.deviceId
                        }?.let { peer ->
                            if (peer.ipAddress.isBlank() || peer.ipAddress == "127.0.0.1") {
                                peer.copy(ipAddress = candidateIp, port = probePort)
                            } else {
                                peer
                            }
                        }
                    }
                }
            }.awaitAll().filterNotNull().distinctBy { it.deviceId }
        }

        _state.update {
            it.copy(
                isScanningPeers = false,
                discoveredPeers = discovered
            )
        }
        return discovered
    }

    private fun extractPrivateSubnetPrefix(ip: String): String? {
        val parts = ip.split('.')
        if (parts.size != 4) return null
        val octets = parts.map { it.toIntOrNull() ?: return null }
        if (octets.any { it !in 0..255 }) return null
        val a = octets[0]
        val b = octets[1]
        val isPrivate = (a == 192 && b == 168) ||
            (a == 10) ||
            (a == 172 && b in 16..31)
        return if (isPrivate) "${octets[0]}.${octets[1]}.${octets[2]}." else null
    }

    companion object {
        fun defaultLocalNodeInfo(): PeerNodeInfo {
            val info = runCatching { getLocalDeviceInfo() }.getOrElse {
                LocalDeviceInfo(
                    deviceId = "local-node",
                    deviceName = "Tangle Device",
                    platformName = "Desktop",
                    localIpAddress = "127.0.0.1"
                )
            }
            return PeerNodeInfo(
                deviceId = info.deviceId,
                deviceName = info.deviceName,
                platform = info.platformName,
                ipAddress = info.localIpAddress,
                port = 8462,
                isHostingAi = false,
                reasoningReady = false,
                actionReady = false,
                embeddingReady = false,
                itemCount = 0,
                spaceCount = 0
            )
        }
    }
}
