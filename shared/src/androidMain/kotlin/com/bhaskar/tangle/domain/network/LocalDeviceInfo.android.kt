package com.bhaskar.tangle.domain.network

import android.os.Build
import com.bhaskar.tangle.TangleApplication
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.util.UUID

actual fun getLocalDeviceInfo(): LocalDeviceInfo {
    val context = TangleApplication.appContext
    val deviceId = runCatching {
        if (context != null) {
            val idFile = File(context.filesDir, "tangle_device_id.txt")
            if (idFile.exists()) {
                idFile.readText().trim().ifBlank { UUID.randomUUID().toString() }
            } else {
                UUID.randomUUID().toString().also { idFile.writeText(it) }
            }
        } else {
            "android-${(Build.MODEL ?: "device").replace(" ", "_")}"
        }
    }.getOrDefault("android-device")

    val deviceName = listOfNotNull(
        Build.MANUFACTURER?.replaceFirstChar { it.uppercase() },
        Build.MODEL
    ).distinct().joinToString(" ").ifBlank { "Android Device" }

    return LocalDeviceInfo(
        deviceId = deviceId,
        deviceName = deviceName,
        platformName = "Android",
        localIpAddress = resolveAndroidLocalIpv4()
    )
}

actual fun getSharedItemsDirectoryPath(): String {
    val context = TangleApplication.appContext
    val baseDir = context?.getExternalFilesDir(null) ?: context?.filesDir ?: File("/tmp")
    val dir = File(baseDir, "shared_items")
    if (!dir.exists()) dir.mkdirs()
    return dir.absolutePath
}

actual fun localFileExists(path: String): Boolean {
    if (path.isBlank()) return false
    return File(path).let { it.exists() && it.isFile }
}

actual fun readLocalItemFileBytes(pathOrFileName: String): ByteArray? {
    if (pathOrFileName.isBlank()) return null
    val direct = File(pathOrFileName)
    if (direct.exists() && direct.isFile) {
        return runCatching { direct.readBytes() }.getOrNull()
    }
    val safeName = File(pathOrFileName).name
    val sharedFile = File(getSharedItemsDirectoryPath(), safeName)
    if (sharedFile.exists() && sharedFile.isFile) {
        return runCatching { sharedFile.readBytes() }.getOrNull()
    }
    val context = TangleApplication.appContext
    val baseDir = context?.getExternalFilesDir(null) ?: context?.filesDir
    if (baseDir != null) {
        val itemsFile = File(File(baseDir, "items"), safeName)
        if (itemsFile.exists() && itemsFile.isFile) {
            return runCatching { itemsFile.readBytes() }.getOrNull()
        }
    }
    return null
}

actual fun writeSharedItemFileBytes(fileName: String, bytes: ByteArray): String? {
    val safeName = File(fileName).name.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { return null }
    return runCatching {
        val dest = File(getSharedItemsDirectoryPath(), safeName)
        dest.parentFile?.mkdirs()
        dest.writeBytes(bytes)
        dest.absolutePath
    }.getOrNull()
}

actual fun findAvailableLocalPort(preferredPort: Int): Int {
    val startPort = preferredPort.coerceIn(1024, 65500)
    for (candidate in startPort..(startPort + 20)) {
        val available = runCatching {
            ServerSocket(candidate).use { true }
        }.getOrDefault(false)
        if (available) return candidate
    }
    return preferredPort
}

private fun resolveAndroidLocalIpv4(): String {
    return runCatching {
        val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
        val candidates = interfaces
            .filter { it.isUp && !it.isLoopback }
            .flatMap { iface ->
                iface.inetAddresses.toList().filterIsInstance<Inet4Address>()
            }
            .filter { !it.isLoopbackAddress && !it.isLinkLocalAddress }
        val preferred = candidates.firstOrNull {
            val addr = it.hostAddress.orEmpty()
            addr.startsWith("192.168.") || addr.startsWith("10.") || addr.startsWith("172.")
        } ?: candidates.firstOrNull()
        preferred?.hostAddress ?: "127.0.0.1"
    }.getOrDefault("127.0.0.1")
}
