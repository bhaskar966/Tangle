package com.bhaskar.tangle.domain.inference

import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.cio.CIOApplicationEngine
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.serialization.json.Json
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface

class DesktopLanInferenceServer(
    private val desktopInferenceClient: OnDeviceInferenceClient,
    private val desktopEmbeddingClient: VectorEmbeddingClient,
    private val modelDownloader: ModelDownloader
) : DesktopLanServerBridge {

    @Volatile
    private var server: EmbeddedServer<CIOApplicationEngine, CIOApplicationEngine.Configuration>? = null

    @Volatile
    private var activePort: Int = 8462

    override val localIpAddress: String
        get() = detectLanIpv4Address()

    override val isRunning: Boolean
        get() = server != null

    @Synchronized
    override fun start(port: Int): Boolean {
        if (server != null && activePort == port) return true
        stop()
        return runCatching {
            activePort = port
            val engine = embeddedServer(CIO, port = port, host = "0.0.0.0") {
                install(ContentNegotiation) {
                    json(
                        Json {
                            ignoreUnknownKeys = true
                            encodeDefaults = true
                        }
                    )
                }
                routing {
                    get("/api/v1/health") {
                        modelDownloader.refreshStatus()
                        val st = modelDownloader.status.value
                        val hostName = runCatching { InetAddress.getLocalHost().hostName }
                            .getOrNull()
                            ?.takeIf { it.isNotBlank() }
                            ?: "Tangle-Desktop"
                        call.respond(
                            LanHealthResponse(
                                hostName = hostName,
                                localIp = detectLanIpv4Address(),
                                port = activePort,
                                reasoningReady = st.reasoningState == ModelDownloadState.DOWNLOADED,
                                actionReady = st.actionState == ModelDownloadState.DOWNLOADED,
                                embeddingReady = st.embeddingState == ModelDownloadState.DOWNLOADED
                            )
                        )
                    }

                    post("/api/v1/generate") {
                        val req = call.receive<LanGenerateRequest>()
                        val role = runCatching { ModelRole.valueOf(req.role.uppercase()) }
                            .getOrDefault(ModelRole.REASONING)
                        val startMs = System.currentTimeMillis()
                        val text = runCatching {
                            desktopInferenceClient.generateResponse(req.prompt, role)
                        }.getOrDefault("")
                        val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                        val actualRoleUsed = desktopInferenceClient.loadedRole?.name ?: role.name
                        call.respond(
                            LanGenerateResponse(
                                text = text,
                                roleUsed = actualRoleUsed,
                                durationMs = elapsedMs
                            )
                        )
                    }

                    post("/api/v1/embed") {
                        val req = call.receive<LanEmbedRequest>()
                        val vec = runCatching {
                            desktopEmbeddingClient.getEmbedding(req.text)
                        }.getOrElse {
                            computeFallbackEmbedding(req.text)
                        }
                        call.respond(
                            LanEmbedResponse(
                                embedding = vec.toList(),
                                dimensions = vec.size
                            )
                        )
                    }
                }
            }
            engine.start(wait = false)
            server = engine
            true
        }.getOrElse {
            it.printStackTrace()
            server = null
            false
        }
    }

    @Synchronized
    override fun stop() {
        runCatching {
            server?.stop(gracePeriodMillis = 300, timeoutMillis = 1_000)
        }
        server = null
    }

    companion object {
        fun detectLanIpv4Address(): String {
            return runCatching {
                val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                interfaces
                    .filter { it.isUp && !it.isLoopback && !it.isVirtual }
                    .flatMap { it.inetAddresses.toList() }
                    .filterIsInstance<Inet4Address>()
                    .firstOrNull { !it.isLoopbackAddress && !it.isLinkLocalAddress }
                    ?.hostAddress
                    ?: InetAddress.getLocalHost().hostAddress
                    ?: "127.0.0.1"
            }.getOrDefault("127.0.0.1")
        }
    }
}
