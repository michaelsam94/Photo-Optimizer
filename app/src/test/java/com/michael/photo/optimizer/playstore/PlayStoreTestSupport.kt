package com.michael.photo.optimizer.playstore

import android.app.Application
import androidx.work.Configuration
import androidx.work.WorkManager
import com.michael.photo.optimizer.di.DependencyProvider
import com.michael.photo.optimizer.feature.PhotoOptimizerViewModel

private fun ensureWorkManagerInitialized(application: Application) {
  if (!WorkManager.isInitialized()) {
    WorkManager.initialize(application, Configuration.Builder().build())
  }
}

fun createSeededPlayStoreViewModel(
  application: Application,
  scene: PlayStoreScene,
): PhotoOptimizerViewModel {
  ensureWorkManagerInitialized(application)
  DependencyProvider.initialize(application)
  val viewModel = PhotoOptimizerViewModel(
    application = application,
    photoRepository = DependencyProvider.photoRepository,
    loadPhotosUseCase = DependencyProvider.loadPhotosUseCase,
    previewUseCase = DependencyProvider.previewUseCase,
    compressBatchUseCase = DependencyProvider.compressBatchUseCase,
    stripExifUseCase = DependencyProvider.stripExifUseCase,
    preferencesRepo = DependencyProvider.preferencesRepository,
    dispatchers = DependencyProvider.dispatchers,
    enableAutoLoad = false,
  )
  viewModel.seedPlayStoreState(PlayStoreTestFixtures.seededState(application, scene))
  return viewModel
}
