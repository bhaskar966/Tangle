package com.bhaskar.tangle.domain.inference

import com.bhaskar.tangle.domain.network.PeerNetworkTransport
import com.bhaskar.tangle.data.network.createLanHttpClient
import com.bhaskar.tangle.domain.model.AgentToolSpec
import com.bhaskar.tangle.domain.network.PeerNetworkController
import io.ktor.client.HttpClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

data class InferenceTelemetryState(
    val activeBackend: String = "On-Device LiteRT-LM",
    val residentRole: ModelRole? = null,
    val lastTaskSummary: String = "Fallback / Vector Fast-Path"
)

/**
 * Orchestrates multi-tier inference by mediating between on-device hardware models and LAN peers.
 *
 * When LAN inference hosting is active and reachable over the local network, workloads are routed
 * transparently to the remote peer; upon network disconnection or timeout, inference fails over
 * seamlessly to local [OnDeviceInferenceClient] models.
 */
class CompositeInferenceClient(
    private val localClient: OnDeviceInferenceClient,
    private val lanController: LanInferenceController? = null,
    private val httpClient: HttpClient = createLanHttpClient(),
    private val transport: LanRemoteTransport? = lanController?.transport,
    private val peerController: PeerNetworkController? = null,
    private val peerTransport: PeerNetworkTransport? = peerController?.transport
) : OnDeviceInferenceClient {

    constructor(
        localClient: OnDeviceInferenceClient,
        peerController: PeerNetworkController,
        httpClient: HttpClient = createLanHttpClient(),
        peerTransport: PeerNetworkTransport = peerController.transport
    ) : this(
        localClient = localClient,
        lanController = null,
        httpClient = httpClient,
        transport = null,
        peerController = peerController,
        peerTransport = peerTransport
    )

    private val _telemetry = MutableStateFlow(
        InferenceTelemetryState(
            activeBackend = currentBackendName(),
            residentRole = localClient.loadedRole,
            lastTaskSummary = "Fallback / Vector Fast-Path"
        )
    )
    val telemetry: StateFlow<InferenceTelemetryState> = _telemetry.asStateFlow()

    override val isAvailable: Boolean
        get() = isRemoteActive() || localClient.isAvailable

    override val loadedRole: ModelRole?
        get() = localClient.loadedRole

    override val loadedModelPath: String?
        get() = localClient.loadedModelPath

    override val preferredBackend: InferenceBackend
        get() = localClient.preferredBackend

    override val activeHardwareBackend: InferenceBackend?
        get() = localClient.activeHardwareBackend

    override suspend fun setPreferredBackend(backend: InferenceBackend) {
        localClient.setPreferredBackend(backend)
        refreshTelemetry()
    }

    fun refreshTelemetry() {
        _telemetry.update {
            it.copy(
                activeBackend = currentBackendName(),
                residentRole = localClient.loadedRole
            )
        }
    }

    override suspend fun generateResponse(prompt: String, role: ModelRole): String {
        val mark = TimeSource.Monotonic.markNow()
        val remoteText = tryRemoteGenerate(prompt, role)
        if (!remoteText.isNullOrBlank()) {
            val elapsedMs = mark.elapsedNow().inWholeMilliseconds.coerceAtLeast(1L)
            _telemetry.update {
                it.copy(
                    activeBackend = currentBackendName(),
                    residentRole = role,
                    lastTaskSummary = "${role.name} • ${elapsedMs}ms"
                )
            }
            return remoteText
        }
        val localText = localClient.generateResponse(prompt, role)
        val elapsedMs = mark.elapsedNow().inWholeMilliseconds.coerceAtLeast(1L)
        val actualRole = localClient.loadedRole ?: role
        _telemetry.update {
            it.copy(
                activeBackend = currentBackendName(),
                residentRole = localClient.loadedRole,
                lastTaskSummary = if (localText.isNotBlank()) {
                    "${actualRole.name} • ${elapsedMs}ms"
                } else {
                    "Fallback / Vector Fast-Path"
                }
            )
        }
        return localText
    }

    override suspend fun runTask(
        prompt: String,
        availableTools: List<AgentToolSpec>
    ): InferenceResult = runTask(prompt, availableTools, ModelRole.REASONING)

    override suspend fun runTask(
        prompt: String,
        availableTools: List<AgentToolSpec>,
        role: ModelRole
    ): InferenceResult {
        val mark = TimeSource.Monotonic.markNow()
        val remoteText = tryRemoteGenerate(prompt, role)
        if (!remoteText.isNullOrBlank()) {
            val elapsedMs = mark.elapsedNow().inWholeMilliseconds.coerceAtLeast(1L)
            _telemetry.update {
                it.copy(
                    activeBackend = currentBackendName(),
                    residentRole = role,
                    lastTaskSummary = "${role.name} • ${elapsedMs}ms"
                )
            }
            return InferenceResult.Success(remoteText, null)
        }
        val result = localClient.runTask(prompt, availableTools, role)
        val elapsedMs = mark.elapsedNow().inWholeMilliseconds.coerceAtLeast(1L)
        val actualRole = localClient.loadedRole ?: role
        _telemetry.update {
            it.copy(
                activeBackend = currentBackendName(),
                residentRole = localClient.loadedRole,
                lastTaskSummary = when (result) {
                    is InferenceResult.Success -> "${actualRole.name} • ${elapsedMs}ms"
                    else -> "Fallback / Vector Fast-Path"
                }
            )
        }
        return result
    }

    override suspend fun evictActiveModel() {
        localClient.evictActiveModel()
        _telemetry.update {
            it.copy(
                activeBackend = currentBackendName(),
                residentRole = null,
                lastTaskSummary = "RAM Evicted"
            )
        }
    }

    private fun isRemoteActive(): Boolean {
        val peer = peerController?.state?.value
        if (peer != null) {
            val host = peer.remoteHostIp.trim()
            val canHost = peer.connectedPeer?.isHostingAi != false
            if (peer.useRemoteAi && host.isNotBlank() && canHost) return true
        }
        val lan = lanController?.state?.value
        if (lan != null) {
            return lan.remoteEnabled && lan.remoteHostIp.isNotBlank()
        }
        return false
    }

    private fun currentBackendName(): String {
        val peer = peerController?.state?.value
        if (peer != null) {
            val host = peer.remoteHostIp.trim()
            val canHost = peer.connectedPeer?.isHostingAi != false
            if (peer.useRemoteAi && host.isNotBlank() && canHost) {
                val label = peer.connectedPeer?.deviceName ?: host
                return "Peer AI ($label)"
            }
        }
        val lan = lanController?.state?.value
        if (lan != null) {
            val host = lan.remoteHostIp.trim()
            if (lan.remoteEnabled && host.isNotBlank()) {
                return "LAN Host ($host)"
            }
        }
        return "On-Device LiteRT-LM (${localClient.activeHardwareBackend?.shortLabel ?: localClient.preferredBackend.shortLabel})"
    }

    private suspend fun tryRemoteGenerate(prompt: String, role: ModelRole): String? {
        val peer = peerController?.state?.value
        val activePeerTransport = peerTransport
        if (peer != null && activePeerTransport != null) {
            val host = peer.remoteHostIp.trim()
            val canHost = peer.connectedPeer?.isHostingAi != false
            if (peer.useRemoteAi && host.isNotBlank() && canHost) {
                val text = runCatching {
                    withTimeout(25_000L.milliseconds) {
                        val response = activePeerTransport.generateAi(
                            host = host,
                            port = peer.remotePort,
                            request = LanGenerateRequest(prompt = prompt, role = role.name)
                        )
                        response.text.trim().takeIf { it.isNotBlank() }
                    }
                }.getOrNull()
                if (text != null) return text
            }
        }

        val lan = lanController?.state?.value
        val activeLanTransport = transport
        if (lan != null && activeLanTransport != null) {
            val host = lan.remoteHostIp.trim()
            if (lan.remoteEnabled && host.isNotBlank()) {
                return runCatching {
                    withTimeout(25_000L.milliseconds) {
                        val response = activeLanTransport.generate(
                            host = host,
                            port = lan.remotePort,
                            request = LanGenerateRequest(prompt = prompt, role = role.name)
                        )
                        response.text.trim().takeIf { it.isNotBlank() }
                    }
                }.getOrNull()
            }
        }
        return null
    }
}
