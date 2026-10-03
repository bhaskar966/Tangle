package com.bhaskar.tangle

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform