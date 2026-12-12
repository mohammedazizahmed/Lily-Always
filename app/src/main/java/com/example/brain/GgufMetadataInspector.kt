package com.example.brain

import com.example.core.model.CompatibilityStatus
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

data class GgufInspectionResult(
    val isValidGguf: Boolean,
    val version: Int,
    val tensorCount: Long,
    val metadataCount: Long,
    val architecture: String,
    val modelName: String,
    val contextLength: Int,
    val fileTypeHint: String,
    val hasChatTemplate: Boolean,
    val tokenizerModel: String,
    val compatibilityStatus: CompatibilityStatus,
    val notes: String
)

/**
 * Pure-Kotlin binary GGUF v1/v2/v3 header & metadata parser.
 * Inspects architecture, context length, tokenizer, and chat template without
 * running unsafe inference when no native GGUF runtime is attached.
 */
object GgufMetadataInspector {
    private const val GGUF_MAGIC = 0x46554747 // "GGUF" little-endian

    fun inspect(inputStream: InputStream, fallbackName: String): GgufInspectionResult {
        return try {
            val stream = DataInputStream(BufferedInputStream(inputStream, 16 * 1024))
            val magic = readIntLE(stream)
            if (magic != GGUF_MAGIC) {
                return GgufInspectionResult(
                    isValidGguf = false,
                    version = 0,
                    tensorCount = 0,
                    metadataCount = 0,
                    architecture = "unknown",
                    modelName = fallbackName,
                    contextLength = 0,
                    fileTypeHint = "Invalid header",
                    hasChatTemplate = false,
                    tokenizerModel = "unknown",
                    compatibilityStatus = CompatibilityStatus.CORRUPTED,
                    notes = "Not a valid GGUF binary (missing GGUF magic header)."
                )
            }

            val version = readIntLE(stream)
            if (version !in 1..3) {
                return GgufInspectionResult(
                    isValidGguf = false,
                    version = version,
                    tensorCount = 0,
                    metadataCount = 0,
                    architecture = "unknown",
                    modelName = fallbackName,
                    contextLength = 0,
                    fileTypeHint = "Unsupported version",
                    hasChatTemplate = false,
                    tokenizerModel = "unknown",
                    compatibilityStatus = CompatibilityStatus.INCOMPATIBLE,
                    notes = "Unsupported GGUF version $version (expected v1–v3)."
                )
            }

            val tensorCount = if (version == 1) readUInt32LE(stream) else readLongLE(stream)
            val kvCount = if (version == 1) readUInt32LE(stream) else readLongLE(stream)

            var architecture = "unknown"
            var modelName = fallbackName
            var contextLength = 2048
            var fileType = -1
            var hasChatTemplate = false
            var tokenizerModel = "unknown"

            val maxKvToScan = minOf(kvCount, 256L)
            for (i in 0 until maxKvToScan) {
                val key = readGgufString(stream, version)
                val valueType = readIntLE(stream)
                when (key) {
                    "general.architecture" -> architecture = readValueAsString(stream, valueType, version) ?: architecture
                    "general.name" -> modelName = readValueAsString(stream, valueType, version) ?: modelName
                    "general.file_type" -> fileType = readValueAsInt(stream, valueType) ?: fileType
                    "tokenizer.ggml.model" -> tokenizerModel = readValueAsString(stream, valueType, version) ?: tokenizerModel
                    "tokenizer.chat_template" -> {
                        val tpl = readValueAsString(stream, valueType, version)
                        hasChatTemplate = !tpl.isNullOrBlank()
                    }
                    else -> {
                        if (key.endsWith(".context_length")) {
                            contextLength = readValueAsInt(stream, valueType) ?: contextLength
                        } else {
                            skipGgufValue(stream, valueType, version)
                        }
                    }
                }
            }

            val fileTypeLabel = mapFileType(fileType)
            val status = if (hasChatTemplate) {
                CompatibilityStatus.INSPECTED_RUNTIME_MISSING
            } else {
                CompatibilityStatus.INSPECTED_RUNTIME_MISSING
            }
            val notes = buildString {
                append("GGUF v$version verified ($tensorCount tensors, arch=$architecture, quant=$fileTypeLabel, ctx=$contextLength). ")
                if (!hasChatTemplate) {
                    append("Warning: no embedded tokenizer.chat_template found. ")
                }
                append("Active runtime in this build is LiteRT-LM (.litertlm); attach a native llama.cpp JNI adapter to execute GGUF directly.")
            }

            GgufInspectionResult(
                isValidGguf = true,
                version = version,
                tensorCount = tensorCount,
                metadataCount = kvCount,
                architecture = architecture,
                modelName = modelName,
                contextLength = contextLength,
                fileTypeHint = fileTypeLabel,
                hasChatTemplate = hasChatTemplate,
                tokenizerModel = tokenizerModel,
                compatibilityStatus = status,
                notes = notes
            )
        } catch (e: EOFException) {
            GgufInspectionResult(
                isValidGguf = false,
                version = 0,
                tensorCount = 0,
                metadataCount = 0,
                architecture = "unknown",
                modelName = fallbackName,
                contextLength = 0,
                fileTypeHint = "Truncated",
                hasChatTemplate = false,
                tokenizerModel = "unknown",
                compatibilityStatus = CompatibilityStatus.CORRUPTED,
                notes = "GGUF file ended unexpectedly (truncated or corrupted)."
            )
        } catch (e: Exception) {
            GgufInspectionResult(
                isValidGguf = false,
                version = 0,
                tensorCount = 0,
                metadataCount = 0,
                architecture = "unknown",
                modelName = fallbackName,
                contextLength = 0,
                fileTypeHint = "Error",
                hasChatTemplate = false,
                tokenizerModel = "unknown",
                compatibilityStatus = CompatibilityStatus.CORRUPTED,
                notes = "GGUF inspection error: ${e.message ?: "Unknown error"}"
            )
        }
    }

