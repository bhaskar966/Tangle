@file:Suppress("DEPRECATION")
package com.bhaskar.tangle.domain.util

import kotlinx.datetime.Instant
import kotlin.time.Clock

actual fun getCurrentInstant(): Instant = Instant.fromEpochMilliseconds(Clock.System.now().toEpochMilliseconds())
