package com.bhaskar.tangle.domain.platform

import com.bhaskar.tangle.domain.model.ItemId

interface ItemProcessingScheduler {
    fun scheduleItemProcessing(itemId: ItemId)
}
