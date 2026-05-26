package com.michael.photo.optimizer.core.domain.usecase

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.michael.photo.optimizer.core.domain.model.CompressionConfig
import com.michael.photo.optimizer.core.domain.model.PhotoItem
import com.michael.photo.optimizer.core.domain.repository.PhotoRepository
import com.michael.photo.optimizer.core.util.CoroutineDispatchers
import com.michael.photo.optimizer.core.util.ImageCompressor
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class PreviewResult(
    val original: Bitmap,
    val compressed: Bitmap,
    val estimatedSizeBytes: Long,
)

class GetBeforeAfterPreviewUseCase @Inject constructor(
    private val photoRepo: PhotoRepository,
    private val dispatchers: CoroutineDispatchers
) {
    suspend operator fun invoke(item: PhotoItem, config: CompressionConfig): PreviewResult =
        withContext(dispatchers.io) {
            val original = photoRepo.loadFullBitmap(item.uri)
            val bytes = ImageCompressor.compressToBytes(original, config, item.sizeBytes)

            val compressed = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                ?: original // Fallback to original if failure

            PreviewResult(
                original = original,
                compressed = compressed,
                estimatedSizeBytes = bytes.size.toLong(),
            )
        }
}
