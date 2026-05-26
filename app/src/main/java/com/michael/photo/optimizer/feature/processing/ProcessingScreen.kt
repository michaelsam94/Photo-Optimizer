package com.michael.photo.optimizer.feature.processing

import android.content.Intent
import android.net.Uri
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.michael.photo.optimizer.core.domain.model.BatchProgress
import com.michael.photo.optimizer.core.domain.model.ProcessingResult
import com.michael.photo.optimizer.core.domain.model.ProcessingStatus
import com.michael.photo.optimizer.feature.PhotoOptimizerIntent
import com.michael.photo.optimizer.feature.PhotoOptimizerViewModel
import com.michael.photo.optimizer.feature.preview.formatSizeBytes
import com.michael.photo.optimizer.worker.BatchOptimizeWorker

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProcessingScreen(
    viewModel: PhotoOptimizerViewModel,
    onNavigateBack: () -> Unit
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current

    // Determine if batch is running in WorkManager or ViewModel Scope
    var total = 0
    var completed = 0
    var currentFile = ""
    var results = emptyList<ProcessingResult>()
    var isDone = false

    val vmProgress = state.viewModelProgress
    if (vmProgress != null) {
        total = vmProgress.total
        completed = vmProgress.completed
        currentFile = vmProgress.currentFileName
        results = vmProgress.results
        isDone = completed >= total && total > 0
    }

    // Always query WorkInfo if we have a workId to get the actual execution status (Done / Succeeded / Cancelled)
    val workId = state.workId
    if (workId != null) {
        val workInfos by WorkManager.getInstance(context)
            .getWorkInfoByIdFlow(workId)
            .collectAsState(initial = null)

        workInfos?.let { info ->
            if (vmProgress == null) {
                val progressData = info.progress
                total = progressData.getInt(BatchOptimizeWorker.KEY_TOTAL, 0)
                completed = progressData.getInt(BatchOptimizeWorker.KEY_COMPLETED, 0)
                currentFile = progressData.getString(BatchOptimizeWorker.KEY_CURRENT_FILE) ?: ""
            }
            isDone = info.state == WorkInfo.State.SUCCEEDED || info.state == WorkInfo.State.FAILED || info.state == WorkInfo.State.CANCELLED
            
            // If succeeded, ensure progress is 100%
            if (info.state == WorkInfo.State.SUCCEEDED) {
                completed = total.coerceAtLeast(1)
                total = total.coerceAtLeast(1)
            }
        }
    }

    val progressFraction = if (total > 0) completed.toFloat() / total else 0f

    // Calculate metrics for summary card
    val totalSavedBytes = results.map { result ->
        if (result.status is ProcessingStatus.Success) (result.originalSizeBytes - result.compressedSizeBytes).coerceAtLeast(0) else 0L
    }.sum()

    val averageCompressionRatio = if (results.isNotEmpty()) {
        val originalTotal = results.sumOf { it.originalSizeBytes }.toDouble()
        val compressedTotal = results.sumOf { it.compressedSizeBytes }.toDouble()
        if (originalTotal > 0) ((originalTotal - compressedTotal) / originalTotal * 100).coerceIn(0.0, 100.0) else 0.0
    } else 0.0

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isDone) "Batch Completed" else "Processing Photos…") },
                modifier = Modifier.testTag("processing_top_bar")
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            
            // Progress Indicator Area
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isDone) "All items processed" else "Compressing: $completed of $total",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "${(progressFraction * 100).toInt()}%",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    
                    Spacer(modifier = Modifier.height(12.dp))
                    
                    LinearProgressIndicator(
                        progress = progressFraction,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .testTag("processing_progress_bar")
                    )

                    if (!isDone && currentFile.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Active file: $currentFile",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.align(Alignment.Start)
                        )
                    }
                }
            }

            // Summary Card visible only on completion
            AnimatedVisibility(
                visible = isDone,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            "Optimization Summary",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("Disk Space Saved", style = MaterialTheme.typography.bodySmall)
                                Text(
                                    text = formatSizeBytes(totalSavedBytes),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Column {
                                Text("Average Space Saved", style = MaterialTheme.typography.bodySmall)
                                Text(
                                    text = String.format("%.1f%%", averageCompressionRatio),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            // Scrollable Live processing logs (Section 5.4)
            Text("Detailed Pipeline Logs", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (results.isEmpty()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = if (currentFile.isNotEmpty()) "Processing $currentFile (${(progressFraction * 100).toInt()}%)" else "Awaiting processing steps…",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                } else {
                    itemsIndexed(results) { index, result ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            when (result.status) {
                                is ProcessingStatus.Success -> {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Success",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            result.sourceUri.lastPathSegment ?: "image",
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                "${formatSizeBytes(result.originalSizeBytes)} ➔ ${formatSizeBytes(result.compressedSizeBytes)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.outline
                                            )
                                            Text(
                                                "•",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.outline
                                            )
                                            Text(
                                                "Step ${index + 1} of $total (${((index + 1).toFloat() / total * 100).toInt()}%)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.outline
                                            )
                                        }
                                    }
                                    // Savings badge utilizing primaryContainer tint
                                    val savingPercent = if (result.originalSizeBytes > 0) {
                                        ((result.originalSizeBytes - result.compressedSizeBytes).toDouble() / result.originalSizeBytes * 100).coerceAtLeast(0.0)
                                    } else 0.0
                                    Box(
                                        modifier = Modifier
                                            .background(MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(4.dp))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            String.format("%.0f%%", savingPercent),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                                is ProcessingStatus.Failed -> {
                                    Icon(
                                        imageVector = Icons.Default.Warning,
                                        contentDescription = "Failed",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            result.sourceUri.lastPathSegment ?: "unknown",
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                "Error: ${(result.status as ProcessingStatus.Failed).reason}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                            Text(
                                                "•",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.outline
                                            )
                                            Text(
                                                "Step ${index + 1} of $total (${((index + 1).toFloat() / total * 100).toInt()}%)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.outline
                                            )
                                        }
                                    }
                                }
                                else -> {}
                            }
                        }
                        Divider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    }
                    if (!isDone && currentFile.isNotEmpty() && completed < total) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp, horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        currentFile,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            "Processing…",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.outline
                                        )
                                        Text(
                                            "•",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.outline
                                        )
                                        Text(
                                            "Step ${completed + 1} of $total (${(progressFraction * 100).toInt()}%)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.outline
                                        )
                                    }
                                }
                            }
                            Divider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }
                    }
                }
            }

            // Operations Bottom Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!isDone) {
                    OutlinedButton(
                        onClick = { viewModel.dispatch(PhotoOptimizerIntent.CancelBatchProcessing) },
                        modifier = Modifier.fillMaxWidth().testTag("cancel_processing_button")
                    ) {
                        Text("Cancel Operation")
                    }
                } else {
                    OutlinedButton(
                        onClick = {
                            viewModel.dispatch(PhotoOptimizerIntent.ClearSelection)
                            onNavigateBack()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Back to Gallery")
                    }

                    if (results.any { it.status is ProcessingStatus.Success }) {
                        Button(
                            onClick = {
                                val successUris = results.mapNotNull { it.outputUri }
                                shareImages(context = context, uris = successUris)
                            },
                            modifier = Modifier.weight(1.2f)
                        ) {
                            Icon(imageVector = Icons.Default.Share, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Share Results")
                        }
                    }
                }
            }
        }
    }
}

fun shareImages(context: android.content.Context, uris: List<Uri>) {
    try {
        if (uris.isEmpty()) return
        val intent = Intent().apply {
            action = Intent.ACTION_SEND_MULTIPLE
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
            type = "image/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share compressed photos"))
    } catch (e: Exception) {
        e.printStackTrace()
    }
}
