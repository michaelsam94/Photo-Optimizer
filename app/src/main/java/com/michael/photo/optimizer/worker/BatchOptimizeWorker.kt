package com.michael.photo.optimizer.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.michael.photo.optimizer.R
import com.michael.photo.optimizer.core.domain.model.BatchProgress
import com.michael.photo.optimizer.core.domain.model.PhotoItem
import com.michael.photo.optimizer.core.domain.repository.PhotoRepository
import com.michael.photo.optimizer.core.domain.repository.PreferencesRepository
import com.michael.photo.optimizer.core.domain.usecase.CompressBatchUseCase
import com.michael.photo.optimizer.core.util.BatchProgressTracker
import com.michael.photo.optimizer.core.util.CoroutineDispatchers
import com.michael.photo.optimizer.di.DependencyProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

class BatchOptimizeWorker(
    private val appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    private val compressBatchUseCase: CompressBatchUseCase
    private val photoRepository: PhotoRepository
    private val preferencesRepository: PreferencesRepository
    private val dispatchers: CoroutineDispatchers

    init {
        DependencyProvider.initialize(appContext)
        compressBatchUseCase = DependencyProvider.compressBatchUseCase
        photoRepository = DependencyProvider.photoRepository
        preferencesRepository = DependencyProvider.preferencesRepository
        dispatchers = DependencyProvider.dispatchers
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        createNotificationChannel()
        val total = inputData.getStringArray(KEY_URIS)?.size ?: 0
        return buildForegroundInfo(
            BatchProgress(
                total = total,
                completed = 0,
                currentFileName = "",
                results = emptyList()
            )
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override suspend fun doWork(): Result {
        val uriStrings = inputData.getStringArray(KEY_URIS) ?: return Result.failure()

        // Promote to foreground immediately so Android/MIUI keep the worker alive in background.
        createNotificationChannel()
        setForeground(getForegroundInfo())

        // Load configuration from local preferences first
        val config = preferencesRepository.compressionConfig.first()

        // 1. Build list of PhotoItem elements from storage with limitedParallelism(4) for memory efficiency
        val items = withContext(dispatchers.io.limitedParallelism(4)) {
            uriStrings.mapNotNull { uriStr ->
                try {
                    val uri = Uri.parse(uriStr)
                    val attributes = photoRepository.getExifAttributes(uri)
                    val displayName = uri.lastPathSegment ?: "image"
                    val sizeBytes = resolveFileSizeBytes(uri)
                    PhotoItem(
                        uri = uri,
                        displayName = displayName,
                        sizeBytes = sizeBytes,
                        mimeType = "image/jpeg",
                        hasExif = attributes.isNotEmpty(),
                        thumbnailBitmap = null
                    )
                } catch (e: Exception) {
                    null
                }
            }
        }

        if (items.isEmpty()) {
            return Result.failure()
        }

        // 2. Clear progress to start
        BatchProgressTracker.clear()
        setProgress(workDataOf(
            KEY_TOTAL to items.size,
            KEY_COMPLETED to 0,
            KEY_CURRENT_FILE to ""
        ))

        // 3. Collect progress and compress the batch
        try {
            // Respect active coroutine context in collecting flows
            compressBatchUseCase(items, config).collect { progress ->
                BatchProgressTracker.updateProgress(progress)
                setProgress(workDataOf(
                    KEY_TOTAL to progress.total,
                    KEY_COMPLETED to progress.completed,
                    KEY_CURRENT_FILE to progress.currentFileName
                ))
                setForeground(buildForegroundInfo(progress))
            }
        } catch (e: Exception) {
            e.printStackTrace()
            return Result.failure()
        }

        return Result.success()
    }

    private fun buildForegroundInfo(progress: BatchProgress): ForegroundInfo {
        val percentage = if (progress.total > 0) (progress.completed.toFloat() / progress.total * 100).toInt() else 0
        val notificationBuilder = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setContentTitle("Optimizing photos…")
            .setContentText("${progress.completed} / ${progress.total} ($percentage%) — ${progress.currentFileName}")
            .setSmallIcon(R.drawable.ic_notification)
            .setProgress(progress.total, progress.completed, false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            notificationBuilder.foregroundServiceBehavior =
                NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE
        }
        val notification = notificationBuilder.build()
        // Define foregroundServiceType to be dataSync as required by Android 14+ API
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIF_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIF_ID, notification)
        }
    }

    private fun resolveFileSizeBytes(uri: Uri): Long {
        try {
            appContext.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                if (pfd.statSize > 0L) return pfd.statSize
            }
        } catch (_: Exception) {
        }
        try {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (idx >= 0) {
                            val size = cursor.getLong(idx)
                            if (size > 0L) return size
                        }
                    }
                }
        } catch (_: Exception) {
        }
        return 0L
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null || existing.importance < NotificationManager.IMPORTANCE_DEFAULT) {
                manager.deleteNotificationChannel(CHANNEL_ID)
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Photo Optimization Progress",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Shows live worker status for batch photo resizing"
                    setShowBadge(true)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    companion object {
        const val KEY_URIS = "uris"
        const val KEY_TOTAL = "total"
        const val KEY_COMPLETED = "completed"
        const val KEY_CURRENT_FILE = "current_file"
        const val CHANNEL_ID = "photo_optimizer"
        const val NOTIF_ID = 42

        fun buildRequest(uris: List<Uri>): OneTimeWorkRequest =
            OneTimeWorkRequestBuilder<BatchOptimizeWorker>()
                .setInputData(workDataOf(KEY_URIS to uris.map { it.toString() }.toTypedArray()))
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()
    }
}
