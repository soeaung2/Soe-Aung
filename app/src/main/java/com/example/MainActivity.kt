package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.StudioViewModel
import com.example.ui.components.SettingsSheet
import com.example.ui.screens.EditorScreen
import com.example.ui.screens.ProcessingScreen
import com.example.ui.theme.BurmaDubTheme

const val ROUTE_EDITOR = "editor"
const val ROUTE_PROCESSING = "processing"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BurmaDubTheme(darkTheme = true) {
                val viewModel: StudioViewModel = viewModel()
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val navController = rememberNavController()

                NavHost(
                    navController = navController,
                    startDestination = ROUTE_EDITOR
                ) {
                    composable(ROUTE_EDITOR) {
                        EditorScreen(
                            uiState = uiState,
                            onVideoPicked = viewModel::selectVideo,
                            onLogoPicked = { uri ->
                                viewModel.updateBranding { it.copy(logoUriString = uri.toString()) }
                            },
                            onSelectToolTab = viewModel::selectToolTab,
                            onUpdateSubtitle = viewModel::updateSubtitleStyle,
                            onUpdateBlur = viewModel::updateBlurMask,
                            onUpdateBranding = viewModel::updateBranding,
                            onMoveLogoDelta = viewModel::moveLogoByDelta,
                            onMoveWatermarkDelta = viewModel::moveWatermarkByDelta,
                            onOpenSettings = viewModel::openSettings,
                            onStartClick = {
                                viewModel.startDubbingPipeline()
                                navController.navigate(ROUTE_PROCESSING)
                            },
                            canStartCheck = viewModel::canStartProcessing,
                            onClearToast = viewModel::clearToast
                        )
                    }

                    composable(ROUTE_PROCESSING) {
                        ProcessingScreen(
                            uiState = uiState,
                            onBackClick = {
                                if (uiState.isProcessing) {
                                    viewModel.cancelProcessing()
                                }
                                navController.popBackStack()
                            },
                            onRetryClick = { viewModel.startDubbingPipeline() },
                            onOpenSettingsClick = viewModel::openSettings,
                            onDownloadVideoClick = viewModel::downloadRenderedVideoToGallery
                        )
                    }
                }

                if (uiState.isSettingsOpen) {
                    SettingsSheet(
                        currentKeys = uiState.apiKeys,
                        onDismiss = viewModel::closeSettings,
                        onSaveAndChange = viewModel::saveAndChangeKeys
                    )
                }
            }
        }
    }
}
