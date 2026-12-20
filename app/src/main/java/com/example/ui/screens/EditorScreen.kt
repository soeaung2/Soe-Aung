package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.Title
import androidx.compose.material.icons.rounded.Close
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
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ApiKeysConfig
import com.example.data.AppLanguage
import com.example.data.BlurMaskConfig
import com.example.data.BrandingConfig
import com.example.data.EditorBottomTab
import com.example.data.EditorToolTab
import com.example.data.NaraVoice
import com.example.data.SttProvider
import com.example.data.SubtitleStyleConfig
import com.example.data.TranslationProvider
import com.example.ui.StudioStrings
import com.example.ui.StudioUiState
import com.example.ui.components.ApiSettingsCardsColumn
import com.example.ui.components.EditorWelcomeContent
import com.example.ui.components.SubtitleSettingsSection
import com.example.ui.components.VideoPreview9x16
import com.example.ui.components.VoiceSettingsSection
import com.example.ui.components.WatermarkSettingsSection
import com.example.ui.studioStrings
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
    onCloseRightPanel: () -> Unit = {},
    onUpdateSubtitle: ((SubtitleStyleConfig) -> SubtitleStyleConfig) -> Unit,
    onUpdateBlur: ((BlurMaskConfig) -> BlurMaskConfig) -> Unit,
    onUpdateBranding: ((BrandingConfig) -> BrandingConfig) -> Unit,
    onLogoPicked: (Uri) -> Unit = {},
    onRemoveLogo: () -> Unit = {},
    onMoveLogoDelta: (Float, Float) -> Unit = { _, _ -> },
    onMoveWatermarkDelta: (Float, Float) -> Unit,
    onSelectSttProvider: (SttProvider) -> Unit,
    onSelectTranslationProvider: (TranslationProvider) -> Unit = {},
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
    onSelectLanguage: (AppLanguage) -> Unit = {},
    onClearToast: () -> Unit
) {
    val strings = remember(uiState.uiLanguage) { studioStrings(uiState.uiLanguage) }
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
                            .padding(horizontal = 14.dp, vertical = 8.dp),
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
                                text = strings.brandSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedGray,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Surface(
                                onClick = {
                                    val next = if (uiState.uiLanguage == AppLanguage.EN) AppLanguage.MY else AppLanguage.EN
                                    onSelectLanguage(next)
                                },
                                shape = RoundedCornerShape(99.dp),
                                color = SoftSkyBlue,
                                border = BorderStroke(1.dp, CardBorderBlue),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("language_toggle_button")
                            ) {
                                Text(
                                    text = if (uiState.uiLanguage == AppLanguage.EN) "မြန်မာ" else "EN",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DarkNavy,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                )
                            }
                            Surface(
                                onClick = onOpenSettings,
                                shape = RoundedCornerShape(99.dp),
                                color = if (uiState.apiKeys.hasRequiredKeys()) SoftGreenBg else SoftSkyBlue,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("api_status_badge")
                            ) {
                                Text(
                                    text = if (uiState.apiKeys.hasRequiredKeys()) strings.statusReady else strings.statusSetup,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (uiState.apiKeys.hasRequiredKeys()) SoftGreenText else SoftBlue,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                )
                            }
                            IconButton(
                                onClick = onOpenSettings,
                                modifier = Modifier.testTag("settings_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Settings,
                                    contentDescription = strings.settingsLabel,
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
                            val selected = uiState.isRightPanelOpen && uiState.activeBottomTab == tab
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
                                        contentDescription = strings.tabLabel(tab)
                                    )
                                },
                                label = {
                                    Text(
                                        text = strings.tabLabel(tab),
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
            val isWideScreen = maxWidth >= 600.dp
            val leftWeightTarget = when {
                !uiState.isRightPanelOpen -> 1f
                isPreviewExpanded -> if (isWideScreen) 0.58f else 0.54f
                isWideScreen -> 0.54f
                else -> 0.49f
            }
            val rightWeightTarget = (1f - leftWeightTarget).coerceAtLeast(0.01f)
            val animatedLeftWeight by animateFloatAsState(
                targetValue = leftWeightTarget,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "left_preview_weight"
            )

            // Generous vertical space so the Preview Video stays BIG on the left side
            val reservedForActionsDp = if (uiState.selectedVideoUri != null) 126.dp else 84.dp
            val targetPreviewHeight = (maxHeight - reservedForActionsDp).coerceIn(200.dp, 640.dp)
            val heroPreviewHeight by animateDpAsState(
                targetValue = targetPreviewHeight,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "preview_stage_height"
            )

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(if (uiState.isRightPanelOpen) 8.dp else 0.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // LEFT SIDE: Large Preview Video + Primary Upload / Start Actions
                Column(
                    modifier = Modifier
                        .weight(animatedLeftWeight)
                        .fillMaxHeight()
                        .testTag("left_preview_pane"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = if (uiState.isRightPanelOpen && uiState.selectedVideoUri != null) {
                            Alignment.CenterStart
                        } else {
                            Alignment.Center
                        }
                    ) {
                        if (uiState.selectedVideoUri == null) {
                            EditorWelcomeContent(
                                strings = strings,
                                compactMode = uiState.isRightPanelOpen && !isWideScreen,
                                onPickVideoClick = {
                                    videoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                    )
                                },
                                onOpenVoiceTab = { onSelectBottomTab(EditorBottomTab.VOICE) }
                            )
                        } else {
                            VideoPreview9x16(
                                videoUri = uiState.selectedVideoUri,
                                videoDurationMs = uiState.videoDurationMs,
                                subtitleStyle = uiState.subtitleStyle,
                                blurMask = uiState.blurMask,
                                branding = uiState.branding,
                                activeBottomTab = if (uiState.isRightPanelOpen) uiState.activeBottomTab else EditorBottomTab.SUBTITLES,
                                highlightBlurFrame = uiState.isRightPanelOpen && uiState.activeToolTab == EditorToolTab.ORIGINAL_BLUR,
                                isExpanded = isPreviewExpanded,
                                onToggleExpand = { isPreviewExpanded = !isPreviewExpanded },
                                onPickVideoClick = {
                                    videoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                    )
                                },
                                onMoveLogoDelta = onMoveLogoDelta,
                                onMoveWatermarkDelta = onMoveWatermarkDelta,
                                maxPreviewHeight = heroPreviewHeight
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Avoid duplicating Upload Video when empty; show Change + Start once a video is loaded.
                    if (uiState.selectedVideoUri == null) {
                        StartActionButton(
                            strings = strings,
                            modifier = Modifier.fillMaxWidth(),
                            canStartCheck = canStartCheck,
                            uiState = uiState,
                            scope = scope,
                            snackbarHostState = snackbarHostState,
                            onStartClick = onStartClick,
                            onMissingKeys = { onSelectBottomTab(EditorBottomTab.API_KEYS) }
                        )
                    } else if (uiState.isRightPanelOpen && !isWideScreen) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StartActionButton(
                                strings = strings,
                                modifier = Modifier.fillMaxWidth(),
                                canStartCheck = canStartCheck,
                                uiState = uiState,
                                scope = scope,
                                snackbarHostState = snackbarHostState,
                                onStartClick = onStartClick,
                                onMissingKeys = { onSelectBottomTab(EditorBottomTab.API_KEYS) }
                            )
                            UploadVideoButton(
                                strings = strings,
                                hasVideo = true,
                                compact = true,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    videoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                    )
                                }
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            UploadVideoButton(
                                strings = strings,
                                hasVideo = true,
                                compact = false,
                                modifier = Modifier.weight(0.46f),
                                onClick = {
                                    videoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                    )
                                }
                            )
                            StartActionButton(
                                strings = strings,
                                modifier = Modifier.weight(0.54f),
                                canStartCheck = canStartCheck,
                                uiState = uiState,
                                scope = scope,
                                snackbarHostState = snackbarHostState,
                                onStartClick = onStartClick,
                                onMissingKeys = { onSelectBottomTab(EditorBottomTab.API_KEYS) }
                            )
                        }
                    }
                }

                // RIGHT SIDE: Feature Panel pops open beside the Preview Video when any of the 4 shortcuts is tapped
                AnimatedVisibility(
                    visible = uiState.isRightPanelOpen,
                    enter = fadeIn() + expandHorizontally(expandFrom = Alignment.End),
                    exit = fadeOut() + shrinkHorizontally(shrinkTowards = Alignment.End),
                    modifier = Modifier
                        .weight(rightWeightTarget)
                        .fillMaxHeight()
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = PureWhite,
                        border = BorderStroke(1.dp, CardBorderBlue),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("right_feature_panel")
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            // Panel Header with Close icon button (48dp touch target)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(SoftSkyBlue)
                                    .padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = when (uiState.activeBottomTab) {
                                            EditorBottomTab.SUBTITLES -> Icons.Rounded.Subtitles
                                            EditorBottomTab.VOICE -> Icons.Rounded.RecordVoiceOver
                                            EditorBottomTab.WATERMARK -> Icons.Rounded.Title
                                            EditorBottomTab.API_KEYS -> Icons.Rounded.Key
                                        },
                                        contentDescription = null,
                                        tint = SoftBlue,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = strings.tabLabel(uiState.activeBottomTab),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = DarkNavy,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = onCloseRightPanel,
                                    modifier = Modifier.testTag("right_panel_close_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = strings.closePanel,
                                        tint = MutedGray,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            HorizontalDivider(color = CardBorderBlue, thickness = 1.dp)

                            // Independently scrollable tool content
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                                    .padding(8.dp),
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
                                            onSelectTranslationProvider = onSelectTranslationProvider,
                                            onSelectNaraVoice = onSelectNaraVoice,
                                            onToggleNormalizeNumbers = onToggleNormalizeNumbers,
                                            strings = strings,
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
                                            saveAllLabel = strings.saveAll
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UploadVideoButton(
    strings: StudioStrings,
    hasVideo: Boolean,
    compact: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, CardBorderBlue),
        contentPadding = PaddingValues(horizontal = if (compact) 8.dp else 12.dp, vertical = 10.dp),
        modifier = modifier
            .height(48.dp)
            .testTag("change_video_button")
    ) {
        Icon(
            imageVector = if (!hasVideo) Icons.Rounded.VideoLibrary else Icons.Rounded.SwapHoriz,
            contentDescription = null,
            tint = SoftBlue,
            modifier = Modifier.size(17.dp)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = when {
                !hasVideo && compact -> strings.uploadShort
                !hasVideo -> strings.uploadVideo
                compact -> strings.changeShort
                else -> strings.changeVideo
            },
            style = MaterialTheme.typography.labelLarge,
            color = DarkNavy,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun StartActionButton(
    strings: StudioStrings,
    modifier: Modifier = Modifier,
    canStartCheck: () -> Pair<Boolean, String?>,
    uiState: StudioUiState,
    scope: kotlinx.coroutines.CoroutineScope,
    snackbarHostState: SnackbarHostState,
    onStartClick: () -> Unit,
    onMissingKeys: () -> Unit
) {
    Button(
        onClick = {
            val (ok, reason) = canStartCheck()
            if (ok) {
                onStartClick()
            } else {
                scope.launch {
                    snackbarHostState.showSnackbar(reason ?: strings.fallbackCheckMessage)
                }
                if (uiState.selectedVideoUri != null && !uiState.apiKeys.hasRequiredKeys()) {
                    onMissingKeys()
                }
            }
        },
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = SoftBlue,
            contentColor = PureWhite
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        modifier = modifier
            .height(48.dp)
            .testTag("start_button")
    ) {
        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(19.dp))
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = strings.start,
            style = MaterialTheme.typography.labelLarge,
            color = PureWhite,
            maxLines = 1
        )
    }
}
