package com.bhaskar.tangle.data.persistence

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "items")
data class ItemEntity(
    @PrimaryKey val id: String,
    val contentType: String,
    val rawStoragePath: String,
    val extractedText: String?,
    val extractionStatus: String,
    val capturedAt: Long,
    val spaceId: String?,
    val decisionMethod: String?,
    val similarityScore: Float?,
    // Storing matchedSignals as a comma-separated string for simplicity in v1
    // Format: "label1|detail1,label2|detail2"
    val matchedSignalsJson: String?
)
