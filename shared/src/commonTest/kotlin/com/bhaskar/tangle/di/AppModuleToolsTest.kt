package com.bhaskar.tangle.di

import com.bhaskar.tangle.data.tools.AnswerFromContextToolImpl
import com.bhaskar.tangle.data.tools.SuggestSpaceToolImpl
import com.bhaskar.tangle.data.tools.SummarizeSpaceToolImpl
import com.bhaskar.tangle.domain.inference.InferenceResult
import com.bhaskar.tangle.domain.inference.OnDeviceInferenceClient
import com.bhaskar.tangle.domain.model.AgentToolSpec
import com.bhaskar.tangle.domain.tools.AgentTool
import com.bhaskar.tangle.domain.tools.AnswerFromContextInput
import com.bhaskar.tangle.domain.tools.AnswerFromContextOutput
import com.bhaskar.tangle.domain.tools.SuggestSpaceInput
import com.bhaskar.tangle.domain.tools.SuggestSpaceOutput
import com.bhaskar.tangle.domain.tools.SummarizeSpaceInput
import com.bhaskar.tangle.domain.tools.SummarizeSpaceOutput
import org.koin.core.qualifier.named
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertIs

class AppModuleToolsTest {

    @Test
    fun named_AgentTool_bindings_do_not_collide_under_Koin_type_erasure() {
        val fakeInference = object : OnDeviceInferenceClient {
            override val isAvailable: Boolean = true
            override suspend fun runTask(
                prompt: String,
                availableTools: List<AgentToolSpec>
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
    fun real_appModule_resolves_and_executes_ClusterItemUseCase_and_ScopedChatUseCase_without_ClassCastException() = kotlinx.coroutines.runBlocking {
        val fakeInference = object : OnDeviceInferenceClient {
            override val isAvailable: Boolean = true
            override suspend fun runTask(
                prompt: String,
                availableTools: List<AgentToolSpec>
            ): InferenceResult = InferenceResult.Success("Tokyo Trip", null)
        }
        val koin = koinApplication {
            allowOverride(true)
            modules(
                appModule,
                module {
                    single<OnDeviceInferenceClient> { fakeInference }
                    single<com.bhaskar.tangle.domain.repository.ItemRepository> { com.bhaskar.tangle.domain.fakes.FakeItemRepository() }
                    single<com.bhaskar.tangle.domain.repository.SpaceRepository> { com.bhaskar.tangle.domain.fakes.FakeSpaceRepository() }
                    single<com.bhaskar.tangle.domain.repository.VectorStoreRepository> { com.bhaskar.tangle.domain.fakes.FakeVectorStoreRepository() }
                }
            )
        }.koin

        val clusterUseCase = koin.get<com.bhaskar.tangle.domain.usecase.ClusterItemUseCase>()
        val scopedChatUseCase = koin.get<com.bhaskar.tangle.domain.usecase.ScopedChatUseCase>()
        val itemRepo = koin.get<com.bhaskar.tangle.domain.repository.ItemRepository>()

        val item = com.bhaskar.tangle.domain.model.Item(
            id = com.bhaskar.tangle.domain.model.ItemId("koin-item-1"),
            contentType = com.bhaskar.tangle.domain.model.ContentType.TEXT,
            rawStoragePath = "",
            extractedText = "Flight to Tokyo Narita on Dec 15, 2026",
            extractionStatus = com.bhaskar.tangle.domain.model.ExtractionStatus.SUCCESS,
            capturedAt = com.bhaskar.tangle.domain.util.getCurrentInstant(),
            spaceId = null,
            clusterExplanation = null
        )
        itemRepo.save(item)

        // Executes both SuggestSpaceTool and SummarizeSpaceTool resolved from appModule
        clusterUseCase.execute(item, FloatArray(128))
        val clustered = itemRepo.getById(item.id)
        kotlin.test.assertNotNull(clustered?.spaceId)

        // Executes AnswerFromContextTool resolved from appModule
        val answer = scopedChatUseCase.execute("Where is the flight going?",
            clustered.spaceId, FloatArray(128))
        kotlin.test.assertEquals("Tokyo Trip", answer)

        // Resolves SuggestSpaceActionsTool from appModule with named("SuggestSpaceActionsTool")
        val actionsTool = koin.get<AgentTool<com.bhaskar.tangle.domain.tools.SuggestSpaceActionsInput, com.bhaskar.tangle.domain.tools.SuggestSpaceActionsOutput>>(
            named("SuggestSpaceActionsTool")
        )
        val actionsOut = actionsTool.execute(
            com.bhaskar.tangle.domain.tools.SuggestSpaceActionsInput(
                spaceName = "Tokyo Trip",
                itemSnippets = listOf("Flight NH105 on Dec 15, 2026 costing $450")
            )
        )
        kotlin.test.assertTrue(actionsOut.actions.isNotEmpty())
    }
}
