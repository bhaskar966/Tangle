package com.bhaskar.tangle.data.network

import com.bhaskar.tangle.domain.inference.LanEmbedRequest
import com.bhaskar.tangle.domain.inference.LanEmbedResponse
import com.bhaskar.tangle.domain.inference.LanGenerateRequest
import com.bhaskar.tangle.domain.inference.LanGenerateResponse
import com.bhaskar.tangle.domain.inference.LanHealthResponse
import com.bhaskar.tangle.domain.inference.LanRemoteTransport
import com.bhaskar.tangle.domain.network.PeerNetworkConstants
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

fun createLanHttpClient(): HttpClient = HttpClient {
    install(ContentNegotiation) {
        json(
            Json {
                ignoreUnknownKeys = true
                encodeDefaults = true
            }
        )
    }
}

class KtorLanRemoteTransport(
    private val httpClient: HttpClient = createLanHttpClient()
) : LanRemoteTransport {

    override suspend fun getHealth(host: String, port: Int): LanHealthResponse {
        return httpClient.get("http://$host:$port${PeerNetworkConstants.ROUTE_HEALTH}").body()
    }

    override suspend fun generate(host: String, port: Int, request: LanGenerateRequest): LanGenerateResponse {
        return httpClient.post("http://$host:$port${PeerNetworkConstants.ROUTE_GENERATE_LEGACY}") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()
    }

    override suspend fun embed(host: String, port: Int, request: LanEmbedRequest): LanEmbedResponse {
        return httpClient.post("http://$host:$port${PeerNetworkConstants.ROUTE_EMBED_LEGACY}") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()
    }
}
