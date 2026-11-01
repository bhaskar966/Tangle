@file:Suppress("DEPRECATION")
package com.bhaskar.tangle.domain.util

import kotlinx.datetime.Instant

expect fun getCurrentInstant(): Instant
