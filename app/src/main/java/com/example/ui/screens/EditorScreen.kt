package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.Title
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ApiKeysConfig
import com.example.data.BlurMaskConfig
import com.example.data.BrandingConfig
import com.example.data.EditorBottomTab
import com.example.data.EditorToolTab
import com.example.data.NaraVoice
import com.example.data.SttProvider
import com.example.data.SubtitleStyleConfig
import com.example.ui.StudioUiState
import com.example.ui.components.ApiSettingsCardsColumn
import com.example.ui.components.SubtitleSettingsSection
import com.example.ui.components.VideoPreview9x16
import com.example.ui.components.VoiceSettingsSection
import com.example.ui.components.WatermarkSettingsSection
import com.example.ui.theme.CardBorderBlue
import com.example.ui.theme.DarkNavy
import com.example.ui.theme.LightBlue
import com.example.ui.theme.MutedGray
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SoftBlue
import com.example.ui.theme.SoftGreenBg
import com.example.ui.theme.SoftGreenText
import com.example.ui.theme.SoftSkyBlue
import kotlinx.coroutines.launch

@Composable
fun EditorScreen(
    uiState: StudioUiState,
    onVideoPicked: (Uri) -> Unit,
    onSelectBottomTab: (EditorBottomTab) -> Unit,
    onUpdateSubtitle: ((SubtitleStyleConfig) -> SubtitleStyleConfig) -> Unit,
    onUpdateBlur: ((BlurMaskConfig) -> BlurMaskConfig) -> Unit,
    onUpdateBranding: ((BrandingConfig) -> BrandingConfig) -> Unit,
    onLogoPicked: (Uri) -> Unit = {},
    onRemoveLogo: () -> Unit = {},
    onMoveLogoDelta: (Float, Float) -> Unit = { _, _ -> },
    onMoveWatermarkDelta: (Float, Float) -> Unit,
    onSelectSttProvider: (SttProvider) -> Unit,
    onSelectNaraVoice: (NaraVoice) -> Unit,
    onToggleNormalizeNumbers: (Boolean) -> Unit,
    onSaveGroqKey: (String) -> Unit,
    onTestGroqConnection: (String) -> Unit,
    onSaveAssemblyKey: (String) -> Unit,
    onTestAssemblyConnection: (String) -> Unit,
    onTestAssemblyTranscription: (String, Boolean) -> Unit = { _, _ -> },
    onToggleSpeakerDiarization: (Boolean) -> Unit = {},
    onSaveNaraSettings: (String, String, NaraVoice, Boolean) -> Unit,
    onTestNaraConnection: (String, String) -> Unit,
    onTestNaraVoice: (String, String, String, Boolean) -> Unit,
    onReplayTestAudio: () -> Unit,
    onSaveAllKeys: (ApiKeysConfig) -> Unit,
    onOpenSettings: () -> Unit,
    onStartClick: () -> Unit,
    canStartCheck: () -> Pair<Boolean, String?>,
    onClearToast: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var isPreviewExpanded by remember { mutableStateOf(false) }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onVideoPicked(uri)
    }

    val logoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onLogoPicked(uri)
    }

    LaunchedEffect(uiState.settingsSavedToast) {
        uiState.settingsSavedToast?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            onClearToast()
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = PureWhite,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Surface(
                color = PureWhite,
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "NT Recap",
                                style = MaterialTheme.typography.titleLarge,
                                color = DarkNavy,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("brand_title")
                            )
                            Text(
                                text = "${uiState.apiKeys.sttProvider.displayName} • Groq • Nara Mini V1",
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedGray,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(99.dp),
                                color = if (uiState.apiKeys.hasRequiredKeys()) SoftGreenBg else SoftSkyBlue
                            ) {
                                Text(
                                    text = if (uiState.apiKeys.hasRequiredKeys()) "API Ready" else "Setup Keys",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (uiState.apiKeys.hasRequiredKeys()) SoftGreenText else SoftBlue,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                            IconButton(
                                onClick = onOpenSettings,
                                modifier = Modifier.testTag("settings_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Settings,
                                    contentDescription = "API Settings",
                                    tint = DarkNavy
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = CardBorderBlue, thickness = 1.dp)
                }
            }
        },
        bottomBar = {
            Surface(
                color = PureWhite,
                shadowElevation = 6.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = CardBorderBlue, thickness = 1.dp)
                    NavigationBar(
                        containerColor = PureWhite,
                        tonalElevation = 0.dp,
                        windowInsets = WindowInsets(0, 0, 0, 0),
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .testTag("editor_bottom_nav")
                    ) {
                        EditorBottomTab.entries.forEach { tab ->
                            val selected = uiState.activeBottomTab == tab
                            val selectedIcon = when (tab) {
                                EditorBottomTab.SUBTITLES -> Icons.Rounded.Subtitles
                                EditorBottomTab.VOICE -> Icons.Rounded.RecordVoiceOver
                                EditorBottomTab.WATERMARK -> Icons.Rounded.Title
                                EditorBottomTab.API_KEYS -> Icons.Rounded.Key
                            }
                            val unselectedIcon = when (tab) {
                                EditorBottomTab.SUBTITLES -> Icons.Outlined.Subtitles
                                EditorBottomTab.VOICE -> Icons.Outlined.RecordVoiceOver
                                EditorBottomTab.WATERMARK -> Icons.Outlined.Title
                                EditorBottomTab.API_KEYS -> Icons.Outlined.Key
                            }
                            NavigationBarItem(
                                selected = selected,
                                onClick = { onSelectBottomTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) selectedIcon else unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = SoftBlue,
                                    selectedTextColor = SoftBlue,
                                    indicatorColor = LightBlue,
                                    unselectedIconColor = MutedGray,
                                    unselectedTextColor = MutedGray
                                ),
                                modifier = Modifier.testTag("bottom_nav_${tab.name}")
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(PureWhite)
                .padding(innerPadding)
                .imePadding()
        ) {
            // Larger, clearly visible Preview Stage with optional one-tap Expand mode
            val targetPreviewHeight = when {
                uiState.selectedVideoUri == null -> (maxHeight * 0.34f).coerceIn(140.dp, 260.dp)
                isPreviewExpanded -> (maxHeight * 0.56f).coerceIn(220.dp, 460.dp)
                else -> (maxHeight * 0.38f).coerceIn(160.dp, 320.dp)
            }
            val stickyPreviewHeight by animateDpAsState(
                targetValue = targetPreviewHeight,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "preview_stage_height"
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth()
                        .fillMaxSize()
                ) {
                    Spacer(modifier = Modifier.height(6.dp))

                    // STICKY 9:16 Video Preview & Action Controls (Pinned at Top)
                    VideoPreview9x16(
                        videoUri = uiState.selectedVideoUri,
                        videoDurationMs = uiState.videoDurationMs,
                        subtitleStyle = uiState.subtitleStyle,
                        blurMask = uiState.blurMask,
                        branding = uiState.branding,
                        activeBottomTab = uiState.activeBottomTab,
                        highlightBlurFrame = uiState.activeToolTab == EditorToolTab.ORIGINAL_BLUR,
                        isExpanded = isPreviewExpanded,
                        onToggleExpand = { isPreviewExpanded = !isPreviewExpanded },
                        onPickVideoClick = {
                            videoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                            )
                        },
                        onMoveLogoDelta = onMoveLogoDelta,
                        onMoveWatermarkDelta = onMoveWatermarkDelta,
                        maxPreviewHeight = stickyPreviewHeight
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    // Compact Primary Action Bar (Upload/Change Video + Start Dubbing)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                videoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, CardBorderBlue),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("change_video_button")
                        ) {
                            Icon(
                                imageVector = if (uiState.selectedVideoUri == null) Icons.Rounded.VideoLibrary else Icons.Rounded.SwapHoriz,
                                contentDescription = null,
                                tint = SoftBlue,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (uiState.selectedVideoUri == null) "Video Upload" else "Change Video",
                                style = MaterialTheme.typography.labelLarge,
                                color = DarkNavy,
                                maxLines = 1
                            )
                        }

                        Button(
                            onClick = {
                                val (ok, reason) = canStartCheck()
                                if (ok) {
                                    onStartClick()
                                } else {
                                    scope.launch {
                                        snackbarHostState.showSnackbar(reason ?: "စစ်ဆေးပါ")
                                    }
                                    if (uiState.selectedVideoUri != null && !uiState.apiKeys.hasRequiredKeys()) {
                                        onSelectBottomTab(EditorBottomTab.API_KEYS)
                                    }
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SoftBlue,
                                contentColor = PureWhite
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("start_button")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Start",
                                style = MaterialTheme.typography.labelLarge,
                                color = PureWhite,
                                maxLines = 1
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Scrollable Tab Content Area (Never overlaps sticky preview or bottom navigation)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        when (uiState.activeBottomTab) {
                            EditorBottomTab.SUBTITLES -> {
                                SubtitleSettingsSection(
                                    subtitleStyle = uiState.subtitleStyle,
                                    blurMask = uiState.blurMask,
                                    onUpdateSubtitle = onUpdateSubtitle,
                                    onUpdateBlur = onUpdateBlur
                                )
                            }
                            EditorBottomTab.VOICE -> {
                                VoiceSettingsSection(
                                    apiKeys = uiState.apiKeys,
                                    naraDiagnostics = uiState.naraDiagnostics,
                                    onSelectSttProvider = onSelectSttProvider,
                                    onSelectNaraVoice = onSelectNaraVoice,
                                    onToggleNormalizeNumbers = onToggleNormalizeNumbers,
                                    onTestNaraVoice = {
                                        onTestNaraVoice(
                                            uiState.apiKeys.naraGradioUrl,
                                            uiState.apiKeys.naraHfToken,
                                            uiState.apiKeys.naraVoice.voiceId,
                                            uiState.apiKeys.naraNormalizeNumbers
                                        )
                                    }
                                )
                            }
                            EditorBottomTab.WATERMARK -> {
                                WatermarkSettingsSection(
                                    branding = uiState.branding,
                                    onUpdateBranding = onUpdateBranding,
                                    onPickLogoClick = {
                                        logoPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    onRemoveLogoClick = onRemoveLogo
                                )
                            }
                            EditorBottomTab.API_KEYS -> {
                                ApiSettingsCardsColumn(
                                    currentKeys = uiState.apiKeys,
                                    providersDiagnostics = uiState.apiProvidersDiagnostics,
                                    naraDiagnostics = uiState.naraDiagnostics,
                                    onSaveGroqKey = onSaveGroqKey,
                                    onTestGroqConnection = onTestGroqConnection,
                                    onSaveAssemblyKey = onSaveAssemblyKey,
                                    onTestAssemblyConnection = onTestAssemblyConnection,
                                    onTestAssemblyTranscription = onTestAssemblyTranscription,
                                    onToggleSpeakerDiarization = onToggleSpeakerDiarization,
                                    onSaveNaraSettings = onSaveNaraSettings,
                                    onTestNaraConnection = onTestNaraConnection,
                                    onTestNaraVoice = onTestNaraVoice,
                                    onReplayTestAudio = onReplayTestAudio,
                                    onSaveAll = onSaveAllKeys,
                                    showSaveAllButton = true,
                                    saveAllLabel = "Save All API Settings"
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                    }
                }
            }
        }
    }
}
