package com.bhaskar.tangle.domain.inference

import com.bhaskar.tangle.data.network.KtorLanRemoteTransport
import com.bhaskar.tangle.data.network.createLanHttpClient
import io.ktor.client.HttpClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

class LanInferenceController(
    private val httpClient: HttpClient = createLanHttpClient(),
    private val serverBridge: DesktopLanServerBridge? = null,
    val transport: LanRemoteTransport = KtorLanRemoteTransport(httpClient)
) {
    val isDesktopServerSupported: Boolean
        get() = serverBridge != null

    private val _state = MutableStateFlow(
        LanConnectionState(
            desktopServerRunning = serverBridge?.isRunning == true,
            desktopLocalIp = serverBridge?.localIpAddress ?: "127.0.0.1"
        )
    )
    val state: StateFlow<LanConnectionState> = _state.asStateFlow()

    fun setRemoteEnabled(enabled: Boolean) {
        _state.update {
            it.copy(
                remoteEnabled = enabled,
                connectionError = if (!enabled) null else it.connectionError
            )
        }
    }

    fun updateRemoteEndpoint(ip: String, port: Int = 8462) {
        _state.update {
            it.copy(
                remoteHostIp = ip.trim(),
                remotePort = port.coerceIn(1, 65535),
                connectionError = null
            )
        }
    }

    suspend fun pingRemoteHost(): Result<LanHealthResponse> {
        val current = _state.value
        val host = current.remoteHostIp.trim()
        if (host.isBlank()) {
            val err = IllegalArgumentException("Remote Host IP is blank")
            _state.update {
                it.copy(
                    lastPingLatencyMs = null,
                    connectedHostInfo = null,
                    connectionError = err.message
                )
            }
            return Result.failure(err)
        }

        val mark = TimeSource.Monotonic.markNow()
        return runCatching {
            withTimeout(4_000L.milliseconds) {
                transport.getHealth(host, current.remotePort)
            }
        }.onSuccess { health ->
            val elapsedMs = mark.elapsedNow().inWholeMilliseconds.coerceAtLeast(1L)
            _state.update {
                it.copy(
                    lastPingLatencyMs = elapsedMs,
                    connectedHostInfo = health,
                    connectionError = null
                )
            }
        }.onFailure { error ->
            _state.update {
                it.copy(
                    lastPingLatencyMs = null,
                    connectedHostInfo = null,
                    connectionError = error.message ?: "Unable to reach $host:${current.remotePort}"
                )
            }
        }
    }

    fun setDesktopServerEnabled(enabled: Boolean) {
        val bridge = serverBridge ?: return
        if (enabled) {
            val port = _state.value.remotePort
            val started = bridge.start(port)
            _state.update {
                it.copy(
                    desktopServerRunning = started,
                    desktopLocalIp = bridge.localIpAddress
                )
            }
        } else {
            bridge.stop()
            _state.update {
                it.copy(
                    desktopServerRunning = false,
                    desktopLocalIp = bridge.localIpAddress
                )
            }
        }
    }
}
