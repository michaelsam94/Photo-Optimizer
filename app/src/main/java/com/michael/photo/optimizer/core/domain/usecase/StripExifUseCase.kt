package com.michael.photo.optimizer.core.domain.usecase

import com.michael.photo.optimizer.core.domain.model.CompressionConfig
import com.michael.photo.optimizer.core.domain.model.OutputFormat
import com.michael.photo.optimizer.core.domain.model.PhotoItem
import com.michael.photo.optimizer.core.domain.model.ProcessingResult
import com.michael.photo.optimizer.core.domain.repository.CompressionRepository
import javax.inject.Inject

class StripExifUseCase @Inject constructor(
    private val compressionRepo: CompressionRepository
) {
    /** Strip metadata only — re-saves the images with EXIF stripped */
    suspend operator fun invoke(items: List<PhotoItem>): List<ProcessingResult> {
        val results = mutableListOf<ProcessingResult>()
        for (item in items) {
            // Map MIME type to output format or default to JPEG
            val format = when (item.mimeType.lowercase()) {
                "image/png" -> OutputFormat.PNG
                "image/webp" -> OutputFormat.WEBP_LOSSY
                else -> OutputFormat.JPEG
            }
            val config = CompressionConfig(
                targetSizeKb = 0, // Off
                quality = 95,     // Very high quality so we just strip metadata with negligible loss
                outputFormat = format,
                stripExif = true,
                preserveOriginal = true,
                outputDirectoryUri = null
            )
            results.add(compressionRepo.compress(item, config))
        }
        return results
    }
}
