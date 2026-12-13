package com.example.brain

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.core.data.db.RegisteredModelEntity
import com.example.core.model.CompatibilityStatus
import com.example.core.model.ModelFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.TimeUnit

data class RecommendedModelCatalogItem(
    val id: String,
    val displayName: String,
    val repo: String,
    val fileName: String,
    val approxSizeLabel: String,
    val expectedMinBytes: Long,
    val architecture: String,
    val quantization: String,
    val contextLength: Int,
    val notes: String
) {
    val downloadUrl: String
        get() = "https://huggingface.co/$repo/resolve/main/$fileName"
}

sealed class DownloadProgress {
    data class InProgress(val downloadedBytes: Long, val totalBytes: Long, val percent: Int) : DownloadProgress()
    data class Completed(val file: File, val bytesWritten: Long) : DownloadProgress()
    data class Failed(val reason: String) : DownloadProgress()
}

class ModelFileManager(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    val recommendedCatalog: List<RecommendedModelCatalogItem> = listOf(
        RecommendedModelCatalogItem(
            id = "litert-qwen2.5-1.5b",
            displayName = "Qwen2.5 1.5B Instruct (LiteRT-LM)",
            repo = "litert-community/Qwen2.5-1.5B-Instruct",
            fileName = "Qwen2.5-1.5B-Instruct.litertlm",
            approxSizeLabel = "~1.1 GB",
            expectedMinBytes = 400_000_000L,
            architecture = "qwen2",
            quantization = "INT4 / LiteRT-LM",
            contextLength = 4096,
            notes = "Extremely smart at coding & chat; ~22 tok/s on Snapdragon 685 (8 GB RAM)."
        ),
        RecommendedModelCatalogItem(
            id = "litert-llama3.2-1b",
            displayName = "Llama 3.2 1B Instruct (LiteRT-LM)",
            repo = "litert-community/Llama-3.2-1B-Instruct",
            fileName = "Llama-3.2-1B-Instruct.litertlm",
            approxSizeLabel = "~750 MB",
            expectedMinBytes = 300_000_000L,
            architecture = "llama",
            quantization = "INT4 / LiteRT-LM",
            contextLength = 4096,
            notes = "Blazing fast (~32 tok/s on Snapdragon 685); ideal for voice and instant responses."
        ),
        RecommendedModelCatalogItem(
            id = "litert-gemma2-2b",
            displayName = "Gemma 2 2B Instruct (LiteRT-LM)",
            repo = "litert-community/Gemma-2-2B-It",
            fileName = "Gemma-2-2B-It.litertlm",
            approxSizeLabel = "~1.6 GB",
            expectedMinBytes = 600_000_000L,
            architecture = "gemma",
            quantization = "INT4 / LiteRT-LM",
            contextLength = 8192,
            notes = "State-of-the-art reasoning intelligence; ~14 tok/s on Snapdragon 685."
        ),
        RecommendedModelCatalogItem(
            id = "litert-phi3.5-mini",
            displayName = "Phi-3.5 Mini Instruct (LiteRT-LM)",
            repo = "litert-community/Phi-3.5-mini-instruct",
            fileName = "Phi-3.5-mini-instruct.litertlm",
            approxSizeLabel = "~2.2 GB",
            expectedMinBytes = 900_000_000L,
            architecture = "phi3",
            quantization = "INT4 / LiteRT-LM",
            contextLength = 4096,
            notes = "Near-GPT-3.5 reasoning capacity; ~11 tok/s on Snapdragon 685 (8 GB RAM)."
        )
    )

    fun modelsDirectory(): File {
        return File(context.filesDir, "models").apply { mkdirs() }
    }

    fun downloadRecommendedModel(
        item: RecommendedModelCatalogItem,
        offlineLockdown: Boolean = false
    ): Flow<DownloadProgress> = flow {
        if (offlineLockdown) {
            emit(DownloadProgress.Failed("Offline Lockdown Mode is enabled. Network downloads are blocked by Lily Security Policy."))
            return@flow
        }
        val destFile = File(modelsDirectory(), item.fileName)
        val tempFile = File(modelsDirectory(), "${item.fileName}.part")
        try {
            val request = Request.Builder().url(item.downloadUrl).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    emit(DownloadProgress.Failed("Download failed (HTTP ${response.code}). Check network or Hugging Face availability."))
                    return@flow
                }
                val body = response.body ?: run {
                    emit(DownloadProgress.Failed("Empty response body from server."))
                    return@flow
                }
                val total = body.contentLength()
                var written = 0L
                val buffer = ByteArray(64 * 1024)
                var lastEmit = 0L

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            written += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmit > 250L) {
                                val pct = if (total > 0) ((written * 100) / total).toInt().coerceIn(0, 100) else 0
                                emit(DownloadProgress.InProgress(written, total, pct))
                                lastEmit = now
                            }
                        }
                    }
                }

                if (written < item.expectedMinBytes && total > 0 && written < total) {
                    tempFile.delete()
                    emit(DownloadProgress.Failed("Downloaded file incomplete ($written bytes)."))
                    return@flow
                }

                if (destFile.exists()) destFile.delete()
                if (!tempFile.renameTo(destFile)) {
                    emit(DownloadProgress.Failed("Failed to finalize model file in private storage."))
                    return@flow
                }
                emit(DownloadProgress.Completed(destFile, written))
            }
        } catch (e: Exception) {
            tempFile.delete()
            emit(DownloadProgress.Failed("Download interrupted: ${e.message ?: "Unknown error"}"))
        }
    }.flowOn(Dispatchers.IO)

    suspend fun importFromUri(
        uri: Uri,
        onCopyProgress: ((copiedBytes: Long, totalBytes: Long) -> Unit)? = null
    ): Result<RegisteredModelEntity> = withContext(Dispatchers.IO) {
        var destFile: File? = null
        try {
            val (rawName, reportedSize) = resolveFileMetadata(uri)
            val fileName = rawName ?: "imported_model_${System.currentTimeMillis()}"
            val lower = fileName.lowercase()

            var format = when {
                lower.endsWith(".litertlm") || lower.contains(".litertlm ") || lower.contains(".litertlm(") -> ModelFormat.LITERT_LM
                lower.endsWith(".gguf") || lower.contains(".gguf ") || lower.contains(".gguf(") -> ModelFormat.GGUF
                lower.endsWith(".onnx") || lower.contains(".onnx ") || lower.contains(".onnx(") -> ModelFormat.ONNX
                else -> null
            }

            // Fallback: sniff magic bytes ("GGUF") when picker URI hides extension
            if (format == null) {
                val sniffedHeader = readUriHeader(uri, 64)
                if (sniffedHeader != null) {
                    if (isGgufMagic(sniffedHeader)) {
                        format = ModelFormat.GGUF
                    } else if (looksLikeBrokenTextPayload(sniffedHeader)) {
                        return@withContext Result.failure(
                            IllegalArgumentException("\"$fileName\" is an HTML/text file, not a binary AI model.")
                        )
                    } else if (lower.endsWith(".litertlm") || fileName.contains("litert", ignoreCase = true)) {
                        format = ModelFormat.LITERT_LM
                    }
                }
            }

            if (format == null) {
                val hint = if (lower.endsWith(".task") || lower.endsWith(".tflite") || lower.endsWith(".bin")) {
                    "\"$fileName\" is not a .litertlm bundle. Please select a .litertlm model to run offline (or .gguf to inspect)."
                } else {
                    "Unsupported file \"$fileName\". Select a .litertlm model file to load on-device, or .gguf to inspect."
                }
                return@withContext Result.failure(IllegalArgumentException(hint))
            }

            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }

            when (format) {
                ModelFormat.GGUF -> {
                    val inspection = context.contentResolver.openInputStream(uri)?.use { stream ->
                        GgufMetadataInspector.inspect(stream, fileName.removeSuffix(".gguf"))
                    } ?: return@withContext Result.failure(
                        IllegalStateException("Unable to open selected .gguf file stream.")
                    )
                    return@withContext Result.success(
                        RegisteredModelEntity(
                            id = "model-${UUID.randomUUID().toString().take(8)}",
                            displayName = inspection.modelName,
                            format = ModelFormat.GGUF.name,
                            localPath = uri.toString(),
                            sizeBytes = reportedSize.coerceAtLeast(0L),
                            architecture = inspection.architecture,
                            quantization = inspection.fileTypeHint,
                            contextLength = inspection.contextLength,
                            chatTemplate = if (inspection.hasChatTemplate) "embedded-gguf" else "missing",
                            isLoaded = false,
                            isPrimary = false,
                            compatibilityStatus = inspection.compatibilityStatus.name,
                            compatibilityNotes = inspection.notes,
                            supportsGpu = false
                        )
                    )
                }

                ModelFormat.ONNX, ModelFormat.BUILTIN -> {
                    return@withContext Result.success(
                        RegisteredModelEntity(
                            id = "model-${UUID.randomUUID().toString().take(8)}",
                            displayName = fileName,
                            format = format.name,
                            localPath = uri.toString(),
                            sizeBytes = reportedSize.coerceAtLeast(0L),
                            architecture = "onnx",
                            quantization = "Unknown",
                            contextLength = 2048,
                            chatTemplate = "external-required",
                            isLoaded = false,
                            isPrimary = false,
                            compatibilityStatus = CompatibilityStatus.INSPECTED_RUNTIME_MISSING.name,
                            compatibilityNotes = "ONNX runtime adapter not attached in this build; LiteRT-LM (.litertlm) is active.",
                            supportsGpu = false
                        )
                    )
                }

                ModelFormat.LITERT_LM -> {
                    val headerPreview = readUriHeader(uri, 64)
                    if (headerPreview != null && isGgufMagic(headerPreview)) {
                        return@withContext Result.failure(
                            IllegalArgumentException("This file starts with GGUF bytes even though it is named \"$fileName\". Rename or select a .litertlm bundle.")
                        )
                    }
                    if (headerPreview != null && looksLikeBrokenTextPayload(headerPreview)) {
                        return@withContext Result.failure(
                            IllegalArgumentException("\"$fileName\" contains an HTML/text error page instead of a .litertlm model.")
                        )
                    }

                    val freeSpace = runCatching { modelsDirectory().usableSpace }.getOrDefault(Long.MAX_VALUE)
                    if (reportedSize > 0L && reportedSize + 32_000_000L > freeSpace) {
                        val needMb = reportedSize / (1024 * 1024)
                        val freeMb = freeSpace / (1024 * 1024)
                        return@withContext Result.failure(
                            IllegalStateException("Not enough free storage to load from device ($needMb MB needed, $freeMb MB free).")
                        )
                    }

                    val safeFileName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
                    val target = File(modelsDirectory(), "${UUID.randomUUID().toString().take(8)}_$safeFileName")
                    destFile = target
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(target).use { output ->
                            val buffer = ByteArray(256 * 1024)
                            var copied = 0L
                            var lastEmit = 0L
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                copied += read
                                val now = System.currentTimeMillis()
                                if (now - lastEmit >= 200L) {
                                    onCopyProgress?.invoke(copied, reportedSize)
                                    lastEmit = now
                                }
                            }
                            onCopyProgress?.invoke(copied, reportedSize)
                        }
                    } ?: return@withContext Result.failure(
                        IllegalStateException("Unable to open selected .litertlm file stream.")
                    )

                    val sizeBytes = target.length()
                    if (sizeBytes < 16_384L) {
                        target.delete()
                        return@withContext Result.failure(
                            IllegalStateException("Selected file is incomplete or too small ($sizeBytes bytes).")
                        )
                    }

                    return@withContext Result.success(
                        RegisteredModelEntity(
                            id = "model-${UUID.randomUUID().toString().take(8)}",
                            displayName = fileName.substringBeforeLast(".litertlm", fileName).ifBlank { fileName },
                            format = ModelFormat.LITERT_LM.name,
                            localPath = target.absolutePath,
                            sizeBytes = sizeBytes,
                            architecture = "litert-lm",
                            quantization = "LiteRT-LM Bundle",
                            contextLength = 4096,
                            chatTemplate = "embedded-litertlm",
                            isLoaded = false,
                            isPrimary = false,
                            compatibilityStatus = CompatibilityStatus.COMPATIBLE.name,
                            compatibilityNotes = "Loaded from device storage; ready for LiteRT-LM CPU/GPU engine.",
                            supportsGpu = true
                        )
                    )
                }
            }
        } catch (t: Throwable) {
            runCatching { destFile?.delete() }
            Result.failure(
                IllegalStateException("Import failed safely: ${t.message ?: t.javaClass.simpleName}", t)
            )
        }
    }

    private fun readUriHeader(uri: Uri, maxBytes: Int): ByteArray? {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val header = ByteArray(maxBytes)
                val read = stream.read(header)
                if (read > 0) header.copyOf(read) else null
            }
        }.getOrNull()
    }

    private fun isGgufMagic(header: ByteArray): Boolean {
        return header.size >= 4 &&
            header[0] == 'G'.code.toByte() &&
            header[1] == 'G'.code.toByte() &&
            header[2] == 'U'.code.toByte() &&
            header[3] == 'F'.code.toByte()
    }

    private fun looksLikeBrokenTextPayload(header: ByteArray): Boolean {
        val text = String(header, Charsets.UTF_8).trimStart().lowercase()
        return text.startsWith("<!doctype") ||
            text.startsWith("<html") ||
            text.startsWith("{\"error") ||
            text.startsWith("entry not found")
    }

    private fun resolveFileMetadata(uri: Uri): Pair<String?, Long> {
        var displayName: String? = null
        var sizeBytes = -1L
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        displayName = cursor.getString(nameIdx)
                    }
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        sizeBytes = cursor.getLong(sizeIdx)
                    }
                }
            }
        }
        val fallbackName = displayName ?: uri.lastPathSegment?.substringAfterLast('/')
        return fallbackName to sizeBytes
    }
}
