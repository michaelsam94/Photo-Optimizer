package com.michael.photo.optimizer.feature

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.michael.photo.optimizer.core.domain.model.DuplicateGroup
import com.michael.photo.optimizer.core.domain.model.BatchProgress
import com.michael.photo.optimizer.core.domain.model.CompressionConfig
import com.michael.photo.optimizer.core.domain.model.OutputFormat
import com.michael.photo.optimizer.core.domain.model.PhotoItem
import com.michael.photo.optimizer.core.domain.model.ProcessingResult
import com.michael.photo.optimizer.core.domain.repository.DeleteResult
import com.michael.photo.optimizer.core.domain.repository.PhotoRepository
import com.michael.photo.optimizer.core.domain.repository.PreferencesRepository
import com.michael.photo.optimizer.core.domain.usecase.CompressBatchUseCase
import com.michael.photo.optimizer.core.domain.usecase.GetBeforeAfterPreviewUseCase
import com.michael.photo.optimizer.core.domain.usecase.LoadPhotosUseCase
import com.michael.photo.optimizer.core.domain.usecase.StripExifUseCase
import com.michael.photo.optimizer.core.util.BatchProgressTracker
import com.michael.photo.optimizer.core.util.CoroutineDispatchers
import com.michael.photo.optimizer.worker.BatchOptimizeWorker
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import androidx.annotation.VisibleForTesting
import java.util.UUID

// --- MVI contract for the App Flow ---

data class PhotoOptimizerState(
    // Gallery / Picker state
    val photos: List<PhotoItem> = emptyList(),
    val selectedUris: Set<Uri> = emptySet(),
    val isPhotosLoading: Boolean = false,
    val folderUri: Uri? = null,

    // Settings state
    val config: CompressionConfig = CompressionConfig(0, 72, OutputFormat.WEBP_LOSSY, true, true, null),

    // Preview state
    val previewItem: PhotoItem? = null,
    val previewOriginalBitmap: Bitmap? = null,
    val previewCompressedBitmap: Bitmap? = null,
    val previewEstimatedSizeBytes: Long? = null,
    val isPreviewLoading: Boolean = false,

    // Processing Batch state
    val isActiveBatchInViewModel: Boolean = false,
    val workId: UUID? = null,
    val viewModelProgress: BatchProgress? = null,
    val isProcessing: Boolean = false,
    val error: String? = null,

    // Duplicate search state
    val duplicateGroups: List<DuplicateGroup> = emptyList(),
    val isScanningDuplicates: Boolean = false,
    val selectedDuplicateUris: Set<Uri> = emptySet()
)

sealed interface PhotoOptimizerIntent {
    // Picker intents
    object LoadPhotos : PhotoOptimizerIntent
    data class ChooseFolder(val uri: Uri?) : PhotoOptimizerIntent
    data class ToggleSelectPhoto(val uri: Uri) : PhotoOptimizerIntent
    data class SelectAll(val select: Boolean) : PhotoOptimizerIntent
    object ClearSelection : PhotoOptimizerIntent
    object StripExifOnly : PhotoOptimizerIntent

    // Settings intents
    data class UpdateConfig(val config: CompressionConfig) : PhotoOptimizerIntent
    object SaveConfig : PhotoOptimizerIntent

    // Preview intents
    data class InitPreview(val item: PhotoItem) : PhotoOptimizerIntent
    object ClearPreview : PhotoOptimizerIntent

    // Process intents
    object StartBatchProcessing : PhotoOptimizerIntent
    object OnNotificationPermissionResolved : PhotoOptimizerIntent
    data class TrackWorkManagerJob(val id: UUID) : PhotoOptimizerIntent
    object CancelBatchProcessing : PhotoOptimizerIntent

    // Delete intents
    object DeleteSelectedPhotos : PhotoOptimizerIntent
    object ScanDuplicates : PhotoOptimizerIntent
    data class ToggleDuplicateSelection(val uri: Uri) : PhotoOptimizerIntent
    object ConfirmDeleteDuplicates : PhotoOptimizerIntent
}

sealed interface PhotoOptimizerEffect {
    object NavigateToSettings : PhotoOptimizerEffect
    object NavigateToPreview : PhotoOptimizerEffect
    data class NavigateToProcessing(val workId: UUID?, val appThread: Boolean) : PhotoOptimizerEffect
    data class ShowSnackbar(val message: String) : PhotoOptimizerEffect
    object NavigateBack : PhotoOptimizerEffect
    object NavigateToDuplicates : PhotoOptimizerEffect
    data class LaunchIntentSender(val intentSender: android.content.IntentSender) : PhotoOptimizerEffect
    object RequestNotificationPermission : PhotoOptimizerEffect
}

