package com.michael.photo.optimizer.core.domain.repository

import android.graphics.Bitmap
import android.net.Uri
import com.michael.photo.optimizer.core.domain.model.CompressionConfig
import com.michael.photo.optimizer.core.domain.model.PhotoItem
import com.michael.photo.optimizer.core.domain.model.ProcessingResult
import kotlinx.coroutines.flow.Flow

sealed class DeleteResult {
    object Success : DeleteResult()
    data class RequiresIntentSender(val intentSender: android.content.IntentSender) : DeleteResult()
    data class Failed(val reason: String) : DeleteResult()
}

interface PhotoRepository {
    /** Stream photos from a given folder URI or the local gallery if null */
    fun getPhotos(folderUri: Uri?): Flow<List<PhotoItem>>
    suspend fun loadFullBitmap(uri: Uri): Bitmap
    suspend fun getExifAttributes(uri: Uri): Map<String, String>
    suspend fun deletePhotos(uris: List<Uri>): DeleteResult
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
