package com.bhaskar.tangle.data.platform

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.usecase.ProcessItemUseCase
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class ItemProcessingWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params), KoinComponent {

    private val processItemUseCase: ProcessItemUseCase by inject()

    override suspend fun doWork(): Result {
        val itemIdStr = inputData.getString(KEY_ITEM_ID)

        return try {
            processItemUseCase.executeAndDrainPending(itemIdStr?.let { ItemId(it) })
            Result.success()
        } catch (e: Throwable) {
            e.printStackTrace()
            Result.failure()
        }
    }

    companion object {
        const val KEY_ITEM_ID = "item_id"
    }
}
