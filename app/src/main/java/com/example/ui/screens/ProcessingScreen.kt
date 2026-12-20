package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.example.data.ProcessStepState
import com.example.data.StepStatus
import com.example.ui.StudioUiState
import com.example.ui.theme.CardBorderBlue
import com.example.ui.theme.DarkNavy
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LightBlue
import com.example.ui.theme.LightBorderGray
import com.example.ui.theme.MutedGray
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
    var showStepDetails by remember { mutableStateOf(false) }
    val currentActiveStep = uiState.steps.firstOrNull { it.status == StepStatus.IN_PROGRESS }
        ?: uiState.steps.firstOrNull { it.status == StepStatus.FAILED }
    val completedStepsCount = uiState.steps.count { it.status == StepStatus.COMPLETED }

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
                                        uiState.renderOutput != null -> "ဗီဒီယို အဆင်သင့်ဖြစ်ပါပြီ"
                                        uiState.processingError != null -> "လုပ်ငန်းစဉ် ရပ်တန့်နေပါသည်"
                                        currentActiveStep != null -> friendlyStepHeadline(currentActiveStep.type)
                                        else -> "ဗီဒီယိုကို ပြင်ဆင်နေပါသည်"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = DarkNavy,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = when {
                                        uiState.renderOutput != null -> "အဆင့်အားလုံး နောက်ကွယ်မှ အောင်မြင်စွာ ပြီးစီးပါပြီ"
                                        uiState.processingError != null -> "အောက်ပါ အကြောင်းပြချက်ကို စစ်ဆေးပြီး ပြန်စမ်းပါ"
                                        currentActiveStep != null && currentActiveStep.detail.isNotBlank() -> currentActiveStep.detail
                                        else -> "နောက်ကွယ်မှ အလိုအလျောက် လုပ်ဆောင်နေပါသည် ($completedStepsCount/${uiState.steps.size})"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedGray,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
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

                // Collapsed-by-default toggle for technical background steps
                Surface(
                    onClick = { showStepDetails = !showStepDetails },
                    shape = RoundedCornerShape(14.dp),
                    color = PureWhite,
                    border = BorderStroke(1.dp, CardBorderBlue),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("processing_details_toggle")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = SoftBlue,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (showStepDetails) "အသေးစိတ် ဖျောက်ရန်" else "အသေးစိတ်ကြည့်ရန် ($completedStepsCount/${uiState.steps.size})",
                                style = MaterialTheme.typography.labelLarge,
                                color = DarkNavy
                            )
                        }
                        Icon(
                            imageVector = if (showStepDetails) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (showStepDetails) "Hide details" else "Show details",
                            tint = MutedGray
                        )
                    }
                }

                // 7 Background Pipeline Step Cards (Hidden by default so main processing screen stays clean)
                AnimatedVisibility(visible = showStepDetails) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        uiState.steps.forEachIndexed { idx, step ->
                            StepStatusCard(index = idx + 1, step = step)
                        }
                    }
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
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

private fun friendlyStepHeadline(type: com.example.data.ProcessStepType): String {
    return when (type) {
        com.example.data.ProcessStepType.UPLOAD -> "ဗီဒီယို ပြင်ဆင်နေပါသည်"
        com.example.data.ProcessStepType.EXTRACT_AUDIO -> "အသံပိုင်းဆိုင်ရာ ပြင်ဆင်နေပါသည်"
        com.example.data.ProcessStepType.TRANSCRIBE -> "စကားပြောစာသားများ ဖတ်ရှုနေပါသည်"
        com.example.data.ProcessStepType.TRANSLATE -> "မြန်မာဘာသာသို့ ပြန်ဆိုနေပါသည်"
        com.example.data.ProcessStepType.TIMELINE_CAPTION -> "မြန်မာအသံသွင်းနေပါသည်"
        com.example.data.ProcessStepType.SUBTITLES -> "စာတန်းထိုးများ ချိန်ကိုက်နေပါသည်"
        com.example.data.ProcessStepType.RENDER_VIDEO -> "ဗီဒီယို အပြီးသတ် ထုတ်လုပ်နေပါသည်"
    }
}

private fun formatFullSec(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return if (min > 0) String.format("%d:%02d (%ds)", min, sec, totalSec) else "${totalSec}s"
}
