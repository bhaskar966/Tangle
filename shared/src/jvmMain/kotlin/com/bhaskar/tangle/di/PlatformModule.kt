package com.bhaskar.tangle.di

import com.bhaskar.tangle.data.platform.DesktopFileIngestion
import com.bhaskar.tangle.domain.inference.DesktopInferenceClient
import com.bhaskar.tangle.domain.inference.DesktopLanInferenceServer
import com.bhaskar.tangle.domain.inference.DesktopLanServerBridge
import com.bhaskar.tangle.domain.inference.OnDeviceInferenceClient
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.platform.ItemProcessingScheduler
import com.bhaskar.tangle.domain.usecase.ProcessItemUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.core.module.Module
import org.koin.core.qualifier.named
import org.koin.dsl.module

class DesktopItemProcessingScheduler(
    private val processItemUseCaseProvider: () -> ProcessItemUseCase
) : ItemProcessingScheduler {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun scheduleItemProcessing(itemId: ItemId) {
        val useCase = processItemUseCaseProvider()
        if (!useCase.tryEnqueue(itemId)) return
        scope.launch {
            useCase.executeAndDrainPending(itemId)
        }
    }
}

actual fun platformModule(): Module = module {
    single<OnDeviceInferenceClient> { DesktopInferenceClient() }
    single<DesktopLanServerBridge> {
        DesktopLanInferenceServer(
            desktopInferenceClient = get(),
            desktopEmbeddingClient = get(named("localEmbeddingClient")),
            modelDownloader = get()
        )
    }
    single<ItemProcessingScheduler> { DesktopItemProcessingScheduler { get() } }
    factory { DesktopFileIngestion(get(), get()) }
}
