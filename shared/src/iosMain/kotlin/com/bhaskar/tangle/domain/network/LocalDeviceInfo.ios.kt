package com.bhaskar.tangle.domain.network

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.interpretPointed
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.toKString
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUUID
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.writeToFile
import platform.UIKit.UIDevice
import platform.darwin.freeifaddrs
import platform.darwin.getifaddrs
import platform.darwin.ifaddrs
import platform.darwin.inet_ntoa
import platform.posix.AF_INET
import platform.posix.memcpy
import platform.posix.sockaddr_in

@OptIn(ExperimentalForeignApi::class)
actual fun getLocalDeviceInfo(): LocalDeviceInfo {
    val device = UIDevice.currentDevice
    val deviceId = device.identifierForVendor?.UUIDString ?: NSUUID().UUIDString
    val deviceName = device.name.ifBlank { "iOS Device" }
    return LocalDeviceInfo(
        deviceId = deviceId,
        deviceName = deviceName,
        platformName = "iOS",
        localIpAddress = resolveIosLocalIpv4()
    )
}

@OptIn(ExperimentalForeignApi::class)
actual fun getSharedItemsDirectoryPath(): String {
    val paths = NSSearchPathForDirectoriesInDomains(
        directory = NSApplicationSupportDirectory,
        domainMask = NSUserDomainMask,
        expandTilde = true
    )
    val baseDir = (paths.firstOrNull() as? String) ?: "/tmp"
    val sharedDir = "$baseDir/shared_items"
    val fileManager = NSFileManager.defaultManager
    if (!fileManager.fileExistsAtPath(sharedDir)) {
        fileManager.createDirectoryAtPath(
            path = sharedDir,
            withIntermediateDirectories = true,
            attributes = null,
            error = null
        )
    }
    return sharedDir
}

@OptIn(ExperimentalForeignApi::class)
actual fun localFileExists(path: String): Boolean {
    if (path.isBlank()) return false
    return NSFileManager.defaultManager.fileExistsAtPath(path)
}

@OptIn(ExperimentalForeignApi::class)
actual fun readLocalItemFileBytes(pathOrFileName: String): ByteArray? {
    if (pathOrFileName.isBlank()) return null
    val fileManager = NSFileManager.defaultManager
    val resolvedPath = when {
        fileManager.fileExistsAtPath(pathOrFileName) -> pathOrFileName
        else -> {
            val safeName = pathOrFileName.substringAfterLast('/')
            val candidate = "${getSharedItemsDirectoryPath()}/$safeName"
            if (fileManager.fileExistsAtPath(candidate)) candidate else return null
        }
    }
    val data = NSData.dataWithContentsOfFile(resolvedPath) ?: return null
    val length = data.length.toInt()
    if (length == 0) return ByteArray(0)
    val bytes = ByteArray(length)
    bytes.usePinned { pinned ->
        memcpy(pinned.addressOf(0), data.bytes, data.length)
    }
    return bytes
}

@OptIn(ExperimentalForeignApi::class)
actual fun writeSharedItemFileBytes(fileName: String, bytes: ByteArray): String? {
    val safeName = fileName.substringAfterLast('/')
        .replace(Regex("[^a-zA-Z0-9._-]"), "_")
        .ifBlank { return null }
    val targetPath = "${getSharedItemsDirectoryPath()}/$safeName"
    val nsData = if (bytes.isEmpty()) {
        NSData()
    } else {
        bytes.usePinned { pinned ->
            NSData.create(bytes = pinned.addressOf(0), length = bytes.size.toULong())
        }
    }
    val written = nsData.writeToFile(targetPath, atomically = true)
    return if (written) targetPath else null
}

@OptIn(ExperimentalForeignApi::class)
private fun resolveIosLocalIpv4(): String = memScoped {
    val ifap = alloc<kotlinx.cinterop.CPointerVar<ifaddrs>>()
    if (getifaddrs(ifap.ptr) != 0) return "127.0.0.1"
    var fallbackIp: String? = null
    try {
        var cursor = ifap.value
        while (cursor != null) {
            val ifa = cursor.pointed
            val addr = ifa.ifa_addr
            if (addr != null && addr.pointed.sa_family.toInt() == AF_INET) {
                val ifName = ifa.ifa_name?.toKString().orEmpty()
                val sAddr = interpretPointed<sockaddr_in>(addr.rawValue).sin_addr.s_addr
                val b0 = sAddr and 0xFFu
                val b1 = (sAddr shr 8) and 0xFFu
                val b2 = (sAddr shr 16) and 0xFFu
                val b3 = (sAddr shr 24) and 0xFFu
                val ipStr = "$b0.$b1.$b2.$b3"
                if (ipStr.isNotBlank() && ipStr != "127.0.0.1" && !ipStr.startsWith("169.254.") && ipStr != "0.0.0.0") {
                    if (ifName == "en0" || ifName == "en1") {
                        return ipStr
                    }
                    if (fallbackIp == null) {
                        fallbackIp = ipStr
                    }
                }
            }
            cursor = ifa.ifa_next
        }
    } finally {
        freeifaddrs(ifap.value)
    }
    return fallbackIp ?: "127.0.0.1"
}
