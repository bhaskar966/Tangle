package com.bhaskar.tangle.domain.network

import com.bhaskar.tangle.data.network.KtorPeerNetworkTransport
import com.bhaskar.tangle.data.network.createLanHttpClient
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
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
            isHostingAiEnabled = serverBridge?.isHostingAiEnabled == true,
            autoSyncEnabled = serverBridge?.isRunning == true
        )
    )
    val state: StateFlow<PeerNetworkState> = _state.asStateFlow()

    init {
        initializeLocalNode()
    }

    private fun initializeLocalNode() {
        backgroundScope.launch(Dispatchers.IO) {
            runCatching { refreshLocalNodeInfo() }
        }
    }

    suspend fun refreshLocalNodeInfo() {
        val currentLocal = _state.value.localNode
        val needsDeviceInfo = currentLocal.deviceId == DEFAULT_DEVICE_ID ||
            currentLocal.ipAddress.isBlank() ||
            currentLocal.ipAddress == "127.0.0.1"
        val probedInfo = if (needsDeviceInfo) runCatching { getLocalDeviceInfo() }.getOrNull() else null
        val refreshedIp = probedInfo?.localIpAddress?.trim()?.takeIf { it.isNotBlank() }
            ?: currentLocal.ipAddress
        val updatedLocal = serverBridge?.buildLocalNodeInfo() ?: currentLocal.copy(
            deviceId = if (currentLocal.deviceId == DEFAULT_DEVICE_ID) {
                probedInfo?.deviceId ?: currentLocal.deviceId
            } else {
                currentLocal.deviceId
            },
            deviceName = if (currentLocal.deviceId == DEFAULT_DEVICE_ID) {
                probedInfo?.deviceName ?: currentLocal.deviceName
            } else {
                currentLocal.deviceName
            },
            platform = if (currentLocal.deviceId == DEFAULT_DEVICE_ID) {
                probedInfo?.platformName ?: currentLocal.platform
            } else {
                currentLocal.platform
            },
            ipAddress = refreshedIp,
            isHostingAi = _state.value.isHostingAiEnabled
        )
        _state.update {
            it.copy(
                localNode = updatedLocal,
                serverRunning = serverBridge?.isRunning == true,
                isHostingAiEnabled = serverBridge?.isHostingAiEnabled == true,
                autoSyncEnabled = if (serverBridge != null) (it.autoSyncEnabled && serverBridge.isRunning) else it.autoSyncEnabled
            )
        }
    }

    fun setServerRunning(enabled: Boolean) {
        val bridge = serverBridge
        if (bridge == null) {
            _state.update {
                it.copy(
                    serverRunning = enabled,
                    autoSyncEnabled = if (!enabled) false else it.autoSyncEnabled
                )
            }
            return
        }
        if (enabled) {
            val preferredPort = _state.value.localNode.port
            val started = bridge.start(preferredPort)
            val boundPort = bridge.activePort
            _state.update {
                it.copy(
                    serverRunning = started,
                    autoSyncEnabled = if (!started) false else it.autoSyncEnabled,
                    localNode = it.localNode.copy(port = boundPort),
                    error = if (!started) "Could not bind port $preferredPort" else null
                )
            }
            backgroundScope.launch { refreshLocalNodeInfo() }
        } else {
            bridge.isHostingAiEnabled = false
            bridge.stop()
            _state.update {
                it.copy(
                    serverRunning = false,
                    autoSyncEnabled = false,
                    isHostingAiEnabled = false,
                    localNode = it.localNode.copy(isHostingAi = false)
                )
            }
        }
    }

    fun setPeerSyncEnabled(enabled: Boolean) {
        setServerRunning(enabled)
        _state.update {
            it.copy(autoSyncEnabled = enabled && it.serverRunning)
        }
        if (enabled && _state.value.serverRunning && _state.value.connectedPeer != null) {
            triggerAutoSyncIfEnabled()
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

    fun updateRemoteEndpoint(ip: String, port: Int = PeerNetworkConstants.DEFAULT_PORT) {
        val raw = ip.trim()
        val parsedHost: String
        val parsedPort: Int
        if (raw.contains(':') && !raw.startsWith('[')) {
            val hostPart = raw.substringBeforeLast(':').trim()
            val portPart = raw.substringAfterLast(':').trim().toIntOrNull()
            parsedHost = hostPart
            parsedPort = (portPart ?: port).coerceIn(1, 65535)
        } else {
            parsedHost = raw
            parsedPort = port.coerceIn(1, 65535)
        }
        _state.update {
            it.copy(
                remoteHostIp = parsedHost,
                remotePort = parsedPort,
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
        setPeerSyncEnabled(enabled)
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
        val rawInput = current.remoteHostIp.trim()
        val host = if (rawInput.contains(':')) rawInput.substringBeforeLast(':').trim() else rawInput
        val explicitPort = if (rawInput.contains(':')) rawInput.substringAfterLast(':').trim().toIntOrNull() else null
        val targetPort = (explicitPort ?: current.remotePort).coerceIn(1, 65535)

        if (host.isBlank()) {
            val err = IllegalArgumentException("Peer IP address is blank")
            _state.update {
                it.copy(
                    isConnecting = false,
                    connectedPeer = null,
                    lastPingLatencyMs = null,
                    error = err.message
                )
            }
            return Result.failure(err)
        }

        _state.update {
            it.copy(
                isConnecting = true,
                remoteHostIp = host,
                remotePort = targetPort,
                error = null,
                scanStatusMessage = "Connecting to $host:$targetPort…"
            )
        }

        val mark = TimeSource.Monotonic.markNow()
        return runCatching {
            val candidatePorts = listOf(targetPort, PeerNetworkConstants.DEFAULT_PORT, PeerNetworkConstants.FALLBACK_PORT).distinct()
            var lastError: Throwable? = null
            var connectedInfo: PeerNodeInfo? = null
            var connectedPort = targetPort
            for (portCandidate in candidatePorts) {
                val attempt = runCatching {
                    withTimeout(4_000L.milliseconds) {
                        transport.getPeerInfo(host, portCandidate)
                    }
                }
                if (attempt.isSuccess) {
                    connectedInfo = attempt.getOrThrow()
                    connectedPort = portCandidate
                    break
                } else {
                    lastError = attempt.exceptionOrNull()
                }
            }
            val resolved = connectedInfo ?: throw (lastError ?: IllegalStateException("No response from $host:$targetPort"))
            if (resolved.ipAddress.isBlank() || resolved.ipAddress == "127.0.0.1") {
                resolved.copy(ipAddress = host, port = connectedPort)
            } else {
                resolved.copy(port = connectedPort)
            }
        }.onSuccess { peerInfo ->
            val latencyMs = mark.elapsedNow().inWholeMilliseconds.coerceAtLeast(1L)
            _state.update {
                it.copy(
                    isConnecting = false,
                    connectedPeer = peerInfo,
                    remoteHostIp = peerInfo.ipAddress,
                    remotePort = peerInfo.port,
                    lastPingLatencyMs = latencyMs,
                    scanStatusMessage = "Connected to ${peerInfo.deviceName} (${peerInfo.ipAddress}:${peerInfo.port})",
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
                    isConnecting = false,
                    connectedPeer = null,
                    useRemoteAi = false,
                    lastPingLatencyMs = null,
                    scanStatusMessage = null,
                    error = "Could not connect to $host:$targetPort (${error.message ?: "Ensure Auto-Sync & Peer Server is enabled on peer"})"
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
        _state.update {
            it.copy(
                isScanningPeers = true,
                scanStatusMessage = "Scanning local Wi-Fi subnet…",
                error = null
            )
        }

        runCatching { refreshLocalNodeInfo() }

        val current = _state.value
        val localNode = current.localNode
        val localIp = localNode.ipAddress.trim().takeIf { it.isNotBlank() && it != "127.0.0.1" }
            ?: runCatching { getLocalDeviceInfo().localIpAddress.trim() }.getOrDefault(localNode.ipAddress.trim())
        val subnetPrefix = extractPrivateSubnetPrefix(localIp)
        if (subnetPrefix == null) {
            _state.update {
                it.copy(
                    isScanningPeers = false,
                    discoveredPeers = emptyList(),
                    scanStatusMessage = null,
                    error = "Local IP ($localIp) is not on a private Wi-Fi subnet. Enter peer IP manually below."
                )
            }
            return emptyList()
        }

        val semaphore = Semaphore(32)
        val primaryPort = current.remotePort.takeIf { it > 0 } ?: 8462
        val fallbackPort = if (primaryPort == 8462) 8463 else 8462

        // Build candidate list: all 1..254 on subnet, plus 10.0.2.2 (Android Emulator host) and localIp on alternate port (Simulator/Desktop co-hosted)
        val candidateTargets = buildList {
            if (localIp.startsWith("10.0.2.")) {
                add("10.0.2.2" to primaryPort)
                add("10.0.2.2" to fallbackPort)
            }
            add(localIp to fallbackPort)
            add(localIp to primaryPort)
            for (hostOctet in 1..254) {
                val candidateIp = "$subnetPrefix$hostOctet"
                if (candidateIp != localIp) {
                    add(candidateIp to primaryPort)
                }
            }
        }

        val discovered = coroutineScope {
            candidateTargets.map { (candidateIp, portToProbe) ->
                async {
                    if (candidateIp == localIp && portToProbe == localNode.port && current.serverRunning) {
                        return@async null
                    }
                    semaphore.withPermit {
                        runCatching {
                            withTimeout(450L.milliseconds) {
                                transport.getPeerInfo(candidateIp, portToProbe)
                            }
                        }.getOrNull()?.takeIf { peer ->
                            peer.deviceId != localNode.deviceId
                        }?.let { peer ->
                            if (peer.ipAddress.isBlank() || peer.ipAddress == "127.0.0.1") {
                                peer.copy(ipAddress = candidateIp, port = portToProbe)
                            } else {
                                peer.copy(port = portToProbe)
                            }
                        }
                    }
                }
            }.awaitAll().filterNotNull().distinctBy { it.deviceId }
        }

        val statusMsg = if (discovered.isNotEmpty()) {
            "Found ${discovered.size} nearby device(s) on ${subnetPrefix}0/24"
        } else {
            "No peers found on ${subnetPrefix}0/24 — ensure Auto-Sync & Peer Server is ON on the other device"
        }

        _state.update {
            it.copy(
                isScanningPeers = false,
                discoveredPeers = discovered,
                scanStatusMessage = statusMsg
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
        private const val DEFAULT_DEVICE_ID = "local-node"

        fun defaultLocalNodeInfo(): PeerNodeInfo {
            return PeerNodeInfo(
                deviceId = DEFAULT_DEVICE_ID,
                deviceName = "Tangle Device",
                platform = "Unknown",
                ipAddress = "127.0.0.1",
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
