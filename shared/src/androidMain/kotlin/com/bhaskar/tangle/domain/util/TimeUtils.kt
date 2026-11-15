package com.bhaskar.tangle.domain.util

import kotlin.time.Clock
import kotlin.time.Instant

actual fun getCurrentInstant(): Instant = Clock.System.now()
