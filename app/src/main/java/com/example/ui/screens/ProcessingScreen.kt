package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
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
import com.example.ui.theme.CoralError
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.JetBrainsMonoFamily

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

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            @kotlin.OptIn(ExperimentalMaterial3Api::class)
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBackClick,
                        modifier = Modifier.testTag("processing_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to Editor"
                        )
                    }
                },
                title = {
                    Text(
                        text = "Processing & Export",
                        style = MaterialTheme.typography.titleLarge
                    )
                }
            )
        },
        bottomBar = {
            if (uiState.renderOutput != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Button(
                            onClick = onDownloadVideoClick,
                            enabled = !uiState.isDownloadingToGallery,
                            modifier = Modifier
                                .widthIn(max = 600.dp)
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("video_download_button"),
                            shape = MaterialTheme.shapes.medium,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldSuccess,
                                contentColor = Color(0xFF052E16)
                            )
                        ) {
                            if (uiState.isDownloadingToGallery) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = Color(0xFF052E16)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("Gallery ထဲသိမ်းဆည်းနေသည်...", fontWeight = FontWeight.Bold)
                            } else {
                                Icon(Icons.Rounded.Download, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Video Download (${formatFullSec(uiState.renderOutput.durationMs)})",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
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
                .padding(innerPadding)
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
                // Real-time Progress Bar + % Card
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = when {
                                    uiState.renderOutput != null -> "Render ပြီးစီးပါပြီ (720×1280 MP4)"
                                    uiState.processingError != null -> "လုပ်ငန်းစဉ် ရပ်တန့်နေပါသည်"
                                    else -> "Nara Mini V1 ဖြင့် အသံသွင်း & Render လုပ်နေသည်"
                                },
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "${uiState.overallPercent}%",
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontFamily = JetBrainsMonoFamily
                                ),
                                color = if (uiState.renderOutput != null) EmeraldSuccess else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag("overall_percent_text")
                            )
                        }

                        LinearProgressIndicator(
                            progress = { animatedProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(99.dp))
                                .testTag("overall_progress_bar"),
                            color = if (uiState.renderOutput != null) EmeraldSuccess else MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surface
                        )
                    }
                }

                // 7 Pipeline Step Cards
                uiState.steps.forEach { step ->
                    StepStatusCard(step = step)
                }

                // PART 4: Character Voice Assignment & Dialogue Editor Card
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

                // Error Banner with Retry / Settings
                uiState.processingError?.let { err ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = CoralError.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, CoralError)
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
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = onRetryClick,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("ပြန်စမ်းရန်")
                                }
                                OutlinedButton(
                                    onClick = onOpenSettingsClick,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Key စစ်ရန်")
                                }
                            }
                        }
                    }
                }

                // Gallery Export Result Message
                uiState.galleryMessage?.let { msg ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = EmeraldSuccess.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, EmeraldSuccess)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.Verified, contentDescription = null, tint = EmeraldSuccess)
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.testTag("gallery_saved_message")
                            )
                        }
                    }
                }

                // Completed Full-Length 9:16 (720x1280) Video Result Player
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
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dialogue_voice_editor_section")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column {
                    Text("Character Dialogue Editor (Nara Mini V1)", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Character တစ်ဦးချင်းစီအတွက် Voice ရွေးပြီး စာသားပြင်ဆင်နိုင်ပါသည်",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        availableVoiceIds.forEach { voiceId ->
                            FilterChip(
                                selected = currentVoice == voiceId,
                                enabled = !isProcessing,
                                onClick = { onAssignCharacterVoice(speaker, voiceId) },
                                label = { Text(voiceId, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("char_voice_${speaker}_$voiceId")
                            )
                        }
                    }
                }
            }

            // Dialogue Lines
            segments.forEach { seg ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${seg.speaker} • ${formatWindow(seg.startMs, seg.endMs)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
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
                                    DialogueTtsStatus.READY -> EmeraldSuccess
                                    DialogueTtsStatus.FAILED -> CoralError
                                    DialogueTtsStatus.GENERATING -> MaterialTheme.colorScheme.primary
                                    DialogueTtsStatus.PENDING -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.testTag("dialogue_status_${seg.index}")
                            )
                        }

                        OutlinedTextField(
                            value = seg.burmeseText,
                            onValueChange = { onUpdateSegmentText(seg.index, it) },
                            label = { Text("Myanmar Translation") },
                            enabled = !isProcessing,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dialogue_text_${seg.index}")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                availableVoiceIds.take(4).forEach { vId ->
                                    FilterChip(
                                        selected = seg.assignedVoiceId == vId,
                                        enabled = !isProcessing,
                                        onClick = { onAssignSegmentVoice(seg.index, vId) },
                                        label = { Text(vId, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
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
                                            contentDescription = if (isPlaying) "Stop" else "Play Dialogue"
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onRegenerateSegment(seg.index) },
                                    enabled = !isProcessing && seg.ttsStatus != DialogueTtsStatus.GENERATING,
                                    modifier = Modifier.testTag("dialogue_regen_${seg.index}")
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "Regenerate Voice")
                                }
                            }
                        }
                    }
                }
            }

            if (hasPendingEdits && !isProcessing) {
                Button(
                    onClick = onRerenderEditedVideo,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rerender_edited_video_button")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("ပြင်ဆင်ထားသော Dialogue များဖြင့် 720×1280 MP4 ပြန်ထုတ်ရန်")
                }
            }
        }
    }
}

@Composable
private fun StepStatusCard(step: ProcessStepState) {
    val borderColor = when (step.status) {
        StepStatus.COMPLETED -> EmeraldSuccess.copy(alpha = 0.7f)
        StepStatus.IN_PROGRESS -> MaterialTheme.colorScheme.primary
        StepStatus.FAILED -> CoralError
        StepStatus.PENDING -> MaterialTheme.colorScheme.outline
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, borderColor),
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
                    text = step.type.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = when (step.status) {
                        StepStatus.COMPLETED -> EmeraldSuccess
                        StepStatus.IN_PROGRESS -> MaterialTheme.colorScheme.primary
                        StepStatus.FAILED -> CoralError
                        StepStatus.PENDING -> MaterialTheme.colorScheme.onSurface
                    }
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = step.detail.ifBlank { step.type.burmeseHint },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            when (step.status) {
                StepStatus.COMPLETED -> {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "${step.type.title} completed",
                        tint = EmeraldSuccess,
                        modifier = Modifier
                            .size(26.dp)
                            .testTag("step_check_${step.type.name}")
                    )
                }
                StepStatus.IN_PROGRESS -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.5.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                StepStatus.FAILED -> {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = "${step.type.title} failed",
                        tint = CoralError,
                        modifier = Modifier.size(26.dp)
                    )
                }
                StepStatus.PENDING -> {
                    Icon(
                        imageVector = Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = "${step.type.title} pending",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.size(24.dp)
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
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.7f))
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
                Text("Final 9:16 (720×1280) Video", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "${formatFullSec(durationMs)} • ${String.format("%.1f MB", fileSizeBytes / (1024.0 * 1024.0))}",
                    style = MaterialTheme.typography.labelMedium,
                    color = EmeraldSuccess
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
