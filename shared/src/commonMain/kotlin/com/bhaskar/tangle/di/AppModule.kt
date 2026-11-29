package com.bhaskar.tangle.di

import com.bhaskar.tangle.data.network.KtorPeerNetworkTransport
import com.bhaskar.tangle.domain.network.PeerNetworkTransport
import com.bhaskar.tangle.data.parsing.ContentExtractorFactory
import com.bhaskar.tangle.data.parsing.createContentExtractorFactory
import com.bhaskar.tangle.data.persistence.ChatDao
import com.bhaskar.tangle.data.persistence.InMemoryVectorStoreRepository
import com.bhaskar.tangle.data.persistence.RoomChatRepository
import com.bhaskar.tangle.data.persistence.RoomItemRepository
import com.bhaskar.tangle.data.persistence.RoomSpaceRepository
import com.bhaskar.tangle.data.persistence.TangleDatabase
import com.bhaskar.tangle.data.persistence.createTangleDatabase
import com.bhaskar.tangle.data.tools.AnswerFromContextToolImpl
import com.bhaskar.tangle.data.tools.SuggestSpaceActionsToolImpl
import com.bhaskar.tangle.data.tools.SuggestSpaceToolImpl
import com.bhaskar.tangle.data.tools.SummarizeSpaceToolImpl
import com.bhaskar.tangle.domain.inference.CompositeInferenceClient
import com.bhaskar.tangle.domain.inference.CompositeVectorEmbeddingClient
import com.bhaskar.tangle.domain.inference.InferenceClient
import com.bhaskar.tangle.domain.inference.LanInferenceController
import com.bhaskar.tangle.domain.inference.ModelDownloader
import com.bhaskar.tangle.domain.inference.OnDeviceInferenceClient
import com.bhaskar.tangle.domain.inference.VectorEmbeddingClient
import com.bhaskar.tangle.data.network.createLanHttpClient
import com.bhaskar.tangle.domain.inference.getModelDownloader
import com.bhaskar.tangle.domain.inference.getVectorEmbeddingClient
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.network.PeerNetworkController
import com.bhaskar.tangle.domain.network.PeerServerBridge
import com.bhaskar.tangle.domain.network.PeerSyncEngine
import com.bhaskar.tangle.domain.network.TanglePeerServer
import com.bhaskar.tangle.domain.repository.ChatRepository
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
import com.bhaskar.tangle.domain.usecase.CaptureItemUseCase
import com.bhaskar.tangle.domain.usecase.ClusterItemUseCase
import com.bhaskar.tangle.domain.usecase.ExplainClusteringUseCase
import com.bhaskar.tangle.domain.usecase.OverrideClusterUseCase
import com.bhaskar.tangle.domain.usecase.ProcessItemUseCase
import com.bhaskar.tangle.domain.usecase.ScopedChatUseCase
import com.bhaskar.tangle.presentation.app.AppViewModel
import com.bhaskar.tangle.presentation.chat.ChatViewModel
import com.bhaskar.tangle.presentation.clusterexplain.ClusterExplainViewModel
import com.bhaskar.tangle.presentation.inbox.InboxViewModel
import com.bhaskar.tangle.presentation.search.SearchViewModel
import com.bhaskar.tangle.presentation.spaces.SpaceDetailViewModel
import com.bhaskar.tangle.presentation.spaces.SpacesViewModel
import org.koin.core.module.dsl.factoryOf
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.core.qualifier.named
import org.koin.dsl.module

