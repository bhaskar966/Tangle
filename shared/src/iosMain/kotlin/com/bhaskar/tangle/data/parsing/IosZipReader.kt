package com.bhaskar.tangle.data.parsing

import com.bhaskar.tangle.domain.platform.DocumentPreviewParser
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UByteVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.dataWithContentsOfFile
import platform.posix.memcpy
import platform.posix.memset
import platform.zlib.ZLIB_VERSION
import platform.zlib.Z_FINISH
import platform.zlib.Z_OK
import platform.zlib.Z_STREAM_END
import platform.zlib.inflate
import platform.zlib.inflateEnd
import platform.zlib.inflateInit2_
import platform.zlib.z_stream

@OptIn(ExperimentalForeignApi::class)
object IosZipReader {

    data class DocxOrXlsxContent(
        val text: String?,
        val tableRows: List<List<String>>
    )

    fun extractDocxOrXlsx(path: String): DocxOrXlsxContent {
        if (path.isBlank() || !NSFileManager.defaultManager.fileExistsAtPath(path)) {
            return DocxOrXlsxContent(null, emptyList())
        }
        val entries = readZipEntries(path)
        if (entries.isEmpty()) return DocxOrXlsxContent(null, emptyList())

        val wordXml = entries["word/document.xml"]?.decodeToString()
        if (!wordXml.isNullOrBlank()) {
            val text = DocumentPreviewParser.parseDocxXml(wordXml).takeIf { it.isNotBlank() }
            return DocxOrXlsxContent(text, emptyList())
        }

        val sheetXml = (entries["xl/worksheets/sheet1.xml"]
            ?: entries.entries.firstOrNull { it.key.startsWith("xl/worksheets/sheet") && it.key.endsWith(".xml") }?.value)
            ?.decodeToString()
        if (!sheetXml.isNullOrBlank()) {
            val sharedStringsXml = entries["xl/sharedStrings.xml"]?.decodeToString()
            val rows = DocumentPreviewParser.parseXlsxXml(sharedStringsXml, sheetXml)
            val text = DocumentPreviewParser.formatTableAsText(rows).takeIf { it.isNotBlank() }
            return DocxOrXlsxContent(text, rows)
        }

        return DocxOrXlsxContent(null, emptyList())
    }

    fun readZipEntries(path: String): Map<String, ByteArray> {
        val data = NSData.dataWithContentsOfFile(path) ?: return emptyMap()
        val length = data.length.toInt()
        if (length < 22) return emptyMap()

        val bytes = ByteArray(length)
        bytes.usePinned { pinned ->
            memcpy(pinned.addressOf(0), data.bytes, data.length)
        }

        val result = mutableMapOf<String, ByteArray>()
        val eocdOffset = findEndOfCentralDirectory(bytes)
        if (eocdOffset >= 0) {
            val totalEntries = readUInt16LE(bytes, eocdOffset + 10)
            var cdOffset = readInt32LE(bytes, eocdOffset + 16)
            for (i in 0 until totalEntries) {
                if (cdOffset + 46 > bytes.size) break
                val sig = readInt32LE(bytes, cdOffset)
                if (sig != 0x02014b50) break

                val compressionMethod = readUInt16LE(bytes, cdOffset + 10)
                val compressedSize = readInt32LE(bytes, cdOffset + 20)
                val uncompressedSize = readInt32LE(bytes, cdOffset + 24)
                val fileNameLen = readUInt16LE(bytes, cdOffset + 28)
                val extraLen = readUInt16LE(bytes, cdOffset + 30)
                val commentLen = readUInt16LE(bytes, cdOffset + 32)
                val localHeaderOffset = readInt32LE(bytes, cdOffset + 42)

                if (cdOffset + 46 + fileNameLen <= bytes.size && localHeaderOffset + 30 <= bytes.size) {
                    val entryName = bytes.decodeToString(cdOffset + 46, cdOffset + 46 + fileNameLen)
                    if (isRelevantXmlEntry(entryName)) {
                        val localNameLen = readUInt16LE(bytes, localHeaderOffset + 26)
                        val localExtraLen = readUInt16LE(bytes, localHeaderOffset + 28)
                        val dataStart = localHeaderOffset + 30 + localNameLen + localExtraLen
                        val dataEnd = dataStart + compressedSize
                        if (compressedSize >= 0 && dataEnd <= bytes.size) {
                            val compressedSlice = bytes.copyOfRange(dataStart, dataEnd)
                            val decoded = when (compressionMethod) {
                                0 -> compressedSlice
                                8 -> inflateRaw(compressedSlice, uncompressedSize)
                                else -> null
                            }
                            if (decoded != null) {
                                result[entryName] = decoded
                            }
                        }
                    }
                }
                cdOffset += 46 + fileNameLen + extraLen + commentLen
            }
        }
        return result
    }

    private fun isRelevantXmlEntry(name: String): Boolean {
        return name == "word/document.xml" ||
            name == "xl/sharedStrings.xml" ||
            (name.startsWith("xl/worksheets/sheet") && name.endsWith(".xml"))
    }

    private fun findEndOfCentralDirectory(bytes: ByteArray): Int {
        val minOffset = (bytes.size - 65557).coerceAtLeast(0)
        for (i in bytes.size - 22 downTo minOffset) {
            if (readInt32LE(bytes, i) == 0x06054b50) {
                return i
            }
        }
        return -1
    }

    private fun inflateRaw(compressed: ByteArray, uncompressedSize: Int): ByteArray? {
        if (uncompressedSize <= 0) return ByteArray(0)
        if (compressed.isEmpty()) return null
        val output = ByteArray(uncompressedSize)
        return memScoped {
            val stream = alloc<z_stream>()
            memset(stream.ptr, 0, sizeOf<z_stream>().toULong())
            compressed.usePinned { inPinned ->
                output.usePinned { outPinned ->
                    stream.next_in = inPinned.addressOf(0).reinterpret<UByteVar>()
                    stream.avail_in = compressed.size.toUInt()
                    stream.next_out = outPinned.addressOf(0).reinterpret<UByteVar>()
                    stream.avail_out = output.size.toUInt()

                    val initRes = inflateInit2_(
                        stream.ptr,
                        -15,
                        ZLIB_VERSION,
                        sizeOf<z_stream>().toInt()
                    )
                    if (initRes != Z_OK) return@memScoped null

                    val infRes = inflate(stream.ptr, Z_FINISH)
                    val totalOut = stream.total_out.toInt()
                    inflateEnd(stream.ptr)

                    if (infRes == Z_STREAM_END || (infRes == Z_OK && totalOut > 0)) {
                        if (totalOut == output.size) output else output.copyOf(totalOut)
                    } else {
                        null
                    }
                }
            }
        }
    }

    private fun readUInt16LE(bytes: ByteArray, offset: Int): Int {
        return (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8)
    }

    private fun readInt32LE(bytes: ByteArray, offset: Int): Int {
        return (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)
    }
}
