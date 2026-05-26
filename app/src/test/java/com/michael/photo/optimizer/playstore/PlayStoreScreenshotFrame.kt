package com.michael.photo.optimizer.playstore

import androidx.compose.runtime.Composable
import com.michael.photo.optimizer.feature.PhotoOptimizerViewModel
import com.michael.photo.optimizer.feature.duplicates.DuplicatesScreen
import com.michael.photo.optimizer.feature.picker.PickerScreen
import com.michael.photo.optimizer.feature.preview.PreviewScreen
import com.michael.photo.optimizer.feature.settings.SettingsScreen
import com.michael.photo.optimizer.ui.theme.MyApplicationTheme

enum class PlayStoreScene {
  PickerGallery,
  Settings,
  Preview,
  Duplicates,
}

@Composable
fun PlayStoreScreenshotFrame(
  scene: PlayStoreScene,
  viewModel: PhotoOptimizerViewModel,
  applyTheme: Boolean = true,
) {
  val content: @Composable () -> Unit = {
    when (scene) {
      PlayStoreScene.PickerGallery ->
        PickerScreen(
          viewModel = viewModel,
          onNavigateToSettings = {},
          onNavigateToPreview = {},
          playStorePreview = true,
        )
      PlayStoreScene.Settings ->
        SettingsScreen(viewModel = viewModel, onNavigateBack = {})
      PlayStoreScene.Preview ->
        PreviewScreen(viewModel = viewModel, onNavigateBack = {})
      PlayStoreScene.Duplicates ->
        DuplicatesScreen(
          viewModel = viewModel,
          onNavigateBack = {},
          animationsEnabled = false,
        )
    }
  }
  if (applyTheme) {
    MyApplicationTheme(dynamicColor = false, content = content)
  } else {
    content()
  }
}
