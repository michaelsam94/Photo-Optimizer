package com.example.core.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.example.core.domain.model.CompressionConfig
import com.example.core.domain.model.OutputFormat
import com.example.core.domain.model.PhotoItem
import com.example.core.domain.model.ProcessingResult
import com.example.core.domain.model.ProcessingStatus
import com.example.core.domain.repository.CompressionRepository
import com.example.core.domain.usecase.EstimateQualityUseCase
import com.example.core.util.CoroutineDispatchers
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CompressionRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dispatchers: CoroutineDispatchers
) : CompressionRepository {

    override suspend fun compress(
        item: PhotoItem,
        config: CompressionConfig
    ): ProcessingResult = withContext(dispatchers.io) {
        try {
            val stream = context.contentResolver.openInputStream(item.uri)
                ?: return@withContext ProcessingResult(
                    item.uri, null, item.sizeBytes, item.sizeBytes,
                    ProcessingStatus.Failed("Cannot open source stream")
                )

            val src: Bitmap = BitmapFactory.decodeStream(stream)
                ?: return@withContext ProcessingResult(
                    item.uri, null, item.sizeBytes, item.sizeBytes,
                    ProcessingStatus.Failed("Decode failed")
                )

            // 1. Determine quality (running CPU bound, use EstimateQualityUseCase)
            val quality = if (config.targetSizeKb > 0) {
                EstimateQualityUseCase()(src, config.targetSizeKb, config.outputFormat)
            } else config.quality

            // 2. Select format
            val compressFormat = when (config.outputFormat) {
                OutputFormat.JPEG -> Bitmap.CompressFormat.JPEG
                OutputFormat.PNG -> Bitmap.CompressFormat.PNG
                OutputFormat.WEBP_LOSSY -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        Bitmap.CompressFormat.WEBP_LOSSY
                    } else {
                        @Suppress("DEPRECATION")
                        Bitmap.CompressFormat.WEBP
                    }
                }
                OutputFormat.WEBP_LOSSLESS -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        Bitmap.CompressFormat.WEBP_LOSSLESS
                    } else {
                        @Suppress("DEPRECATION")
                        Bitmap.CompressFormat.WEBP
                    }
                }
            }

            // 3. Compress to byte array
            val bytes: ByteArray = ByteArrayOutputStream().use { baos ->
                src.compress(compressFormat, quality, baos)
                baos.toByteArray()
            }

            // Recycle bitmap once done to free native memory (Performance Rule 2)
            src.recycle()

            // 4. Determine path and write output file
            val outputMimeType = when (config.outputFormat) {
                OutputFormat.JPEG -> "image/jpeg"
                OutputFormat.PNG -> "image/png"
                OutputFormat.WEBP_LOSSY, OutputFormat.WEBP_LOSSLESS -> "image/webp"
            }

            // Clean display name by replacing extension
            val baseName = item.displayName.substringBeforeLast(".")
            val ext = when (config.outputFormat) {
                OutputFormat.JPEG -> "jpg"
                OutputFormat.PNG -> "png"
                OutputFormat.WEBP_LOSSY, OutputFormat.WEBP_LOSSLESS -> "webp"
            }
            val outputFileName = "${baseName}_compressed_${System.currentTimeMillis()}.$ext"

            val outUri = writeOutput(outputFileName, outputMimeType, bytes, config)
                ?: return@withContext ProcessingResult(
                    item.uri, null, item.sizeBytes, bytes.size.toLong(),
                    ProcessingStatus.Failed("Write output failed")
                )

            // 5. Strip EXIF from output if requested (Not supported for PNG and lossless sometimes)
            if (config.stripExif && config.outputFormat != OutputFormat.PNG) {
                stripExif(outUri)
            }

            ProcessingResult(
                sourceUri = item.uri,
                outputUri = outUri,
                originalSizeBytes = item.sizeBytes,
                compressedSizeBytes = bytes.size.toLong(),
                status = ProcessingStatus.Success
            )
        } catch (e: Exception) {
            ProcessingResult(
                item.uri, null, item.sizeBytes, item.sizeBytes,
                ProcessingStatus.Failed(e.localizedMessage ?: "Unknown compilation/write error")
            )
        }
    }

    private fun stripExif(uri: Uri) {
        try {
            if (uri.scheme == "file") {
                uri.path?.let { path ->
                    val exif = ExifInterface(path)
                    allExifTags.forEach { exif.setAttribute(it, null) }
                    exif.saveAttributes()
                }
            } else {
                context.contentResolver.openFileDescriptor(uri, "rw")?.use { pfd ->
                    val exif = ExifInterface(pfd.fileDescriptor)
                    allExifTags.forEach { exif.setAttribute(it, null) }
                    exif.saveAttributes()
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun writeOutput(
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        config: CompressionConfig
    ): Uri? {
        val destUri = config.outputDirectoryUri
        if (destUri != null) {
            // Write to user chosen directory using SAF DocumentFile
            val documentFile = DocumentFile.fromTreeUri(context, destUri) ?: return null
            val createdFile = documentFile.createFile(mimeType, fileName) ?: return null
            context.contentResolver.openOutputStream(createdFile.uri)?.use { out ->
                out.write(bytes)
            }
            return createdFile.uri
        } else {
            // Write to default Pictures/PhotoOptimizer
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, mimeType)
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/PhotoOptimizer")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val imageUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
                resolver.openOutputStream(imageUri)?.use { out ->
                    out.write(bytes)
                }
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(imageUri, values, null, null)
                return imageUri
            } else {
                val picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                val myDir = File(picturesDir, "PhotoOptimizer")
                if (!myDir.exists()) {
                    myDir.mkdirs()
                }
                val file = File(myDir, fileName)
                try {
                    FileOutputStream(file).use { out ->
                        out.write(bytes)
                    }
                    return Uri.fromFile(file)
                } catch (e: Exception) {
                    e.printStackTrace()
                    return null
                }
            }
        }
    }

    companion object {
        val allExifTags = listOf(
            ExifInterface.TAG_GPS_LATITUDE,
            ExifInterface.TAG_GPS_LONGITUDE,
            ExifInterface.TAG_GPS_LATITUDE_REF,
            ExifInterface.TAG_GPS_LONGITUDE_REF,
            ExifInterface.TAG_GPS_ALTITUDE,
            ExifInterface.TAG_GPS_ALTITUDE_REF,
            ExifInterface.TAG_GPS_TIMESTAMP,
            ExifInterface.TAG_GPS_DATESTAMP,
            ExifInterface.TAG_MAKE,
            ExifInterface.TAG_MODEL,
            ExifInterface.TAG_DATETIME,
            ExifInterface.TAG_DATETIME_DIGITIZED,
            ExifInterface.TAG_DATETIME_ORIGINAL,
            ExifInterface.TAG_SUBSEC_TIME,
            ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
            ExifInterface.TAG_SUBSEC_TIME_DIGITIZED,
            ExifInterface.TAG_SOFTWARE,
            ExifInterface.TAG_USER_COMMENT,
            ExifInterface.TAG_ARTIST,
            ExifInterface.TAG_COPYRIGHT,
            ExifInterface.TAG_DEVICE_SETTING_DESCRIPTION
        )
    }
}
