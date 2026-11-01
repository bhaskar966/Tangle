package com.bhaskar.tangle.domain.inference

import io.ktor.client.HttpClient
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration.Companion.milliseconds

class CompositeVectorEmbeddingClient(
    private val localClient: VectorEmbeddingClient,
    private val lanController: LanInferenceController,
    private val httpClient: HttpClient = createLanHttpClient(),
    private val transport: LanRemoteTransport = lanController.transport
) : VectorEmbeddingClient {

    override suspend fun getEmbedding(text: String): FloatArray {
        val lan = lanController.state.value
        val host = lan.remoteHostIp.trim()
        if (lan.remoteEnabled && host.isNotBlank()) {
            val remoteVector = runCatching {
                withTimeout(10_000L.milliseconds) {
                    val response = transport.embed(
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
        return localClient.getEmbedding(text)
    }
}
