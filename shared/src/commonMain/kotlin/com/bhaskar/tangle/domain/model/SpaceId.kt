package com.bhaskar.tangle.domain.model

import kotlin.jvm.JvmInline

const val GLOBAL_SPACE_ID = "__GLOBAL__"
const val GLOBAL_SPACE_NAME = "All Memories"

@JvmInline value class SpaceId(val value: String)
