package com.bhaskar.tangle.domain.network

import kotlinx.serialization.Serializable

@Serializable
data class LocalDeviceInfo(
    val deviceId: String,
    val deviceName: String,
    val platformName: String,
    val localIpAddress: String
)

expect fun getLocalDeviceInfo(): LocalDeviceInfo

expect fun getSharedItemsDirectoryPath(): String

expect fun localFileExists(path: String): Boolean

expect fun readLocalItemFileBytes(pathOrFileName: String): ByteArray?

expect fun writeSharedItemFileBytes(fileName: String, bytes: ByteArray): String?

expect fun findAvailableLocalPort(preferredPort: Int = 8462): Int
