package com.michael.photo.optimizer

import android.graphics.Bitmap
import com.michael.photo.optimizer.core.domain.model.OutputFormat
import com.michael.photo.optimizer.core.domain.usecase.EstimateQualityUseCase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PhotoOptimizerUseCaseTest {

    @Test
    fun estimateQuality_defaultsToSeventyTwo_whenNoTargetKb() {
        val useCase = EstimateQualityUseCase()
        val bitmap = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        
        val quality = useCase(bitmap, targetSizeKb = 0, OutputFormat.JPEG)
        assertEquals(72, quality)
    }

    @Test
    fun estimateQuality_returnsLosslessValues_whenPng() {
        val useCase = EstimateQualityUseCase()
        val bitmap = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        
        val qualityPng = useCase(bitmap, targetSizeKb = 200, OutputFormat.PNG)
        val qualityWebp = useCase(bitmap, targetSizeKb = 200, OutputFormat.WEBP_LOSSLESS)
        
        assertEquals(100, qualityPng)
        assertEquals(100, qualityWebp)
    }

    @Test
    fun estimateQuality_recursivelySearches_whenTargetIsPresent() {
        val useCase = EstimateQualityUseCase()
        val bitmap = Bitmap.createBitmap(500, 500, Bitmap.Config.ARGB_8888)
        
        // Quality should reside inside 1..100 boundary limits
        val quality = useCase(bitmap, targetSizeKb = 50, OutputFormat.JPEG)
        assertTrue(quality in 1..100)
    }
}
