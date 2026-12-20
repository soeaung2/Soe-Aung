package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AiApiConfig
import com.example.data.ApiKeysConfig
import com.example.data.ApiProvidersDiagnosticsState
import com.example.data.NaraConnectionStatus
import com.example.data.NaraTtsDiagnosticsState
import com.example.data.NaraVoice
import com.example.data.ProviderConnectionStatus
import com.example.ui.theme.CardBorderBlue
import com.example.ui.theme.DarkNavy
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LightBlue
import com.example.ui.theme.LightBorderGray
import com.example.ui.theme.MutedGray
import com.example.ui.theme.PendingBgGray
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SoftBlue
import com.example.ui.theme.SoftGreenBorder
import com.example.ui.theme.SoftGreenBg
import com.example.ui.theme.SoftGreenText
import com.example.ui.theme.SoftRedBorder
import com.example.ui.theme.SoftRedBg
import com.example.ui.theme.SoftRedText
import com.example.ui.theme.SoftSkyBlue

@Composable
fun ApiSettingsCardsColumn(
    currentKeys: ApiKeysConfig,
    providersDiagnostics: ApiProvidersDiagnosticsState,
    naraDiagnostics: NaraTtsDiagnosticsState,
    onSaveGroqKey: (String) -> Unit,
    onTestGroqConnection: (String) -> Unit,
    onSaveAssemblyKey: (String) -> Unit,
    onTestAssemblyConnection: (String) -> Unit,
    onTestAssemblyTranscription: (key: String, speakerDiarization: Boolean) -> Unit = { _, _ -> },
    onToggleSpeakerDiarization: (Boolean) -> Unit = {},
    onSaveNaraSettings: (gradioUrl: String, hfToken: String, voice: NaraVoice, normalizeNumbers: Boolean) -> Unit,
    onTestNaraConnection: (gradioUrl: String, hfToken: String) -> Unit,
    onTestNaraVoice: (gradioUrl: String, hfToken: String, voiceId: String, normalizeNumbers: Boolean) -> Unit,
    onReplayTestAudio: () -> Unit,
    onSaveAll: (ApiKeysConfig) -> Unit,
    showSaveAllButton: Boolean = true,
    saveAllLabel: String = "Save All Changes",
    modifier: Modifier = Modifier
) {
    var groqKey by remember(currentKeys.groqApiKey) { mutableStateOf(currentKeys.groqApiKey) }
    var assemblyKey by remember(currentKeys.assemblyAiApiKey) { mutableStateOf(currentKeys.assemblyAiApiKey) }
    var assemblyDiarization by remember(currentKeys.assemblySpeakerDiarization) { mutableStateOf(currentKeys.assemblySpeakerDiarization) }
    var gradioUrl by remember(currentKeys.naraGradioUrl) { mutableStateOf(currentKeys.naraGradioUrl) }
    var hfToken by remember(currentKeys.naraHfToken) { mutableStateOf(currentKeys.naraHfToken) }
    var normalizeNumbers by remember(currentKeys.naraNormalizeNumbers) { mutableStateOf(currentKeys.naraNormalizeNumbers) }
    var naraVoice by remember(currentKeys.naraVoice) { mutableStateOf(currentKeys.naraVoice) }
    var showHfToken by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Card A. Groq API
        ApiProviderCard(
            title = "Groq API",
            subtitle = "Primary: ${AiApiConfig.GROQ_PRIMARY_MODEL} • Fallback: ${AiApiConfig.GROQ_FALLBACK_MODEL}",
            icon = Icons.Rounded.Translate,
            keyLabel = "Groq API Key",
            keyValue = groqKey,
            onKeyChange = { groqKey = it },
            placeholder = "gsk_...",
            getKeyUrl = ApiKeysConfig.GROQ_KEY_URL,
            status = providersDiagnostics.groqStatus,
            statusMessage = providersDiagnostics.groqMessage,
            isTesting = providersDiagnostics.isTestingGroq,
            onSaveClick = { onSaveGroqKey(groqKey.trim()) },
            onTestConnectionClick = { onTestGroqConnection(groqKey.trim()) },
            inputTag = "groq_key_input",
            getKeyTag = "groq_get_key_button",
            saveTag = "groq_save_button",
            testTag = "groq_test_connection_button",
            statusTag = "groq_connection_status"
        )

        // Card B. AssemblyAI
        ApiProviderCard(
            title = "AssemblyAI",
            subtitle = "Model: ${AiApiConfig.ASSEMBLY_MODEL_UNIVERSAL_2} • Auto Language & Speaker Labels",
            icon = Icons.Rounded.GraphicEq,
            keyLabel = "AssemblyAI API Key",
            keyValue = assemblyKey,
            onKeyChange = { assemblyKey = it },
            placeholder = "AssemblyAI secret key...",
            getKeyUrl = ApiKeysConfig.ASSEMBLY_KEY_URL,
            status = providersDiagnostics.assemblyStatus,
            statusMessage = providersDiagnostics.assemblyMessage,
            isTesting = providersDiagnostics.isTestingAssembly,
            onSaveClick = { onSaveAssemblyKey(assemblyKey.trim()) },
            onTestConnectionClick = { onTestAssemblyConnection(assemblyKey.trim()) },
            inputTag = "assembly_key_input",
            getKeyTag = "assembly_get_key_button",
            saveTag = "assembly_save_button",
            testTag = "assembly_test_connection_button",
            statusTag = "assembly_connection_status",
            extraContent = {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val isCompact = maxWidth < 250.dp
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Free Credit & Speaker Diarization Add-On Disclosure (Never auto-upgrades)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 6.dp)
                            ) {
                                Text(
                                    text = if (isCompact) "Speaker Diarization" else "Speaker Diarization (speaker_labels)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = DarkNavy
                                )
                                Text(
                                    text = "${AiApiConfig.ASSEMBLY_BASE_COST_NOTE}\n${AiApiConfig.ASSEMBLY_DIARIZATION_COST_NOTE}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedGray
                                )
                            }
                            Switch(
                                checked = assemblyDiarization,
                                onCheckedChange = { enabled ->
                                    assemblyDiarization = enabled
                                    onToggleSpeakerDiarization(enabled)
                                },
                                colors = lightSwitchColors(),
                                modifier = Modifier.testTag("assembly_diarization_switch")
                            )
                        }

                        // Separate Real Transcription Test Status + Action Button
                        val txStyle = when (providersDiagnostics.assemblyTranscriptTestStatus) {
                            ProviderConnectionStatus.CONNECTED -> Triple(SoftGreenBg, SoftGreenBorder, SoftGreenText)
                            ProviderConnectionStatus.ERROR -> Triple(SoftRedBg, SoftRedBorder, SoftRedText)
                            ProviderConnectionStatus.TESTING -> Triple(SoftSkyBlue, LightBlue, SoftBlue)
                            ProviderConnectionStatus.NOT_TESTED -> Triple(PendingBgGray, LightBorderGray, MutedGray)
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = txStyle.first,
                            border = BorderStroke(1.dp, txStyle.second)
                        ) {
                            if (isCompact) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = providersDiagnostics.assemblyTranscriptTestStatus.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = txStyle.third,
                                        modifier = Modifier.testTag("assembly_transcript_test_status")
                                    )
                                    Text(
                                        text = providersDiagnostics.assemblyTranscriptTestMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = DarkNavy,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = providersDiagnostics.assemblyTranscriptTestStatus.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = txStyle.third,
                                        modifier = Modifier.testTag("assembly_transcript_test_status")
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = providersDiagnostics.assemblyTranscriptTestMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = DarkNavy,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = { onTestAssemblyTranscription(assemblyKey.trim(), assemblyDiarization) },
                            enabled = !providersDiagnostics.isTestingAssemblyTranscript && !providersDiagnostics.isTestingAssembly,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, SoftBlue.copy(alpha = 0.5f)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("assembly_test_transcription_button")
                        ) {
                            if (providersDiagnostics.isTestingAssemblyTranscript) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = SoftBlue)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isCompact) "Testing..." else "Testing Transcription...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SoftBlue,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = SoftBlue, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isCompact) "Test STT" else "Test Transcription (universal-2)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SoftBlue,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        )

        // Card C. Nara Mini V1 TTS (Preserves full Gradio /gradio_api/info & /generate contract)
        val context = LocalContext.current
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = PureWhite,
            border = BorderStroke(
                1.dp,
                when (naraDiagnostics.connectionStatus) {
                    NaraConnectionStatus.CONNECTED -> SoftGreenBorder
                    NaraConnectionStatus.ERROR -> SoftRedBorder
                    NaraConnectionStatus.SCHEMA_VERIFIED -> SoftBlue.copy(alpha = 0.6f)
                    else -> CardBorderBlue
                }
            ),
            shadowElevation = 2.dp
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val isCompact = maxWidth < 270.dp
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(if (isCompact) 10.dp else 16.dp),
                    verticalArrangement = Arrangement.spacedBy(if (isCompact) 8.dp else 12.dp)
                ) {
                    val titleHeader: @Composable (Modifier) -> Unit = { m ->
                        Row(
                            modifier = m,
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = SoftSkyBlue,
                                modifier = Modifier.size(if (isCompact) 34.dp else 40.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RecordVoiceOver,
                                    contentDescription = null,
                                    tint = SoftBlue,
                                    modifier = Modifier.padding(if (isCompact) 7.dp else 9.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "Nara Mini V1 TTS",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = DarkNavy,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Gradio Engine • YeeNyunn/nara-mini-v1",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedGray,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    val getTokenButton: @Composable (Modifier) -> Unit = { m ->
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(ApiKeysConfig.NARA_KEY_URL))
                                    )
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, CardBorderBlue),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = m
                                .height(48.dp)
                                .testTag("nara_get_key_button")
                        ) {
                            Text("Get Token", style = MaterialTheme.typography.bodySmall, color = SoftBlue, maxLines = 1)
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = "Get HF Token",
                                tint = SoftBlue,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }

                    if (isCompact) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            titleHeader(Modifier.fillMaxWidth())
                            getTokenButton(Modifier.fillMaxWidth())
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            titleHeader(Modifier.weight(1f))
                            getTokenButton(Modifier)
                        }
                    }

                    // Gradio Service URL Input
                    OutlinedTextField(
                        value = gradioUrl,
                        onValueChange = { gradioUrl = it },
                        label = { Text("Gradio Service URL", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        placeholder = { Text(ApiKeysConfig.DEFAULT_NARA_GRADIO_URL) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge,
                        shape = RoundedCornerShape(14.dp),
                        colors = lightFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("nara_gradio_url_input")
                    )

                    // Hugging Face Token Input (Password Masked — never reveals full token unless toggled)
                    OutlinedTextField(
                        value = hfToken,
                        onValueChange = { hfToken = it },
                        label = { Text(if (isCompact) "HF Token (Optional)" else "Hugging Face Token (Optional for Public Space)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        placeholder = { Text("hf_...") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge,
                        shape = RoundedCornerShape(14.dp),
                        colors = lightFieldColors(),
                        visualTransformation = if (showHfToken) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showHfToken = !showHfToken }) {
                                Icon(
                                    imageVector = if (showHfToken) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showHfToken) "Hide token" else "Show token",
                                    tint = MutedGray
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("nara_hf_token_input")
                    )

                    // Connection & Gradio Schema Status Pill
                    val statusColors = when (naraDiagnostics.connectionStatus) {
                        NaraConnectionStatus.CONNECTED -> Triple(SoftGreenBg, SoftGreenBorder, SoftGreenText)
                        NaraConnectionStatus.ERROR -> Triple(SoftRedBg, SoftRedBorder, SoftRedText)
                        NaraConnectionStatus.SCHEMA_VERIFIED -> Triple(SoftSkyBlue, LightBlue, SoftBlue)
                        else -> Triple(PendingBgGray, LightBorderGray, MutedGray)
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = statusColors.first,
                        border = BorderStroke(1.dp, statusColors.second)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (isCompact) {
                                Text("Connection Status", style = MaterialTheme.typography.bodySmall, color = MutedGray)
                                Text(
                                    text = naraDiagnostics.connectionStatus.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusColors.third,
                                    modifier = Modifier.testTag("nara_connection_status")
                                )
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Connection Status", style = MaterialTheme.typography.bodySmall, color = MutedGray)
                                    Text(
                                        text = naraDiagnostics.connectionStatus.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = statusColors.third,
                                        modifier = Modifier.testTag("nara_connection_status")
                                    )
                                }
                            }
                            Text(
                                text = naraDiagnostics.schemaStatusMessage,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = DarkNavy,
                                modifier = Modifier.testTag("nara_schema_status")
                            )
                        }
                    }

                    // Save, Test Connection & Test Voice Buttons
                    val saveBtn: @Composable (Modifier) -> Unit = { m ->
                        OutlinedButton(
                            onClick = {
                                onSaveNaraSettings(
                                    gradioUrl.trim().trimEnd('/'),
                                    hfToken.trim(),
                                    naraVoice,
                                    normalizeNumbers
                                )
                            },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, CardBorderBlue),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = m
                                .height(48.dp)
                                .testTag("nara_save_button")
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = null, tint = SoftBlue, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Save", style = MaterialTheme.typography.labelLarge, color = DarkNavy, maxLines = 1)
                        }
                    }

                    val testConnBtn: @Composable (Modifier) -> Unit = { m ->
                        OutlinedButton(
                            onClick = { onTestNaraConnection(gradioUrl, hfToken) },
                            enabled = !naraDiagnostics.isTestingConnection && !naraDiagnostics.isTestingVoice,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, SoftBlue.copy(alpha = 0.5f)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = m
                                .height(48.dp)
                                .testTag("nara_test_connection_button")
                        ) {
                            if (naraDiagnostics.isTestingConnection) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = SoftBlue)
                                Spacer(modifier = Modifier.width(6.dp))
                            } else {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = SoftBlue, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            Text(
                                text = "Test Connection",
                                style = MaterialTheme.typography.bodySmall,
                                color = SoftBlue,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    val testVoiceBtn: @Composable (Modifier) -> Unit = { m ->
                        Button(
                            onClick = {
                                onTestNaraVoice(gradioUrl, hfToken, naraVoice.voiceId, normalizeNumbers)
                            },
                            enabled = !naraDiagnostics.isTestingVoice && !naraDiagnostics.isTestingConnection,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SoftBlue,
                                contentColor = PureWhite
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = m
                                .height(48.dp)
                                .testTag("nara_test_voice_button")
                        ) {
                            if (naraDiagnostics.isTestingVoice) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = PureWhite)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Testing...", style = MaterialTheme.typography.bodySmall, color = PureWhite, maxLines = 1)
                            } else {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Test Voice", style = MaterialTheme.typography.bodySmall, color = PureWhite, maxLines = 1)
                            }
                        }
                    }

                    if (isCompact) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            saveBtn(Modifier.fillMaxWidth())
                            testConnBtn(Modifier.fillMaxWidth())
                            testVoiceBtn(Modifier.fillMaxWidth())
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            saveBtn(Modifier)
                            testConnBtn(Modifier.weight(1f))
                            testVoiceBtn(Modifier.weight(1f))
                        }
                    }

                    // Real Audio Test Output + Replay
                    if (naraDiagnostics.testAudioPath != null && naraDiagnostics.testAudioDurationMs > 0L) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = SoftGreenBg,
                            border = BorderStroke(1.dp, SoftGreenBorder)
                        ) {
                            val replayBtn: @Composable (Modifier) -> Unit = { m ->
                                OutlinedButton(
                                    onClick = onReplayTestAudio,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, SoftGreenBorder),
                                    modifier = m
                                        .height(48.dp)
                                        .testTag("nara_replay_test_audio_button")
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = SoftGreenText, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (naraDiagnostics.isPlayingTestAudio) "Playing" else "Play",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SoftGreenText
                                    )
                                }
                            }
                            if (isCompact) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "မြန်မာအသံ ထုတ်ယူမှု အောင်မြင်ပါသည်",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SoftGreenText
                                    )
                                    Text(
                                        text = "Duration: ${naraDiagnostics.testAudioDurationMs}ms",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                        color = DarkNavy
                                    )
                                    replayBtn(Modifier.fillMaxWidth())
                                }
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "မြန်မာအသံ ထုတ်ယူမှု အောင်မြင်ပါသည်",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = SoftGreenText
                                        )
                                        Text(
                                            text = "Audio Duration: ${naraDiagnostics.testAudioDurationMs}ms",
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                            color = DarkNavy
                                        )
                                    }
                                    replayBtn(Modifier)
                                }
                            }
                        }
                    }

                    // Visible Error Message
                    naraDiagnostics.errorMessage?.let { err ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = SoftRedBg,
                            border = BorderStroke(1.dp, SoftRedBorder)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = SoftRedText)
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SoftRedText,
                                    modifier = Modifier.testTag("nara_error_message")
                                )
                            }
                        }
                    }

                    // Supported Voice Options (Verified by Gradio Schema)
                    Text(
                        text = if (naraDiagnostics.availableVoices.isNotEmpty()) {
                            "Supported Voice Options (Schema Verified)"
                        } else {
                            "Supported Voice Options"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = DarkNavy
                    )
                    if (isCompact) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            NaraVoice.entries.forEach { voice ->
                                val isSupportedBySchema = naraDiagnostics.availableVoices.isEmpty() ||
                                    voice.voiceId in naraDiagnostics.availableVoices
                                FilterChip(
                                    selected = naraVoice == voice,
                                    enabled = isSupportedBySchema,
                                    onClick = { naraVoice = voice },
                                    label = {
                                        Text(
                                            text = voice.displayName,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = LightBlue,
                                        selectedLabelColor = DarkNavy,
                                        containerColor = PureWhite,
                                        labelColor = MutedGray
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = isSupportedBySchema,
                                        selected = naraVoice == voice,
                                        borderColor = LightBorderGray,
                                        selectedBorderColor = SoftBlue
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("nara_voice_chip_${voice.voiceId}")
                                )
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            NaraVoice.entries.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    pair.forEach { voice ->
                                        val isSupportedBySchema = naraDiagnostics.availableVoices.isEmpty() ||
                                            voice.voiceId in naraDiagnostics.availableVoices
                                        FilterChip(
                                            selected = naraVoice == voice,
                                            enabled = isSupportedBySchema,
                                            onClick = { naraVoice = voice },
                                            label = {
                                                Text(
                                                    text = voice.displayName,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = LightBlue,
                                                selectedLabelColor = DarkNavy,
                                                containerColor = PureWhite,
                                                labelColor = MutedGray
                                            ),
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = isSupportedBySchema,
                                                selected = naraVoice == voice,
                                                borderColor = LightBorderGray,
                                                selectedBorderColor = SoftBlue
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("nara_voice_chip_${voice.voiceId}")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "မြန်မာဂဏန်းများကို စာသားဖြင့် ဖတ်ရန်",
                            style = MaterialTheme.typography.bodyMedium,
                            color = DarkNavy,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 6.dp)
                        )
                        Switch(
                            checked = normalizeNumbers,
                            onCheckedChange = { normalizeNumbers = it },
                            colors = lightSwitchColors()
                        )
                    }
                }
            }
        }

        if (showSaveAllButton) {
            Button(
                onClick = {
                    onSaveAll(
                        currentKeys.copy(
                            groqApiKey = groqKey.trim(),
                            assemblyAiApiKey = assemblyKey.trim(),
                            assemblySpeakerDiarization = assemblyDiarization,
                            naraGradioUrl = gradioUrl.trim().trimEnd('/'),
                            naraHfToken = hfToken.trim(),
                            naraNormalizeNumbers = normalizeNumbers,
                            naraVoice = naraVoice
                        )
                    )
                },
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SoftBlue,
                    contentColor = PureWhite
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("save_and_change_button")
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(saveAllLabel, style = MaterialTheme.typography.labelLarge, color = PureWhite)
            }
        }
    }
}

