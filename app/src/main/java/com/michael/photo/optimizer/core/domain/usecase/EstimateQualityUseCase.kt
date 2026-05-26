package com.michael.photo.optimizer.core.domain.usecase

import android.graphics.Bitmap
import android.os.Build
import com.michael.photo.optimizer.core.domain.model.OutputFormat
import com.michael.photo.optimizer.core.util.ImageCompressor
import java.io.ByteArrayOutputStream

class EstimateQualityUseCase {
    /**
     * Binary-search the quality value (1–100) that will produce
     * a compressed file <= targetSizeKb for the given bitmap.
     * Pure function — no disk/network I/O (just memory buffer compression).
     */
    operator fun invoke(bitmap: Bitmap, targetSizeKb: Int, format: OutputFormat): Int {
        if (targetSizeKb <= 0) return ImageCompressor.DEFAULT_QUALITY
        
        // PNG is lossless, its quality parameter is ignored or compressed differently.
        // WebP Lossless does not support binary searching on quality parameter for size target the same way!
        if (format == OutputFormat.PNG || format == OutputFormat.WEBP_LOSSLESS) {
            return 100
        }

        val compressFormat = when (format) {
            OutputFormat.JPEG -> Bitmap.CompressFormat.JPEG
            OutputFormat.WEBP_LOSSY -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
            }
            else -> Bitmap.CompressFormat.JPEG
        }

        var lo = 1
        var hi = 100
        var best = 50
        val targetBytes = targetSizeKb * 1024L

        repeat(6) {
            val mid = (lo + hi) / 2
            val size = ByteArrayOutputStream().use { out ->
                try {
                    bitmap.compress(compressFormat, mid, out)
                    out.size().toLong()
                } catch (e: Exception) {
                    0L
                }
            }

            if (size <= targetBytes) {
                best = mid
                lo = mid + 1 // try to find if a higher quality still fits
            } else {
                hi = mid - 1 // too large, search in lower qualities
            }
        }
        return best
    }
}
