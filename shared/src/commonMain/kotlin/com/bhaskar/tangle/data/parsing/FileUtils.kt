package com.bhaskar.tangle.data.parsing

expect fun readTextFromFile(path: String): String
expect fun writeTextToNewFile(text: String): String
expect fun writeBytesToNewFile(bytes: ByteArray, extension: String = "jpg"): String
expect fun extractPdfTextFromBytes(bytes: ByteArray): String?
expect fun deleteLocalFile(path: String)
