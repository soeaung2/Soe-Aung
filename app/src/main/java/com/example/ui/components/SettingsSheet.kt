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
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.ApiKeysConfig
import com.example.data.NaraVoice
import com.example.data.SttProvider
import com.example.ui.theme.EmeraldSuccess

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    currentKeys: ApiKeysConfig,
    onDismiss: () -> Unit,
    onSaveAndChange: (ApiKeysConfig) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var groqKey by remember(currentKeys.groqApiKey) { mutableStateOf(currentKeys.groqApiKey) }
    var assemblyKey by remember(currentKeys.assemblyAiApiKey) { mutableStateOf(currentKeys.assemblyAiApiKey) }
    var naraKey by remember(currentKeys.naraApiKey) { mutableStateOf(currentKeys.naraApiKey) }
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
                        text = "API Keys & Engine Settings",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "Built-in AI မသုံးဘဲ ကိုယ်ပိုင် Key များဖြင့် တိုက်ရိုက်ချိတ်ဆက်အသုံးပြုပါ",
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
                subtitle = "တိကျသော စကားပြောစက္ကန့်မှတ်တမ်း Transcribe",
                icon = Icons.Rounded.GraphicEq,
                value = assemblyKey,
                onValueChange = { assemblyKey = it },
                placeholder = "AssemblyAI secret key...",
                keyUrl = ApiKeysConfig.ASSEMBLY_KEY_URL,
                inputTag = "assembly_key_input",
                getKeyTag = "assembly_get_key_button"
            )

            // 3. Nara Mini V1 TTS Key Card
            ApiKeyProviderCard(
                title = "Nara Mini V1 TTS Key",
                subtitle = "သဘာဝကျသော မြန်မာအသံသွင်း (nara-mini-1)",
                icon = Icons.Rounded.RecordVoiceOver,
                value = naraKey,
                onValueChange = { naraKey = it },
                placeholder = "nara_sk_...",
                keyUrl = ApiKeysConfig.NARA_KEY_URL,
                inputTag = "nara_key_input",
                getKeyTag = "nara_get_key_button"
            )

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

                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Nara Mini V1 Voice ရွေးချယ်ရန်",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        NaraVoice.entries.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                pair.forEach { voice ->
                                    FilterChip(
                                        selected = naraVoice == voice,
                                        onClick = { naraVoice = voice },
                                        label = { Text(voice.displayName) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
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
                            naraApiKey = naraKey.trim(),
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
