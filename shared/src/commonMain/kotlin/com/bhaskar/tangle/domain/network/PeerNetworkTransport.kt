package com.bhaskar.tangle.domain.network

import com.bhaskar.tangle.domain.inference.LanEmbedRequest
import com.bhaskar.tangle.domain.inference.LanEmbedResponse
import com.bhaskar.tangle.domain.inference.LanGenerateRequest
import com.bhaskar.tangle.domain.inference.LanGenerateResponse

interface PeerNetworkTransport {
    suspend fun getPeerInfo(host: String, port: Int): PeerNodeInfo
    suspend fun generateAi(host: String, port: Int, request: LanGenerateRequest): LanGenerateResponse
    suspend fun embedAi(host: String, port: Int, request: LanEmbedRequest): LanEmbedResponse
    suspend fun fetchSnapshot(host: String, port: Int): SyncPayload
    suspend fun pushMerge(host: String, port: Int, payload: SyncPayload): SyncMergeResponse
    suspend fun downloadSharedFile(host: String, port: Int, fileName: String): ByteArray?
}
