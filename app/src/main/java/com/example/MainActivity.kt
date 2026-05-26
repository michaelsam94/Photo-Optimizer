package com.example

import android.app.Application
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.di.DependencyProvider
import com.example.feature.PhotoOptimizerEffect
import com.example.feature.PhotoOptimizerViewModel
import com.example.feature.picker.PickerScreen
import com.example.feature.preview.PreviewScreen
import com.example.feature.processing.ProcessingScreen
import com.example.feature.settings.SettingsScreen
import com.example.ui.theme.MyApplicationTheme

@Suppress("UNCHECKED_CAST")
class PhotoOptimizerViewModelFactory(
    private val application: Application
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        DependencyProvider.initialize(application)
        return PhotoOptimizerViewModel(
            application,
            DependencyProvider.loadPhotosUseCase,
            DependencyProvider.previewUseCase,
            DependencyProvider.compressBatchUseCase,
            DependencyProvider.stripExifUseCase,
            DependencyProvider.preferencesRepository,
            DependencyProvider.dispatchers
        ) as T
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                val navController = rememberNavController()
                val context = LocalContext.current
                val viewModel: PhotoOptimizerViewModel = viewModel(
                    factory = PhotoOptimizerViewModelFactory(context.applicationContext as Application)
                )

                LaunchedEffect(Unit) {
                    viewModel.effects.collect { effect ->
                        when (effect) {
                            is PhotoOptimizerEffect.NavigateToSettings -> {
                                navController.navigate("settings")
                            }
                            is PhotoOptimizerEffect.NavigateToPreview -> {
                                navController.navigate("preview")
                            }
                            is PhotoOptimizerEffect.NavigateToProcessing -> {
                                navController.navigate("processing")
                            }
                            is PhotoOptimizerEffect.ShowSnackbar -> {
                                Toast.makeText(this@MainActivity, effect.message, Toast.LENGTH_LONG).show()
                            }
                            is PhotoOptimizerEffect.NavigateBack -> {
                                navController.popBackStack()
                            }
                        }
                    }
                }

                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    NavHost(
                        navController = navController,
                        startDestination = "picker",
                        modifier = Modifier.padding(innerPadding)
                    ) {
                        composable("picker") {
                            PickerScreen(
                                viewModel = viewModel,
                                onNavigateToSettings = { navController.navigate("settings") },
                                onNavigateToPreview = { navController.navigate("preview") }
                            )
                        }
                        composable("settings") {
                            SettingsScreen(
                                viewModel = viewModel,
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }
                        composable("preview") {
                            PreviewScreen(
                                viewModel = viewModel,
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }
                        composable("processing") {
                            ProcessingScreen(
                                viewModel = viewModel,
                                onNavigateBack = {
                                    navController.popBackStack("picker", inclusive = false)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
