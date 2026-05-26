package com.michael.photo.optimizer.feature.preview

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.michael.photo.optimizer.feature.PhotoOptimizerIntent
import com.michael.photo.optimizer.feature.PhotoOptimizerViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PreviewScreen(
    viewModel: PhotoOptimizerViewModel,
    onNavigateBack: () -> Unit
) {
    val state by viewModel.state.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Quality Real-time Comparison") },
                navigationIcon = {
                    IconButton(onClick = {
                        viewModel.dispatch(PhotoOptimizerIntent.ClearPreview)
                        onNavigateBack()
                    }) {
                        Icon(imageVector = Icons.Default.ArrowBack, contentDescription = "Navigate Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                modifier = Modifier.testTag("preview_top_bar")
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
            
            // Image Comparison Pane
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                if (state.isPreviewLoading || state.previewOriginalBitmap == null || state.previewCompressedBitmap == null) {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                } else {
                    SplitSliderView(
                        originalBitmap = state.previewOriginalBitmap!!,
                        compressedBitmap = state.previewCompressedBitmap!!,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            // Metadata tag stats below the canvas
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // BEFORE stats
                Card(
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            "BEFORE",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        state.previewItem?.let {
                            Text("Name: ${it.displayName}", style = MaterialTheme.typography.bodySmall, maxLines = 1)
                            Text("Size: ${formatSizeBytes(it.sizeBytes)}", style = MaterialTheme.typography.bodyMedium)
                            Text("EXIF: ${if (it.hasExif) "Loaded Exif tags" else "None"}", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                // AFTER estimates
                Card(
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            "AFTER (ESTIMATED)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        state.previewEstimatedSizeBytes?.let { estimatedBytes ->
                            Text("Format: ${state.config.outputFormat.name}", style = MaterialTheme.typography.bodySmall)
                            Text("Size: ${formatSizeBytes(estimatedBytes)}", style = MaterialTheme.typography.bodyMedium)
                            state.previewItem?.let { item ->
                                if (item.sizeBytes > 0 && estimatedBytes < item.sizeBytes) {
                                    val savings = ((item.sizeBytes - estimatedBytes).toDouble() / item.sizeBytes * 100)
                                    Text(
                                        "Saves ~${String.format("%.0f", savings)}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                            state.previewCompressedBitmap?.let { bitmap ->
                                Text("Resolution: ${bitmap.width}x${bitmap.height}", style = MaterialTheme.typography.labelSmall)
                            }
                            Text("EXIF: ${if (state.config.stripExif) "0 tags (Stripped)" else "Preserved"}", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            // Operations Area
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onNavigateBack,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Change Settings")
                }
                
                Button(
                    onClick = {
                        viewModel.dispatch(PhotoOptimizerIntent.StartBatchProcessing)
                    },
                    modifier = Modifier.weight(1.2f).testTag("confirm_and_process_button")
                ) {
                    Text("Confirm & Write")
                }
            }
        }
    }
}

@Composable
fun SplitSliderView(
    originalBitmap: Bitmap,
    compressedBitmap: Bitmap,
    modifier: Modifier = Modifier
) {
    var sliderX by remember { mutableStateOf(0.5f) } // 0f..1f range fraction
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    val density = LocalDensity.current
    var containerWidth by remember { mutableStateOf(1) }

    // Multi-touch Zoom/Pan Gesture handlers
    val transformState = rememberTransformableState { zoomChange, offsetChange, _ ->
        scale = (scale * zoomChange).coerceIn(1f, 5f)
        offset += offsetChange
    }

    BoxWithConstraints(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black)
            .transformable(state = transformState)
            .onSizeChanged { containerWidth = it.width }
    ) {
        val widthDp = maxWidth
        
        // Custom canvas centered drawing
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y
                )
        ) {
            val drawWidth = size.width
            val drawHeight = size.height

            // 1. Draw original on the whole canvas
            drawImage(
                image = originalBitmap.asImageBitmap(),
                dstSize = IntSize(drawWidth.toInt(), drawHeight.toInt())
            )

            // 2. Clip the right half size and draw the compressed after state
            clipRect(left = drawWidth * sliderX) {
                drawImage(
                    image = compressedBitmap.asImageBitmap(),
                    dstSize = IntSize(drawWidth.toInt(), drawHeight.toInt())
                )
            }

            // 3. Draw vertical divider split line
            drawLine(
                color = Color.White,
                start = Offset(drawWidth * sliderX, 0f),
                end = Offset(drawWidth * sliderX, drawHeight),
                strokeWidth = 3.dp.toPx()
            )
        }

        // Draggable pill slider handle on top of the graphics layer
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset(
                    x = widthDp * sliderX - 12.dp, // Center the handle over divide line
                    y = 0.dp
                )
                .size(height = 64.dp, width = 24.dp)
                .shadow(4.dp, shape = RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(12.dp))
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { change, dragAmount ->
                        change.consume()
                        sliderX = (sliderX + dragAmount / containerWidth).coerceIn(0.01f, 0.99f)
                    }
                }
        ) {
            // Slider vertical grab indicators
            Row(
                modifier = Modifier.fillMaxHeight().width(4.dp).align(Alignment.Center),
                horizontalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Spacer(modifier = Modifier.fillMaxHeight().width(1.dp).background(MaterialTheme.colorScheme.onSurfaceVariant))
                Spacer(modifier = Modifier.fillMaxHeight().width(1.dp).background(MaterialTheme.colorScheme.onSurfaceVariant))
            }
        }
    }
}

fun formatSizeBytes(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val units = listOf("B", "KB", "MB", "GB")
    var index = 0
    var value = bytes.toDouble()
    while (value >= 1024 && index < units.size - 1) {
        value /= 1024
        index++
    }
    return String.format("%.2f %s", value, units[index])
}
