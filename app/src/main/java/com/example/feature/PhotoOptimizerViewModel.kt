package com.example.feature

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.example.core.domain.model.BatchProgress
import com.example.core.domain.model.CompressionConfig
import com.example.core.domain.model.OutputFormat
import com.example.core.domain.model.PhotoItem
import com.example.core.domain.model.ProcessingResult
import com.example.core.domain.repository.PreferencesRepository
import com.example.core.domain.usecase.CompressBatchUseCase
import com.example.core.domain.usecase.GetBeforeAfterPreviewUseCase
import com.example.core.domain.usecase.LoadPhotosUseCase
import com.example.core.domain.usecase.StripExifUseCase
import com.example.core.util.CoroutineDispatchers
import com.example.worker.BatchOptimizeWorker
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

// --- MVI contract for the App Flow ---

data class PhotoOptimizerState(
    // Gallery / Picker state
    val photos: List<PhotoItem> = emptyList(),
    val selectedUris: Set<Uri> = emptySet(),
    val isPhotosLoading: Boolean = false,
    val folderUri: Uri? = null,

    // Settings state
    val config: CompressionConfig = CompressionConfig(0, 80, OutputFormat.WEBP_LOSSY, true, true, null),

    // Preview state
    val previewItem: PhotoItem? = null,
    val previewOriginalBitmap: Bitmap? = null,
    val previewCompressedBitmap: Bitmap? = null,
    val isPreviewLoading: Boolean = false,

    // Processing Batch state
    val isActiveBatchInViewModel: Boolean = false,
    val workId: UUID? = null,
    val viewModelProgress: BatchProgress? = null,
    val isProcessing: Boolean = false,
    val error: String? = null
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
    data class TrackWorkManagerJob(val id: UUID) : PhotoOptimizerIntent
    object CancelBatchProcessing : PhotoOptimizerIntent
}

sealed interface PhotoOptimizerEffect {
    object NavigateToSettings : PhotoOptimizerEffect
    object NavigateToPreview : PhotoOptimizerEffect
    data class NavigateToProcessing(val workId: UUID?, val appThread: Boolean) : PhotoOptimizerEffect
    data class ShowSnackbar(val message: String) : PhotoOptimizerEffect
    object NavigateBack : PhotoOptimizerEffect
}

class PhotoOptimizerViewModel(
    application: Application,
    private val loadPhotosUseCase: LoadPhotosUseCase,
    private val previewUseCase: GetBeforeAfterPreviewUseCase,
    private val compressBatchUseCase: CompressBatchUseCase,
    private val stripExifUseCase: StripExifUseCase,
    private val preferencesRepo: PreferencesRepository,
    private val dispatchers: CoroutineDispatchers
) : AndroidViewModel(application) {

    private val context = application.applicationContext
    private val workManager = WorkManager.getInstance(context)

    private val _state = MutableStateFlow(PhotoOptimizerState())
    val state: StateFlow<PhotoOptimizerState> = _state.asStateFlow()

    private val _effects = MutableSharedFlow<PhotoOptimizerEffect>()
    val effects: SharedFlow<PhotoOptimizerEffect> = _effects.asSharedFlow()

    init {
        // Observe central saved settings configuration
        viewModelScope.launch(dispatchers.io) {
            preferencesRepo.compressionConfig.collect { saved ->
                _state.update { it.copy(config = saved) }
            }
        }
        dispatch(PhotoOptimizerIntent.LoadPhotos)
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
                _state.update { it.copy(previewItem = null, previewOriginalBitmap = null, previewCompressedBitmap = null) }
            }
            is PhotoOptimizerIntent.StartBatchProcessing -> startBatchProcessing()
            is PhotoOptimizerIntent.TrackWorkManagerJob -> {
                _state.update { it.copy(workId = intent.id, isActiveBatchInViewModel = false) }
            }
            is PhotoOptimizerIntent.CancelBatchProcessing -> cancelBatchProcessing()
        }
    }

    private fun loadPhotos() {
        _state.update { it.copy(isPhotosLoading = true) }
        viewModelScope.launch(dispatchers.io) {
            try {
                loadPhotosUseCase(_state.value.folderUri).collect { list ->
                    _state.update { it.copy(photos = list, isPhotosLoading = false) }
                }
            } catch (e: Exception) {
                _state.update { it.copy(isPhotosLoading = false, error = e.localizedMessage) }
            }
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
                val (orig, comp) = previewUseCase(item, currentConfig)
                _state.update {
                    it.copy(
                        previewOriginalBitmap = orig,
                        previewCompressedBitmap = comp,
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

    private fun startBatchProcessing() {
        val uris = _state.value.selectedUris.toList()
        if (uris.isEmpty()) return

        val itemsToProcess = _state.value.photos.filter { uris.contains(it.uri) }
        val activeConfig = _state.value.config

        if (uris.size > 10) {
            // Section 4.2 - WorkManager for long batches
            val request = BatchOptimizeWorker.buildRequest(uris)
            workManager.enqueue(request)
            _state.update { it.copy(workId = request.id, isActiveBatchInViewModel = false, isProcessing = true) }
            viewModelScope.launch {
                _effects.emit(PhotoOptimizerEffect.NavigateToProcessing(request.id, false))
            }
        } else {
            // Section 4.2 - short batch in viewModelScope
            _state.update { it.copy(isProcessing = true, isActiveBatchInViewModel = true, workId = null) }
            viewModelScope.launch(dispatchers.default) {
                _effects.emit(PhotoOptimizerEffect.NavigateToProcessing(null, true))
                try {
                    compressBatchUseCase(itemsToProcess, activeConfig).collect { progress ->
                        _state.update { s ->
                            s.copy(viewModelProgress = progress)
                        }
                    }
                    _state.update { it.copy(isProcessing = false) }
                } catch (e: Exception) {
                    _state.update { it.copy(isProcessing = false, error = e.localizedMessage) }
                }
            }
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
}
