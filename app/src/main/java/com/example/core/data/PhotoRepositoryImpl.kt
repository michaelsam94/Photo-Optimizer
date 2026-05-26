package com.example.core.data

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.net.Uri
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.example.core.domain.model.PhotoItem
import com.example.core.domain.repository.PhotoRepository
import com.example.core.util.CoroutineDispatchers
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

                    // Generate quick low-res thumbnail
                    val thumb = loadThumbnail(uri)
                    val hasExif = checkIfHasExif(uri)

                    list.add(PhotoItem(
                        uri = uri,
                        displayName = name,
                        sizeBytes = size,
                        mimeType = mime,
                        hasExif = hasExif,
                        thumbnailBitmap = thumb
                    ))

                    // Emit progressively
                    if (list.size % 20 == 0) {
                        emit(list.toList())
                    }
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

                        val thumb = loadThumbnail(uri)
                        val hasExif = checkIfHasExif(uri)

                        list.add(PhotoItem(
                            uri = uri,
                            displayName = name,
                            sizeBytes = size,
                            mimeType = mime,
                            hasExif = hasExif,
                            thumbnailBitmap = thumb
                        ))

                        if (list.size % 20 == 0) {
                            emit(list.toList())
                        }
                    }
                }
            }
            emit(list.toList())
        }
    }.flowOn(dispatchers.io)

    override suspend fun loadFullBitmap(uri: Uri): Bitmap = withContext(dispatchers.io) {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream)
        } ?: throw IllegalArgumentException("Cannot decode $uri")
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

    private fun loadThumbnail(uri: Uri): Bitmap? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val options = BitmapFactory.Options().apply {
                    inJustDecodeBounds = true
                }
                BitmapFactory.decodeStream(stream, null, options)
                
                // Scale target to about 128x128
                var size = 1
                while ((options.outWidth / size / 2) >= 128 && (options.outHeight / size / 2) >= 128) {
                    size *= 2
                }

                val options2 = BitmapFactory.Options().apply {
                    inSampleSize = size
                }
                
                context.contentResolver.openInputStream(uri)?.use { stream2 ->
                    BitmapFactory.decodeStream(stream2, null, options2)
                }
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun checkIfHasExif(uri: Uri): Boolean {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                // Check some standard tags
                val gpsLat = exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE)
                val make = exif.getAttribute(ExifInterface.TAG_MAKE)
                val model = exif.getAttribute(ExifInterface.TAG_MODEL)
                gpsLat != null || make != null || model != null
            } ?: false
        } catch (e: Exception) {
            false
        }
    }
}
