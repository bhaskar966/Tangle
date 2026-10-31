package com.bhaskar.tangle.di

import com.bhaskar.tangle.TangleApplication
import com.bhaskar.tangle.data.inference.AndroidInferenceClient
import com.bhaskar.tangle.data.platform.ShareIntentHandler
import com.bhaskar.tangle.data.platform.WorkManagerScheduler
import com.bhaskar.tangle.domain.inference.InferenceClient
import com.bhaskar.tangle.domain.inference.ModelStatus
import com.bhaskar.tangle.domain.inference.OnDeviceInferenceClient
import com.bhaskar.tangle.domain.platform.ItemProcessingScheduler
import org.koin.core.module.Module
import org.koin.dsl.module
import java.io.File

actual fun platformModule(): Module = module {
    single<OnDeviceInferenceClient> {
        val context = TangleApplication.appContext ?: throw IllegalStateException("Context not initialized")
        val modelPath = File(context.filesDir, ModelStatus.DEFAULT_LLM_FILE).absolutePath
        AndroidInferenceClient(modelPath)
    }
    single<InferenceClient> { get<OnDeviceInferenceClient>() }
    single {
        val context = TangleApplication.appContext ?: throw IllegalStateException("Context not initialized")
        WorkManagerScheduler(context) { get() }
    }
    single<ItemProcessingScheduler> { get<WorkManagerScheduler>() }
    factory {
        val context = TangleApplication.appContext ?: throw IllegalStateException("Context not initialized")
        ShareIntentHandler(context, get(), get())
    }
}
