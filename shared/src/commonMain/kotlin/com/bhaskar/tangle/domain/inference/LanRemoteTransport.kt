package com.bhaskar.tangle.domain.inference

interface LanRemoteTransport {
    suspend fun getHealth(host: String, port: Int): LanHealthResponse
    suspend fun generate(host: String, port: Int, request: LanGenerateRequest): LanGenerateResponse
    suspend fun embed(host: String, port: Int, request: LanEmbedRequest): LanEmbedResponse
}
