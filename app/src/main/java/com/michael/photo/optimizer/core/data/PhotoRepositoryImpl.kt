package com.michael.photo.optimizer.core.data

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.media.ExifInterface
import android.net.Uri
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.michael.photo.optimizer.core.domain.model.PhotoItem
import android.os.Build
import com.michael.photo.optimizer.core.domain.repository.DeleteResult
import com.michael.photo.optimizer.core.domain.repository.PhotoRepository
import com.michael.photo.optimizer.core.util.CoroutineDispatchers
import com.michael.photo.optimizer.core.util.ImageCompressor
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PhotoRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dispatchers: CoroutineDispatchers
) : PhotoRepository {

    override fun getPhotos(folderUri: Uri?): Flow<List<PhotoItem>> = flow {
        if (folderUri == null) {
            // Query standard MediaStore
            val list = mutableListOf<PhotoItem>()
            val projection = arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.SIZE,
                MediaStore.Images.Media.MIME_TYPE
            )
            val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"

            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                sortOrder
            )?.use { cursor ->
                val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val sizeColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
                val mimeColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idColumn)
                    val name = cursor.getString(nameColumn) ?: "Image-$id"
                    val size = cursor.getLong(sizeColumn)
                    val mime = cursor.getString(mimeColumn) ?: "image/jpeg"
                    val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)

                    list.add(PhotoItem(
                        uri = uri,
                        displayName = name,
                        sizeBytes = size,
                        mimeType = mime,
                        hasExif = false,
                        thumbnailBitmap = null
                    ))
                }
            }
            emit(list.toList())
        } else {
            // Traverse chosen DocumentFile tree
            val list = mutableListOf<PhotoItem>()
            val documentFile = DocumentFile.fromTreeUri(context, folderUri)
            if (documentFile != null && documentFile.isDirectory) {
                val files = documentFile.listFiles()
                for (i in files.indices) {
                    val file = files[i]
                    if (file.isFile && file.type?.startsWith("image/") == true) {
                        val name = file.name ?: "Image"
                        val size = file.length()
                        val mime = file.type ?: "image/jpeg"
                        val uri = file.uri

                        list.add(PhotoItem(
                            uri = uri,
                            displayName = name,
                            sizeBytes = size,
                            mimeType = mime,
                            hasExif = false,
                            thumbnailBitmap = null
                        ))
                    }
                }
            }
            emit(list.toList())
        }
    }.flowOn(dispatchers.io)

    override suspend fun loadFullBitmap(uri: Uri): Bitmap = withContext(dispatchers.io) {
        ImageCompressor.decodeSampled(context, uri)
            ?: throw IllegalArgumentException("Cannot decode $uri")
    }

    override suspend fun getExifAttributes(uri: Uri): Map<String, String> = withContext(dispatchers.io) {
        val attributes = mutableMapOf<String, String>()
        try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                val allTags = listOf(
                    ExifInterface.TAG_GPS_LATITUDE,
                    ExifInterface.TAG_GPS_LONGITUDE,
                    ExifInterface.TAG_MAKE,
                    ExifInterface.TAG_MODEL,
                    ExifInterface.TAG_DATETIME,
                    ExifInterface.TAG_IMAGE_WIDTH,
                    ExifInterface.TAG_IMAGE_LENGTH,
                    ExifInterface.TAG_EXPOSURE_TIME,
                    ExifInterface.TAG_F_NUMBER,
                    ExifInterface.TAG_ISO_SPEED_RATINGS
                )
                for (tag in allTags) {
                    exif.getAttribute(tag)?.let { value ->
                        attributes[tag] = value
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        attributes
    }

    override suspend fun deletePhotos(uris: List<Uri>): DeleteResult = withContext(dispatchers.io) {
        try {
            val mediaStoreUris = uris.filter { isMediaStoreUri(it) }
            val safUris = uris.filter { !isMediaStoreUri(it) }

            // Delete SAF URIs directly
            for (uri in safUris) {
                val file = DocumentFile.fromSingleUri(context, uri)
                file?.delete()
            }

            if (mediaStoreUris.isNotEmpty()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val pendingIntent = MediaStore.createDeleteRequest(context.contentResolver, mediaStoreUris)
                    return@withContext DeleteResult.RequiresIntentSender(pendingIntent.intentSender)
                } else {
                    // Pre-R (Android 10 Q or older)
                    var requiresIntentSender: android.content.IntentSender? = null
                    for (uri in mediaStoreUris) {
                        try {
                            context.contentResolver.delete(uri, null, null)
                        } catch (securityException: SecurityException) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                val recoverableSecurityException = securityException as? android.app.RecoverableSecurityException
                                if (recoverableSecurityException != null) {
                                    requiresIntentSender = recoverableSecurityException.userAction.actionIntent.intentSender
                                }
                            } else {
                                throw securityException
                            }
                        }
                    }
                    if (requiresIntentSender != null) {
                        return@withContext DeleteResult.RequiresIntentSender(requiresIntentSender)
                    }
                }
            }
            DeleteResult.Success
        } catch (e: Exception) {
            DeleteResult.Failed(e.localizedMessage ?: "Unknown error")
        }
    }

    private fun isMediaStoreUri(uri: Uri): Boolean {
        return uri.authority == MediaStore.AUTHORITY
    }
}
