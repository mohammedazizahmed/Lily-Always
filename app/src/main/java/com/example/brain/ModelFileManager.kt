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
            id = "litert-qwen3-0.6b",
            displayName = "Qwen3 0.6B (LiteRT-LM)",
            repo = "litert-community/Qwen3-0.6B",
            fileName = "Qwen3-0.6B.litertlm",
            approxSizeLabel = "~600 MB",
            expectedMinBytes = 200_000_000L,
            architecture = "qwen3",
            quantization = "INT4 / LiteRT-LM",
            contextLength = 4096,
            notes = "Recommended for Redmi 15 (8 GB RAM). Runs on CPU and GPU with fast first-token latency."
        ),
        RecommendedModelCatalogItem(
            id = "litert-gemma4-e2b",
            displayName = "Gemma 4 E2B Instruct (LiteRT-LM)",
            repo = "litert-community/gemma-4-E2B-it-litert-lm",
            fileName = "gemma-4-E2B-it.litertlm",
            approxSizeLabel = "~2.6 GB",
            expectedMinBytes = 1_000_000_000L,
            architecture = "gemma4",
            quantization = "INT4 / LiteRT-LM",
            contextLength = 8192,
            notes = "Higher reasoning quality; requires ~3+ GB free RAM and storage."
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

    suspend fun importFromUri(uri: Uri): Result<RegisteredModelEntity> = withContext(Dispatchers.IO) {
        try {
            val fileName = resolveFileName(uri) ?: "imported_model_${System.currentTimeMillis()}"
            val lower = fileName.lowercase()
            val format = when {
                lower.endsWith(".litertlm") -> ModelFormat.LITERT_LM
                lower.endsWith(".gguf") -> ModelFormat.GGUF
                lower.endsWith(".onnx") -> ModelFormat.ONNX
                else -> return@withContext Result.failure(
                    IllegalArgumentException("Unsupported model extension for \"$fileName\". Expected .litertlm, .gguf, or .onnx.")
                )
            }

            val destFile = File(modelsDirectory(), "${UUID.randomUUID().toString().take(8)}_$fileName")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            } ?: return@withContext Result.failure(IllegalStateException("Unable to open selected file stream."))

            val sizeBytes = destFile.length()
            if (sizeBytes < 1024L) {
                destFile.delete()
                return@withContext Result.failure(IllegalStateException("Selected file is empty or too small ($sizeBytes bytes)."))
            }

            when (format) {
                ModelFormat.LITERT_LM -> {
                    Result.success(
                        RegisteredModelEntity(
                            id = "model-${UUID.randomUUID().toString().take(8)}",
                            displayName = fileName.removeSuffix(".litertlm"),
                            format = ModelFormat.LITERT_LM.name,
                            localPath = destFile.absolutePath,
                            sizeBytes = sizeBytes,
                            architecture = "litert-lm",
                            quantization = "LiteRT-LM Bundle",
                            contextLength = 4096,
                            chatTemplate = "embedded-litertlm",
                            isLoaded = false,
                            isPrimary = false,
                            compatibilityStatus = CompatibilityStatus.COMPATIBLE.name,
                            compatibilityNotes = "Ready to load on LiteRT-LM CPU/GPU engine.",
                            supportsGpu = true
                        )
                    )
                }

                ModelFormat.GGUF -> {
                    val inspection = destFile.inputStream().use { GgufMetadataInspector.inspect(it, fileName) }
                    Result.success(
                        RegisteredModelEntity(
                            id = "model-${UUID.randomUUID().toString().take(8)}",
                            displayName = inspection.modelName,
                            format = ModelFormat.GGUF.name,
                            localPath = destFile.absolutePath,
                            sizeBytes = sizeBytes,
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
                    Result.success(
                        RegisteredModelEntity(
                            id = "model-${UUID.randomUUID().toString().take(8)}",
                            displayName = fileName,
                            format = format.name,
                            localPath = destFile.absolutePath,
                            sizeBytes = sizeBytes,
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
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun resolveFileName(uri: Uri): String? {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return cursor.getString(idx)
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }
}
