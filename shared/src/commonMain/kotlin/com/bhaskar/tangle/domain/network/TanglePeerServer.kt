package com.bhaskar.tangle.domain.network

import com.bhaskar.tangle.domain.inference.LanEmbedRequest
import com.bhaskar.tangle.domain.inference.LanEmbedResponse
import com.bhaskar.tangle.domain.inference.LanGenerateRequest
import com.bhaskar.tangle.domain.inference.LanGenerateResponse
import com.bhaskar.tangle.domain.inference.LanHealthResponse
import com.bhaskar.tangle.domain.inference.ModelDownloadState
import com.bhaskar.tangle.domain.inference.ModelDownloader
import com.bhaskar.tangle.domain.inference.ModelRole
import com.bhaskar.tangle.domain.inference.OnDeviceInferenceClient
import com.bhaskar.tangle.domain.inference.VectorEmbeddingClient
import com.bhaskar.tangle.domain.repository.ItemRepository
import com.bhaskar.tangle.domain.repository.SpaceRepository
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.cio.CIOApplicationEngine
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import kotlin.concurrent.Volatile
import kotlin.time.TimeSource

interface PeerServerBridge {
    val isRunning: Boolean
    val activePort: Int
    var isHostingAiEnabled: Boolean
    suspend fun buildLocalNodeInfo(): PeerNodeInfo
    fun start(port: Int = 8462): Boolean
    fun stop()
}

class TanglePeerServer(
    private val localInferenceClient: OnDeviceInferenceClient,
    private val localEmbeddingClientProvider: () -> VectorEmbeddingClient,
    private val modelDownloaderProvider: () -> ModelDownloader?,
    private val itemRepo: ItemRepository,
    private val spaceRepo: SpaceRepository,
    private val syncEngine: PeerSyncEngine
) : PeerServerBridge {

    @Volatile
    private var server: EmbeddedServer<CIOApplicationEngine, CIOApplicationEngine.Configuration>? = null

    @Volatile
    override var activePort: Int = 8462
        private set

    @Volatile
    override var isHostingAiEnabled: Boolean = false

    override val isRunning: Boolean
        get() = server != null

    override suspend fun buildLocalNodeInfo(): PeerNodeInfo {
        val device = getLocalDeviceInfo()
        val status = runCatching { modelDownloaderProvider()?.status?.value }.getOrNull()
        val itemsCount = runCatching { itemRepo.observeAll().first().size }.getOrDefault(0)
        val spacesCount = runCatching { spaceRepo.observeAll().first().size }.getOrDefault(0)
        return PeerNodeInfo(
            deviceId = device.deviceId,
            deviceName = device.deviceName,
            platform = device.platformName,
            ipAddress = device.localIpAddress,
            port = activePort,
            isHostingAi = isHostingAiEnabled,
            reasoningReady = status?.reasoningState == ModelDownloadState.DOWNLOADED,
            actionReady = status?.actionState == ModelDownloadState.DOWNLOADED,
            embeddingReady = status?.embeddingState == ModelDownloadState.DOWNLOADED,
            itemCount = itemsCount,
            spaceCount = spacesCount
        )
    }

    override fun start(port: Int): Boolean {
        if (server != null && activePort == port) return true
        stop()
        return runCatching {
            activePort = port
            val created = embeddedServer(CIO, port = port, host = "0.0.0.0") {
                install(ContentNegotiation) {
                    json(
                        Json {
                            ignoreUnknownKeys = true
                            encodeDefaults = true
                        }
                    )
                }
                routing {
                    mountDiscoveryRoutes()
                    mountInferenceRoutes()
                    mountSyncRoutes()
                }
            }
            created.start(wait = false)
            server = created
            true
        }.getOrElse { error ->
            error.printStackTrace()
            server = null
            false
        }
    }

    override fun stop() {
        runCatching {
            server?.stop(gracePeriodMillis = 300, timeoutMillis = 800)
        }
        server = null
    }

    private fun Route.mountDiscoveryRoutes() {
        get("/api/v1/peer/info") {
            call.respond(buildLocalNodeInfo())
        }

        get("/api/v1/health") {
            val node = buildLocalNodeInfo()
            call.respond(
                LanHealthResponse(
                    hostName = node.deviceName,
                    localIp = node.ipAddress,
                    port = node.port,
                    reasoningReady = node.reasoningReady,
                    actionReady = node.actionReady,
                    embeddingReady = node.embeddingReady
                )
            )
        }
    }

    private fun Route.mountInferenceRoutes() {
        suspend fun handleGenerate(request: LanGenerateRequest): Pair<HttpStatusCode, Any> {
            if (!isHostingAiEnabled) {
                return HttpStatusCode.Forbidden to mapOf("error" to "AI hosting is disabled on this peer")
            }
            val role = runCatching { ModelRole.valueOf(request.role) }
                .getOrDefault(ModelRole.REASONING)
            val mark = TimeSource.Monotonic.markNow()
            val text = localInferenceClient.generateResponse(request.prompt, role)
            val durationMs = mark.elapsedNow().inWholeMilliseconds.coerceAtLeast(1L)
            return HttpStatusCode.OK to LanGenerateResponse(
                text = text,
                roleUsed = role.name,
                durationMs = durationMs
            )
        }

        suspend fun handleEmbed(request: LanEmbedRequest): Pair<HttpStatusCode, Any> {
            if (!isHostingAiEnabled) {
                return HttpStatusCode.Forbidden to mapOf("error" to "AI hosting is disabled on this peer")
            }
            val vector = localEmbeddingClientProvider().getEmbedding(request.text)
            val list = vector.toList()
            return HttpStatusCode.OK to LanEmbedResponse(
                embedding = list,
                dimensions = list.size
            )
        }

        post("/api/v1/ai/generate") {
            val req = call.receive<LanGenerateRequest>()
            val (status, body) = handleGenerate(req)
            call.respond(status, body)
        }

        post("/api/v1/generate") {
            val req = call.receive<LanGenerateRequest>()
            val (status, body) = handleGenerate(req)
            call.respond(status, body)
        }

        post("/api/v1/ai/embed") {
            val req = call.receive<LanEmbedRequest>()
            val (status, body) = handleEmbed(req)
            call.respond(status, body)
        }

        post("/api/v1/embed") {
            val req = call.receive<LanEmbedRequest>()
            val (status, body) = handleEmbed(req)
            call.respond(status, body)
        }
    }

    private fun Route.mountSyncRoutes() {
        get("/api/v1/sync/snapshot") {
            val snapshot = syncEngine.buildLocalSnapshot(buildLocalNodeInfo())
            call.respond(snapshot)
        }

        post("/api/v1/sync/merge") {
            val payload = call.receive<SyncPayload>()
            val peerBaseUrl = payload.sourceNode?.let { "http://${it.ipAddress}:${it.port}" }
            val result = syncEngine.mergeSnapshot(payload, peerBaseUrl)
            call.respond(result)
        }

        get("/api/v1/sync/file/{fileName}") {
            val fileName = call.parameters["fileName"].orEmpty()
            val bytes = readLocalItemFileBytes(fileName)
            if (bytes == null) {
                call.respond(HttpStatusCode.NotFound, mapOf("error" to "File not found: $fileName"))
            } else {
                call.respondBytes(bytes, ContentType.Application.OctetStream)
            }
        }
    }
}
