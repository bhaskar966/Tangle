package com.bhaskar.tangle.domain

import com.bhaskar.tangle.domain.inference.CompositeInferenceClient
import com.bhaskar.tangle.domain.inference.CompositeVectorEmbeddingClient
import com.bhaskar.tangle.domain.inference.InferenceResult
import com.bhaskar.tangle.domain.inference.LanEmbedRequest
import com.bhaskar.tangle.domain.inference.LanEmbedResponse
import com.bhaskar.tangle.domain.inference.LanGenerateRequest
import com.bhaskar.tangle.domain.inference.LanGenerateResponse
import com.bhaskar.tangle.domain.inference.LanHealthResponse
import com.bhaskar.tangle.domain.inference.LanInferenceController
import com.bhaskar.tangle.domain.inference.LanRemoteTransport
import com.bhaskar.tangle.domain.inference.ModelRole
import com.bhaskar.tangle.domain.inference.OnDeviceInferenceClient
import com.bhaskar.tangle.domain.inference.VectorEmbeddingClient
import com.bhaskar.tangle.domain.model.AgentToolSpec
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class LanCompositeInferenceTest {

    private class FakeLocalInferenceClient : OnDeviceInferenceClient {
        override val isAvailable: Boolean = true
        var localCalls: Int = 0
        var lastLocalRole: ModelRole? = null

        override suspend fun runTask(
            prompt: String,
            availableTools: List<AgentToolSpec>
        ): InferenceResult = runTask(prompt, availableTools, ModelRole.REASONING)

        override suspend fun runTask(
            prompt: String,
            availableTools: List<AgentToolSpec>,
            role: ModelRole
        ): InferenceResult {
            localCalls++
            lastLocalRole = role
            return InferenceResult.Success("local-${role.name}:$prompt", null)
        }
    }

    private class FakeLocalEmbeddingClient : VectorEmbeddingClient {
        var localCalls: Int = 0
        override suspend fun getEmbedding(text: String): FloatArray {
            localCalls++
            return floatArrayOf(0.1f, 0.2f, 0.3f)
        }
    }

    private class FakeLanTransport(
        var shouldFail: Boolean = false
    ) : LanRemoteTransport {
        var generateCalls: Int = 0
        var embedCalls: Int = 0
        var lastRequestedRole: String? = null
        var lastHost: String? = null

        override suspend fun getHealth(host: String, port: Int): LanHealthResponse {
            if (shouldFail) throw RuntimeException("Connection refused")
            return LanHealthResponse(
                hostName = "MacStudio-LAN",
                localIp = host,
                port = port,
                reasoningReady = true,
                actionReady = true,
                embeddingReady = true
            )
        }

        override suspend fun generate(
            host: String,
            port: Int,
            request: LanGenerateRequest
        ): LanGenerateResponse {
            if (shouldFail) throw RuntimeException("LAN timeout")
            generateCalls++
            lastHost = host
            lastRequestedRole = request.role
            return LanGenerateResponse(
                text = "remote-${request.role}:${request.prompt}",
                roleUsed = request.role,
                durationMs = 12L
            )
        }

        override suspend fun embed(
            host: String,
            port: Int,
            request: LanEmbedRequest
        ): LanEmbedResponse {
            if (shouldFail) throw RuntimeException("LAN embed error")
            embedCalls++
            return LanEmbedResponse(
                embedding = listOf(0.9f, 0.8f, 0.7f),
                dimensions = 3
            )
        }
    }

    @Test
    fun CompositeInferenceClient_routes_to_remote_LAN_host_when_enabled_and_preserves_role(): Unit = runBlocking {
        val localClient = FakeLocalInferenceClient()
        val transport = FakeLanTransport(shouldFail = false)
        val controller = LanInferenceController(transport = transport)
        controller.updateRemoteEndpoint("192.168.1.50", 8462)
        controller.setRemoteEnabled(true)

        val composite = CompositeInferenceClient(
            localClient = localClient,
            lanController = controller,
            transport = transport
        )

        val reasoningResp = composite.generateResponse("Explain cluster", ModelRole.REASONING)
        assertEquals("remote-REASONING:Explain cluster", reasoningResp)
        assertEquals("REASONING", transport.lastRequestedRole)
        assertEquals(0, localClient.localCalls)

        val actionResp = composite.generateResponse("Suggest actions", ModelRole.ACTION)
        assertEquals("remote-ACTION:Suggest actions", actionResp)
        assertEquals("ACTION", transport.lastRequestedRole)
        assertEquals(2, transport.generateCalls)
        assertEquals(0, localClient.localCalls)
    }

    @Test
    fun CompositeInferenceClient_and_CompositeVectorEmbeddingClient_fall_back_to_local_when_LAN_unreachable(): Unit = runBlocking {
        val localInference = FakeLocalInferenceClient()
        val localEmbedding = FakeLocalEmbeddingClient()
        val transport = FakeLanTransport(shouldFail = true)
        val controller = LanInferenceController(transport = transport)
        controller.updateRemoteEndpoint("192.168.1.99", 8462)
        controller.setRemoteEnabled(true)

        val compositeInference = CompositeInferenceClient(
            localClient = localInference,
            lanController = controller,
            transport = transport
        )
        val compositeEmbedding = CompositeVectorEmbeddingClient(
            localClient = localEmbedding,
            lanController = controller,
            transport = transport
        )

        val text = compositeInference.generateResponse("Action prompt", ModelRole.ACTION)
        assertEquals("local-ACTION:Action prompt", text)
        assertEquals(1, localInference.localCalls)
        assertEquals(ModelRole.ACTION, localInference.lastLocalRole)

        val vec = compositeEmbedding.getEmbedding("Tokyo flight")
        assertContentEquals(floatArrayOf(0.1f, 0.2f, 0.3f), vec)
        assertEquals(1, localEmbedding.localCalls)
    }

    @Test
    fun LanInferenceController_pingRemoteHost_updates_connection_state(): Unit = runBlocking {
        val transport = FakeLanTransport(shouldFail = false)
        val controller = LanInferenceController(transport = transport)
        controller.updateRemoteEndpoint("192.168.1.50", 8462)

        val ok = controller.pingRemoteHost()
        assertTrue(ok.isSuccess)
        assertEquals("MacStudio-LAN", controller.state.value.connectedHostInfo?.hostName)
        assertNotNull(controller.state.value.lastPingLatencyMs)

        transport.shouldFail = true
        val failed = controller.pingRemoteHost()
        assertTrue(failed.isFailure)
        assertNotNull(controller.state.value.connectionError)
    }
}
