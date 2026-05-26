package com.michael.photo.optimizer.playstore

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import com.michael.photo.optimizer.core.domain.model.CompressionConfig
import com.michael.photo.optimizer.core.domain.model.DuplicateGroup
import com.michael.photo.optimizer.core.domain.model.OutputFormat
import com.michael.photo.optimizer.core.domain.model.PhotoItem
import com.michael.photo.optimizer.feature.PhotoOptimizerState

object PlayStoreTestFixtures {

  private fun photoUri(index: Int): Uri =
    Uri.parse("content://media/external/images/media/$index")

  private fun thumbnail(color: Int, label: String): Bitmap {
    val size = 256
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(color)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      this.color = Color.WHITE
      textSize = 48f
      textAlign = Paint.Align.CENTER
    }
    canvas.drawText(label, size / 2f, size / 2f + 16f, paint)
    return bitmap
  }

  private fun comparisonBitmap(leftColor: Int, rightColor: Int): Bitmap {
    val width = 640
    val height = 480
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(leftColor)
    canvas.drawRect(width / 2f, 0f, width.toFloat(), height.toFloat(), Paint().apply { color = rightColor })
    return bitmap
  }

  fun demoPhotos(): List<PhotoItem> = listOf(
    PhotoItem(photoUri(1), "Sunset_Beach.jpg", 4_200_000, "image/jpeg", true, thumbnail(0xFF5C6BC0.toInt(), "01")),
    PhotoItem(photoUri(2), "Mountain_Trail.jpg", 3_100_000, "image/jpeg", true, thumbnail(0xFF26A69A.toInt(), "02")),
    PhotoItem(photoUri(3), "City_Night.png", 8_400_000, "image/png", false, thumbnail(0xFFEF6C00.toInt(), "03")),
    PhotoItem(photoUri(4), "Family_Portrait.jpg", 2_800_000, "image/jpeg", true, thumbnail(0xFFAB47BC.toInt(), "04")),
    PhotoItem(photoUri(5), "Garden_Closeup.webp", 1_900_000, "image/webp", false, thumbnail(0xFF42A5F5.toInt(), "05")),
    PhotoItem(photoUri(6), "Duplicate_A.jpg", 1_200_000, "image/jpeg", true, thumbnail(0xFF78909C.toInt(), "06")),
    PhotoItem(photoUri(7), "Duplicate_B.jpg", 1_200_000, "image/jpeg", true, thumbnail(0xFF78909C.toInt(), "07")),
    PhotoItem(photoUri(8), "Archive_Scan.heic", 5_600_000, "image/heic", true, thumbnail(0xFF8D6E63.toInt(), "08")),
    PhotoItem(photoUri(9), "Weekend_Hike.jpg", 3_400_000, "image/jpeg", false, thumbnail(0xFF66BB6A.toInt(), "09")),
  )

  fun pickerGalleryState(): PhotoOptimizerState {
    val photos = demoPhotos()
    return PhotoOptimizerState(
      photos = photos,
      selectedUris = setOf(photos[0].uri, photos[2].uri, photos[4].uri),
      isPhotosLoading = false,
      config = CompressionConfig(0, 72, OutputFormat.WEBP_LOSSY, true, true, null),
    )
  }

  fun settingsState(): PhotoOptimizerState =
    pickerGalleryState().copy(
      selectedUris = emptySet(),
      config = CompressionConfig(1500, 85, OutputFormat.JPEG, true, true, null),
    )

  fun previewState(): PhotoOptimizerState {
    val item = demoPhotos().first()
    return pickerGalleryState().copy(
      previewItem = item,
      previewOriginalBitmap = comparisonBitmap(0xFF37474F.toInt(), 0xFF37474F.toInt()),
      previewCompressedBitmap = comparisonBitmap(0xFF37474F.toInt(), 0xFF00897B.toInt()),
      previewEstimatedSizeBytes = 420_000L,
      isPreviewLoading = false,
      selectedUris = setOf(item.uri),
    )
  }

  fun duplicatesState(): PhotoOptimizerState {
    val photos = demoPhotos()
    val original = photos[5]
    val duplicate = photos[6]
    return pickerGalleryState().copy(
      selectedUris = emptySet(),
      duplicateGroups = listOf(DuplicateGroup(original, listOf(duplicate))),
      selectedDuplicateUris = setOf(duplicate.uri),
      isScanningDuplicates = false,
    )
  }

  fun seededState(application: Application, scene: PlayStoreScene): PhotoOptimizerState =
    when (scene) {
      PlayStoreScene.PickerGallery -> pickerGalleryState()
      PlayStoreScene.Settings -> settingsState()
      PlayStoreScene.Preview -> previewState()
      PlayStoreScene.Duplicates -> duplicatesState()
    }
}
