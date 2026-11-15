package com.bhaskar.tangle.domain.network

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.CPointerVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.interpretPointed
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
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
import platform.posix.AF_INET
import platform.posix.INADDR_ANY
import platform.posix.SOCK_STREAM
import platform.posix.SOL_SOCKET
import platform.posix.SO_REUSEADDR
import platform.posix.bind
import platform.posix.close
import platform.posix.memcpy
import platform.posix.memset
import platform.posix.setsockopt
import platform.posix.sockaddr
import platform.posix.sockaddr_in
import platform.posix.socket
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf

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

actual fun localFileExists(path: String): Boolean {
    return path.isNotBlank() && NSFileManager.defaultManager.fileExistsAtPath(path)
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

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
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
actual fun findAvailableLocalPort(preferredPort: Int): Int = memScoped {
    val startPort = preferredPort.coerceIn(1024, 65500)
    for (candidate in startPort..(startPort + 20)) {
        val fd = socket(AF_INET, SOCK_STREAM, 0)
        if (fd < 0) continue
        try {
            val reuse = alloc<IntVar>()
            reuse.value = 1
            setsockopt(fd, SOL_SOCKET, SO_REUSEADDR, reuse.ptr, sizeOf<IntVar>().toUInt())

            val addr = alloc<sockaddr_in>()
            memset(addr.ptr, 0, sizeOf<sockaddr_in>().toULong())
            addr.sin_len = sizeOf<sockaddr_in>().toUByte()
            addr.sin_family = AF_INET.toUByte()
            val portU16 = candidate.toUShort()
            val netPort = ((portU16.toInt() and 0xFF) shl 8) or ((portU16.toInt() shr 8) and 0xFF)
            addr.sin_port = netPort.toUShort()
            addr.sin_addr.s_addr = INADDR_ANY

            val bound = bind(fd, addr.ptr.reinterpret<sockaddr>(), sizeOf<sockaddr_in>().toUInt())
            if (bound == 0) {
                return candidate
            }
        } finally {
            close(fd)
        }
    }
    return preferredPort
}

@OptIn(ExperimentalForeignApi::class)
private fun resolveIosLocalIpv4(): String = memScoped {
    val ifap = alloc<CPointerVar<ifaddrs>>()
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
