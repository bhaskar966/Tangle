package com.bhaskar.tangle.data.parsing

import java.io.File
import java.util.UUID

actual fun readTextFromFile(path: String): String {
    return File(path).readText()
}

actual fun writeTextToNewFile(text: String): String {
    val dir = File(System.getProperty("user.home"), ".tangle/items").apply { mkdirs() }
    val file = File(dir, "${UUID.randomUUID()}.txt")
    file.writeText(text)
    return file.absolutePath
}
