package com.bhaskar.tangle.domain

import com.bhaskar.tangle.domain.network.PeerNetworkTransport
import com.bhaskar.tangle.data.persistence.ChatDao
import com.bhaskar.tangle.data.persistence.ChatMessageEntity
import com.bhaskar.tangle.domain.fakes.FakeItemRepository
import com.bhaskar.tangle.domain.fakes.FakeSpaceRepository
import com.bhaskar.tangle.domain.fakes.FakeVectorStoreRepository
import com.bhaskar.tangle.domain.inference.BaseOnDeviceInferenceClient
import com.bhaskar.tangle.domain.inference.CompositeInferenceClient
import com.bhaskar.tangle.domain.inference.CompositeVectorEmbeddingClient
import com.bhaskar.tangle.domain.inference.InferenceResult
import com.bhaskar.tangle.domain.inference.LanEmbedRequest
import com.bhaskar.tangle.domain.inference.LanEmbedResponse
import com.bhaskar.tangle.domain.inference.LanGenerateRequest
import com.bhaskar.tangle.domain.inference.LanGenerateResponse
import com.bhaskar.tangle.domain.inference.ModelRole
import com.bhaskar.tangle.domain.inference.VectorEmbeddingClient
import com.bhaskar.tangle.domain.model.AgentToolSpec
import com.bhaskar.tangle.domain.model.ClusterExplanation
import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.model.DecisionMethod
import com.bhaskar.tangle.domain.model.ExtractionStatus
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.Space
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.network.PeerNetworkController
import com.bhaskar.tangle.domain.network.PeerNodeInfo
import com.bhaskar.tangle.domain.network.PeerServerBridge
import com.bhaskar.tangle.domain.network.PeerSyncEngine
import com.bhaskar.tangle.domain.network.SyncMergeResponse
import com.bhaskar.tangle.domain.network.SyncPayload
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlin.time.Instant
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class PeerSyncAndMeshTest {

    private class InMemoryChatDao : ChatDao {
        private val messagesFlow = MutableStateFlow<List<ChatMessageEntity>>(emptyList())

        override fun getMessagesForSpace(spaceId: String): Flow<List<ChatMessageEntity>> =
            messagesFlow.map { list -> list.filter { it.spaceId == spaceId }.sortedBy { it.createdAt } }

        override suspend fun getAllMessages(): List<ChatMessageEntity> =
            messagesFlow.value.sortedBy { it.createdAt }

        override suspend fun insertMessage(message: ChatMessageEntity) {
            messagesFlow.value = messagesFlow.value.filterNot { it.id == message.id } + message
        }

        override suspend fun deleteMessagesForSpace(spaceId: String) {
            messagesFlow.value = messagesFlow.value.filterNot { it.spaceId == spaceId }
        }

        override suspend fun clearAllMessages() {
            messagesFlow.value = emptyList()
        }
    }

    private class DeviceNodeFixture(
        val nodeInfo: PeerNodeInfo
    ) {
        val spaceRepo = FakeSpaceRepository()
        val itemRepo = FakeItemRepository()
        val vectorStore = FakeVectorStoreRepository()
        val chatDao = InMemoryChatDao()
        val localFiles = mutableMapOf<String, ByteArray>()

        lateinit var syncEngine: PeerSyncEngine
    }

    @Test
    fun bidirectionalSyncConvergesWithoutDuplicates() = runBlocking {
        val deviceA = DeviceNodeFixture(
            PeerNodeInfo(
                deviceId = "dev-a",
                deviceName = "Pixel 9 Pro",
                platform = "Android",
                ipAddress = "192.168.1.10",
                port = 8462,
                isHostingAi = true,
                reasoningReady = true,
                actionReady = true,
                embeddingReady = true,
                itemCount = 4,
                spaceCount = 2
            )
        )
        val deviceB = DeviceNodeFixture(
            PeerNodeInfo(
                deviceId = "dev-b",
                deviceName = "iPhone 16 Pro",
                platform = "iOS",
                ipAddress = "192.168.1.20",
                port = 8462,
                isHostingAi = false,
                reasoningReady = false,
                actionReady = false,
                embeddingReady = false,
                itemCount = 2,
                spaceCount = 1
            )
        )

        val peerTransport = object : PeerNetworkTransport {
            override suspend fun getPeerInfo(host: String, port: Int): PeerNodeInfo = deviceB.nodeInfo
            override suspend fun generateAi(host: String, port: Int, request: LanGenerateRequest): LanGenerateResponse =
                error("Not used in sync test")
            override suspend fun embedAi(host: String, port: Int, request: LanEmbedRequest): LanEmbedResponse =
                error("Not used in sync test")
            override suspend fun fetchSnapshot(host: String, port: Int): SyncPayload =
                deviceB.syncEngine.buildLocalSnapshot(deviceB.nodeInfo)
            override suspend fun pushMerge(host: String, port: Int, payload: SyncPayload): SyncMergeResponse =
                deviceB.syncEngine.mergeSnapshot(payload, "http://${deviceA.nodeInfo.ipAddress}:${deviceA.nodeInfo.port}")
            override suspend fun downloadSharedFile(host: String, port: Int, fileName: String): ByteArray? {
                return if (host == deviceA.nodeInfo.ipAddress) {
                    deviceA.localFiles[fileName]
                } else {
                    deviceB.localFiles[fileName]
                }
            }
        }

        deviceA.syncEngine = PeerSyncEngine(
            spaceRepo = deviceA.spaceRepo,
            itemRepo = deviceA.itemRepo,
            vectorStore = deviceA.vectorStore,
            chatDao = deviceA.chatDao,
            transport = peerTransport,
            fileExistsChecker = { path -> deviceA.localFiles.containsKey(path.substringAfterLast('/')) },
            sharedFileWriter = { fileName, bytes ->
                deviceA.localFiles[fileName] = bytes
                "/deviceA/shared_items/$fileName"
            }
        )
        deviceB.syncEngine = PeerSyncEngine(
            spaceRepo = deviceB.spaceRepo,
            itemRepo = deviceB.itemRepo,
            vectorStore = deviceB.vectorStore,
            chatDao = deviceB.chatDao,
            transport = peerTransport,
            fileExistsChecker = { path -> deviceB.localFiles.containsKey(path.substringAfterLast('/')) },
            sharedFileWriter = { fileName, bytes ->
                deviceB.localFiles[fileName] = bytes
                "/deviceB/shared_items/$fileName"
            }
        )

        // Seed Device A: 2 Spaces, 4 Items, vectors, and chat messages
        val spaceA1 = Space(SpaceId("space-trip"), "Kraków Trip", Instant.fromEpochMilliseconds(1000L), 2, isUserCreated = true)
        val spaceA2 = Space(SpaceId("space-bills"), "Bills & Receipts", Instant.fromEpochMilliseconds(2000L), 2, isUserCreated = false)
        deviceA.spaceRepo.save(spaceA1)
        deviceA.spaceRepo.save(spaceA2)

        deviceA.localFiles["boarding_pass.pdf"] = "PDF_BYTES_LO3923".encodeToByteArray()

        val itemsA = listOf(
            Item(
                id = ItemId("item-a1"),
                contentType = ContentType.PDF,
                rawStoragePath = "/deviceA/shared_items/boarding_pass.pdf",
                extractedText = "LOT Polish Airlines LO3923 Boarding Pass",
                extractionStatus = ExtractionStatus.SUCCESS,
                capturedAt = Instant.fromEpochMilliseconds(1010L),
                spaceId = spaceA1.id,
                clusterExplanation = ClusterExplanation(emptyList(), 0.92f, DecisionMethod.DETERMINISTIC_SIMILARITY)
            ),
            Item(
                id = ItemId("item-a2"),
                contentType = ContentType.TEXT,
                rawStoragePath = "Hotel Stary Booking",
                extractedText = "Hotel Stary Kraków Rynek Glowny",
                extractionStatus = ExtractionStatus.SUCCESS,
                capturedAt = Instant.fromEpochMilliseconds(1020L),
                spaceId = spaceA1.id,
                clusterExplanation = ClusterExplanation(emptyList(), 0.89f, DecisionMethod.AGENT_JUDGMENT)
            ),
            Item(
                id = ItemId("item-a3"),
                contentType = ContentType.TEXT,
                rawStoragePath = "Hetzner Invoice",
                extractedText = "Hetzner Cloud EUR 49.40",
                extractionStatus = ExtractionStatus.SUCCESS,
                capturedAt = Instant.fromEpochMilliseconds(2010L),
                spaceId = spaceA2.id,
                clusterExplanation = ClusterExplanation(emptyList(), 0.95f, DecisionMethod.DETERMINISTIC_SIMILARITY)
            ),
            Item(
                id = ItemId("item-a4"),
                contentType = ContentType.TEXT,
                rawStoragePath = "ConEdison Utility",
                extractedText = "ConEdison Electricity Bill $142.80",
                extractionStatus = ExtractionStatus.SUCCESS,
                capturedAt = Instant.fromEpochMilliseconds(2020L),
                spaceId = spaceA2.id,
                clusterExplanation = ClusterExplanation(emptyList(), 0.91f, DecisionMethod.DETERMINISTIC_SIMILARITY)
            )
        )
        itemsA.forEachIndexed { idx, item ->
            deviceA.itemRepo.save(item)
            deviceA.vectorStore.storeEmbedding(item.id, floatArrayOf(0.1f * (idx + 1), 0.5f, 0.9f), item.spaceId)
        }
        deviceA.chatDao.insertMessage(ChatMessageEntity("chat-1", spaceA1.id.value, "What is my flight?", true, 3000L))
        deviceA.chatDao.insertMessage(ChatMessageEntity("chat-2", spaceA1.id.value, "Flight LO3923.", false, 3001L))

        // Seed Device B: 1 Space and 2 Items +vectors + chat
        val spaceB1 = Space(SpaceId("space-ai"), "AI Research", Instant.fromEpochMilliseconds(4000L), 2, isUserCreated = true)
        deviceB.spaceRepo.save(spaceB1)
        val itemsB = listOf(
            Item(
                id = ItemId("item-b1"),
                contentType = ContentType.TEXT,
                rawStoragePath = "LiteRT-LM Notes",
                extractedText = "Gemma 4B + FunctionGemma 270M + EmbeddingGemma 300M",
                extractionStatus = ExtractionStatus.SUCCESS,
                capturedAt = Instant.fromEpochMilliseconds(4010L),
                spaceId = spaceB1.id,
                clusterExplanation = ClusterExplanation(emptyList(), 1.0f, DecisionMethod.USER_MANUAL)
            ),
            Item(
                id = ItemId("item-b2"),
                contentType = ContentType.TEXT,
                rawStoragePath = "Koog Agent Graph",
                extractedText = "Single-run Koog tool loop with schema validation",
                extractionStatus = ExtractionStatus.SUCCESS,
                capturedAt = Instant.fromEpochMilliseconds(4020L),
                spaceId = spaceB1.id,
                clusterExplanation = ClusterExplanation(emptyList(), 0.88f, DecisionMethod.DETERMINISTIC_SIMILARITY)
            )
        )
        itemsB.forEachIndexed { idx, item ->
            deviceB.itemRepo.save(item)
            deviceB.vectorStore.storeEmbedding(item.id, floatArrayOf(0.8f, 0.2f * (idx + 1), 0.4f), item.spaceId)
        }
        deviceB.chatDao.insertMessage(ChatMessageEntity("chat-3", spaceB1.id.value, "Which models are in the cascade?", true, 5000L))

        // Connect & run bidirectional sync via PeerNetworkController on Device A
        val controllerA = PeerNetworkController(
            syncEngine = deviceA.syncEngine,
            transport = peerTransport,
            initialLocalNode = deviceA.nodeInfo
        )
        controllerA.updateRemoteEndpoint(deviceB.nodeInfo.ipAddress, deviceB.nodeInfo.port)
        val connectRes = controllerA.connectToPeer(autoTriggerSync = false)
        assertTrue(connectRes.isSuccess)

        val syncRes = controllerA.syncWithConnectedPeer()
        assertTrue(syncRes.isSuccess)
        assertEquals("Synced 3 Spaces, 6 Items", controllerA.state.value.lastSyncSummary)

        // Verify both Device A and Device B converged on the exact same 3 Spaces, 6 Items, vectors, chat history, and media file!
        val spacesOnA = deviceA.spaceRepo.observeAll().first().sortedBy { it.id.value }
        val spacesOnB = deviceB.spaceRepo.observeAll().first().sortedBy { it.id.value }
        assertEquals(3, spacesOnA.size)
        assertEquals(3, spacesOnB.size)
        assertEquals(spacesOnA.map { it.id to it.itemCount }, spacesOnB.map { it.id to it.itemCount })

        val itemsOnA = deviceA.itemRepo.observeAll().first().sortedBy { it.id.value }
        val itemsOnB = deviceB.itemRepo.observeAll().first().sortedBy { it.id.value }
        assertEquals(6, itemsOnA.size)
        assertEquals(6, itemsOnB.size)
        assertEquals(itemsOnA.map { it.id }, itemsOnB.map { it.id })

        // Verify vectors were transferred to both devices without recomputation
        assertEquals(6, deviceA.vectorStore.embeddings.size)
        assertEquals(6, deviceB.vectorStore.embeddings.size)
        for (item in itemsOnA) {
            val vecA = deviceA.vectorStore.getEmbedding(item.id)
            val vecB = deviceB.vectorStore.getEmbedding(item.id)
            assertNotNull(vecA)
            assertNotNull(vecB)
            assertContentEquals(vecA, vecB)
        }

        // Verify chat messages converged (3 total across both spaces)
        assertEquals(3, deviceA.chatDao.getAllMessages().size)
        assertEquals(3, deviceB.chatDao.getAllMessages().size)

        // Verify media file boarding_pass.pdf was downloaded onto Device B and path rewritten
        assertTrue(deviceB.localFiles.containsKey("boarding_pass.pdf"))
        val syncedPdfOnB = deviceB.itemRepo.getById(ItemId("item-a1"))!!
        assertEquals("/deviceB/shared_items/boarding_pass.pdf", syncedPdfOnB.rawStoragePath)

        // Re-running sync is idempotent (still 3 Spaces, 6 Items, 3 Chat messages)
        controllerA.syncWithConnectedPeer()
        assertEquals(3, deviceA.spaceRepo.observeAll().first().size)
        assertEquals(6, deviceA.itemRepo.observeAll().first().size)
        assertEquals(3, deviceA.chatDao.getAllMessages().size)
    }

    @Test
    fun routesInferenceToHostPeerAndFallsBackOnDisconnect() = runBlocking {
        var peerReachable = true
        val recordedRolesOnPeer = mutableListOf<String>()

        val fakeTransport = object : PeerNetworkTransport {
            override suspend fun getPeerInfo(host: String, port: Int): PeerNodeInfo {
                if (!peerReachable) throw RuntimeException("Peer unreachable")
                return PeerNodeInfo(
                    deviceId = "peer-mac",
                    deviceName = "Bhaskar's MacBook",
                    platform = "Desktop",
                    ipAddress = host,
                    port = port,
                    isHostingAi = true,
                    reasoningReady = true,
                    actionReady = true,
                    embeddingReady = true,
                    itemCount = 8,
                    spaceCount = 3
                )
            }

            override suspend fun generateAi(
                host: String,
                port: Int,
                request: LanGenerateRequest
            ): LanGenerateResponse {
                if (!peerReachable) throw RuntimeException("Peer disconnected")
                recordedRolesOnPeer += request.role
                return LanGenerateResponse(
                    text = "Peer(${request.role}): ${request.prompt}",
                    roleUsed = request.role,
                    durationMs = 11L
                )
            }

            override suspend fun embedAi(
                host: String,
                port: Int,
                request: LanEmbedRequest
            ): LanEmbedResponse {
                if (!peerReachable) throw RuntimeException("Peer disconnected")
                return LanEmbedResponse(
                    embedding = listOf(0.9f, 0.8f, 0.7f, 0.6f),
                    dimensions = 4
                )
            }

            override suspend fun fetchSnapshot(host: String, port: Int): SyncPayload = SyncPayload()
            override suspend fun pushMerge(host: String, port: Int, payload: SyncPayload): SyncMergeResponse =
                SyncMergeResponse(0, 0, 0, 0, 0)
            override suspend fun downloadSharedFile(host: String, port: Int, fileName: String): ByteArray? = null
        }

        val localCalls = mutableListOf<ModelRole>()
        val fakeLocalClient = object : BaseOnDeviceInferenceClient() {
            override val isAvailable: Boolean = true
            override var loadedRole: ModelRole? = null
            override suspend fun generateResponse(prompt: String, role: ModelRole): String {
                localCalls += role
                loadedRole = role
                return "Local(${role.name}): $prompt"
            }
            override suspend fun runTask(
                prompt: String,
                availableTools: List<AgentToolSpec>,
                role: ModelRole
            ): InferenceResult {
                localCalls += role
                loadedRole = role
                return InferenceResult.Success("LocalTask(${role.name})", null)
            }
            override suspend fun runTask(prompt: String, availableTools: List<AgentToolSpec>): InferenceResult =
                runTask(prompt, availableTools, ModelRole.REASONING)
        }

        val fakeLocalEmbedding = object : VectorEmbeddingClient {
            override suspend fun getEmbedding(text: String): FloatArray = floatArrayOf(0.1f, 0.2f, 0.3f, 0.4f)
        }

        val peerController = PeerNetworkController(transport = fakeTransport)
        peerController.updateRemoteEndpoint("192.168.1.42", 8462)
        peerController.connectToPeer(autoTriggerSync = false)
        peerController.setUseRemoteAi(true)

        val compositeLlm = CompositeInferenceClient(
            localClient = fakeLocalClient,
            peerController = peerController,
            peerTransport = fakeTransport
        )
        val compositeEmbedding = CompositeVectorEmbeddingClient(
            localClient = fakeLocalEmbedding,
            peerController = peerController,
            peerTransport = fakeTransport
        )

        // 1. Both REASONING and ACTION route to the hosting peer when useRemoteAi == true
        val reasoningOut = compositeLlm.generateResponse("Cluster item", ModelRole.REASONING)
        val actionOut = compositeLlm.generateResponse("Suggest actions", ModelRole.ACTION)
        val embedOut = compositeEmbedding.getEmbedding("Vectorize text")

        assertEquals("Peer(REASONING): Cluster item", reasoningOut)
        assertEquals("Peer(ACTION): Suggest actions", actionOut)
        assertEquals(listOf("REASONING", "ACTION"), recordedRolesOnPeer)
        assertTrue(localCalls.isEmpty())
        assertContentEquals(floatArrayOf(0.9f, 0.8f, 0.7f, 0.6f), embedOut)
        assertEquals("Peer AI (Bhaskar's MacBook)", compositeLlm.telemetry.value.activeBackend)

        // 2. Disabling useRemoteAi routes immediately to On-Device LiteRT-LM
        peerController.setUseRemoteAi(false)
        val localOut = compositeLlm.generateResponse("Offline prompt", ModelRole.REASONING)
        assertEquals("Local(REASONING): Offline prompt", localOut)
        assertEquals(listOf(ModelRole.REASONING), localCalls)

        // 3. Re-enabling useRemoteAi when peer disconnects gracefully falls back to On-Device
        peerController.setUseRemoteAi(true)
        peerReachable = false
        val fallbackOut = compositeLlm.generateResponse("Fallback action", ModelRole.ACTION)
        val fallbackVec = compositeEmbedding.getEmbedding("Fallback embed")
        assertEquals("Local(ACTION): Fallback action", fallbackOut)
        assertContentEquals(floatArrayOf(0.1f, 0.2f, 0.3f, 0.4f), fallbackVec)
    }

    @Test
    fun discoversSubnetPeersAndFiltersSelf() = runBlocking {
        val localNode = PeerNodeInfo(
            deviceId = "self-device-id",
            deviceName = "My Pixel",
            platform = "Android",
            ipAddress = "192.168.1.10",
            port = 8462,
            isHostingAi = false,
            reasoningReady = false,
            actionReady = false,
            embeddingReady = false,
            itemCount = 2,
            spaceCount = 1
        )

        val macPeer = PeerNodeInfo(
            deviceId = "mac-device-id",
            deviceName = "Bhaskar's MacBook",
            platform = "Desktop",
            ipAddress = "192.168.1.42",
            port = 8462,
            isHostingAi = true,
            reasoningReady = true,
            actionReady = true,
            embeddingReady = true,
            itemCount = 12,
            spaceCount = 3
        )
        val iphonePeer = PeerNodeInfo(
            deviceId = "iphone-device-id",
            deviceName = "iPhone 16",
            platform = "iOS",
            ipAddress = "127.0.0.1", // tests IP normalization to probed candidateIp
            port = 8462,
            isHostingAi = false,
            reasoningReady = false,
            actionReady = false,
            embeddingReady = false,
            itemCount = 5,
            spaceCount = 2
        )
        val selfLoopbackAlias = localNode.copy(ipAddress = "192.168.1.99")

        val fakeTransport = object : PeerNetworkTransport {
            override suspend fun getPeerInfo(host: String, port: Int): PeerNodeInfo {
                return when (host) {
                    "192.168.1.42" -> macPeer
                    "192.168.1.77" -> iphonePeer
                    "192.168.1.99" -> selfLoopbackAlias
                    else -> throw RuntimeException("No peer at $host")
                }
            }
            override suspend fun generateAi(host: String, port: Int, request: LanGenerateRequest): LanGenerateResponse =
                error("Not used")
            override suspend fun embedAi(host: String, port: Int, request: LanEmbedRequest): LanEmbedResponse =
                error("Not used")
            override suspend fun fetchSnapshot(host: String, port: Int): SyncPayload = SyncPayload()
            override suspend fun pushMerge(host: String, port: Int, payload: SyncPayload): SyncMergeResponse =
                SyncMergeResponse(0, 0, 0, 0, 0)
            override suspend fun downloadSharedFile(host: String, port: Int, fileName: String): ByteArray? = null
        }

        val controller = PeerNetworkController(
            transport = fakeTransport,
            initialLocalNode = localNode
        )

        val discovered = controller.scanForNearbyPeers()
        assertEquals(2, discovered.size)
        assertTrue(discovered.none { it.deviceId == localNode.deviceId })
        assertEquals(setOf("mac-device-id", "iphone-device-id"), discovered.map { it.deviceId }.toSet())

        val normalizedIphone = discovered.first { it.deviceId == "iphone-device-id" }
        assertEquals("192.168.1.77", normalizedIphone.ipAddress)
        assertEquals(discovered, controller.state.value.discoveredPeers)
    }

    @Test
    fun peerSyncToggleCouplesLocalServerAndAutoSync(): Unit = runBlocking {
        val localNode = PeerNodeInfo(
            deviceId = "self-device-id",
            deviceName = "Pixel 9 Pro",
            platform = "Android",
            ipAddress = "192.168.1.18",
            port = 8462,
            isHostingAi = false,
            reasoningReady = false,
            actionReady = false,
            embeddingReady = false,
            itemCount = 0,
            spaceCount = 0
        )
        var shouldStartSucceed = true
        val fakeBridge = object : PeerServerBridge {
            override var isRunning: Boolean = false
            override var activePort: Int = 8462
            override var isHostingAiEnabled: Boolean = false
            override suspend fun buildLocalNodeInfo(): PeerNodeInfo = localNode.copy(port = activePort)
            override fun start(port: Int): Boolean {
                if (!shouldStartSucceed) return false
                activePort = port
                isRunning = true
                return true
            }
            override fun stop() {
                isRunning = false
            }
        }
        val fakeTransport = object : PeerNetworkTransport {
            override suspend fun getPeerInfo(host: String, port: Int): PeerNodeInfo = localNode
            override suspend fun generateAi(host: String, port: Int, request: LanGenerateRequest): LanGenerateResponse =
                error("Not used")
            override suspend fun embedAi(host: String, port: Int, request: LanEmbedRequest): LanEmbedResponse =
                error("Not used")
            override suspend fun fetchSnapshot(host: String, port: Int): SyncPayload = SyncPayload()
            override suspend fun pushMerge(host: String, port: Int, payload: SyncPayload): SyncMergeResponse =
                SyncMergeResponse(0, 0, 0, 0, 0)
            override suspend fun downloadSharedFile(host: String, port: Int, fileName: String): ByteArray? = null
        }

        val controller = PeerNetworkController(
            serverBridge = fakeBridge,
            transport = fakeTransport,
            initialLocalNode = localNode
        )

        // Default state starts stopped with auto-sync off
        assertFalse(controller.state.value.serverRunning)
        assertFalse(controller.state.value.autoSyncEnabled)

        // Enabling peer sync starts server and enables auto-sync together
        controller.setPeerSyncEnabled(true)
        assertTrue(fakeBridge.isRunning)
        assertTrue(controller.state.value.serverRunning)
        assertTrue(controller.state.value.autoSyncEnabled)

        // Disabling stops server and turns off auto-sync together
        controller.setPeerSyncEnabled(false)
        assertFalse(fakeBridge.isRunning)
        assertFalse(controller.state.value.serverRunning)
        assertFalse(controller.state.value.autoSyncEnabled)

        // Failed server bind keeps both flags off and surfaces error
        shouldStartSucceed = false
        controller.setPeerSyncEnabled(true)
        assertFalse(controller.state.value.serverRunning)
        assertFalse(controller.state.value.autoSyncEnabled)
        assertNotNull(controller.state.value.error)
    }
}
