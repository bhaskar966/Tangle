package com.bhaskar.tangle.domain.usecase

import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.model.ExtractionStatus
import com.bhaskar.tangle.domain.model.Item
import com.bhaskar.tangle.domain.model.ItemId
import com.bhaskar.tangle.domain.repository.ItemRepository
import com.bhaskar.tangle.domain.util.getCurrentInstant
import kotlinx.datetime.Clock
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

class CaptureItemUseCase(private val itemRepo: ItemRepository) {
    suspend fun execute(contentType: ContentType, rawPath: String): Item {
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
        return item
    }
}
