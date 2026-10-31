package com.bhaskar.tangle.domain

import com.bhaskar.tangle.data.persistence.EmbeddingDao
import com.bhaskar.tangle.data.persistence.EmbeddingEntity
import com.bhaskar.tangle.data.persistence.InMemoryVectorStoreRepository
import com.bhaskar.tangle.domain.inference.InferenceResult
import com.bhaskar.tangle.domain.inference.ModelRole
import com.bhaskar.tangle.domain.inference.ModelStatus
import com.bhaskar.tangle.domain.inference.OnDeviceInferenceClient
import com.bhaskar.tangle.domain.model.AgentToolSpec
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.SpaceId
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ModelCascadeAndVectorPersistenceTest {

    private class FakePersistentEmbeddingDao : EmbeddingDao {
        val rows = mutableMapOf<String, EmbeddingEntity>()
        var findAllCount = 0

        override suspend fun insert(embedding: EmbeddingEntity) {
            rows[embedding.itemId] = embedding
        }

        override suspend fun findAll(): List<EmbeddingEntity> {
            findAllCount++
            return rows.values.toList()
        }

        override suspend fun deleteByItemId(itemId: String) {
            rows.remove(itemId)
        }

        override suspend fun deleteAll() {
            rows.clear()
        }
    }

    @Test
    fun vector_store_persists_across_repository_instances_and_bulk_hydrates_once() = runBlocking {
        val sharedDao = FakePersistentEmbeddingDao()
        val repoInstance1 = InMemoryVectorStoreRepository(sharedDao)

        val item1 = ItemId("item-1")
        val item2 = ItemId("item-2")
        val spaceA = SpaceId("space-a")
        repoInstance1.upsertVector(item1, floatArrayOf(1f, 0f, 0f), spaceA)
        repoInstance1.upsertVector(item2, floatArrayOf(0f, 1f, 0f), spaceA)

        // Second repository instance simulates app restart reading from the same Room DAO
        val repoInstance2 = InMemoryVectorStoreRepository(sharedDao)
        val initialFindAllCalls = sharedDao.findAllCount

        val matches1 = repoInstance2.findSimilar(floatArrayOf(1f, 0f, 0f), topK = 5, threshold = 0.8f)
        val matches2 = repoInstance2.findSimilarWithinSpace(floatArrayOf(0f, 1f, 0f), spaceA, topK = 5)

        // Bulk hydration from Room happened only once for repoInstance2
        assertEquals(initialFindAllCalls + 1, sharedDao.findAllCount)
        assertEquals(1, matches1.size)
        assertEquals(item1, matches1.first().itemId)
        assertEquals(2, matches2.size)
        assertEquals(item2, matches2.first().itemId)

        // Removing a vector updates both memory and Room DAO
        repoInstance2.removeVector(item1)
        assertTrue(item1.value !in sharedDao.rows)
        val afterRemove = InMemoryVectorStoreRepository(sharedDao).findSimilar(floatArrayOf(1f, 0f, 0f), topK = 5, threshold = 0.8f)
        assertTrue(afterRemove.isEmpty())

        // Clearing all vectors empties both memory and Room DAO
        repoInstance2.clearAll()
        assertTrue(sharedDao.rows.isEmpty())
    }

    @Test
    fun role_resolution_falls_back_gracefully_when_only_one_LLM_is_present() {
        val onlyReasoning = listOf(ModelStatus.DEFAULT_LLM_FILE, ModelStatus.DEFAULT_EMBEDDING_FILE)
        assertEquals(
            ModelRole.REASONING to ModelStatus.DEFAULT_LLM_FILE,
            ModelStatus.resolveLlmFileName(ModelRole.REASONING, onlyReasoning)
        )
        assertEquals(
            ModelRole.REASONING to ModelStatus.DEFAULT_LLM_FILE,
            ModelStatus.resolveLlmFileName(ModelRole.ACTION, onlyReasoning)
        )

        val onlyAction = listOf(ModelStatus.DEFAULT_ACTION_FILE)
        assertEquals(
            ModelRole.ACTION to ModelStatus.DEFAULT_ACTION_FILE,
            ModelStatus.resolveLlmFileName(ModelRole.ACTION, onlyAction)
        )
        assertEquals(
            ModelRole.ACTION to ModelStatus.DEFAULT_ACTION_FILE,
            ModelStatus.resolveLlmFileName(ModelRole.REASONING, onlyAction)
        )

        val bothLlms = listOf(ModelStatus.DEFAULT_LLM_FILE, ModelStatus.DEFAULT_ACTION_FILE)
        assertEquals(
            ModelRole.REASONING to ModelStatus.DEFAULT_LLM_FILE,
            ModelStatus.resolveLlmFileName(ModelRole.REASONING, bothLlms)
        )
        assertEquals(
            ModelRole.ACTION to ModelStatus.DEFAULT_ACTION_FILE,
            ModelStatus.resolveLlmFileName(ModelRole.ACTION, bothLlms)
        )

        val onlyEmbedding = listOf(ModelStatus.DEFAULT_EMBEDDING_FILE)
        assertNull(ModelStatus.resolveLlmFileName(ModelRole.REASONING, onlyEmbedding))
        assertNull(ModelStatus.resolveLlmFileName(ModelRole.ACTION, onlyEmbedding))
    }

    @Test
    fun InferenceClient_switches_active_role_exclusively_and_supports_eviction() = runBlocking {
        val availableFiles = mutableListOf(ModelStatus.DEFAULT_LLM_FILE, ModelStatus.DEFAULT_ACTION_FILE)
        val fakeClient = object : OnDeviceInferenceClient {
            override var loadedRole: ModelRole? = null
            override var loadedModelPath: String? = null
            override val isAvailable: Boolean
                get() = ModelStatus.resolveLlmFileName(ModelRole.REASONING, availableFiles) != null

            override suspend fun runTask(
                prompt: String,
                availableTools: List<AgentToolSpec>
            ): InferenceResult = runTask(prompt, availableTools, ModelRole.REASONING)

            override suspend fun runTask(
                prompt: String,
                availableTools: List<AgentToolSpec>,
                role: ModelRole
            ): InferenceResult {
                val resolved = ModelStatus.resolveLlmFileName(role, availableTools = availableFiles)
                    ?: return InferenceResult.Unavailable("No LLM")
                loadedRole = resolved.first
                loadedModelPath = "/models/${resolved.second}"
                return InferenceResult.Success("Handled by ${resolved.first}", null)
            }

            private fun ModelStatus.Companion.resolveLlmFileName(
                role: ModelRole,
                availableTools: Collection<String>
            ) = resolveLlmFileName(role, availableTools)

            override suspend fun evictActiveModel() {
                loadedRole = null
                loadedModelPath = null
            }
        }

        assertEquals("Handled by REASONING", fakeClient.generateResponse("Summarize", ModelRole.REASONING))
        assertEquals(ModelRole.REASONING, fakeClient.loadedRole)
        assertEquals("/models/${ModelStatus.DEFAULT_LLM_FILE}", fakeClient.loadedModelPath)

        assertEquals("Handled by ACTION", fakeClient.generateResponse("Run action", ModelRole.ACTION))
        assertEquals(ModelRole.ACTION, fakeClient.loadedRole)
        assertEquals("/models/${ModelStatus.DEFAULT_ACTION_FILE}", fakeClient.loadedModelPath)

        fakeClient.evictActiveModel()
        assertNull(fakeClient.loadedRole)
        assertNull(fakeClient.loadedModelPath)
    }
}
