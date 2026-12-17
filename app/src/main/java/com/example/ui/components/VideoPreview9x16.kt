package com.example.ui.components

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
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.data.BlurMaskConfig
import com.example.data.BrandingConfig
import com.example.data.EditorToolTab
import com.example.data.SubtitleStyleConfig
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NotoSansMyanmarFamily
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
@Composable
fun VideoPreview9x16(
    videoUri: Uri?,
    videoDurationMs: Long,
    subtitleStyle: SubtitleStyleConfig,
    blurMask: BlurMaskConfig,
    branding: BrandingConfig,
    activeToolTab: EditorToolTab,
    onPickVideoClick: () -> Unit,
    onMoveLogoDelta: (Float, Float) -> Unit,
    onMoveWatermarkDelta: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isPlaying by remember { mutableStateOf(false) }
    var currentPosMs by remember { mutableLongStateOf(0L) }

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
        onDispose {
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
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.66f)
                .aspectRatio(9f / 16f),
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF090C12),
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
        ) {
            if (videoUri == null || exoPlayer == null) {
                // Empty state upload prompt
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(onClick = onPickVideoClick)
                        .padding(20.dp)
                        .testTag("upload_video_dropzone"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(64.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.VideoLibrary,
                                contentDescription = "Upload Video",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "9:16 Video Upload တင်ပါ",
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Upload တင်လိုက်တာနဲ့ Preview မှာ Live ပြင်ဆင်နိုင်ပါမယ်",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = onPickVideoClick,
                        modifier = Modifier.testTag("upload_video_button")
                    ) {
                        Text("Video ရွေးချယ်ရန်")
                    }
                }
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val density = LocalDensity.current
                    val widthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
                    val heightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

                    // 1. Video Layer
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                player = exoPlayer
                                useController = false
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            }
                        },
                        update = { view ->
                            if (view.player !== exoPlayer) {
                                view.player = exoPlayer
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    // 2. Live Translucent Frosted Original-Subtitle Blur Mask ("မှုန်မှုန်အကြည်လေး")
                    if (blurMask.enabled) {
                        val boxW = maxWidth * blurMask.widthFraction
                        val boxH = maxHeight * blurMask.heightFraction
                        val centerYDp = (maxHeight * blurMask.verticalPositionFraction)
                            .coerceIn(boxH / 2f, maxHeight - boxH / 2f)
                        val frostAlpha = (0.18f + blurMask.frostIntensity * 0.34f).coerceIn(0.15f, 0.56f)

                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .offset(y = centerYDp - boxH / 2f)
                                .size(width = boxW, height = boxH)
                                .clip(RoundedCornerShape(12.dp))
                                .then(
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                        Modifier.blur((6f + blurMask.frostIntensity * 14f).dp)
                                    } else Modifier
                                )
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color(0xFFE2E8F0).copy(alpha = frostAlpha),
                                            Color(0xFFCBD5E1).copy(alpha = frostAlpha * 0.85f)
                                        )
                                    )
                                )
                                .border(
                                    width = if (activeToolTab == EditorToolTab.ORIGINAL_BLUR) 1.5.dp else 0.8.dp,
                                    color = if (activeToolTab == EditorToolTab.ORIGINAL_BLUR) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        Color.White.copy(alpha = 0.45f)
                                    },
                                    shape = RoundedCornerShape(12.dp)
                                )
                        )
                    }

                    // 3. Live Burmese Subtitle Preview (with Fill + Outline Stroke + Bold + Vertical Position)
                    val sampleLine = "မင်္ဂလာပါ၊ ဒီနေ့ နေ့စဉ်သုံး မြန်မာစကားနဲ့ အသံသွင်းကြည့်ရအောင်နော်"
                    val scaledSp = (subtitleStyle.fontSizeSp * 0.68f).coerceIn(11f, 28f).sp
                    val subCenterY = maxHeight * subtitleStyle.verticalPositionFraction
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
                            .offset(y = (subCenterY - 26.dp).coerceIn(8.dp, maxHeight - 60.dp))
                            .fillMaxWidth(0.90f),
                        contentAlignment = Alignment.Center
                    ) {
                        // Outline layer
                        if (android.graphics.Color.alpha(subtitleStyle.outlineColorArgb) > 0 && subtitleStyle.outlineWidthPx > 0.5f) {
                            Text(
                                text = sampleLine,
                                style = textStyleBase.copy(
                                    color = Color(subtitleStyle.outlineColorArgb),
                                    drawStyle = Stroke(
                                        width = subtitleStyle.outlineWidthPx * 0.7f,
                                        join = StrokeJoin.Round
                                    )
                                )
                            )
                        }
                        // Fill layer
                        Text(
                            text = sampleLine,
                            style = textStyleBase.copy(
                                color = Color(subtitleStyle.textColorArgb)
                            )
                        )
                    }

                    // 4. Draggable Circular Logo inside 9:16 Preview
                    val logoDiameter = (maxWidth * branding.logoSizeFraction).coerceIn(28.dp, maxWidth * 0.36f)
                    val logoDiameterPx = with(density) { logoDiameter.toPx() }
                    val logoOffsetX = ((widthPx * branding.logoXFraction) - logoDiameterPx / 2f)
                        .roundToInt()
                        .coerceIn(0, (widthPx - logoDiameterPx).roundToInt().coerceAtLeast(0))
                    val logoOffsetY = ((heightPx * branding.logoYFraction) - logoDiameterPx / 2f)
                        .roundToInt()
                        .coerceIn(0, (heightPx - logoDiameterPx).roundToInt().coerceAtLeast(0))

                    if (branding.logoUriString != null) {
                        AsyncImage(
                            model = Uri.parse(branding.logoUriString),
                            contentDescription = "Circular Logo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .offset { IntOffset(logoOffsetX, logoOffsetY) }
                                .size(logoDiameter)
                                .clip(CircleShape)
                                .border(
                                    width = if (activeToolTab == EditorToolTab.LOGO_WATERMARK) 2.dp else 1.2.dp,
                                    color = if (activeToolTab == EditorToolTab.LOGO_WATERMARK) {
                                        MaterialTheme.colorScheme.primary
                                    } else Color.White.copy(alpha = 0.85f),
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
                    } else if (activeToolTab == EditorToolTab.LOGO_WATERMARK) {
                        // Placeholder circle so user can drag & see where logo sits
                        Box(
                            modifier = Modifier
                                .offset { IntOffset(logoOffsetX, logoOffsetY) }
                                .size(logoDiameter)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.45f))
                                .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                                .pointerInput(widthPx, heightPx) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        onMoveLogoDelta(dragAmount.x / widthPx, dragAmount.y / heightPx)
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AddPhotoAlternate,
                                contentDescription = "Logo Position",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    // 5. Draggable Watermark Text inside 9:16 Preview
                    if (branding.watermarkText.isNotBlank()) {
                        val wmOffsetX = ((widthPx * branding.watermarkXFraction) - 55f)
                            .roundToInt()
                            .coerceIn(0, (widthPx - 110f).roundToInt().coerceAtLeast(0))
                        val wmOffsetY = ((heightPx * branding.watermarkYFraction) - 20f)
                            .roundToInt()
                            .coerceIn(0, (heightPx - 40f).roundToInt().coerceAtLeast(0))

                        Box(
                            modifier = Modifier
                                .offset { IntOffset(wmOffsetX, wmOffsetY) }
                                .then(
                                    if (activeToolTab == EditorToolTab.LOGO_WATERMARK) {
                                        Modifier
                                            .border(
                                                1.dp,
                                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.8f),
                                                RoundedCornerShape(6.dp)
                                            )
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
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
                                fontSize = (branding.watermarkSizeSp * 0.72f).coerceIn(10f, 24f).sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.alpha(branding.watermarkAlpha)
                            )
                        }
                    }

                    // 6. Subtle 9:16 Duration Badge
                    Surface(
                        color = Color.Black.copy(alpha = 0.58f),
                        shape = RoundedCornerShape(99.dp),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = "9:16 • ${formatMs(videoDurationMs)}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFamily
                            ),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        // Compact Playback Scrubber below 9:16 frame when video loaded
        if (videoUri != null && exoPlayer != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth(0.78f)
                    .padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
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
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = if (videoDurationMs > 0) (currentPosMs.toFloat() / videoDurationMs.toFloat()).coerceIn(0f, 1f) else 0f,
                    onValueChange = { frac ->
                        val target = (frac * videoDurationMs).toLong()
                        currentPosMs = target
                        exoPlayer.seekTo(target)
                    },
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "${formatMs(currentPosMs)}/${formatMs(videoDurationMs)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
