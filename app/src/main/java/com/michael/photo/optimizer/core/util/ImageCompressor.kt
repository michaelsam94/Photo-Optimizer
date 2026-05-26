package com.michael.photo.optimizer.core.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import com.michael.photo.optimizer.core.domain.model.CompressionConfig
import com.michael.photo.optimizer.core.domain.model.OutputFormat
import com.michael.photo.optimizer.core.domain.usecase.EstimateQualityUseCase
import java.io.ByteArrayOutputStream

/**
 * Shared decode + encode path for batch compression and previews.
 * Decodes with [inSampleSize] so pixels are capped, then lowers quality until output fits the source size.
 */
object ImageCompressor {

    const val MAX_DECODE_DIMENSION = 2048
    const val DEFAULT_QUALITY = 72
    private const val MIN_QUALITY = 35
    private const val QUALITY_STEP = 12

    private val estimateQuality = EstimateQualityUseCase()

    fun decodeSampled(context: Context, uri: Uri, maxDimension: Int = MAX_DECODE_DIMENSION): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        }
    }

    fun calculateInSampleSize(width: Int, height: Int, maxDimension: Int): Int {
        val maxSide = maxOf(width, height)
        if (maxSide <= maxDimension) return 1
        var inSampleSize = 1
        var half = maxSide
        while (half / inSampleSize > maxDimension) {
            inSampleSize *= 2
        }
        return inSampleSize.coerceAtLeast(1)
    }

    fun toCompressFormat(format: OutputFormat): Bitmap.CompressFormat = when (format) {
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

    fun isLossy(format: OutputFormat): Boolean =
        format == OutputFormat.JPEG || format == OutputFormat.WEBP_LOSSY

    fun resolveQuality(bitmap: Bitmap, config: CompressionConfig): Int {
        return if (config.targetSizeKb > 0) {
            estimateQuality(bitmap, config.targetSizeKb, config.outputFormat)
        } else {
            config.quality
        }
    }

    fun compressToBytes(
        bitmap: Bitmap,
        config: CompressionConfig,
        originalSizeBytes: Long
    ): ByteArray {
        val format = toCompressFormat(config.outputFormat)
        val initialQuality = resolveQuality(bitmap, config)
        if (!isLossy(config.outputFormat) || originalSizeBytes <= 0L) {
            return encode(bitmap, format, initialQuality)
        }

        var quality = initialQuality.coerceIn(MIN_QUALITY, 100)
        var bytes = encode(bitmap, format, quality)
        while (bytes.size.toLong() >= originalSizeBytes && quality > MIN_QUALITY) {
            quality = (quality - QUALITY_STEP).coerceAtLeast(MIN_QUALITY)
            bytes = encode(bitmap, format, quality)
        }
        return bytes
    }

    private fun encode(bitmap: Bitmap, format: Bitmap.CompressFormat, quality: Int): ByteArray =
        ByteArrayOutputStream().use { out ->
            bitmap.compress(format, quality, out)
            out.toByteArray()
        }
}
