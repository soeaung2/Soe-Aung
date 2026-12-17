package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.ApiKeysConfig
import com.example.data.ApiProvidersDiagnosticsState
import com.example.data.NaraTtsDiagnosticsState
import com.example.data.NaraVoice
import com.example.ui.theme.DarkNavy
import com.example.ui.theme.MutedGray
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SoftBlue

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    currentKeys: ApiKeysConfig,
    providersDiagnostics: ApiProvidersDiagnosticsState = ApiProvidersDiagnosticsState(),
    naraDiagnostics: NaraTtsDiagnosticsState,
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
    onReplayTestAudio: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
                            text = "API Keys & Nara Mini V1 Settings",
                            style = MaterialTheme.typography.headlineSmall,
                            color = DarkNavy
                        )
                        Text(
                            text = "Groq, AssemblyAI, Nara TTS • v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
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

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}
