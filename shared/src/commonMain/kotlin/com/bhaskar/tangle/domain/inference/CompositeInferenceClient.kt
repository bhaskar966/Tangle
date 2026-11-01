package com.bhaskar.tangle.domain.inference

import com.bhaskar.tangle.domain.model.AgentToolSpec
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

class CompositeInferenceClient(
    private val localClient: OnDeviceInferenceClient,
    private val lanController: LanInferenceController,
    private val httpClient: HttpClient = createLanHttpClient(),
    private val transport: LanRemoteTransport = lanController.transport
) : OnDeviceInferenceClient {

    private val _telemetry = MutableStateFlow(
        InferenceTelemetryState(
            activeBackend = currentBackendName(),
            residentRole = localClient.loadedRole,
            lastTaskSummary = "Fallback / Vector Fast-Path"
        )
    )
    val telemetry: StateFlow<InferenceTelemetryState> = _telemetry.asStateFlow()

    override val isAvailable: Boolean
        get() {
            val lan = lanController.state.value
            return (lan.remoteEnabled && lan.remoteHostIp.isNotBlank()) || localClient.isAvailable
        }

    override val loadedRole: ModelRole?
        get() = localClient.loadedRole

    override val loadedModelPath: String?
        get() = localClient.loadedModelPath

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
            val host = lanController.state.value.remoteHostIp.trim()
            _telemetry.update {
                it.copy(
                    activeBackend = "LAN Host ($host)",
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
                activeBackend = "On-Device LiteRT-LM",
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
            val host = lanController.state.value.remoteHostIp.trim()
            _telemetry.update {
                it.copy(
                    activeBackend = "LAN Host ($host)",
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
                activeBackend = "On-Device LiteRT-LM",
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

    private fun currentBackendName(): String {
        val lan = lanController.state.value
        val host = lan.remoteHostIp.trim()
        return if (lan.remoteEnabled && host.isNotBlank()) {
            "LAN Host ($host)"
        } else {
            "On-Device LiteRT-LM"
        }
    }

    private suspend fun tryRemoteGenerate(prompt: String, role: ModelRole): String? {
        val lan = lanController.state.value
        val host = lan.remoteHostIp.trim()
        if (!lan.remoteEnabled || host.isBlank()) return null

        return runCatching {
            withTimeout(25_000L.milliseconds) {
                val response = transport.generate(
                    host = host,
                    port = lan.remotePort,
                    request = LanGenerateRequest(prompt = prompt, role = role.name)
                )
                response.text.trim().takeIf { it.isNotBlank() }
            }
        }.getOrNull()
    }
}
