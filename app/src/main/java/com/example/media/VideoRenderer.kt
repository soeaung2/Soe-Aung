package com.example.media

import android.content.ContentValues
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.example.data.BlurMaskConfig
import com.example.data.BrandingConfig
import com.example.data.RECAP_PLAYBACK_SPEED
import com.example.data.SubtitleStyleConfig
import com.example.data.TimedSegment
import com.google.common.collect.ImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class RenderOutput(
    val outputFile: File,
    val durationMs: Long,
    val fileSizeBytes: Long
)

object VideoRenderer {

    /**
     * Renders the 9:16 (720x1280) MP4 video WITHOUT cropping (Presentation.LAYOUT_SCALE_TO_FIT),
     * sped up cleanly at [playbackSpeed] (default 1.35x) locked 1:1 with the pitch-preserved
     * synchronized Burmese voiceover WAV and synced Burmese subtitles + circular logo.
     */
    @UnstableApi
    suspend fun renderFullLengthVideo(
        context: Context,
        sourceVideoUri: Uri,
        masterVoiceoverWav: File,
        expectedDurationMs: Long,
        segments: List<TimedSegment>,
        subtitleStyle: SubtitleStyleConfig,
        blurConfig: BlurMaskConfig,
        brandingConfig: BrandingConfig,
        outputMp4File: File,
        playbackSpeed: Float = RECAP_PLAYBACK_SPEED,
        onProgressPercent: (Int) -> Unit
    ): RenderOutput = withContext(Dispatchers.Main) {
        outputMp4File.parentFile?.mkdirs()
        if (outputMp4File.exists()) outputMp4File.delete()

        val videoEffects = mutableListOf<Effect>()
        videoEffects += Presentation.createForWidthAndHeight(
            720,
            1280,
            Presentation.LAYOUT_SCALE_TO_FIT
        )
        if (kotlin.math.abs(playbackSpeed - 1.0f) > 0.01f) {
            videoEffects += SpeedChangeEffect(playbackSpeed)
        }
        if (blurConfig.enabled) {
            videoEffects += FrostedBlurGlEffect(blurConfig)
        }
        val overlay = BurmaDubOverlay(
            context = context,
            segments = segments,
            subtitleStyle = subtitleStyle,
            blurConfig = blurConfig,
            brandingConfig = brandingConfig
        )
        videoEffects += OverlayEffect(ImmutableList.of<TextureOverlay>(overlay))

        val videoItem = EditedMediaItem.Builder(MediaItem.fromUri(sourceVideoUri))
            .setRemoveAudio(true)
            .setEffects(Effects(emptyList(), videoEffects))
            .build()

        val audioItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(masterVoiceoverWav)))
            .build()

        val videoSequence = EditedMediaItemSequence.withVideoFrom(listOf(videoItem))
        val audioSequence = EditedMediaItemSequence.withAudioFrom(listOf(audioItem))
        val composition = Composition.Builder(listOf(videoSequence, audioSequence)).build()

        suspendCancellableCoroutine { cont ->
            val mainHandler = Handler(Looper.getMainLooper())
            val progressHolder = ProgressHolder()
            var isDone = false

            lateinit var transformer: Transformer
            val poller = object : Runnable {
                override fun run() {
                    if (isDone) return
                    val state = transformer.getProgress(progressHolder)
                    if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                        onProgressPercent(progressHolder.progress.coerceIn(0, 99))
                    }
                    mainHandler.postDelayed(this, 200L)
                }
            }

            transformer = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        isDone = true
                        mainHandler.removeCallbacks(poller)
                        onProgressPercent(100)

                        val probedDuration = probeFileDurationMs(outputMp4File)
                        val finalDuration = maxOf(probedDuration, exportResult.durationMs)
                        if (cont.isActive) {
                            cont.resume(
                                RenderOutput(
                                    outputFile = outputMp4File,
                                    durationMs = if (finalDuration > 0L) finalDuration else expectedDurationMs,
                                    fileSizeBytes = outputMp4File.length()
                                )
                            )
                        }
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        isDone = true
                        mainHandler.removeCallbacks(poller)
                        if (cont.isActive) {
                            cont.resumeWithException(exportException)
                        }
                    }
                })
                .build()

            cont.invokeOnCancellation {
                isDone = true
                mainHandler.removeCallbacks(poller)
                mainHandler.post { runCatching { transformer.cancel() } }
            }

            transformer.start(composition, outputMp4File.absolutePath)
            mainHandler.post(poller)
        }
    }

    fun probeFileDurationMs(file: File): Long {
        if (!file.exists() || file.length() == 0L) return 0L
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Throwable) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    /**
     * Exports the complete rendered MP4 file into the device's Gallery (Movies/NT Recap).
     */
    suspend fun saveVideoToGallery(
        context: Context,
        sourceMp4File: File,
        durationMs: Long,
        displayName: String = "NT_Recap_${System.currentTimeMillis()}.mp4"
    ): Uri = withContext(Dispatchers.IO) {
        if (!sourceMp4File.exists() || sourceMp4File.length() <= 0L) {
            throw IOException("Rendered video file not found.")
        }

        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (durationMs > 0L) {
                put(MediaStore.Video.Media.DURATION, durationMs)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/NT Recap")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }

        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val itemUri = resolver.insert(collection, values)
            ?: throw IOException("Failed to create MediaStore entry for video.")

        try {
            resolver.openOutputStream(itemUri)?.use { out ->
                FileInputStream(sourceMp4File).use { input ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                    }
                    out.flush()
                }
            } ?: throw IOException("Could not open Gallery output stream.")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val doneValues = ContentValues().apply {
                    put(MediaStore.Video.Media.IS_PENDING, 0)
                    if (durationMs > 0L) {
                        put(MediaStore.Video.Media.DURATION, durationMs)
                    }
                }
                resolver.update(itemUri, doneValues, null, null)
            }
            itemUri
        } catch (t: Throwable) {
            runCatching { resolver.delete(itemUri, null, null) }
            throw t
        }
    }
}
