package com.michael.photo.optimizer.playstore

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.experimental.categories.Category
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val PHONE = "w360dp-h640dp-xxhdpi"
private const val TABLET = "w800dp-h1280dp-xhdpi"

@RunWith(RobolectricTestRunner::class)
@Category(PlayStoreScreenshotTests::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class PlayStoreScreenshotTest {

  private val app: Application
    get() = ApplicationProvider.getApplicationContext()

  @Test
  @Config(qualifiers = PHONE)
  fun phone_01_picker_gallery() {
    val viewModel = createSeededPlayStoreViewModel(app, PlayStoreScene.PickerGallery)
    capturePlayStoreImage("phone/01_picker_gallery.png") {
      PlayStoreScreenshotFrame(PlayStoreScene.PickerGallery, viewModel)
    }
  }

  @Test
  @Config(qualifiers = PHONE)
  fun phone_02_settings() {
    val viewModel = createSeededPlayStoreViewModel(app, PlayStoreScene.Settings)
    capturePlayStoreImage("phone/02_settings.png") {
      PlayStoreScreenshotFrame(PlayStoreScene.Settings, viewModel)
    }
  }

  @Test
  @Config(qualifiers = PHONE)
  fun phone_03_preview() {
    val viewModel = createSeededPlayStoreViewModel(app, PlayStoreScene.Preview)
    capturePlayStoreImage("phone/03_preview.png") {
      PlayStoreScreenshotFrame(PlayStoreScene.Preview, viewModel)
    }
  }

  @Test
  @Config(qualifiers = PHONE)
  fun phone_04_duplicates() {
    val viewModel = createSeededPlayStoreViewModel(app, PlayStoreScene.Duplicates)
    capturePlayStoreImage("phone/04_duplicates.png") {
      PlayStoreScreenshotFrame(PlayStoreScene.Duplicates, viewModel)
    }
  }

  @Test
  @Config(qualifiers = TABLET)
  fun tablet_01_picker_gallery() {
    val viewModel = createSeededPlayStoreViewModel(app, PlayStoreScene.PickerGallery)
    capturePlayStoreImage("tablet/01_picker_gallery.png") {
      PlayStoreScreenshotFrame(PlayStoreScene.PickerGallery, viewModel)
    }
  }

  @Test
  @Config(qualifiers = TABLET)
  fun tablet_02_settings() {
    val viewModel = createSeededPlayStoreViewModel(app, PlayStoreScene.Settings)
    capturePlayStoreImage("tablet/02_settings.png") {
      PlayStoreScreenshotFrame(PlayStoreScene.Settings, viewModel)
    }
  }

  @Test
  @Config(qualifiers = TABLET)
  fun tablet_03_preview() {
    val viewModel = createSeededPlayStoreViewModel(app, PlayStoreScene.Preview)
    capturePlayStoreImage("tablet/03_preview.png") {
      PlayStoreScreenshotFrame(PlayStoreScene.Preview, viewModel)
    }
  }

  @Test
  @Config(qualifiers = TABLET)
  fun tablet_04_duplicates() {
    val viewModel = createSeededPlayStoreViewModel(app, PlayStoreScene.Duplicates)
    capturePlayStoreImage("tablet/04_duplicates.png") {
      PlayStoreScreenshotFrame(PlayStoreScene.Duplicates, viewModel)
    }
  }
}
