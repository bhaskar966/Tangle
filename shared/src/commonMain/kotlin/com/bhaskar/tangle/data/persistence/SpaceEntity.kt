package com.bhaskar.tangle.data.persistence

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "spaces")
data class SpaceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long,
    val itemCount: Int,
    val isUserCreated: Boolean = false
)
