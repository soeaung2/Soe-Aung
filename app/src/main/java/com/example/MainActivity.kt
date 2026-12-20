package com.example

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.firebase.configureAppCheck
import com.example.ui.StudioViewModel
import com.example.ui.components.SettingsSheet
import com.example.ui.screens.EditorScreen
import com.example.ui.screens.ProcessingScreen
import com.example.ui.screens.ResultScreen
import com.example.ui.theme.BurmaDubTheme

const val ROUTE_EDITOR = "editor"
const val ROUTE_PROCESSING = "processing"
const val ROUTE_RESULT = "result"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(AndroidColor.WHITE, AndroidColor.WHITE),
            navigationBarStyle = SystemBarStyle.light(AndroidColor.WHITE, AndroidColor.WHITE)
        )
        setContent {
            BurmaDubTheme(darkTheme = false) {
                val viewModel: StudioViewModel = viewModel()
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val navController = rememberNavController()

                LaunchedEffect(uiState.shouldOpenResultScreen) {
                    if (uiState.shouldOpenResultScreen) {
                        viewModel.consumeOpenResultScreen()
                        navController.navigate(ROUTE_RESULT) {
                            popUpTo(ROUTE_EDITOR) { inclusive = false }
                            launchSingleTop = true
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ROUTE_EDITOR
                ) {
                    composable(ROUTE_EDITOR) {
                        EditorScreen(
                            uiState = uiState,
                            onVideoPicked = viewModel::selectVideo,
                            onSelectBottomTab = viewModel::selectBottomTab,
                            onCloseRightPanel = viewModel::closeRightPanel,
                            onUpdateSubtitle = viewModel::updateSubtitleStyle,
                            onUpdateBlur = viewModel::updateBlurMask,
                            onUpdateBranding = viewModel::updateBranding,
                            onLogoPicked = viewModel::selectLogoImage,
                            onRemoveLogo = viewModel::removeLogoImage,
                            onMoveLogoDelta = viewModel::moveLogoByDelta,
                            onMoveWatermarkDelta = viewModel::moveWatermarkByDelta,
                            onSelectSttProvider = { provider ->
                                viewModel.updateApiKeysAndSave(
                                    transform = { it.copy(sttProvider = provider) },
                                    toastMessage = "Transcribe Engine ကို ${provider.displayName} သို့ ပြောင်းလဲပြီးပါပြီ။"
                                )
                            },
                            onSelectTranslationProvider = { provider ->
                                viewModel.updateApiKeysAndSave(
                                    transform = { it.copy(translationProvider = provider) },
                                    toastMessage = "Translate AI ကို ${provider.displayName} သို့ ပြောင်းလဲပြီးပါပြီ။"
                                )
                            },
                            onSelectNaraVoice = { voice ->
                                viewModel.updateApiKeysAndSave(
                                    transform = { it.copy(naraVoice = voice) },
                                    toastMessage = "Nara Voice ကို ${voice.displayName} သို့ ရွေးချယ်ပြီးပါပြီ။"
                                )
                            },
                            onToggleNormalizeNumbers = { norm ->
                                viewModel.updateApiKeysAndSave(
                                    transform = { it.copy(naraNormalizeNumbers = norm) },
                                    toastMessage = "Number Normalization setting ကို သိမ်းဆည်းပြီးပါပြီ။"
                                )
                            },
                            onSaveGroqKey = { key ->
                                viewModel.updateApiKeysAndSave(
                                    transform = { it.copy(groqApiKey = key) },
                                    toastMessage = "Groq API Key ကို သိမ်းဆည်းပြီးပါပြီ။"
                                )
                            },
                            onTestGroqConnection = viewModel::testGroqConnection,
                            onSaveAssemblyKey = { key ->
                                viewModel.updateApiKeysAndSave(
                                    transform = { it.copy(assemblyAiApiKey = key) },
                                    toastMessage = "AssemblyAI API Key ကို သိမ်းဆည်းပြီးပါပြီ။"
                                )
                            },
                            onTestAssemblyConnection = viewModel::testAssemblyConnection,
                            onTestAssemblyTranscription = viewModel::testAssemblyTranscription,
                            onToggleSpeakerDiarization = { enabled ->
                                viewModel.updateApiKeysAndSave(
                                    transform = { it.copy(assemblySpeakerDiarization = enabled) },
                                    toastMessage = if (enabled) "Speaker Diarization ဖွင့်ထားပါပြီ။" else "Speaker Diarization ပိတ်ထားပါပြီ။"
                                )
                            },
                            onSaveNaraSettings = { url, token, voice, norm ->
                                viewModel.updateApiKeysAndSave(
                                    transform = {
                                        it.copy(
                                            naraGradioUrl = url.ifBlank { it.naraGradioUrl },
                                            naraHfToken = token,
                                            naraVoice = voice,
                                            naraNormalizeNumbers = norm
                                        )
                                    },
                                    toastMessage = "Nara Mini V1 Settings ကို သိမ်းဆည်းပြီးပါပြီ။"
                                )
                            },
                            onTestNaraConnection = viewModel::testNaraConnection,
                            onTestNaraVoice = viewModel::testNaraVoice,
                            onReplayTestAudio = viewModel::replayTestAudio,
                            onSaveAllKeys = viewModel::saveAndChangeKeys,
                            onOpenSettings = viewModel::openSettings,
                            onStartClick = {
                                viewModel.startDubbingPipeline()
                                navController.navigate(ROUTE_PROCESSING)
                            },
                            canStartCheck = viewModel::canStartProcessing,
                            onSelectLanguage = viewModel::setUiLanguage,
                            onClearToast = viewModel::clearToast
                        )
                    }

                    composable(ROUTE_PROCESSING) {
                        ProcessingScreen(
                            uiState = uiState,
                            onBackClick = {
                                viewModel.stopAudioPlayback()
                                if (uiState.isProcessing) {
                                    viewModel.cancelProcessing()
                                }
                                navController.popBackStack()
                            },
                            onRetryClick = { viewModel.startDubbingPipeline() },
                            onOpenSettingsClick = viewModel::openSettings,
                            onDownloadVideoClick = viewModel::downloadRenderedVideoToGallery,
                            onAssignCharacterVoice = viewModel::assignCharacterVoice,
                            onUpdateSegmentText = viewModel::updateSegmentBurmeseText,
                            onAssignSegmentVoice = viewModel::assignSegmentVoice,
                            onRegenerateSegment = viewModel::regenerateSingleSegment,
                            onPlaySegmentAudio = viewModel::playSegmentAudio,
                            onStopAudio = viewModel::stopAudioPlayback,
                            onRerenderEditedVideo = viewModel::rerenderVideoWithEditedDialogues
                        )
                    }

                    composable(ROUTE_RESULT) {
                        ResultScreen(
                            uiState = uiState,
                            onBackToEditor = {
                                viewModel.stopAudioPlayback()
                                navController.popBackStack(ROUTE_EDITOR, inclusive = false)
                            },
                            onDownloadVideoClick = viewModel::downloadRenderedVideoToGallery,
                            onUpdateThumbnailCaption = viewModel::updateThumbnailCaption,
                            onDownloadThumbnailClick = viewModel::downloadThumbnailToGallery,
                            onUpdateHashtags = viewModel::updateHashtagsText
                        )
                    }
                }

                if (uiState.isSettingsOpen) {
                    SettingsSheet(
                        currentKeys = uiState.apiKeys,
                        providersDiagnostics = uiState.apiProvidersDiagnostics,
                        naraDiagnostics = uiState.naraDiagnostics,
                        subtitleStyle = uiState.subtitleStyle,
                        blurMask = uiState.blurMask,
                        branding = uiState.branding,
                        onDismiss = viewModel::closeSettings,
                        onSaveAndChange = viewModel::saveAndChangeKeys,
                        onSaveGroqKey = { key ->
                            viewModel.updateApiKeysAndSave(
                                transform = { it.copy(groqApiKey = key) },
                                toastMessage = "Groq API Key ကို သိမ်းဆည်းပြီးပါပြီ။"
                            )
                        },
                        onTestGroqConnection = viewModel::testGroqConnection,
                        onSaveAssemblyKey = { key ->
                            viewModel.updateApiKeysAndSave(
                                transform = { it.copy(assemblyAiApiKey = key) },
                                toastMessage = "AssemblyAI API Key ကို သိမ်းဆည်းပြီးပါပြီ။"
                            )
                        },
                        onTestAssemblyConnection = viewModel::testAssemblyConnection,
                        onTestAssemblyTranscription = viewModel::testAssemblyTranscription,
                        onToggleSpeakerDiarization = { enabled ->
                            viewModel.updateApiKeysAndSave(
                                transform = { it.copy(assemblySpeakerDiarization = enabled) },
                                toastMessage = if (enabled) "Speaker Diarization ဖွင့်ထားပါပြီ။" else "Speaker Diarization ပိတ်ထားပါပြီ။"
                            )
                        },
                        onSaveNaraSettings = { url, token, voice, norm ->
                            viewModel.updateApiKeysAndSave(
                                transform = {
                                    it.copy(
                                        naraGradioUrl = url.ifBlank { it.naraGradioUrl },
                                        naraHfToken = token,
                                        naraVoice = voice,
                                        naraNormalizeNumbers = norm
                                    )
                                },
                                toastMessage = "Nara Mini V1 Settings ကို သိမ်းဆည်းပြီးပါပြီ။"
                            )
                        },
                        onTestNaraConnection = viewModel::testNaraConnection,
                        onTestNaraVoice = viewModel::testNaraVoice,
                        onReplayTestAudio = viewModel::replayTestAudio,
                        onUpdateSubtitle = viewModel::updateSubtitleStyle,
                        onUpdateBlur = viewModel::updateBlurMask,
                        onUpdateBranding = viewModel::updateBranding,
                        onSelectSttProvider = { provider ->
                            viewModel.updateApiKeysAndSave(
                                transform = { it.copy(sttProvider = provider) },
                                toastMessage = "Transcribe Engine ကို ${provider.displayName} သို့ ပြောင်းလဲပြီးပါပြီ။"
                            )
                        },
                        onSelectTranslationProvider = { provider ->
                            viewModel.updateApiKeysAndSave(
                                transform = { it.copy(translationProvider = provider) },
                                toastMessage = "Translate AI ကို ${provider.displayName} သို့ ပြောင်းလဲပြီးပါပြီ။"
                            )
                        },
                        onSelectNaraVoice = { voice ->
                            viewModel.updateApiKeysAndSave(
                                transform = { it.copy(naraVoice = voice) },
                                toastMessage = "Nara Voice ကို ${voice.displayName} သို့ ရွေးချယ်ပြီးပါပြီ။"
                            )
                        },
                        onToggleNormalizeNumbers = { norm ->
                            viewModel.updateApiKeysAndSave(
                                transform = { it.copy(naraNormalizeNumbers = norm) },
                                toastMessage = "Number Normalization setting ကို သိမ်းဆည်းပြီးပါပြီ။"
                            )
                        },
                        onLogoPicked = viewModel::selectLogoImage,
                        onRemoveLogo = viewModel::removeLogoImage
                    )
                }
            }
        }
    }
}
