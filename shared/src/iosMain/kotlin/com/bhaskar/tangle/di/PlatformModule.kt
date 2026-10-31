package com.bhaskar.tangle.di

import com.bhaskar.tangle.data.inference.IosInferenceClient
import com.bhaskar.tangle.domain.inference.InferenceClient
import com.bhaskar.tangle.domain.inference.OnDeviceInferenceClient
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.platform.FileIngestor
import com.bhaskar.tangle.domain.platform.IosFileIngestor
import com.bhaskar.tangle.domain.platform.ItemProcessingScheduler
import com.bhaskar.tangle.domain.usecase.ProcessItemUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.core.module.Module
import org.koin.dsl.module

class IosItemProcessingScheduler(
    private val processItemUseCaseProvider: () -> ProcessItemUseCase
) : ItemProcessingScheduler {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun scheduleItemProcessing(itemId: ItemId) {
        val useCase = processItemUseCaseProvider()
        if (!useCase.tryEnqueue(itemId)) return
        scope.launch {
            useCase.executeAndDrainPending(itemId)
        }
    }
}

actual fun platformModule(): Module = module {
    single<OnDeviceInferenceClient> { IosInferenceClient() }
    single<InferenceClient> { get<OnDeviceInferenceClient>() }
    single<ItemProcessingScheduler> { IosItemProcessingScheduler { get() } }
    single { IosFileIngestor(get(), get()) }
    single<FileIngestor> { get<IosFileIngestor>() }
}
