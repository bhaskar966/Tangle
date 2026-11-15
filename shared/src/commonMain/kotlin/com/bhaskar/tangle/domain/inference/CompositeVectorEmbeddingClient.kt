package com.bhaskar.tangle.domain.inference

import com.bhaskar.tangle.domain.network.PeerNetworkTransport
import com.bhaskar.tangle.data.network.createLanHttpClient
import com.bhaskar.tangle.domain.network.PeerNetworkController
import io.ktor.client.HttpClient
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration.Companion.milliseconds

class CompositeVectorEmbeddingClient(
    private val localClient: VectorEmbeddingClient,
    private val lanController: LanInferenceController? = null,
    private val httpClient: HttpClient = createLanHttpClient(),
    private val transport: LanRemoteTransport? = lanController?.transport,
    private val peerController: PeerNetworkController? = null,
    private val peerTransport: PeerNetworkTransport? = peerController?.transport
) : VectorEmbeddingClient {

    constructor(
        localClient: VectorEmbeddingClient,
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

    override suspend fun getEmbedding(text: String): FloatArray {
        val peer = peerController?.state?.value
        val activePeerTransport = peerTransport
        if (peer != null && activePeerTransport != null) {
            val host = peer.remoteHostIp.trim()
            val canHost = peer.connectedPeer?.isHostingAi != false
            if (peer.useRemoteAi && host.isNotBlank() && canHost) {
                val remoteVector = runCatching {
                    withTimeout(10_000L.milliseconds) {
                        val response = activePeerTransport.embedAi(
                            host = host,
                            port = peer.remotePort,
                            request = LanEmbedRequest(text = text)
                        )
                        response.embedding.toFloatArray().takeIf { it.isNotEmpty() }
                    }
                }.getOrNull()
                if (remoteVector != null) {
                    return remoteVector
                }
            }
        }

        val lan = lanController?.state?.value
        val activeLanTransport = transport
        if (lan != null && activeLanTransport != null) {
            val host = lan.remoteHostIp.trim()
            if (lan.remoteEnabled && host.isNotBlank()) {
                val remoteVector = runCatching {
                    withTimeout(10_000L.milliseconds) {
                        val response = activeLanTransport.embed(
                            host = host,
                            port = lan.remotePort,
                            request = LanEmbedRequest(text = text)
                        )
                        response.embedding.toFloatArray().takeIf { it.isNotEmpty() }
                    }
                }.getOrNull()
                if (remoteVector != null) {
                    return remoteVector
                }
            }
        }
        return localClient.getEmbedding(text)
    }
}
