package com.bhaskar.tangle.data.platform

import android.content.Context
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.platform.ItemProcessingScheduler
import com.bhaskar.tangle.domain.usecase.ProcessItemUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class WorkManagerScheduler(
    private val context: Context,
    private val processItemUseCaseProvider: () -> ProcessItemUseCase
) : ItemProcessingScheduler {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun scheduleItemProcessing(itemId: ItemId) {
        val useCase = processItemUseCaseProvider()
        if (!useCase.tryEnqueue(itemId)) {
            return
        }

        scope.launch {
            runCatching {
                useCase.drainPendingQueue(itemId)
            }
        }

        val inputData = Data.Builder()
            .putString(ItemProcessingWorker.KEY_ITEM_ID, itemId.value)
            .build()

        val request = OneTimeWorkRequestBuilder<ItemProcessingWorker>()
            .setInputData(inputData)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            "tangle_item_processing",
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request
        )
    }
}