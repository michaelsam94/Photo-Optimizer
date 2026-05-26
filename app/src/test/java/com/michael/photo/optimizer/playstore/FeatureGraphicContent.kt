package com.michael.photo.optimizer.playstore

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.michael.photo.optimizer.ui.theme.MyApplicationTheme
import com.michael.photo.optimizer.ui.theme.Pink40
import com.michael.photo.optimizer.ui.theme.Purple40
import com.michael.photo.optimizer.ui.theme.PurpleGrey40

@Composable
fun FeatureGraphicContent() {
  val app = LocalContext.current.applicationContext as Application
  val previewVm = remember(app) {
    createSeededPlayStoreViewModel(app, PlayStoreScene.PickerGallery)
  }

  MyApplicationTheme(dynamicColor = false) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.horizontalGradient(
            listOf(Purple40, PurpleGrey40, Pink40)
          )
        )
        .padding(horizontal = 48.dp, vertical = 40.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(
          modifier = Modifier
            .weight(1f)
            .fillMaxHeight(),
          verticalArrangement = Arrangement.Center,
        ) {
          Icon(
            imageVector = Icons.Default.AutoFixHigh,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(56.dp),
          )
          Text(
            text = "Photo Optimizer",
            color = Color.White,
            fontSize = 44.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 16.dp),
          )
          Text(
            text = "Compress, strip EXIF, and find duplicates — fully offline on your device.",
            color = Color.White.copy(alpha = 0.92f),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = 12.dp),
          )
        }
        Card(
          modifier = Modifier
            .width(280.dp)
            .fillMaxHeight(),
          shape = RoundedCornerShape(20.dp),
          colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.15f)),
          elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
        ) {
          Box(
            modifier = Modifier
              .fillMaxSize()
              .padding(8.dp)
              .clip(RoundedCornerShape(16.dp)),
          ) {
            PlayStoreScreenshotFrame(
              scene = PlayStoreScene.PickerGallery,
              viewModel = previewVm,
              applyTheme = false,
            )
          }
        }
      }
    }
  }
}
