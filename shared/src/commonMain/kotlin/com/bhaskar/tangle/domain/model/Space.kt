@file:Suppress("DEPRECATION")
package com.bhaskar.tangle.domain.model

import kotlinx.datetime.Instant

data class Space(
    val id: SpaceId,
    val name: String,
    val createdAt: Instant,
    val itemCount: Int,
    val isUserCreated: Boolean = false
)
