package com.bhaskar.tangle.data.network

import com.bhaskar.tangle.domain.inference.InferenceConstants
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable

suspend fun downloadWithKtor(
    url: String,
    onProgress: (Int) -> Unit,
    onChunk: (ByteArray, Int) -> Unit
) {
    val client = HttpClient {
        followRedirects = true
        install(HttpTimeout) {
            connectTimeoutMillis = InferenceConstants.KTOR_CONNECT_TIMEOUT_MS
            socketTimeoutMillis = InferenceConstants.KTOR_SOCKET_TIMEOUT_MS
        }
    }
    try {
        client.prepareGet(url) {
            header(HttpHeaders.UserAgent, InferenceConstants.USER_AGENT_TANGLE)
        }.execute { response ->
            if (!response.status.isSuccess()) {
                throw IllegalStateException("HTTP ${response.status.value} from $url")
            }
            val totalBytes = response.contentLength() ?: -1L
            val channel = response.bodyAsChannel()
            val buffer = ByteArray(InferenceConstants.KTOR_BUFFER_SIZE_BYTES)
            var downloadedBytes = 0L
            var lastPct = 0

            while (!channel.isClosedForRead) {
                val read = channel.readAvailable(buffer, 0, buffer.size)
                if (read <= 0) break
                onChunk(buffer, read)
                downloadedBytes += read
                if (totalBytes > 0L) {
                    val pct = ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 99)
                    if (pct > lastPct) {
                        lastPct = pct
                        onProgress(pct)
                    }
                }
            }
        }
    } finally {
        client.close()
    }
}