    private fun mapFileType(code: Int): String = when (code) {
        0 -> "F32"
        1 -> "F16"
        2 -> "Q4_0"
        3 -> "Q4_1"
        7 -> "Q8_0"
        8 -> "Q5_0"
        9 -> "Q5_1"
        10 -> "Q2_K"
        11 -> "Q3_K_S"
        12 -> "Q3_K_M"
        14 -> "Q4_K_S"
        15 -> "Q4_K_M"
        16 -> "Q5_K_S"
        17 -> "Q5_K_M"
        18 -> "Q6_K"
        else -> if (code >= 0) "Type#$code" else "Unknown"
    }

    private fun readValueAsString(stream: DataInputStream, type: Int, version: Int): String? {
        return if (type == 8) readGgufString(stream, version) else {
            skipGgufValue(stream, type, version)
            null
        }
    }

    private fun readValueAsInt(stream: DataInputStream, type: Int): Int? {
        return when (type) {
            4, 5 -> readIntLE(stream)
            0, 1 -> stream.readUnsignedByte()
            2, 3 -> readShortLE(stream).toInt()
            10, 11 -> readLongLE(stream).toInt()
            else -> {
                skipGgufValue(stream, type, 3)
                null
            }
        }
    }

    private fun skipGgufValue(stream: DataInputStream, type: Int, version: Int) {
        when (type) {
            0, 1, 7 -> stream.skipBytesFully(1)
            2, 3 -> stream.skipBytesFully(2)
            4, 5, 6 -> stream.skipBytesFully(4)
            8 -> readGgufString(stream, version)
            9 -> { // ARRAY
                val elemType = readIntLE(stream)
                val count = if (version == 1) readUInt32LE(stream) else readLongLE(stream)
                val safeCount = minOf(count, 50_000L)
                for (i in 0 until safeCount) {
                    skipGgufValue(stream, elemType, version)
                }
            }
            10, 11, 12 -> stream.skipBytesFully(8)
            else -> throw IllegalArgumentException("Unsupported GGUF metadata value type: $type")
        }
    }

    private fun readGgufString(stream: DataInputStream, version: Int): String {
        val len = if (version == 1) readUInt32LE(stream) else readLongLE(stream)
        require(len in 0..16_777_216) { "Invalid GGUF string length: $len" }
        val bytes = ByteArray(len.toInt())
        stream.readFully(bytes)
        return String(bytes, StandardCharsets.UTF_8)
    }

    private fun DataInputStream.skipBytesFully(count: Int) {
        var remaining = count
        while (remaining > 0) {
            val skipped = skipBytes(remaining)
            if (skipped <= 0) {
                readByte()
                remaining--
            } else {
                remaining -= skipped
            }
        }
    }

    private fun readShortLE(stream: DataInputStream): Short {
        val b = ByteArray(2)
        stream.readFully(b)
        return ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).short
    }

    private fun readIntLE(stream: DataInputStream): Int {
        val b = ByteArray(4)
        stream.readFully(b)
        return ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).int
    }

    private fun readUInt32LE(stream: DataInputStream): Long {
        return readIntLE(stream).toLong() and 0xFFFFFFFFL
    }

    private fun readLongLE(stream: DataInputStream): Long {
        val b = ByteArray(8)
        stream.readFully(b)
        return ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).long
    }
}
