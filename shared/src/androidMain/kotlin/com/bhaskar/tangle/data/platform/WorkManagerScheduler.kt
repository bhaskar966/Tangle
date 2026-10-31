package com.bhaskar.tangle.data.platform

import android.content.Context
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.platform.ItemProcessingScheduler
import com.bhaskar.tangle.domain.usecase.ProcessItemUseCase

class WorkManagerScheduler(
    private val context: Context,
    private val processItemUseCaseProvider: () -> ProcessItemUseCase
) : ItemProcessingScheduler {
    override fun scheduleItemProcessing(itemId: ItemId) {
        if (!processItemUseCaseProvider().tryEnqueue(itemId)) {
            return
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
