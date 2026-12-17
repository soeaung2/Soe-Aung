package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.ApiKeysConfig
import com.example.data.NaraConnectionStatus
import com.example.data.NaraTtsDiagnosticsState
import com.example.data.NaraVoice
import com.example.data.SttProvider
import com.example.ui.theme.CoralError
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.JetBrainsMonoFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    currentKeys: ApiKeysConfig,
    naraDiagnostics: NaraTtsDiagnosticsState,
    onDismiss: () -> Unit,
    onSaveAndChange: (ApiKeysConfig) -> Unit,
    onTestNaraConnection: (gradioUrl: String, hfToken: String) -> Unit,
    onTestNaraVoice: (gradioUrl: String, hfToken: String, voiceId: String, normalizeNumbers: Boolean) -> Unit,
    onReplayTestAudio: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var groqKey by remember(currentKeys.groqApiKey) { mutableStateOf(currentKeys.groqApiKey) }
    var assemblyKey by remember(currentKeys.assemblyAiApiKey) { mutableStateOf(currentKeys.assemblyAiApiKey) }
    var gradioUrl by remember(currentKeys.naraGradioUrl) { mutableStateOf(currentKeys.naraGradioUrl) }
    var hfToken by remember(currentKeys.naraHfToken) { mutableStateOf(currentKeys.naraHfToken) }
    var showHfToken by remember { mutableStateOf(false) }
    var normalizeNumbers by remember(currentKeys.naraNormalizeNumbers) { mutableStateOf(currentKeys.naraNormalizeNumbers) }
    var sttProvider by remember(currentKeys.sttProvider) { mutableStateOf(currentKeys.sttProvider) }
    var naraVoice by remember(currentKeys.naraVoice) { mutableStateOf(currentKeys.naraVoice) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Key,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Text(
                        text = "API Keys & Nara Mini V1 Settings",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "Groq, AssemblyAI နှင့် Nara Mini V1 Burmese TTS Engine",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 1. Groq API Key Card
            ApiKeyProviderCard(
                title = "Groq API Key",
                subtitle = "နေ့စဉ်သုံး မြန်မာစကား ဘာသာပြန် & Whisper STT",
                icon = Icons.Rounded.Translate,
                value = groqKey,
                onValueChange = { groqKey = it },
                placeholder = "gsk_...",
                keyUrl = ApiKeysConfig.GROQ_KEY_URL,
                inputTag = "groq_key_input",
                getKeyTag = "groq_get_key_button"
            )

            // 2. AssemblyAI API Key Card
            ApiKeyProviderCard(
                title = "AssemblyAI API Key",
                subtitle = "Speaker ခွဲခြားမှုနှင့် စက္ကန့်မှတ်တမ်း Transcribe",
                icon = Icons.Rounded.GraphicEq,
                value = assemblyKey,
                onValueChange = { assemblyKey = it },
                placeholder = "AssemblyAI secret key...",
                keyUrl = ApiKeysConfig.ASSEMBLY_KEY_URL,
                inputTag = "assembly_key_input",
                getKeyTag = "assembly_get_key_button"
            )

            // 3. Nara Mini V1 TTS Gradio Backend Card (PART 1, 2, 3, 6)
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(
                    1.dp,
                    when (naraDiagnostics.connectionStatus) {
                        NaraConnectionStatus.CONNECTED -> EmeraldSuccess
                        NaraConnectionStatus.ERROR -> CoralError
                        NaraConnectionStatus.SCHEMA_VERIFIED -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.outline
                    }
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RecordVoiceOver,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text("Nara Mini V1 TTS (Gradio)", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Model: YeeNyunn/nara-mini-v1",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(ApiKeysConfig.NARA_KEY_URL))
                                    )
                                }
                            },
                            modifier = Modifier.testTag("nara_get_key_button")
                        ) {
                            Text("Get Token")
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = "Get HF Token",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    // Gradio Service URL Input
                    OutlinedTextField(
                        value = gradioUrl,
                        onValueChange = { gradioUrl = it },
                        label = { Text("Gradio Service URL") },
                        placeholder = { Text(ApiKeysConfig.DEFAULT_NARA_GRADIO_URL) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("nara_gradio_url_input")
                    )

                    // HF Token Input (Password Mask)
                    OutlinedTextField(
                        value = hfToken,
                        onValueChange = { hfToken = it },
                        label = { Text("HF Token (Optional for Public Space)") },
                        placeholder = { Text("hf_... (Private Space အတွက် လိုအပ်သည်)") },
                        singleLine = true,
                        visualTransformation = if (showHfToken) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showHfToken = !showHfToken }) {
                                Icon(
                                    imageVector = if (showHfToken) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showHfToken) "Hide token" else "Show token"
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("nara_hf_token_input")
                    )

                    // Connection Status & Schema Status
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Connection Status", style = MaterialTheme.typography.labelSmall)
                                Text(
                                    text = naraDiagnostics.connectionStatus.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = when (naraDiagnostics.connectionStatus) {
                                        NaraConnectionStatus.CONNECTED -> EmeraldSuccess
                                        NaraConnectionStatus.ERROR -> CoralError
                                        NaraConnectionStatus.SCHEMA_VERIFIED -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.testTag("nara_connection_status")
                                )
                            }
                            Text(
                                text = naraDiagnostics.schemaStatusMessage,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("nara_schema_status")
                            )
                        }
                    }

                    // Test Connection & Test Voice Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onTestNaraConnection(gradioUrl, hfToken) },
                            enabled = !naraDiagnostics.isTestingConnection && !naraDiagnostics.isTestingVoice,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("nara_test_connection_button")
                        ) {
                            if (naraDiagnostics.isTestingConnection) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(6.dp))
                            } else {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            Text("Test Connection")
                        }

                        Button(
                            onClick = {
                                onTestNaraVoice(gradioUrl, hfToken, naraVoice.voiceId, normalizeNumbers)
                            },
                            enabled = !naraDiagnostics.isTestingVoice && !naraDiagnostics.isTestingConnection,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("nara_test_voice_button")
                        ) {
                            if (naraDiagnostics.isTestingVoice) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Testing...")
                            } else {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Test Voice")
                            }
                        }
                    }

                    // Test Voice Audio Result Replay
                    if (naraDiagnostics.testAudioPath != null && naraDiagnostics.testAudioDurationMs > 0L) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = EmeraldSuccess.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, EmeraldSuccess)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "မြန်မာအသံ ထုတ်ယူမှု အောင်မြင်ပါသည်",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = EmeraldSuccess
                                    )
                                    Text(
                                        text = "Audio Duration: ${naraDiagnostics.testAudioDurationMs}ms",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily)
                                    )
                                }
                                OutlinedButton(
                                    onClick = onReplayTestAudio,
                                    modifier = Modifier.testTag("nara_replay_test_audio_button")
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (naraDiagnostics.isPlayingTestAudio) "Playing" else "Play")
                                }
                            }
                        }
                    }

                    // TTS Error Message Box (never fake success)
                    naraDiagnostics.errorMessage?.let { err ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = CoralError.copy(alpha = 0.15f),
                            border = BorderStroke(1.dp, CoralError)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = CoralError)
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White,
                                    modifier = Modifier.testTag("nara_error_message")
                                )
                            }
                        }
                    }

                    // Available Voice List (ONLY enabled voices verified by Gradio Schema)
                    Text(
                        text = if (naraDiagnostics.availableVoices.isNotEmpty()) {
                            "Available Voices (Schema Verified)"
                        } else {
                            "Available Voices (Schema စစ်ဆေးပြီးမှ Voice များ Activate ဖြစ်ပါမည်)"
                        },
                        style = MaterialTheme.typography.labelLarge
                    )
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
                                        label = { Text(voice.displayName) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("nara_voice_chip_${voice.voiceId}")
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("မြန်မာဂဏန်းများကို စာသားဖြင့် ဖတ်ရန်", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = normalizeNumbers,
                            onCheckedChange = { normalizeNumbers = it }
                        )
                    }
                }
            }

            // STT Provider Choice
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Transcribe Engine ရွေးချယ်ရန်",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SttProvider.entries.forEach { provider ->
                            FilterChip(
                                selected = sttProvider == provider,
                                onClick = { sttProvider = provider },
                                label = { Text(provider.displayName) }
                            )
                        }
                    }
                }
            }

            Button(
                onClick = {
                    onSaveAndChange(
                        ApiKeysConfig(
                            groqApiKey = groqKey.trim(),
                            assemblyAiApiKey = assemblyKey.trim(),
                            naraGradioUrl = gradioUrl.trim().trimEnd('/'),
                            naraHfToken = hfToken.trim(),
                            naraNormalizeNumbers = normalizeNumbers,
                            sttProvider = sttProvider,
                            naraVoice = naraVoice
                        )
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_and_change_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Save and Change", fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun ApiKeyProviderCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    keyUrl: String,
    inputTag: String,
    getKeyTag: String
) {
    val context = LocalContext.current
    var showKey by remember { mutableStateOf(false) }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
            1.dp,
            if (value.isNotBlank()) EmeraldSuccess.copy(alpha = 0.6f)
            else MaterialTheme.colorScheme.outline
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(text = title, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        runCatching {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(keyUrl))
                            context.startActivity(intent)
                        }
                    },
                    modifier = Modifier.testTag(getKeyTag)
                ) {
                    Text("Get Key")
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = "Open $title link",
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(inputTag),
                placeholder = { Text(placeholder) },
                singleLine = true,
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showKey = !showKey }) {
                        Icon(
                            imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (showKey) "Hide key" else "Show key"
                        )
                    }
                }
            )
        }
    }
}
