package com.bhaskar.tangle.data.parsing

import com.bhaskar.tangle.TangleApplication
import java.io.File
import java.util.UUID

actual fun readTextFromFile(path: String): String {
    return File(path).readText()
}

actual fun writeTextToNewFile(text: String): String {
    val baseDir = TangleApplication.appContext?.getExternalFilesDir(null) ?: File(System.getProperty("java.io.tmpdir"))
    val dir = File(baseDir, "items").apply { mkdirs() }
    val file = File(dir, "${UUID.randomUUID()}.txt")
    file.writeText(text)
    return file.absolutePath
}
