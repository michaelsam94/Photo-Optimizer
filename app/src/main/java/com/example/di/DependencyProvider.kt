package com.example.di

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import com.example.core.data.CompressionRepositoryImpl
import com.example.core.data.PhotoRepositoryImpl
import com.example.core.data.PreferencesRepositoryImpl
import com.example.core.domain.repository.CompressionRepository
import com.example.core.domain.repository.PhotoRepository
import com.example.core.domain.repository.PreferencesRepository
import com.example.core.domain.usecase.CompressBatchUseCase
import com.example.core.domain.usecase.GetBeforeAfterPreviewUseCase
import com.example.core.domain.usecase.LoadPhotosUseCase
import com.example.core.domain.usecase.StripExifUseCase
import com.example.core.util.CoroutineDispatchers

object DependencyProvider {
    private var isInitialized = false
    
    lateinit var dispatchers: CoroutineDispatchers
    lateinit var photoRepository: PhotoRepository
    lateinit var compressionRepository: CompressionRepository
    lateinit var preferencesRepository: PreferencesRepository
    
    lateinit var loadPhotosUseCase: LoadPhotosUseCase
    lateinit var previewUseCase: GetBeforeAfterPreviewUseCase
    lateinit var compressBatchUseCase: CompressBatchUseCase
    lateinit var stripExifUseCase: StripExifUseCase

    @Synchronized
    fun initialize(context: Context) {
        if (isInitialized) return
        
        val appContext = context.applicationContext
        
        dispatchers = CoroutineDispatchers()
        photoRepository = PhotoRepositoryImpl(appContext, dispatchers)
        compressionRepository = CompressionRepositoryImpl(appContext, dispatchers)
        
        val dataStore = PreferenceDataStoreFactory.create {
            appContext.preferencesDataStoreFile("prefs")
        }
        preferencesRepository = PreferencesRepositoryImpl(dataStore)
        
        loadPhotosUseCase = LoadPhotosUseCase(photoRepository)
        previewUseCase = GetBeforeAfterPreviewUseCase(photoRepository, dispatchers)
        compressBatchUseCase = CompressBatchUseCase(compressionRepository, dispatchers)
        stripExifUseCase = StripExifUseCase(compressionRepository)

        isInitialized = true
    }
}
