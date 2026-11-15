package com.bhaskar.tangle.domain.model

import kotlin.time.Instant

data class Space(
    val id: SpaceId,
    val name: String,
    val createdAt: Instant,
    val itemCount: Int,
    val isUserCreated: Boolean = false
)
