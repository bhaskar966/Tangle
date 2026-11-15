package com.bhaskar.tangle.domain.network

import java.io.File
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.util.UUID

actual fun getLocalDeviceInfo(): LocalDeviceInfo {
    val tangleDir = File(System.getProperty("user.home"), ".tangle").apply { mkdirs() }
    val idFile = File(tangleDir, "device_id.txt")
    val deviceId = runCatching {
        if (idFile.exists()) {
            idFile.readText().trim().ifBlank { UUID.randomUUID().toString() }
        } else {
            UUID.randomUUID().toString().also { idFile.writeText(it) }
        }
    }.getOrDefault("desktop-host")

    val hostName = runCatching {
        InetAddress.getLocalHost().hostName.ifBlank { "Tangle Desktop" }
    }.getOrDefault("Tangle Desktop")

    return LocalDeviceInfo(
        deviceId = deviceId,
        deviceName = hostName,
        platformName = "Desktop",
        localIpAddress = resolveJvmLocalIpv4()
    )
}

actual fun getSharedItemsDirectoryPath(): String {
    val dir = File(System.getProperty("user.home"), ".tangle/shared_items")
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
    val itemsFile = File(File(System.getProperty("user.home"), ".tangle/items"), safeName)
    if (itemsFile.exists() && itemsFile.isFile) {
        return runCatching { itemsFile.readBytes() }.getOrNull()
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

private fun resolveJvmLocalIpv4(): String {
    return runCatching {
        val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
        val candidates = interfaces
            .filter { it.isUp && !it.isLoopback && !it.isVirtual }
            .flatMap { iface ->
                iface.inetAddresses.toList().filterIsInstance<Inet4Address>()
            }
            .filter { !it.isLoopbackAddress && !it.isLinkLocalAddress }
        val preferred = candidates.firstOrNull {
            val addr = it.hostAddress.orEmpty()
            addr.startsWith("192.168.") || addr.startsWith("10.") || addr.startsWith("172.")
        } ?: candidates.firstOrNull()
        preferred?.hostAddress ?: InetAddress.getLocalHost().hostAddress ?: "127.0.0.1"
    }.getOrDefault("127.0.0.1")
}
