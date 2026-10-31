package com.bhaskar.tangle.data.persistence

import androidx.room.Entity

@Entity(tableName = "embeddings", primaryKeys = ["itemId"])
data class EmbeddingEntity(
    val itemId: String,
    val vector: FloatArray,
    val spaceId: String?
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || this::class != other::class) return false

        other as EmbeddingEntity

        if (itemId != other.itemId) return false
        if (!vector.contentEquals(other.vector)) return false
        if (spaceId != other.spaceId) return false

        return true
    }

    override fun hashCode(): Int {
        var result = itemId.hashCode()
        result = 31 * result + vector.contentHashCode()
        result = 31 * result + spaceId.hashCode()
        return result
    }
}
