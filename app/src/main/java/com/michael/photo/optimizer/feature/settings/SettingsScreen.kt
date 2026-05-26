package com.michael.photo.optimizer.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.michael.photo.optimizer.core.domain.model.OutputFormat
import com.michael.photo.optimizer.feature.PhotoOptimizerIntent
import com.michael.photo.optimizer.feature.PhotoOptimizerViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: PhotoOptimizerViewModel,
    onNavigateBack: () -> Unit
) {
    val state by viewModel.state.collectAsState()
    val config = state.config

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Compression Settings") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(imageVector = Icons.Default.ArrowBack, contentDescription = "Navigate Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                modifier = Modifier.testTag("settings_top_bar")
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            
            // Output Format chips
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Output Target Format",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutputFormat.values().forEach { format ->
                            FilterChip(
                                selected = config.outputFormat == format,
                                onClick = {
                                    viewModel.dispatch(PhotoOptimizerIntent.UpdateConfig(config.copy(outputFormat = format)))
                                },
                                label = { Text(format.name.replace("_", " ")) },
                                modifier = Modifier.testTag("format_chip_${format.name}")
                            )
                        }
                    }
                }
            }

            // Target size slider (mutually exclusive with quality)
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Target Max Size", style = MaterialTheme.typography.titleMedium)
                        BoxVariant(
                            text = if (config.targetSizeKb > 0) "${config.targetSizeKb} KB" else "Off (Quality Prescribed)"
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        "Auto-resolves the highest possible image quality binary searching down to this KB size budget.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Slider(
                        value = config.targetSizeKb.toFloat(),
                        onValueChange = { value ->
                            viewModel.dispatch(PhotoOptimizerIntent.UpdateConfig(config.copy(targetSizeKb = value.toInt())))
                        },
                        valueRange = 0f..5000f,
                        steps = 9 // Adds snaps at 500, 1000, 1500, 2000 ...
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Off", style = MaterialTheme.typography.bodySmall)
                        Text("1000 KB", style = MaterialTheme.typography.bodySmall)
                        Text("2000 KB", style = MaterialTheme.typography.bodySmall)
                        Text("5000 KB", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            // Static visual Quality slider
            val isQualityEnabled = config.targetSizeKb == 0 && config.outputFormat != OutputFormat.PNG && config.outputFormat != OutputFormat.WEBP_LOSSLESS
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = if (isQualityEnabled) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Default Compression Quality", style = MaterialTheme.typography.titleMedium)
                        BoxVariant(
                            text = "${config.quality}%",
                            enabled = isQualityEnabled
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (config.outputFormat == OutputFormat.PNG || config.outputFormat == OutputFormat.WEBP_LOSSLESS) 
                            "Lossless formats ignore the custom quality ratio." 
                            else "Adjust physical compression quality. Disabled when automatic Target Size fits.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Slider(
                        value = config.quality.toFloat(),
                        onValueChange = { value ->
                            viewModel.dispatch(PhotoOptimizerIntent.UpdateConfig(config.copy(quality = value.toInt())))
                        },
                        valueRange = 1f..100f,
                        enabled = isQualityEnabled
                    )
                }
            }

            // Metadata tag removal card
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Wipe EXIF Metadata", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Strips sensitive information like GPS location tags, hardware names, software serial stamps, and timestamps.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        Switch(
                            checked = config.stripExif,
                            onCheckedChange = { value ->
                                viewModel.dispatch(PhotoOptimizerIntent.UpdateConfig(config.copy(stripExif = value)))
                            }
                        )
                    }
                }
            }

            // Save original options card
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Preserve File Originals", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Saves the optimized photos into a dedicated PhotoOptimizer folder tree, preserving your gallery originals intact.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        Switch(
                            checked = config.preserveOriginal,
                            onCheckedChange = { value ->
                                viewModel.dispatch(PhotoOptimizerIntent.UpdateConfig(config.copy(preserveOriginal = value)))
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Confirm bottom apply button
            Button(
                onClick = {
                    viewModel.dispatch(PhotoOptimizerIntent.SaveConfig)
                    onNavigateBack()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("apply_batch_configs")
            ) {
                Text("Apply & Save Configurations", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
fun BoxVariant(text: String, enabled: Boolean = true) {
    val color = if (enabled) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
    val textColor = if (enabled) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .padding(2.dp)
            .background(color, shape = RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = textColor)
    }
}
