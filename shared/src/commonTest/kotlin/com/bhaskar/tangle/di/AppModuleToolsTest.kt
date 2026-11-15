package com.bhaskar.tangle.di

import com.bhaskar.tangle.data.tools.AnswerFromContextToolImpl
import com.bhaskar.tangle.data.tools.SuggestSpaceToolImpl
import com.bhaskar.tangle.data.tools.SummarizeSpaceToolImpl
import com.bhaskar.tangle.domain.fakes.FakeItemRepository
import com.bhaskar.tangle.domain.fakes.FakeSpaceRepository
import com.bhaskar.tangle.domain.fakes.FakeVectorStoreRepository
import com.bhaskar.tangle.domain.inference.BaseOnDeviceInferenceClient
import com.bhaskar.tangle.domain.inference.InferenceResult
import com.bhaskar.tangle.domain.inference.ModelRole
import com.bhaskar.tangle.domain.inference.OnDeviceInferenceClient
import com.bhaskar.tangle.domain.model.AgentToolSpec
import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.model.ExtractionStatus
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.repository.ItemRepository
import com.bhaskar.tangle.domain.repository.SpaceRepository
import com.bhaskar.tangle.domain.repository.VectorStoreRepository
import com.bhaskar.tangle.domain.tools.AgentTool
import com.bhaskar.tangle.domain.tools.AnswerFromContextInput
import com.bhaskar.tangle.domain.tools.AnswerFromContextOutput
import com.bhaskar.tangle.domain.tools.SuggestSpaceActionsInput
import com.bhaskar.tangle.domain.tools.SuggestSpaceActionsOutput
import com.bhaskar.tangle.domain.tools.SuggestSpaceInput
import com.bhaskar.tangle.domain.tools.SuggestSpaceOutput
import com.bhaskar.tangle.domain.tools.SummarizeSpaceInput
import com.bhaskar.tangle.domain.tools.SummarizeSpaceOutput
import com.bhaskar.tangle.domain.usecase.ClusterItemUseCase
import com.bhaskar.tangle.domain.usecase.ScopedChatUseCase
import com.bhaskar.tangle.domain.util.getCurrentInstant
import kotlinx.coroutines.runBlocking
import org.koin.core.qualifier.named
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AppModuleToolsTest {

    @Test
    fun resolvesAgentToolsWithoutTypeCollision() {
        val fakeInference = object : BaseOnDeviceInferenceClient() {
            override val isAvailable: Boolean = true
            override suspend fun runTask(
                prompt: String,
                availableTools: List<AgentToolSpec>,
                role: ModelRole
            ): InferenceResult = InferenceResult.Success("Finance", null)
        }
        val koin = koinApplication {
            modules(
                module {
                    single<OnDeviceInferenceClient> { fakeInference }
                    single<AgentTool<SuggestSpaceInput, SuggestSpaceOutput>>(named("suggestSpace")) { SuggestSpaceToolImpl(get()) }
                    single<AgentTool<SummarizeSpaceInput, SummarizeSpaceOutput>>(named("summarizeSpace")) { SummarizeSpaceToolImpl(get()) }
                    single<AgentTool<AnswerFromContextInput, AnswerFromContextOutput>>(named("answerFromContext")) { AnswerFromContextToolImpl(get()) }
                }
            )
        }.koin

        val suggestTool = koin.get<AgentTool<SuggestSpaceInput, SuggestSpaceOutput>>(named("suggestSpace"))
        val summarizeTool = koin.get<AgentTool<SummarizeSpaceInput, SummarizeSpaceOutput>>(named("summarizeSpace"))
        val answerTool = koin.get<AgentTool<AnswerFromContextInput, AnswerFromContextOutput>>(named("answerFromContext"))

        assertIs<SuggestSpaceToolImpl>(suggestTool)
        assertIs<SummarizeSpaceToolImpl>(summarizeTool)
        assertIs<AnswerFromContextToolImpl>(answerTool)
    }

    @Test
    fun resolvesCoreUseCasesFromAppModule() = runBlocking {
        val fakeInference = object : BaseOnDeviceInferenceClient() {
            override val isAvailable: Boolean = true
            override suspend fun runTask(
                prompt: String,
                availableTools: List<AgentToolSpec>,
                role: ModelRole
            ): InferenceResult = InferenceResult.Success("Tokyo Trip", null)
        }
        val koin = koinApplication {
            allowOverride(true)
            modules(
                appModule,
                module {
                    single<OnDeviceInferenceClient> { fakeInference }
                    single<ItemRepository> { FakeItemRepository() }
                    single<SpaceRepository> { FakeSpaceRepository() }
                    single<VectorStoreRepository> { FakeVectorStoreRepository() }
                }
            )
        }.koin

        val clusterUseCase = koin.get<ClusterItemUseCase>()
        val scopedChatUseCase = koin.get<ScopedChatUseCase>()
        val itemRepo = koin.get<ItemRepository>()

        val item = Item(
            id = ItemId("koin-item-1"),
            contentType = ContentType.TEXT,
            rawStoragePath = "",
            extractedText = "Flight to Tokyo Narita on Dec 15, 2026",
            extractionStatus = ExtractionStatus.SUCCESS,
            capturedAt = getCurrentInstant(),
            spaceId = null,
            clusterExplanation = null
        )
        itemRepo.save(item)

        // Executes both SuggestSpaceTool and SummarizeSpaceTool resolved from appModule
        clusterUseCase.execute(item, FloatArray(128))
        val clustered = itemRepo.getById(item.id)
        assertNotNull(clustered?.spaceId)

        // Executes AnswerFromContextTool resolved from appModule
        val answer = scopedChatUseCase.execute("Where is the flight going?",
            clustered.spaceId, FloatArray(128))
        assertEquals("Tokyo Trip", answer)

        // Resolves SuggestSpaceActionsTool from appModule with named("SuggestSpaceActionsTool")
        val actionsTool = koin.get<AgentTool<SuggestSpaceActionsInput, SuggestSpaceActionsOutput>>(
            named("SuggestSpaceActionsTool")
        )
        val actionsOut = actionsTool.execute(
            SuggestSpaceActionsInput(
                spaceName = "Tokyo Trip",
                itemSnippets = listOf("Flight NH105 on Dec 15, 2026 costing $450")
            )
        )
        assertTrue(actionsOut.actions.isNotEmpty())
    }
}
