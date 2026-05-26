package com.example.core.domain.usecase

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import com.example.core.domain.model.CompressionConfig
import com.example.core.domain.model.OutputFormat
import com.example.core.domain.model.PhotoItem
import com.example.core.domain.repository.PhotoRepository
import com.example.core.util.CoroutineDispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import javax.inject.Inject

class GetBeforeAfterPreviewUseCase @Inject constructor(
    private val photoRepo: PhotoRepository,
    private val dispatchers: CoroutineDispatchers
) {
    suspend operator fun invoke(item: PhotoItem, config: CompressionConfig): Pair<Bitmap, Bitmap> = 
        withContext(dispatchers.io) {
            val original = photoRepo.loadFullBitmap(item.uri)
            
            // 1. Determine quality
            val estimateQualityUseCase = EstimateQualityUseCase()
            val quality = if (config.targetSizeKb > 0) {
                estimateQualityUseCase(original, config.targetSizeKb, config.outputFormat)
            } else {
                config.quality
            }

            // 2. Transcode to byte array to simulate compression
            val compressFormat = when (config.outputFormat) {
                OutputFormat.JPEG -> Bitmap.CompressFormat.JPEG
                OutputFormat.PNG -> Bitmap.CompressFormat.PNG
                OutputFormat.WEBP_LOSSY -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        Bitmap.CompressFormat.WEBP_LOSSY
                    } else {
                        @Suppress("DEPRECATION")
                        Bitmap.CompressFormat.WEBP
                    }
                }
                OutputFormat.WEBP_LOSSLESS -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        Bitmap.CompressFormat.WEBP_LOSSLESS
                    } else {
                        @Suppress("DEPRECATION")
                        Bitmap.CompressFormat.WEBP
                    }
                }
            }

            val bytes = ByteArrayOutputStream().use { baos ->
                original.compress(compressFormat, quality, baos)
                baos.toByteArray()
            }

            val compressed = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                ?: original // Fallback to original if failure

            original to compressed
        }
}
