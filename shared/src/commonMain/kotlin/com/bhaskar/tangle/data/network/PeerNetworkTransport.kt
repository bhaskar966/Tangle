package com.bhaskar.tangle.data.network

import com.bhaskar.tangle.domain.inference.LanEmbedRequest
import com.bhaskar.tangle.domain.inference.LanEmbedResponse
import com.bhaskar.tangle.domain.inference.LanGenerateRequest
import com.bhaskar.tangle.domain.inference.LanGenerateResponse
import com.bhaskar.tangle.domain.network.PeerNodeInfo
import com.bhaskar.tangle.domain.network.SyncMergeResponse
import com.bhaskar.tangle.domain.network.SyncPayload
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.encodeURLPathPart

interface PeerNetworkTransport {
    suspend fun getPeerInfo(host: String, port: Int): PeerNodeInfo
    suspend fun generateAi(host: String, port: Int, request: LanGenerateRequest): LanGenerateResponse
    suspend fun embedAi(host: String, port: Int, request: LanEmbedRequest): LanEmbedResponse
    suspend fun fetchSnapshot(host: String, port: Int): SyncPayload
    suspend fun pushMerge(host: String, port: Int, payload: SyncPayload): SyncMergeResponse
    suspend fun downloadSharedFile(host: String, port: Int, fileName: String): ByteArray?
}

class KtorPeerNetworkTransport(
    private val httpClient: HttpClient
) : PeerNetworkTransport {

    override suspend fun getPeerInfo(host: String, port: Int): PeerNodeInfo {
        return httpClient.get("http://$host:$port/api/v1/peer/info").body()
    }

    override suspend fun generateAi(
        host: String,
        port: Int,
        request: LanGenerateRequest
    ): LanGenerateResponse {
        return httpClient.post("http://$host:$port/api/v1/ai/generate") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()
    }

    override suspend fun embedAi(
        host: String,
        port: Int,
        request: LanEmbedRequest
    ): LanEmbedResponse {
        return httpClient.post("http://$host:$port/api/v1/ai/embed") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()
    }

    override suspend fun fetchSnapshot(host: String, port: Int): SyncPayload {
        return httpClient.get("http://$host:$port/api/v1/sync/snapshot").body()
    }

    override suspend fun pushMerge(
        host: String,
        port: Int,
        payload: SyncPayload
    ): SyncMergeResponse {
        return httpClient.post("http://$host:$port/api/v1/sync/merge") {
            contentType(ContentType.Application.Json)
            setBody(payload)
        }.body()
    }

    override suspend fun downloadSharedFile(
        host: String,
        port: Int,
        fileName: String
    ): ByteArray? {
        val safeName = fileName.substringAfterLast('/').encodeURLPathPart()
        val response = httpClient.get("http://$host:$port/api/v1/sync/file/$safeName")
        return if (response.status == HttpStatusCode.OK) {
            response.body<ByteArray>()
        } else {
            null
        }
    }
}
