package com.bhaskar.tangle.data.parsing

import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSFileManager
import platform.Foundation.NSString
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUUID
import platform.Foundation.stringWithContentsOfFile
import platform.Foundation.writeToFile
import platform.Foundation.NSUTF8StringEncoding

@OptIn(ExperimentalForeignApi::class)
actual fun readTextFromFile(path: String): String {
    if (path.isBlank()) return ""
    return if (NSFileManager.defaultManager.fileExistsAtPath(path)) {
        NSString.stringWithContentsOfFile(path, NSUTF8StringEncoding, null) ?: ""
    } else {
        path
    }
}

@OptIn(ExperimentalForeignApi::class)
actual fun writeTextToNewFile(text: String): String {
    val path = "${NSTemporaryDirectory()}${NSUUID().UUIDString}.txt"
    (text as NSString).writeToFile(path, true, NSUTF8StringEncoding, null)
    return path
}
