package com.bhaskar.tangle.domain.util

import kotlin.time.Instant
import kotlin.time.Clock

actual fun getCurrentInstant(): Instant = Clock.System.now()
