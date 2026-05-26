package com.michael.photo.optimizer.core.util

import com.michael.photo.optimizer.core.domain.model.BatchProgress
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object BatchProgressTracker {
    private val _progress = MutableStateFlow<BatchProgress?>(null)
    val progress: StateFlow<BatchProgress?> = _progress.asStateFlow()

    fun updateProgress(batchProgress: BatchProgress) {
        _progress.value = batchProgress
    }

    fun clear() {
        _progress.value = null
    }
}
