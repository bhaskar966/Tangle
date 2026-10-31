@file:Suppress("DEPRECATION")
package com.bhaskar.tangle.domain.model

import kotlinx.datetime.Instant

data class Item(
    val id: ItemId,
    val contentType: ContentType,
    val rawStoragePath: String,
    val extractedText: String?,
    val extractionStatus: ExtractionStatus,
    val capturedAt: Instant,
    val spaceId: SpaceId?,
    val clusterExplanation: ClusterExplanation?
)
