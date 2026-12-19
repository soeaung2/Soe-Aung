package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.RECAP_PLAYBACK_SPEED
import com.example.ui.StudioUiState
import com.example.ui.components.lightFieldColors
import com.example.ui.theme.CardBorderBlue
import com.example.ui.theme.DarkNavy
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LightBlue
import com.example.ui.theme.MutedGray
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SoftBlue
import com.example.ui.theme.SoftGreen
import com.example.ui.theme.SoftGreenBg
import com.example.ui.theme.SoftGreenBorder
import com.example.ui.theme.SoftGreenText
import com.example.ui.theme.SoftSkyBlue
import java.io.File

@OptIn(UnstableApi::class)
@Composable
fun ResultScreen(
    uiState: StudioUiState,
    onBackToEditor: () -> Unit,
    onDownloadVideoClick: () -> Unit,
    onUpdateThumbnailCaption: (String) -> Unit,
    onDownloadThumbnailClick: () -> Unit,
    onUpdateHashtags: (String) -> Unit
) {
    BackHandler {
        onBackToEditor()
    }

    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    var hashtagsCopied by remember { mutableStateOf(false) }
    var showThumbnailEditor by remember { mutableStateOf(false) }
    var showHashtagsEditor by remember { mutableStateOf(false) }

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
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onBackToEditor,
                                modifier = Modifier.testTag("result_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back to Editor",
                                    tint = DarkNavy
                                )
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            Column {
                                Text(
                                    text = "Recap Ready",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = DarkNavy,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("result_screen_title")
                                )
                                Text(
                                    text = "Ready to download & share",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedGray,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = SoftGreenBg,
                            border = BorderStroke(1.dp, SoftGreenBorder),
                            modifier = Modifier.padding(end = 8.dp)
                        ) {
                            Text(
                                text = "100% Done ✓",
                                style = MaterialTheme.typography.labelSmall,
                                color = SoftGreenText,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                    HorizontalDivider(color = CardBorderBlue, thickness = 1.dp)
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(PureWhite)
                .padding(innerPadding)
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. Rendered 9:16 Video Card + Video Download
                uiState.renderOutput?.let { output ->
                    ResultVideoPlayerCard(
                        fileUri = Uri.fromFile(output.outputFile),
                        durationMs = output.durationMs,
                        fileSizeBytes = output.fileSizeBytes,
                        isDownloading = uiState.isDownloadingToGallery,
                        galleryMessage = uiState.galleryMessage,
                        onDownloadClick = onDownloadVideoClick
                    )
                }

                // 2. AI-Generated 9:16 Story Thumbnail Card (Top-Center Editable Caption + Download)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = PureWhite,
                    border = BorderStroke(1.dp, CardBorderBlue),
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.Image, contentDescription = null, tint = SoftBlue, modifier = Modifier.size(18.dp))
                                Text("Thumbnail (9:16)", style = MaterialTheme.typography.titleMedium, color = DarkNavy)
                            }
                            OutlinedButton(
                                onClick = { showThumbnailEditor = !showThumbnailEditor },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, CardBorderBlue),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("thumbnail_edit_toggle")
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = null, tint = SoftBlue, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (showThumbnailEditor) "ပိတ်ရန်" else "ပြင်ရန်",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = DarkNavy
                                )
                            }
                        }

                        val thumbFile = uiState.thumbnailFilePath?.let { File(it) }
                        if (thumbFile != null && thumbFile.exists()) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF0A101A),
                                border = BorderStroke(1.dp, CardBorderBlue),
                                modifier = Modifier
                                    .fillMaxWidth(0.54f)
                                    .aspectRatio(9f / 16f)
                            ) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(thumbFile)
                                        .memoryCacheKey("thumb_${uiState.thumbnailVersion}")
                                        .diskCacheKey("thumb_${uiState.thumbnailVersion}")
                                        .build(),
                                    contentDescription = "Generated 9:16 Story Thumbnail",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .testTag("thumbnail_preview_image")
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.54f)
                                    .aspectRatio(9f / 16f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(SoftSkyBlue),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = SoftBlue)
                                    Text("Thumbnail ပြင်ဆင်နေသည်...", style = MaterialTheme.typography.bodySmall, color = MutedGray)
                                }
                            }
                        }

                        AnimatedVisibility(visible = showThumbnailEditor) {
                            OutlinedTextField(
                                value = uiState.thumbnailCaption,
                                onValueChange = onUpdateThumbnailCaption,
                                label = { Text("Thumbnail Caption (ပုံထိပ်အလယ်)") },
                                placeholder = { Text("ဇာတ်လမ်းခေါင်းစဉ် ရေးပါ...") },
                                minLines = 2,
                                maxLines = 3,
                                textStyle = MaterialTheme.typography.bodyLarge,
                                shape = RoundedCornerShape(14.dp),
                                colors = lightFieldColors(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("thumbnail_caption_input")
                            )
                        }

                        uiState.thumbnailMessage?.let { msg ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = SoftGreenBg,
                                border = BorderStroke(1.dp, SoftGreenBorder)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Rounded.Verified, contentDescription = null, tint = SoftGreenText, modifier = Modifier.size(16.dp))
                                    Text(
                                        text = msg,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SoftGreenText,
                                        modifier = Modifier.testTag("thumbnail_saved_message")
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = onDownloadThumbnailClick,
                            enabled = !uiState.isDownloadingThumbnail && thumbFile?.exists() == true,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SoftBlue,
                                contentColor = PureWhite
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("thumbnail_download_button")
                        ) {
                            if (uiState.isDownloadingThumbnail) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = PureWhite)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Saving Thumbnail...", style = MaterialTheme.typography.labelLarge)
                            } else {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Thumbnail Download (9:16)", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }

                // 3. AI Story TikTok Hashtags Card + Copy All
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = SoftSkyBlue,
                    border = BorderStroke(1.dp, CardBorderBlue),
                    shadowElevation = 2.dp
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
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.Tag, contentDescription = null, tint = SoftBlue, modifier = Modifier.size(18.dp))
                                Text("TikTok Hashtags", style = MaterialTheme.typography.titleMedium, color = DarkNavy)
                            }
                            OutlinedButton(
                                onClick = { showHashtagsEditor = !showHashtagsEditor },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, CardBorderBlue),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("hashtags_edit_toggle")
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = null, tint = SoftBlue, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (showHashtagsEditor) "ပိတ်ရန်" else "ကြည့်/ပြင်ရန်",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = DarkNavy
                                )
                            }
                        }

                        AnimatedVisibility(visible = showHashtagsEditor) {
                            OutlinedTextField(
                                value = uiState.hashtagsText,
                                onValueChange = {
                                    hashtagsCopied = false
                                    onUpdateHashtags(it)
                                },
                                label = { Text("TikTok Hashtags") },
                                minLines = 3,
                                maxLines = 5,
                                textStyle = MaterialTheme.typography.bodyMedium,
                                shape = RoundedCornerShape(14.dp),
                                colors = lightFieldColors(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("tiktok_hashtags_input")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (hashtagsCopied) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = SoftGreenBg,
                                    border = BorderStroke(1.dp, SoftGreenBorder)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = SoftGreenText, modifier = Modifier.size(14.dp))
                                        Text(
                                            text = "Copied All ✓",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SoftGreenText,
                                            modifier = Modifier.testTag("hashtags_copied_badge")
                                        )
                                    }
                                }
                            } else {
                                Spacer(modifier = Modifier.width(4.dp))
                            }

                            Button(
                                onClick = {
                                    clipboardManager.setText(AnnotatedString(uiState.hashtagsText.trim()))
                                    hashtagsCopied = true
                                },
                                enabled = uiState.hashtagsText.isNotBlank(),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SoftBlue,
                                    contentColor = PureWhite
                                ),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("copy_hashtags_button")
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Copy All", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }

                // 4. Create Another Recap Action
                OutlinedButton(
                    onClick = onBackToEditor,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, CardBorderBlue),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("new_project_button")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, tint = SoftBlue, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("နောက်ထပ် Video အသစ်ပြုလုပ်ရန်", style = MaterialTheme.typography.labelLarge, color = DarkNavy)
                }

                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun ResultVideoPlayerCard(
    fileUri: Uri,
    durationMs: Long,
    fileSizeBytes: Long,
    isDownloading: Boolean,
    galleryMessage: String?,
    onDownloadClick: () -> Unit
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
        shape = RoundedCornerShape(16.dp),
        color = SoftSkyBlue,
        border = BorderStroke(1.dp, CardBorderBlue),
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
                Text("Render Video (9:16)", style = MaterialTheme.typography.titleMedium, color = DarkNavy)
                Surface(shape = RoundedCornerShape(99.dp), color = LightBlue) {
                    Text(
                        text = if (kotlin.math.abs(RECAP_PLAYBACK_SPEED - 1.0f) > 0.01f) {
                            "${RECAP_PLAYBACK_SPEED}x • ${formatResultSec(durationMs)} • ${String.format("%.1f MB", fileSizeBytes / (1024.0 * 1024.0))}"
                        } else {
                            "720×1280 • ${formatResultSec(durationMs)} • ${String.format("%.1f MB", fileSizeBytes / (1024.0 * 1024.0))}"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = DarkNavy,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth(0.54f)
                    .aspectRatio(9f / 16f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF0B1018))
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

            galleryMessage?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SoftGreenBg,
                    border = BorderStroke(1.dp, SoftGreenBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Verified, contentDescription = null, tint = SoftGreenText, modifier = Modifier.size(16.dp))
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = SoftGreenText,
                            modifier = Modifier.testTag("gallery_saved_message")
                        )
                    }
                }
            }

            Button(
                onClick = onDownloadClick,
                enabled = !isDownloading,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SoftGreen,
                    contentColor = PureWhite
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("video_download_button")
            ) {
                if (isDownloading) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = PureWhite)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Gallery ထဲသိမ်းဆည်းနေသည်...", style = MaterialTheme.typography.labelLarge)
                } else {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Video Download (${formatResultSec(durationMs)})",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

private fun formatResultSec(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return if (min > 0) String.format("%d:%02d (%ds)", min, sec, totalSec) else "${totalSec}s"
}
