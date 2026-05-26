package com.example.core.domain.repository

import android.graphics.Bitmap
import android.net.Uri
import com.example.core.domain.model.CompressionConfig
import com.example.core.domain.model.PhotoItem
import com.example.core.domain.model.ProcessingResult
import kotlinx.coroutines.flow.Flow

interface PhotoRepository {
    /** Stream photos from a given folder URI or the local gallery if null */
    fun getPhotos(folderUri: Uri?): Flow<List<PhotoItem>>
    suspend fun loadFullBitmap(uri: Uri): Bitmap
    suspend fun getExifAttributes(uri: Uri): Map<String, String>
}

interface CompressionRepository {
    /**
     * Compress a single photo according to config.
     * Returns the processing result with output URI and size.
     */
    suspend fun compress(item: PhotoItem, config: CompressionConfig): ProcessingResult
}

interface PreferencesRepository {
    val compressionConfig: Flow<CompressionConfig>
    suspend fun saveCompressionConfig(config: CompressionConfig)
}