class PhotoOptimizerViewModel(
    application: Application,
    private val photoRepository: PhotoRepository,
    private val loadPhotosUseCase: LoadPhotosUseCase,
    private val previewUseCase: GetBeforeAfterPreviewUseCase,
    private val compressBatchUseCase: CompressBatchUseCase,
    private val stripExifUseCase: StripExifUseCase,
    private val preferencesRepo: PreferencesRepository,
    private val dispatchers: CoroutineDispatchers,
    private val enableAutoLoad: Boolean = true,
) : AndroidViewModel(application) {

    private val context = application.applicationContext
    private val workManager = WorkManager.getInstance(context)

    private val _state = MutableStateFlow(PhotoOptimizerState())
    val state: StateFlow<PhotoOptimizerState> = _state.asStateFlow()

    private val _effects = MutableSharedFlow<PhotoOptimizerEffect>()
    val effects: SharedFlow<PhotoOptimizerEffect> = _effects.asSharedFlow()

    private var loadPhotosJob: Job? = null
    private var loadPhotosGeneration = 0
    private var pendingDeleteRescanDuplicates = false

    init {
        // Observe central saved settings configuration
        viewModelScope.launch(dispatchers.io) {
            preferencesRepo.compressionConfig.collect { saved ->
                _state.update { it.copy(config = saved) }
            }
        }
        viewModelScope.launch {
            BatchProgressTracker.progress.collect { progress ->
                if (progress != null) {
                    _state.update { it.copy(viewModelProgress = progress) }
                }
            }
        }
        if (enableAutoLoad) {
            dispatch(PhotoOptimizerIntent.LoadPhotos)
        }
    }

    @VisibleForTesting
    internal fun seedPlayStoreState(state: PhotoOptimizerState) {
        _state.value = state
    }

    fun dispatch(intent: PhotoOptimizerIntent) {
        when (intent) {
            is PhotoOptimizerIntent.LoadPhotos -> loadPhotos()
            is PhotoOptimizerIntent.ChooseFolder -> {
                _state.update { it.copy(folderUri = intent.uri) }
                loadPhotos()
            }
            is PhotoOptimizerIntent.ToggleSelectPhoto -> {
                _state.update { s ->
                    val next = s.selectedUris.toMutableSet()
                    if (next.contains(intent.uri)) {
                        next.remove(intent.uri)
                    } else {
                        next.add(intent.uri)
                    }
                    s.copy(selectedUris = next)
                }
            }
            is PhotoOptimizerIntent.SelectAll -> {
                _state.update { s ->
                    val next = if (intent.select) s.photos.map { it.uri }.toSet() else emptySet()
                    s.copy(selectedUris = next)
                }
            }
            is PhotoOptimizerIntent.ClearSelection -> {
                _state.update { it.copy(selectedUris = emptySet()) }
            }
            is PhotoOptimizerIntent.StripExifOnly -> stripExifOnly()
            is PhotoOptimizerIntent.UpdateConfig -> {
                _state.update { it.copy(config = intent.config) }
            }
            is PhotoOptimizerIntent.SaveConfig -> {
                viewModelScope.launch(dispatchers.io) {
                    preferencesRepo.saveCompressionConfig(_state.value.config)
                    _effects.emit(PhotoOptimizerEffect.ShowSnackbar("Settings saved successfully"))
                }
            }
            is PhotoOptimizerIntent.InitPreview -> initPreview(intent.item)
            is PhotoOptimizerIntent.ClearPreview -> {
                // Recycle bitmaps responsibility to avoid OOMs (Performance Rule 2)
                _state.value.previewOriginalBitmap?.recycle()
                _state.value.previewCompressedBitmap?.recycle()
                _state.update {
                    it.copy(
                        previewItem = null,
                        previewOriginalBitmap = null,
                        previewCompressedBitmap = null,
                        previewEstimatedSizeBytes = null,
                    )
                }
            }
            is PhotoOptimizerIntent.StartBatchProcessing -> requestBatchProcessing()
            is PhotoOptimizerIntent.OnNotificationPermissionResolved -> startBatchProcessing()
            is PhotoOptimizerIntent.TrackWorkManagerJob -> {
                _state.update { it.copy(workId = intent.id, isActiveBatchInViewModel = false) }
            }
            is PhotoOptimizerIntent.CancelBatchProcessing -> cancelBatchProcessing()
            is PhotoOptimizerIntent.DeleteSelectedPhotos -> {
                deletePhotos(_state.value.selectedUris.toList(), rescanDuplicatesAfter = false)
            }
            is PhotoOptimizerIntent.ScanDuplicates -> scanForDuplicates(navigate = true)
            is PhotoOptimizerIntent.ToggleDuplicateSelection -> {
                _state.update { s ->
                    val next = s.selectedDuplicateUris.toMutableSet()
                    if (next.contains(intent.uri)) {
                        next.remove(intent.uri)
                    } else {
                        next.add(intent.uri)
                    }
                    s.copy(selectedDuplicateUris = next)
                }
            }
            is PhotoOptimizerIntent.ConfirmDeleteDuplicates -> {
                deletePhotos(_state.value.selectedDuplicateUris.toList(), rescanDuplicatesAfter = true)
            }
        }
    }

    private fun loadPhotos(onComplete: (() -> Unit)? = null) {
        loadPhotosJob?.cancel()
        val generation = ++loadPhotosGeneration
        val showFullScreenLoading = _state.value.photos.isEmpty()
        _state.update {
            it.copy(
                isPhotosLoading = showFullScreenLoading,
                error = null
            )
        }
        loadPhotosJob = viewModelScope.launch(dispatchers.io) {
            try {
                val folderUri = _state.value.folderUri
                val list = loadPhotosUseCase(folderUri).first()
                if (generation != loadPhotosGeneration) return@launch
                recyclePhotoBitmaps(_state.value.photos)
                _state.update { it.copy(photos = list) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation == loadPhotosGeneration) {
                    _state.update { it.copy(error = e.localizedMessage) }
                }
            } finally {
                if (generation == loadPhotosGeneration) {
                    _state.update { it.copy(isPhotosLoading = false) }
                    onComplete?.invoke()
                }
            }
        }
    }

    private fun recyclePhotoBitmaps(photos: List<PhotoItem>) {
        photos.forEach { item ->
            item.thumbnailBitmap?.takeIf { !it.isRecycled }?.recycle()
        }
    }

    private fun stripExifOnly() {
        val uris = _state.value.selectedUris
        if (uris.isEmpty()) return
        val currentPhotos = _state.value.photos.filter { uris.contains(it.uri) }

        _state.update { it.copy(isProcessing = true) }
        viewModelScope.launch(dispatchers.io) {
            _effects.emit(PhotoOptimizerEffect.NavigateToProcessing(null, true))
            try {
                val results = stripExifUseCase(currentPhotos)
                val total = currentPhotos.size
                _state.update { s ->
                    s.copy(
                        isProcessing = false,
                        viewModelProgress = BatchProgress(
                            total = total,
                            completed = total,
                            currentFileName = "Completed EXIF Metadata Wipe",
                            results = results
                        ),
                        isActiveBatchInViewModel = true
                    )
                }
            } catch (e: Exception) {
                _state.update { s ->
                    s.copy(isProcessing = false, error = e.localizedMessage)
                }
            }
        }
    }

    private fun initPreview(item: PhotoItem) {
        _state.update { it.copy(previewItem = item, isPreviewLoading = true) }
        viewModelScope.launch(dispatchers.io) {
            try {
                // Safely load displaying bitmaps
                val currentConfig = _state.value.config
                val preview = previewUseCase(item, currentConfig)
                _state.update {
                    it.copy(
                        previewOriginalBitmap = preview.original,
                        previewCompressedBitmap = preview.compressed,
                        previewEstimatedSizeBytes = preview.estimatedSizeBytes,
                        isPreviewLoading = false
                    )
                }
                _effects.emit(PhotoOptimizerEffect.NavigateToPreview)
            } catch (e: Exception) {
                _state.update { it.copy(isPreviewLoading = false) }
                _effects.emit(PhotoOptimizerEffect.ShowSnackbar("Cannot open preview: ${e.localizedMessage}"))
            }
        }
    }

    private fun resolveProcessingUris(): List<Uri> {
        val selected = _state.value.selectedUris.toList()
        if (selected.isNotEmpty()) return selected
        val previewUri = _state.value.previewItem?.uri ?: return emptyList()
        return listOf(previewUri)
    }

    private fun requestBatchProcessing() {
        val uris = resolveProcessingUris()
        if (uris.isEmpty()) {
            viewModelScope.launch {
                _effects.emit(PhotoOptimizerEffect.ShowSnackbar("No photos selected to process"))
            }
            return
        }

        if (needsNotificationPermission()) {
            viewModelScope.launch {
                _effects.emit(PhotoOptimizerEffect.RequestNotificationPermission)
            }
            return
        }
        startBatchProcessing()
    }

    private fun needsNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) != PackageManager.PERMISSION_GRANTED
    }

    private fun startBatchProcessing() {
        val uris = resolveProcessingUris()
        if (uris.isEmpty()) return

        _state.update { it.copy(viewModelProgress = null, error = null) }
        BatchProgressTracker.clear()

        val request = BatchOptimizeWorker.buildRequest(uris)
        workManager.enqueue(request)
        _state.update { it.copy(workId = request.id, isActiveBatchInViewModel = false, isProcessing = true) }
        viewModelScope.launch {
            _effects.emit(PhotoOptimizerEffect.NavigateToProcessing(request.id, false))
        }
    }

    private fun cancelBatchProcessing() {
        val activeWorkId = _state.value.workId
        if (activeWorkId != null) {
            workManager.cancelWorkById(activeWorkId)
        }
        _state.update {
            it.copy(
                isProcessing = false,
                workId = null,
                viewModelProgress = null,
                isActiveBatchInViewModel = false
            )
        }
        viewModelScope.launch {
            _effects.emit(PhotoOptimizerEffect.ShowSnackbar("Process cancelled"))
            _effects.emit(PhotoOptimizerEffect.NavigateBack)
        }
    }

    private fun getFileMd5(uri: Uri): String {
        return try {
            val digest = java.security.MessageDigest.getInstance("MD5")
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val buffer = ByteArray(8192)
                var read: Int
                while (stream.read(buffer).also { read = it } > 0) {
                    digest.update(buffer, 0, read)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        } catch (e: Exception) {
            uri.toString() // Fallback unique identifier if file cannot be read
        }
    }

    private fun scanForDuplicates(navigate: Boolean = false) {
        _state.update { it.copy(isScanningDuplicates = true, duplicateGroups = emptyList(), selectedDuplicateUris = emptySet()) }
        viewModelScope.launch(dispatchers.io) {
            try {
                if (navigate) {
                    _effects.emit(PhotoOptimizerEffect.NavigateToDuplicates)
                }
                val allPhotos = _state.value.photos
                // Group by size first
                val sizeGroups = allPhotos.groupBy { it.sizeBytes }.filter { it.value.size > 1 }

                val groups = mutableListOf<DuplicateGroup>()
                val allDuplicates = mutableSetOf<Uri>()

                for (sizeGroup in sizeGroups.values) {
                    // Compute MD5 hash for each file in this size group to find actual duplicates
                    val hashGroups = sizeGroup.groupBy { getFileMd5(it.uri) }.filter { it.value.size > 1 }
                    for (hashGroup in hashGroups.values) {
                        // The first is the original, others are duplicates
                        val original = hashGroup.first()
                        val duplicates = hashGroup.drop(1)
                        groups.add(DuplicateGroup(original, duplicates))
                        allDuplicates.addAll(duplicates.map { it.uri })
                    }
                }

                _state.update { s ->
                    s.copy(
                        duplicateGroups = groups,
                        selectedDuplicateUris = allDuplicates,
                        isScanningDuplicates = false
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(isScanningDuplicates = false, error = e.localizedMessage) }
            }
        }
    }

    private fun deletePhotos(uris: List<Uri>, rescanDuplicatesAfter: Boolean) {
        if (uris.isEmpty()) return
        pendingDeleteRescanDuplicates = rescanDuplicatesAfter
        viewModelScope.launch(dispatchers.io) {
            when (val result = photoRepository.deletePhotos(uris)) {
                is DeleteResult.Success -> {
                    // Clear selected Uris
                    _state.update { s ->
                        s.copy(
                            selectedUris = s.selectedUris.filter { !uris.contains(it) }.toSet(),
                            selectedDuplicateUris = s.selectedDuplicateUris.filter { !uris.contains(it) }.toSet(),
                            photos = s.photos.filter { !uris.contains(it.uri) }
                        )
                    }
                    _effects.emit(PhotoOptimizerEffect.ShowSnackbar("Deleted ${uris.size} photos successfully"))
                    loadPhotos(onComplete = {
                        if (rescanDuplicatesAfter) scanForDuplicates()
                    })
                }
                is DeleteResult.RequiresIntentSender -> {
                    _effects.emit(PhotoOptimizerEffect.LaunchIntentSender(result.intentSender))
                }
                is DeleteResult.Failed -> {
                    pendingDeleteRescanDuplicates = false
                    _effects.emit(PhotoOptimizerEffect.ShowSnackbar("Delete failed: ${result.reason}"))
                }
            }
        }
    }

    fun onDeleteRequestApproved() {
        val rescanDuplicatesAfter = pendingDeleteRescanDuplicates
        pendingDeleteRescanDuplicates = false
        val deletedUris = _state.value.selectedUris + _state.value.selectedDuplicateUris
        _state.update { s ->
            s.copy(
                selectedUris = emptySet(),
                selectedDuplicateUris = emptySet(),
                photos = s.photos.filter { it.uri !in deletedUris }
            )
        }
        loadPhotos(onComplete = {
            if (rescanDuplicatesAfter) scanForDuplicates()
        })
    }
}
