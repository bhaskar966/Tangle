package com.bhaskar.tangle.domain.usecase

import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.model.ExtractionStatus
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.repository.ItemRepository
import com.bhaskar.tangle.domain.util.getCurrentInstant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlin.uuid.Uuid

class CaptureItemUseCase(private val itemRepo: ItemRepository) {
    suspend fun execute(contentType: ContentType, rawPath: String): Item = withContext(Dispatchers.IO) {
        val item = Item(
            id = ItemId(Uuid.random().toString()),
            contentType = contentType,
            rawStoragePath = rawPath,
            extractedText = null,
            extractionStatus = ExtractionStatus.PENDING,
            capturedAt = getCurrentInstant(),
            spaceId = null,
            clusterExplanation = null
        )
        itemRepo.save(item)
        item
    }
}
