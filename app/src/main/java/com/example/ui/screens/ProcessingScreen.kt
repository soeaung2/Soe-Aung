package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.data.DialogueTtsStatus
import com.example.data.NaraVoice
import com.example.data.ProcessStepState
import com.example.data.StepStatus
import com.example.data.TimedSegment
import com.example.ui.StudioUiState
import com.example.ui.components.lightFieldColors
import com.example.ui.theme.CardBorderBlue
import com.example.ui.theme.DarkNavy
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LightBlue
import com.example.ui.theme.LightBorderGray
import com.example.ui.theme.MutedGray
import com.example.ui.theme.NotoSansMyanmarFamily
import com.example.ui.theme.PendingBgGray
import com.example.ui.theme.PendingIconGray
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SoftBlue
import com.example.ui.theme.SoftGreen
import com.example.ui.theme.SoftGreenBg
import com.example.ui.theme.SoftGreenBorder
import com.example.ui.theme.SoftGreenText
import com.example.ui.theme.SoftRedBorder
import com.example.ui.theme.SoftRedBg
import com.example.ui.theme.SoftRedText
import com.example.ui.theme.SoftSkyBlue

@OptIn(UnstableApi::class)
@Composable
fun ProcessingScreen(
    uiState: StudioUiState,
    onBackClick: () -> Unit,
    onRetryClick: () -> Unit,
    onOpenSettingsClick: () -> Unit,
    onDownloadVideoClick: () -> Unit,
    onAssignCharacterVoice: (speaker: String, voiceId: String) -> Unit = { _, _ -> },
    onUpdateSegmentText: (index: Int, newText: String) -> Unit = { _, _ -> },
    onAssignSegmentVoice: (index: Int, voiceId: String) -> Unit = { _, _ -> },
    onRegenerateSegment: (index: Int) -> Unit = {},
    onPlaySegmentAudio: (index: Int) -> Unit = {},
    onStopAudio: () -> Unit = {},
    onRerenderEditedVideo: () -> Unit = {}
) {
    BackHandler {
        onBackClick()
    }

    val animatedProgress by animateFloatAsState(
        targetValue = (uiState.overallPercent / 100f).coerceIn(0f, 1f),
        label = "overall_progress"
    )
    val currentActiveStep = uiState.steps.firstOrNull { it.status == StepStatus.IN_PROGRESS }
        ?: uiState.steps.firstOrNull { it.status == StepStatus.FAILED }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = PureWhite,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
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
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onBackClick,
                            modifier = Modifier.testTag("processing_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back to Editor",
                                tint = DarkNavy
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Processing & Export",
                            style = MaterialTheme.typography.titleLarge,
                            color = DarkNavy,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    HorizontalDivider(color = CardBorderBlue, thickness = 1.dp)
                }
            }
        },
        bottomBar = {
            if (uiState.renderOutput != null) {
                Surface(
                    color = PureWhite,
                    shadowElevation = 6.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                    ) {
                        HorizontalDivider(color = CardBorderBlue, thickness = 1.dp)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Button(
                                onClick = onDownloadVideoClick,
                                enabled = !uiState.isDownloadingToGallery,
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SoftGreen,
                                    contentColor = PureWhite
                                ),
                                modifier = Modifier
                                    .widthIn(max = 600.dp)
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("video_download_button")
                            ) {
                                if (uiState.isDownloadingToGallery) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = PureWhite
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text("Gallery ထဲသိမ်းဆည်းနေသည်...", style = MaterialTheme.typography.labelLarge)
                                } else {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Video Download (${formatFullSec(uiState.renderOutput.durationMs)})",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(PureWhite)
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Overall Progress Summary Card
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = SoftSkyBlue,
                    border = BorderStroke(1.dp, CardBorderBlue),
                    shadowElevation = 2.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = when {
                                        uiState.renderOutput != null -> "Render ပြီးစီးပါပြီ (720×1280 MP4)"
                                        uiState.processingError != null -> "လုပ်ငန်းစဉ် ရပ်တန့်နေပါသည်"
                                        currentActiveStep != null -> "လက်ရှိအဆင့် • ${currentActiveStep.type.title}"
                                        else -> "Nara Mini V1 ဖြင့် ပြင်ဆင်နေသည်"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = DarkNavy,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (currentActiveStep != null && currentActiveStep.detail.isNotBlank()) {
                                    Text(
                                        text = currentActiveStep.detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MutedGray,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "${uiState.overallPercent}%",
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontFamily = JetBrainsMonoFamily
                                ),
                                color = if (uiState.renderOutput != null) SoftGreenText else SoftBlue,
                                modifier = Modifier.testTag("overall_percent_text")
                            )
                        }

                        LinearProgressIndicator(
                            progress = { animatedProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(99.dp))
                                .testTag("overall_progress_bar"),
                            color = if (uiState.renderOutput != null) SoftGreen else SoftBlue,
                            trackColor = LightBlue
                        )
                    }
                }

                // 7 Premium Pipeline Step Cards
                uiState.steps.forEachIndexed { idx, step ->
                    StepStatusCard(index = idx + 1, step = step)
                }

                // Character Dialogue Editor Card
                if (uiState.timedSegments.isNotEmpty()) {
                    DialogueVoiceEditorSection(
                        segments = uiState.timedSegments,
                        characterVoices = uiState.characterVoices,
                        availableVoiceIds = uiState.naraDiagnostics.availableVoices.ifEmpty {
                            NaraVoice.entries.map { it.voiceId }
                        },
                        playingSegmentIndex = uiState.playingSegmentIndex,
                        isProcessing = uiState.isProcessing,
                        hasPendingEdits = uiState.hasPendingDialogueEdits,
                        onAssignCharacterVoice = onAssignCharacterVoice,
                        onUpdateSegmentText = onUpdateSegmentText,
                        onAssignSegmentVoice = onAssignSegmentVoice,
                        onRegenerateSegment = onRegenerateSegment,
                        onPlaySegmentAudio = onPlaySegmentAudio,
                        onStopAudio = onStopAudio,
                        onRerenderEditedVideo = onRerenderEditedVideo
                    )
                }

                // Error Banner with Retry / Key Check
                uiState.processingError?.let { err ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = SoftRedBg,
                        border = BorderStroke(1.dp, SoftRedBorder),
                        shadowElevation = 2.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodyMedium,
                                color = SoftRedText
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = onRetryClick,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = SoftBlue,
                                        contentColor = PureWhite
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("ပြန်စမ်းရန်", style = MaterialTheme.typography.labelLarge)
                                }
                                OutlinedButton(
                                    onClick = onOpenSettingsClick,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, SoftRedBorder),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = PureWhite,
                                        contentColor = DarkNavy
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Key, contentDescription = null, tint = SoftBlue, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Key စစ်ရန်", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }

                // Gallery Export Result Message
                uiState.galleryMessage?.let { msg ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = SoftGreenBg,
                        border = BorderStroke(1.dp, SoftGreenBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.Verified, contentDescription = null, tint = SoftGreenText)
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodyMedium,
                                color = SoftGreenText,
                                modifier = Modifier.testTag("gallery_saved_message")
                            )
                        }
                    }
                }

                // Final 9:16 Rendered Video Player
                uiState.renderOutput?.let { output ->
                    RenderedResultPlayerCard(
                        fileUri = Uri.fromFile(output.outputFile),
                        durationMs = output.durationMs,
                        fileSizeBytes = output.fileSizeBytes
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun StepStatusCard(index: Int, step: ProcessStepState) {
    val (bgColor, borderColor, titleColor) = when (step.status) {
        StepStatus.PENDING -> Triple(PendingBgGray, LightBorderGray, MutedGray)
        StepStatus.IN_PROGRESS -> Triple(SoftSkyBlue, SoftBlue, SoftBlue)
        StepStatus.COMPLETED -> Triple(SoftGreenBg, SoftGreenBorder, SoftGreenText)
        StepStatus.FAILED -> Triple(SoftRedBg, SoftRedBorder, SoftRedText)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (step.status == StepStatus.PENDING) PureWhite else bgColor,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = if (step.status == StepStatus.IN_PROGRESS) 3.dp else 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("step_card_${step.type.name}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$index. ${step.type.title}",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (step.status == StepStatus.PENDING) DarkNavy else titleColor
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = step.detail.ifBlank { step.type.burmeseHint },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (step.status == StepStatus.FAILED) SoftRedText else MutedGray
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            when (step.status) {
                StepStatus.COMPLETED -> {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "${step.type.title} completed",
                        tint = SoftGreenText,
                        modifier = Modifier
                            .size(24.dp)
                            .testTag("step_check_${step.type.name}")
                    )
                }
                StepStatus.IN_PROGRESS -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.5.dp,
                        color = SoftBlue
                    )
                }
                StepStatus.FAILED -> {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = "${step.type.title} failed",
                        tint = SoftRedText,
                        modifier = Modifier.size(24.dp)
                    )
                }
                StepStatus.PENDING -> {
                    Icon(
                        imageVector = Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = "${step.type.title} pending",
                        tint = PendingIconGray,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DialogueVoiceEditorSection(
    segments: List<TimedSegment>,
    characterVoices: Map<String, String>,
    availableVoiceIds: List<String>,
    playingSegmentIndex: Int?,
    isProcessing: Boolean,
    hasPendingEdits: Boolean,
    onAssignCharacterVoice: (String, String) -> Unit,
    onUpdateSegmentText: (Int, String) -> Unit,
    onAssignSegmentVoice: (Int, String) -> Unit,
    onRegenerateSegment: (Int) -> Unit,
    onPlaySegmentAudio: (Int) -> Unit,
    onStopAudio: () -> Unit,
    onRerenderEditedVideo: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = PureWhite,
        border = BorderStroke(1.dp, CardBorderBlue),
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dialogue_voice_editor_section")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = SoftBlue, modifier = Modifier.size(20.dp))
                Column {
                    Text("Character Dialogue Editor", style = MaterialTheme.typography.titleMedium, color = DarkNavy)
                    Text(
                        text = "Character တစ်ဦးချင်းစီအတွက် Voice ရွေးပြီး မြန်မာစာသားပြင်နိုင်သည်",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedGray
                    )
                }
            }

            // Character Voice Assignment
            val speakers = segments.map { it.speaker }.distinct()
            speakers.forEach { speaker ->
                val currentVoice = characterVoices[speaker] ?: availableVoiceIds.firstOrNull() ?: "shoon"
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "$speaker Voice:",
                        style = MaterialTheme.typography.titleSmall,
                        color = SoftBlue
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        availableVoiceIds.forEach { voiceId ->
                            val isSelected = currentVoice == voiceId
                            FilterChip(
                                selected = isSelected,
                                enabled = !isProcessing,
                                onClick = { onAssignCharacterVoice(speaker, voiceId) },
                                label = {
                                    Text(
                                        text = voiceId,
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
                                    enabled = !isProcessing,
                                    selected = isSelected,
                                    borderColor = LightBorderGray,
                                    selectedBorderColor = SoftBlue
                                ),
                                modifier = Modifier.testTag("char_voice_${speaker}_$voiceId")
                            )
                        }
                    }
                }
            }

            // Dialogue Lines
            segments.forEach { seg ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SoftSkyBlue,
                    border = BorderStroke(1.dp, CardBorderBlue)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${seg.speaker} • ${formatWindow(seg.startMs, seg.endMs)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = SoftBlue
                            )
                            Text(
                                text = buildString {
                                    append(seg.ttsStatus.label)
                                    if (seg.ttsDurationMs > 0L) {
                                        append(" (${String.format("%.1fs", seg.ttsDurationMs / 1000.0)})")
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = when (seg.ttsStatus) {
                                    DialogueTtsStatus.READY -> SoftGreenText
                                    DialogueTtsStatus.FAILED -> SoftRedText
                                    DialogueTtsStatus.GENERATING -> SoftBlue
                                    DialogueTtsStatus.PENDING -> MutedGray
                                },
                                modifier = Modifier.testTag("dialogue_status_${seg.index}")
                            )
                        }

                        OutlinedTextField(
                            value = seg.burmeseText,
                            onValueChange = { onUpdateSegmentText(seg.index, it) },
                            label = { Text("Myanmar Translation") },
                            enabled = !isProcessing,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = NotoSansMyanmarFamily),
                            shape = RoundedCornerShape(12.dp),
                            colors = lightFieldColors(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dialogue_text_${seg.index}")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                availableVoiceIds.take(4).forEach { vId ->
                                    val isSegSelected = seg.assignedVoiceId == vId
                                    FilterChip(
                                        selected = isSegSelected,
                                        enabled = !isProcessing,
                                        onClick = { onAssignSegmentVoice(seg.index, vId) },
                                        label = {
                                            Text(
                                                text = vId,
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = LightBlue,
                                            selectedLabelColor = DarkNavy,
                                            containerColor = PureWhite,
                                            labelColor = MutedGray
                                        )
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                if (seg.ttsAudioPath != null) {
                                    val isPlaying = playingSegmentIndex == seg.index
                                    IconButton(
                                        onClick = {
                                            if (isPlaying) onStopAudio() else onPlaySegmentAudio(seg.index)
                                        },
                                        modifier = Modifier.testTag("dialogue_play_${seg.index}")
                                    ) {
                                        Icon(
                                            imageVector = if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                            contentDescription = if (isPlaying) "Stop" else "Play Dialogue",
                                            tint = SoftBlue
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onRegenerateSegment(seg.index) },
                                    enabled = !isProcessing && seg.ttsStatus != DialogueTtsStatus.GENERATING,
                                    modifier = Modifier.testTag("dialogue_regen_${seg.index}")
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "Regenerate Voice", tint = SoftBlue)
                                }
                            }
                        }
                    }
                }
            }

            if (hasPendingEdits && !isProcessing) {
                Button(
                    onClick = onRerenderEditedVideo,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SoftBlue,
                        contentColor = PureWhite
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("rerender_edited_video_button")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "ပြင်ဆင်ထားသော Dialogue များဖြင့် 720×1280 MP4 ပြန်ထုတ်ရန်",
                        style = MaterialTheme.typography.bodySmall,
                        color = PureWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun RenderedResultPlayerCard(
    fileUri: Uri,
    durationMs: Long,
    fileSizeBytes: Long
) {
    val context = LocalContext.current
    val player = remember(fileUri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(fileUri))
            repeatMode = Player.REPEAT_MODE_ONE
            prepare()
        }
    }
    DisposableEffect(player) {
        onDispose { player.release() }
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = SoftSkyBlue,
        border = BorderStroke(1.dp, SoftGreenBorder),
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Final 9:16 (720×1280) Video", style = MaterialTheme.typography.titleMedium, color = DarkNavy)
                Text(
                    text = "${formatFullSec(durationMs)} • ${String.format("%.1f MB", fileSizeBytes / (1024.0 * 1024.0))}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = SoftGreenText
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth(0.56f)
                    .aspectRatio(9f / 16f)
                    .clip(RoundedCornerShape(16.dp))
            ) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            this.player = player
                            useController = true
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

private fun formatWindow(startMs: Long, endMs: Long): String {
    return String.format("%.1fs–%.1fs", startMs / 1000.0, endMs / 1000.0)
}

private fun formatFullSec(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return if (min > 0) String.format("%d:%02d (%ds)", min, sec, totalSec) else "${totalSec}s"
}
