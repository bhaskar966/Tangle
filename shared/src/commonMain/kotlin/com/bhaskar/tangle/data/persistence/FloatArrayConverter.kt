package com.bhaskar.tangle.data.persistence

import androidx.room.TypeConverter

class FloatArrayConverter {
    @TypeConverter
    fun fromByteArray(value: ByteArray): FloatArray {
        if (value.isEmpty()) return FloatArray(0)
        val floats = FloatArray(value.size / 4)
        for (i in floats.indices) {
            val bit0 = value[i * 4].toInt() and 0xFF
            val bit1 = value[i * 4 + 1].toInt() and 0xFF
            val bit2 = value[i * 4 + 2].toInt() and 0xFF
            val bit3 = value[i * 4 + 3].toInt() and 0xFF
            val bits = (bit0 shl 24) or (bit1 shl 16) or (bit2 shl 8) or bit3
            floats[i] = Float.fromBits(bits)
        }
        return floats
    }

    @TypeConverter
    fun toByteArray(value: FloatArray): ByteArray {
        val bytes = ByteArray(value.size * 4)
        for (i in value.indices) {
            val bits = value[i].toBits()
            bytes[i * 4] = (bits ushr 24).toByte()
            bytes[i * 4 + 1] = (bits ushr 16).toByte()
            bytes[i * 4 + 2] = (bits ushr 8).toByte()
            bytes[i * 4 + 3] = bits.toByte()
        }
        return bytes
    }
}
