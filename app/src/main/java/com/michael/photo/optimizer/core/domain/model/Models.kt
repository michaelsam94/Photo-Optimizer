package com.michael.photo.optimizer.core.domain.model

import android.graphics.Bitmap
import android.net.Uri

data class PhotoItem(
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val mimeType: String,           // image/jpeg, image/heic, image/png, image/webp
    val hasExif: Boolean,
    val thumbnailBitmap: Bitmap? = null    // low-res, for list previews only
)

data class CompressionConfig(
    val targetSizeKb: Int,          // 0 = use quality directly
    val quality: Int,               // 1–100
    val outputFormat: OutputFormat, // WEBP_LOSSY | WEBP_LOSSLESS | JPEG | PNG
    val stripExif: Boolean,
    val preserveOriginal: Boolean,
    val outputDirectoryUri: Uri?    // null = same folder as source
)

enum class OutputFormat {
    WEBP_LOSSY, WEBP_LOSSLESS, JPEG, PNG
}

data class ProcessingResult(
    val sourceUri: Uri,
    val outputUri: Uri?,
    val originalSizeBytes: Long,
    val compressedSizeBytes: Long,
    val status: ProcessingStatus
)

sealed class ProcessingStatus {
    object Success : ProcessingStatus()
    data class Failed(val reason: String) : ProcessingStatus()
    object Skipped : ProcessingStatus()
}

data class BatchProgress(
    val total: Int,
    val completed: Int,
    val currentFileName: String,
    val results: List<ProcessingResult>
)
