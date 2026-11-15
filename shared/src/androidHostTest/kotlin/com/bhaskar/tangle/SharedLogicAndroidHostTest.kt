package com.bhaskar.tangle

import kotlin.test.Test
import kotlin.test.assertEquals

class SharedLogicAndroidHostTest {

    @Test
    fun androidHostEnvironmentInitializes() {
        assertEquals(3, 1 + 2)
    }
}