val appModule = module {
    // Database
    single<TangleDatabase> { createTangleDatabase() }

    // DAOs
    single { get<TangleDatabase>().itemDao() }
    single { get<TangleDatabase>().spaceDao() }
    single { get<TangleDatabase>().embeddingDao() }
    single { get<TangleDatabase>().chatDao() }

    // Repositories
    single<ItemRepository> { RoomItemRepository(get()) }
    single<ChatRepository> { RoomChatRepository(get()) }
    single<SpaceRepository> {
        RoomSpaceRepository(
            get(),
            runCatching { get<ChatDao>() }.getOrNull()
        )
    }
    single<VectorStoreRepository> { InMemoryVectorStoreRepository(get()) }

    // Parsing, Peer Mesh Network & Inference Clients
    single<ContentExtractorFactory> { createContentExtractorFactory() }
    single<ModelDownloader> { getModelDownloader() }
    single { createLanHttpClient() }
    single<PeerNetworkTransport> { KtorPeerNetworkTransport(get()) }
    single<VectorEmbeddingClient>(named("localEmbeddingClient")) { getVectorEmbeddingClient() }
    single {
        PeerSyncEngine(
            spaceRepo = get(),
            itemRepo = get(),
            vectorStore = get(),
            chatDao = runCatching { get<ChatDao>() }.getOrNull(),
            transport = get(),
            chatRepository = runCatching { get<ChatRepository>() }.getOrNull()
        )
    }
    single<PeerServerBridge> {
        TanglePeerServer(
            localInferenceClient = get<OnDeviceInferenceClient>(),
            localEmbeddingClientProvider = { get(named("localEmbeddingClient")) },
            modelDownloaderProvider = { runCatching { get<ModelDownloader>() }.getOrNull() },
            itemRepo = get(),
            spaceRepo = get(),
            syncEngine = get()
        )
    }
    single {
        PeerNetworkController(
            httpClient = get(), serverBridge = get(), syncEngine = get(), transport = get()
        )
    }
    single { LanInferenceController(httpClient = get(), serverBridge = getOrNull()) }
    single<VectorEmbeddingClient> {
        CompositeVectorEmbeddingClient(
            localClient = get(named("localEmbeddingClient")),
            peerController = get(),
            httpClient = get(),
            peerTransport = get()
        )
    }
    single {
        CompositeInferenceClient(
            localClient = get<OnDeviceInferenceClient>(),
            peerController = get(),
            httpClient = get(),
            peerTransport = get()
        )
    }
    single<InferenceClient> { get<CompositeInferenceClient>() }

    // Tools (named qualifiers prevent Koin generic type erasure collisions)
    single<AgentTool<SuggestSpaceInput, SuggestSpaceOutput>>(named("suggestSpace")) {
        SuggestSpaceToolImpl(get<CompositeInferenceClient>())
    }
    single<AgentTool<SummarizeSpaceInput, SummarizeSpaceOutput>>(named("summarizeSpace")) {
        SummarizeSpaceToolImpl(get<CompositeInferenceClient>())
    }
    single<AgentTool<AnswerFromContextInput, AnswerFromContextOutput>>(named("answerFromContext")) {
        AnswerFromContextToolImpl(get<CompositeInferenceClient>())
    }
    single<AgentTool<SuggestSpaceActionsInput, SuggestSpaceActionsOutput>>(named("SuggestSpaceActionsTool")) {
        SuggestSpaceActionsToolImpl(get<InferenceClient>())
    }

    // Use Cases
    factoryOf(::CaptureItemUseCase)
    single { ProcessItemUseCase(get(), get(), get(), get(), getOrNull(), getOrNull<CompositeInferenceClient>()) }
    factory {
        ClusterItemUseCase(
            vectorStore = get(),
            itemRepo = get(),
            spaceRepo = get(),
            suggestSpaceTool = get(named("suggestSpace")),
            summarizeSpaceTool = get(named("summarizeSpace")),
            suggestSpaceActionsTool = get(named("SuggestSpaceActionsTool"))
        )
    }
    factory {
        ScopedChatUseCase(
            vectorStore = get(), itemRepo = get(), answerTool = get(named("answerFromContext"))
        )
    }
    factory { OverrideClusterUseCase(get(), get(), get(), get()) }
    factoryOf(::ExplainClusteringUseCase)

    // ViewModels
    viewModel {
        AppViewModel(
            spaceRepo = get(),
            captureItemUseCase = get(),
            processItemUseCase = get(),
            itemProcessingScheduler = get(),
            modelDownloader = get(),
            peerController = get(),
            compositeClient = get(),
            clipboardPasteHandler = get(),
            chatRepository = getOrNull()
        )
    }
    viewModel { (spaceId: SpaceId) ->
        ChatViewModel(
            spaceId = spaceId,
            scopedChatUseCase = get(),
            vectorEmbeddingClient = get(),
            chatRepository = getOrNull(),
            itemRepository = getOrNull(),
            spaceRepository = getOrNull()
        )
    }
    viewModel { (itemId: ItemId) ->
        ClusterExplainViewModel(itemId, get())
    }
    viewModelOf(::InboxViewModel)
    viewModelOf(::SearchViewModel)
    viewModelOf(::SpacesViewModel)
    viewModel { (spaceId: SpaceId) ->
        SpaceDetailViewModel(
            spaceId = spaceId,
            spaceRepo = get(),
            itemRepo = get(),
            overrideClusterUseCase = get(),
            suggestSpaceActionsTool = get(named("SuggestSpaceActionsTool")),
            processItemUseCase = get()
        )
    }
}
