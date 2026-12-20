package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.ApiKeysConfig
import com.example.data.ApiProvidersDiagnosticsState
import com.example.data.BlurMaskConfig
import com.example.data.BrandingConfig
import com.example.data.NaraTtsDiagnosticsState
import com.example.data.NaraVoice
import com.example.data.SttProvider
import com.example.data.SubtitleStyleConfig
import com.example.data.TranslationProvider
import com.example.ui.theme.CardBorderBlue
import com.example.ui.theme.DarkNavy
import com.example.ui.theme.MutedGray
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SoftBlue
import com.example.ui.theme.SoftSkyBlue

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    currentKeys: ApiKeysConfig,
    providersDiagnostics: ApiProvidersDiagnosticsState = ApiProvidersDiagnosticsState(),
    naraDiagnostics: NaraTtsDiagnosticsState,
    subtitleStyle: SubtitleStyleConfig = SubtitleStyleConfig(),
    blurMask: BlurMaskConfig = BlurMaskConfig(),
    branding: BrandingConfig = BrandingConfig(),
    onDismiss: () -> Unit,
    onSaveAndChange: (ApiKeysConfig) -> Unit,
    onSaveGroqKey: (String) -> Unit = {},
    onTestGroqConnection: (String) -> Unit = {},
    onSaveAssemblyKey: (String) -> Unit = {},
    onTestAssemblyConnection: (String) -> Unit = {},
    onTestAssemblyTranscription: (String, Boolean) -> Unit = { _, _ -> },
    onToggleSpeakerDiarization: (Boolean) -> Unit = {},
    onSaveNaraSettings: (String, String, NaraVoice, Boolean) -> Unit = { _, _, _, _ -> },
    onTestNaraConnection: (gradioUrl: String, hfToken: String) -> Unit,
    onTestNaraVoice: (gradioUrl: String, hfToken: String, voiceId: String, normalizeNumbers: Boolean) -> Unit,
    onReplayTestAudio: () -> Unit,
    onUpdateSubtitle: ((SubtitleStyleConfig) -> SubtitleStyleConfig) -> Unit = {},
    onUpdateBlur: ((BlurMaskConfig) -> BlurMaskConfig) -> Unit = {},
    onUpdateBranding: ((BrandingConfig) -> BrandingConfig) -> Unit = {},
    onSelectSttProvider: (SttProvider) -> Unit = {},
    onSelectTranslationProvider: (TranslationProvider) -> Unit = {},
    onSelectNaraVoice: (NaraVoice) -> Unit = {},
    onToggleNormalizeNumbers: (Boolean) -> Unit = {},
    onLogoPicked: (Uri) -> Unit = {},
    onRemoveLogo: () -> Unit = {}
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showAdvancedStudioOptions by remember { mutableStateOf(false) }
    val logoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onLogoPicked(uri)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = PureWhite
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Key,
                        contentDescription = null,
                        tint = SoftBlue
                    )
                    Column {
                        Text(
                            text = "Settings",
                            style = MaterialTheme.typography.headlineSmall,
                            color = DarkNavy
                        )
                        Text(
                            text = "NT Recap • v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedGray
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close Settings", tint = MutedGray)
                }
            }

            ApiSettingsCardsColumn(
                currentKeys = currentKeys,
                providersDiagnostics = providersDiagnostics,
                naraDiagnostics = naraDiagnostics,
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
                onSaveAll = onSaveAndChange,
                showSaveAllButton = true,
                saveAllLabel = "Save and Change"
            )

            // Hidden-by-default Advanced Studio Defaults (Subtitle, Blur, Voice, Watermark)
            Surface(
                onClick = { showAdvancedStudioOptions = !showAdvancedStudioOptions },
                shape = RoundedCornerShape(14.dp),
                color = SoftSkyBlue,
                border = BorderStroke(1.dp, CardBorderBlue),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("advanced_studio_options_toggle")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = SoftBlue,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = "အဆင့်မြင့် ပြင်ဆင်မှုများ (Advanced)",
                                style = MaterialTheme.typography.titleSmall,
                                color = DarkNavy
                            )
                            Text(
                                text = "Subtitle • Blur • Voice • Logo & Watermark",
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedGray
                            )
                        }
                    }
                    Icon(
                        imageVector = if (showAdvancedStudioOptions) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (showAdvancedStudioOptions) "Collapse advanced options" else "Expand advanced options",
                        tint = MutedGray
                    )
                }
            }

            AnimatedVisibility(visible = showAdvancedStudioOptions) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("advanced_studio_options_panel"),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SubtitleSettingsSection(
                        subtitleStyle = subtitleStyle,
                        blurMask = blurMask,
                        onUpdateSubtitle = onUpdateSubtitle,
                        onUpdateBlur = onUpdateBlur
                    )
                    VoiceSettingsSection(
                        apiKeys = currentKeys,
                        naraDiagnostics = naraDiagnostics,
                        onSelectSttProvider = onSelectSttProvider,
                        onSelectTranslationProvider = onSelectTranslationProvider,
                        onSelectNaraVoice = onSelectNaraVoice,
                        onToggleNormalizeNumbers = onToggleNormalizeNumbers,
                        onTestNaraVoice = {
                            onTestNaraVoice(
                                currentKeys.naraGradioUrl,
                                currentKeys.naraHfToken,
                                currentKeys.naraVoice.voiceId,
                                currentKeys.naraNormalizeNumbers
                            )
                        }
                    )
                    WatermarkSettingsSection(
                        branding = branding,
                        onUpdateBranding = onUpdateBranding,
                        onPickLogoClick = {
                            logoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onRemoveLogoClick = onRemoveLogo
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