@Composable
private fun ApiProviderCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    keyLabel: String,
    keyValue: String,
    onKeyChange: (String) -> Unit,
    placeholder: String,
    getKeyUrl: String,
    status: ProviderConnectionStatus,
    statusMessage: String,
    isTesting: Boolean,
    onSaveClick: () -> Unit,
    onTestConnectionClick: () -> Unit,
    inputTag: String,
    getKeyTag: String,
    saveTag: String,
    testTag: String,
    statusTag: String,
    extraContent: (@Composable () -> Unit)? = null
) {
    val context = LocalContext.current
    var showKey by remember { mutableStateOf(false) }

    val statusStyle = when (status) {
        ProviderConnectionStatus.CONNECTED -> Triple(SoftGreenBg, SoftGreenBorder, SoftGreenText)
        ProviderConnectionStatus.ERROR -> Triple(SoftRedBg, SoftRedBorder, SoftRedText)
        ProviderConnectionStatus.TESTING -> Triple(SoftSkyBlue, LightBlue, SoftBlue)
        ProviderConnectionStatus.NOT_TESTED -> Triple(PendingBgGray, LightBorderGray, MutedGray)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = PureWhite,
        border = BorderStroke(1.dp, CardBorderBlue),
        shadowElevation = 2.dp
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isCompact = maxWidth < 270.dp
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(if (isCompact) 10.dp else 16.dp),
                verticalArrangement = Arrangement.spacedBy(if (isCompact) 8.dp else 10.dp)
            ) {
                val titleHeader: @Composable (Modifier) -> Unit = { m ->
                    Row(
                        modifier = m,
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = SoftSkyBlue,
                            modifier = Modifier.size(if (isCompact) 34.dp else 40.dp)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = SoftBlue,
                                modifier = Modifier.padding(if (isCompact) 7.dp else 9.dp)
                            )
                        }
                        Column {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium,
                                color = DarkNavy,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedGray,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                val getKeyButton: @Composable (Modifier) -> Unit = { m ->
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(getKeyUrl)))
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, CardBorderBlue),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = m
                            .height(48.dp)
                            .testTag(getKeyTag)
                    ) {
                        Text("Get Key", style = MaterialTheme.typography.bodySmall, color = SoftBlue, maxLines = 1)
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = "Open $title key page",
                            tint = SoftBlue,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                if (isCompact) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        titleHeader(Modifier.fillMaxWidth())
                        getKeyButton(Modifier.fillMaxWidth())
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        titleHeader(Modifier.weight(1f))
                        getKeyButton(Modifier)
                    }
                }

                OutlinedTextField(
                    value = keyValue,
                    onValueChange = onKeyChange,
                    label = { Text(keyLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    placeholder = { Text(placeholder) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge,
                    shape = RoundedCornerShape(14.dp),
                    colors = lightFieldColors(),
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(
                                imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showKey) "Hide key" else "Show key",
                                tint = MutedGray
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(inputTag)
                )

                // Connection Status pill
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = statusStyle.first,
                    border = BorderStroke(1.dp, statusStyle.second)
                ) {
                    if (isCompact) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = status.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = statusStyle.third,
                                modifier = Modifier.testTag(statusTag)
                            )
                            Text(
                                text = statusMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = DarkNavy,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = status.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = statusStyle.third,
                                modifier = Modifier.testTag(statusTag)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = statusMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = DarkNavy,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                    }
                }

                val saveBtn: @Composable (Modifier) -> Unit = { m ->
                    OutlinedButton(
                        onClick = onSaveClick,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, CardBorderBlue),
                        modifier = m
                            .height(48.dp)
                            .testTag(saveTag)
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, tint = SoftBlue, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save", style = MaterialTheme.typography.labelLarge, color = DarkNavy, maxLines = 1)
                    }
                }

                val testBtn: @Composable (Modifier) -> Unit = { m ->
                    Button(
                        onClick = onTestConnectionClick,
                        enabled = !isTesting,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SoftBlue,
                            contentColor = PureWhite
                        ),
                        modifier = m
                            .height(48.dp)
                            .testTag(testTag)
                    ) {
                        if (isTesting) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = PureWhite)
                            Spacer(modifier = Modifier.width(6.dp))
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(
                            text = if (isCompact) "Test" else "Test Connection",
                            style = MaterialTheme.typography.bodySmall,
                            color = PureWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (isCompact) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        saveBtn(Modifier.fillMaxWidth())
                        testBtn(Modifier.fillMaxWidth())
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        saveBtn(Modifier.weight(1f))
                        testBtn(Modifier.weight(1f))
                    }
                }

                extraContent?.invoke()
            }
        }
    }
}

@Composable
fun lightFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = SoftBlue,
    unfocusedBorderColor = CardBorderBlue,
    focusedContainerColor = PureWhite,
    unfocusedContainerColor = PendingBgGray,
    focusedTextColor = DarkNavy,
    unfocusedTextColor = DarkNavy,
    focusedLabelColor = SoftBlue,
    unfocusedLabelColor = MutedGray,
    cursorColor = SoftBlue
)

@Composable
fun lightSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = PureWhite,
    checkedTrackColor = SoftBlue,
    uncheckedThumbColor = MutedGray,
    uncheckedTrackColor = LightBorderGray,
    uncheckedBorderColor = LightBorderGray
)
