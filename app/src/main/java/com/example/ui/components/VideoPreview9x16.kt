package com.example.ui.components

import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.BlurMaskConfig
import com.example.data.BrandingConfig
import com.example.data.EditorBottomTab
import com.example.data.SubtitleStyleConfig
import com.example.ui.theme.CardBorderBlue
import com.example.ui.theme.DarkNavy
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LightBlue
import com.example.ui.theme.MutedGray
import com.example.ui.theme.NotoSansMyanmarFamily
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SoftBlue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
@Composable
fun VideoPreview9x16(
    videoUri: Uri?,
    videoDurationMs: Long,
    subtitleStyle: SubtitleStyleConfig,
    blurMask: BlurMaskConfig,
    branding: BrandingConfig,
    activeBottomTab: EditorBottomTab,
    highlightBlurFrame: Boolean = false,
    isExpanded: Boolean = false,
    onToggleExpand: () -> Unit = {},
    onPickVideoClick: () -> Unit,
    onMoveLogoDelta: (Float, Float) -> Unit = { _, _ -> },
    onMoveWatermarkDelta: (Float, Float) -> Unit,
    maxPreviewHeight: Dp = 320.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isPlaying by remember { mutableStateOf(false) }
    var currentPosMs by remember { mutableLongStateOf(0L) }
    var videoAspectRatio by remember(videoUri) { mutableFloatStateOf(9f / 16f) }

    LaunchedEffect(videoUri) {
        if (videoUri != null) {
            val detected = withContext(Dispatchers.IO) {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, videoUri)
                    val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toFloatOrNull() ?: 0f
                    val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toFloatOrNull() ?: 0f
                    val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                    if (w > 0f && h > 0f) {
                        val (effW, effH) = if (rot == 90 || rot == 270) h to w else w to h
                        (effW / effH).coerceIn(0.35f, 2.4f)
                    } else null
                } catch (_: Throwable) {
                    null
                } finally {
                    runCatching { retriever.release() }
                }
            }
            if (detected != null) {
                videoAspectRatio = detected
            }
        }
    }

    val exoPlayer = remember(videoUri) {
        if (videoUri != null) {
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(videoUri))
                repeatMode = Player.REPEAT_MODE_ALL
                prepare()
            }
        } else null
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    val par = if (videoSize.pixelWidthHeightRatio > 0f) videoSize.pixelWidthHeightRatio else 1f
                    val ratio = ((videoSize.width.toFloat() * par) / videoSize.height.toFloat()).coerceIn(0.35f, 2.4f)
                    if (abs(ratio - videoAspectRatio) > 0.01f) {
                        videoAspectRatio = ratio
                    }
                }
            }
        }
        exoPlayer?.addListener(listener)
        onDispose {
            exoPlayer?.removeListener(listener)
            exoPlayer?.release()
        }
    }

    LaunchedEffect(exoPlayer, isPlaying) {
        while (exoPlayer != null && isPlaying) {
            currentPosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            delay(200L)
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (videoUri == null || exoPlayer == null) {
            // Minimal compact button before a video is chosen; full native-ratio preview appears only after upload.
            Button(
                onClick = onPickVideoClick,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, CardBorderBlue),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = LightBlue,
                    contentColor = DarkNavy
                ),
                elevation = ButtonDefaults.buttonElevation(
                    defaultElevation = 1.dp,
                    pressedElevation = 0.dp
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("upload_video_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.UploadFile,
                    contentDescription = "Upload Video",
                    tint = SoftBlue,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Upload Video",
                    style = MaterialTheme.typography.labelLarge,
                    color = DarkNavy,
                    maxLines = 1
                )
            }
        } else {
            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                val clampedRatio = videoAspectRatio.coerceIn(0.35f, 2.4f)
                val targetW = (maxPreviewHeight * clampedRatio).coerceAtMost(maxWidth)
                val targetH = (targetW / clampedRatio).coerceAtMost(maxPreviewHeight)

                Surface(
                    modifier = Modifier.size(width = targetW, height = targetH),
                    shape = RoundedCornerShape(14.dp),
                    color = Color.Black,
                    shadowElevation = 2.dp
                ) {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val density = LocalDensity.current
                        val widthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
                        val heightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

                        // 1. Original-Aspect Video Layer (zero side boxes)
                        AndroidView(
                            factory = { ctx ->
                                PlayerView(ctx).apply {
                                    player = exoPlayer
                                    useController = false
                                    setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                }
                            },
                            update = { view ->
                                if (view.player !== exoPlayer) {
                                    view.player = exoPlayer
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )

                        // 2. Dark Smoked Translucent Frosted Original-Subtitle Blur Mask ("အနက်အကြည် မှုန်ဝါးဝါးလေး")
                        if (blurMask.enabled) {
                            val boxW = maxWidth * blurMask.widthFraction
                            val boxH = maxHeight * blurMask.heightFraction
                            val centerYDp = (maxHeight * blurMask.verticalPositionFraction)
                                .coerceIn(boxH / 2f, maxHeight - boxH / 2f)
                            val frostAlpha = (0.42f + blurMask.frostIntensity * 0.40f).coerceIn(0.32f, 0.80f)

                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .offset(y = centerYDp - boxH / 2f)
                                    .size(width = boxW, height = boxH)
                                    .clip(RoundedCornerShape(10.dp))
                                    .then(
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                            Modifier.blur((6f + blurMask.frostIntensity * 14f).dp)
                                        } else Modifier
                                    )
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                Color(0xFF080B10).copy(alpha = frostAlpha),
                                                Color(0xFF101620).copy(alpha = frostAlpha * 0.90f)
                                            )
                                        )
                                    )
                                    .then(
                                        if (highlightBlurFrame) {
                                            Modifier.border(
                                                width = 1.5.dp,
                                                color = SoftBlue,
                                                shape = RoundedCornerShape(10.dp)
                                            )
                                        } else Modifier
                                    )
                            )
                        }

                        // 3. Proportional Live Burmese Subtitle Preview (scales with preview width to match 720p render)
                        val sampleLine = "မင်္ဂလာပါ၊ နေ့စဉ်သုံး မြန်မာစကားနဲ့ အသံသွင်းကြည့်ရအောင်"
                        val widthScale = (maxWidth.value / 360f).coerceIn(0.32f, 1.0f)
                        val scaledSp = (subtitleStyle.fontSizeSp * widthScale * 1.12f).coerceIn(8.5f, 20f).sp
                        var subtitleBoxHeightPx by remember { mutableIntStateOf(0) }
                        val subOffsetYPx = ((heightPx * subtitleStyle.verticalPositionFraction) - subtitleBoxHeightPx / 2f)
                            .roundToInt()
                            .coerceIn(6, (heightPx - subtitleBoxHeightPx - 6f).roundToInt().coerceAtLeast(6))
                        val textStyleBase = TextStyle(
                            fontFamily = NotoSansMyanmarFamily,
                            fontWeight = if (subtitleStyle.isBold) FontWeight.Bold else FontWeight.Normal,
                            fontSize = scaledSp,
                            lineHeight = scaledSp * 1.25f,
                            textAlign = TextAlign.Center
                        )

                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .offset { IntOffset(0, subOffsetYPx) }
                                .onSizeChanged { subtitleBoxHeightPx = it.height }
                                .fillMaxWidth(0.90f),
                            contentAlignment = Alignment.Center
                        ) {
                            if (android.graphics.Color.alpha(subtitleStyle.outlineColorArgb) > 0 && subtitleStyle.outlineWidthPx > 0.5f) {
                                Text(
                                    text = sampleLine,
                                    style = textStyleBase.copy(
                                        color = Color(subtitleStyle.outlineColorArgb),
                                        drawStyle = Stroke(
                                            width = (subtitleStyle.outlineWidthPx * widthScale * 1.15f).coerceAtLeast(1.5f),
                                            join = StrokeJoin.Round
                                        )
                                    )
                                )
                            }
                            Text(
                                text = sampleLine,
                                style = textStyleBase.copy(color = Color(subtitleStyle.textColorArgb))
                            )
                        }

                        // 4. Draggable Circular User Logo (if uploaded)
                        val logoUriStr = branding.logoUriString
                        if (!logoUriStr.isNullOrBlank()) {
                            val logoSizePx = (widthPx * branding.logoSizeFraction).coerceIn(18f, widthPx * 0.35f)
                            val logoSizeDp = with(density) { logoSizePx.toDp() }
                            val logoOffsetX = ((widthPx * branding.logoXFraction) - logoSizePx / 2f)
                                .roundToInt()
                                .coerceIn(0, (widthPx - logoSizePx).roundToInt().coerceAtLeast(0))
                            val logoOffsetY = ((heightPx * branding.logoYFraction) - logoSizePx / 2f)
                                .roundToInt()
                                .coerceIn(0, (heightPx - logoSizePx).roundToInt().coerceAtLeast(0))

                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(Uri.parse(logoUriStr))
                                    .crossfade(false)
                                    .build(),
                                contentDescription = "Channel Circular Logo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .offset { IntOffset(logoOffsetX, logoOffsetY) }
                                    .size(logoSizeDp)
                                    .clip(CircleShape)
                                    .border(
                                        width = if (activeBottomTab == EditorBottomTab.WATERMARK) 1.5.dp else 1.dp,
                                        color = if (activeBottomTab == EditorBottomTab.WATERMARK) SoftBlue else PureWhite.copy(alpha = 0.8f),
                                        shape = CircleShape
                                    )
                                    .pointerInput(widthPx, heightPx) {
                                        detectDragGestures { change, dragAmount ->
                                            change.consume()
                                            onMoveLogoDelta(dragAmount.x / widthPx, dragAmount.y / heightPx)
                                        }
                                    }
                                    .testTag("draggable_circular_logo")
                            )
                        }

                        // 5. Draggable Text Watermark
                        if (branding.watermarkText.isNotBlank()) {
                            val wmOffsetX = ((widthPx * branding.watermarkXFraction) - 38f)
                                .roundToInt()
                                .coerceIn(0, (widthPx - 76f).roundToInt().coerceAtLeast(0))
                            val wmOffsetY = ((heightPx * branding.watermarkYFraction) - 14f)
                                .roundToInt()
                                .coerceIn(0, (heightPx - 28f).roundToInt().coerceAtLeast(0))

                            Box(
                                modifier = Modifier
                                    .offset { IntOffset(wmOffsetX, wmOffsetY) }
                                    .then(
                                        if (activeBottomTab == EditorBottomTab.WATERMARK) {
                                            Modifier
                                                .border(
                                                    1.dp,
                                                    SoftBlue.copy(alpha = 0.85f),
                                                    RoundedCornerShape(6.dp)
                                                )
                                                .padding(horizontal = 4.dp, vertical = 1.dp)
                                        } else Modifier
                                    )
                                    .pointerInput(widthPx, heightPx) {
                                        detectDragGestures { change, dragAmount ->
                                            change.consume()
                                            onMoveWatermarkDelta(dragAmount.x / widthPx, dragAmount.y / heightPx)
                                        }
                                    }
                                    .testTag("draggable_watermark")
                            ) {
                                Text(
                                    text = branding.watermarkText,
                                    color = Color(branding.watermarkColorArgb),
                                    fontSize = (branding.watermarkSizeSp * 0.58f).coerceIn(8f, 18f).sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.alpha(branding.watermarkAlpha)
                                )
                            }
                        }

                        // 5. Crisp Original Aspect & Duration Pill
                        val aspectBadge = when {
                            videoAspectRatio < 0.65f -> "9:16"
                            videoAspectRatio < 0.90f -> "3:4"
                            videoAspectRatio <= 1.12f -> "1:1"
                            else -> "16:9"
                        }
                        Surface(
                            color = DarkNavy.copy(alpha = 0.72f),
                            shape = RoundedCornerShape(99.dp),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                        ) {
                            Text(
                                text = "$aspectBadge • ${formatMs(videoDurationMs)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = PureWhite,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }

        // Compact Preview Controls: Play/Pause, Timeline Slider & Duration
        if (videoUri != null && exoPlayer != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = PureWhite,
                border = BorderStroke(1.dp, CardBorderBlue),
                modifier = Modifier.fillMaxWidth()
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val isCompactControls = maxWidth < 250.dp
                    val playPauseBtn: @Composable () -> Unit = {
                        IconButton(
                            onClick = {
                                if (isPlaying) {
                                    exoPlayer.pause()
                                    isPlaying = false
                                } else {
                                    exoPlayer.play()
                                    isPlaying = true
                                }
                            },
                            modifier = Modifier.testTag("preview_play_pause")
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = SoftBlue,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    val expandBtn: @Composable () -> Unit = {
                        IconButton(
                            onClick = onToggleExpand,
                            modifier = Modifier.testTag("preview_expand_toggle")
                        ) {
                            Icon(
                                imageVector = if (isExpanded) Icons.Rounded.CloseFullscreen else Icons.Rounded.OpenInFull,
                                contentDescription = if (isExpanded) "Shrink preview" else "Expand preview",
                                tint = SoftBlue,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (isCompactControls) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 2.dp, vertical = 2.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                playPauseBtn()
                                Slider(
                                    value = if (videoDurationMs > 0) (currentPosMs.toFloat() / videoDurationMs.toFloat()).coerceIn(0f, 1f) else 0f,
                                    onValueChange = { frac ->
                                        val target = (frac * videoDurationMs).toLong()
                                        currentPosMs = target
                                        exoPlayer.seekTo(target)
                                    },
                                    colors = SliderDefaults.colors(
                                        thumbColor = SoftBlue,
                                        activeTrackColor = SoftBlue,
                                        inactiveTrackColor = LightBlue
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("preview_timeline_slider")
                                )
                                expandBtn()
                            }
                            Text(
                                text = "${formatMs(currentPosMs)} / ${formatMs(videoDurationMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedGray,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 4.dp)
                                    .testTag("preview_duration_text")
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            playPauseBtn()
                            Slider(
                                value = if (videoDurationMs > 0) (currentPosMs.toFloat() / videoDurationMs.toFloat()).coerceIn(0f, 1f) else 0f,
                                onValueChange = { frac ->
                                    val target = (frac * videoDurationMs).toLong()
                                    currentPosMs = target
                                    exoPlayer.seekTo(target)
                                },
                                colors = SliderDefaults.colors(
                                    thumbColor = SoftBlue,
                                    activeTrackColor = SoftBlue,
                                    inactiveTrackColor = LightBlue
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("preview_timeline_slider")
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "${formatMs(currentPosMs)} / ${formatMs(videoDurationMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedGray,
                                modifier = Modifier
                                    .padding(end = 2.dp)
                                    .testTag("preview_duration_text")
                            )
                            expandBtn()
                        }
                    }
                }
            }
        }
    }
}

private fun formatMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format("%d:%02d", min, sec)
}
