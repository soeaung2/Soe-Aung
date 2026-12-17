package com.example.data

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

data class TimedPcmClip(
    val startMs: Long,
    val endMs: Long,
    val pcmSamples: ShortArray
)

data class AudioProbeResult(
    val sampleRateHz: Int,
    val channels: Int,
    val durationMs: Long,
    val fileSizeBytes: Long
)

object AudioPipeline {

    const val MAX_NATURAL_SPEED = 1.28

    fun probeVideoDurationMs(context: Context, videoUri: Uri): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, videoUri)
            val durStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            durStr?.toLongOrNull()?.coerceAtLeast(1000L) ?: 0L
        } catch (_: Throwable) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun probeVideoDimensions(context: Context, videoUri: Uri): Pair<Int, Int> {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, videoUri)
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 1080
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 1920
            val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            if (rot == 90 || rot == 270) h to w else w to h
        } catch (_: Throwable) {
            1080 to 1920
        } finally {
            runCatching { retriever.release() }
        }
    }

    /**
     * Extracts the full audio track from [videoUri] into a 16-bit mono WAV at [targetSampleRate].
     * If the video has no audio track, writes a silent WAV matching [videoDurationMs].
     */
    fun extractAudioToWav(
        context: Context,
        videoUri: Uri,
        outputWavFile: File,
        videoDurationMs: Long,
        targetSampleRate: Int = 16000
    ): ShortArray {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, videoUri, null)
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = fmt
                    break
                }
            }

            if (audioTrackIndex == -1 || audioFormat == null) {
                val silentSamples = ShortArray(((videoDurationMs * targetSampleRate) / 1000L).toInt().coerceAtLeast(targetSampleRate))
                writePcmToWav(silentSamples, targetSampleRate, outputWavFile)
                return silentSamples
            }

            extractor.selectTrack(audioTrackIndex)
            val mime = audioFormat.getString(MediaFormat.KEY_MIME)!!
            var sourceSampleRate = if (audioFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                audioFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else 44100
            var sourceChannels = if (audioFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                audioFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else 1

            val codec = MediaCodec.createDecoderByType(mime)
            val pcmByteStream = ByteArrayOutputStream()
            try {
                codec.configure(audioFormat, null, null, 0)
                codec.start()

                val bufferInfo = MediaCodec.BufferInfo()
                var sawInputEos = false
                var sawOutputEos = false

                while (!sawOutputEos) {
                    if (!sawInputEos) {
                        val inIdx = codec.dequeueInputBuffer(10_000)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx)!!
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                sawInputEos = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000)
                    when {
                        outIdx >= 0 -> {
                            val outBuf = codec.getOutputBuffer(outIdx)
                            if (outBuf != null && bufferInfo.size > 0) {
                                val chunk = ByteArray(bufferInfo.size)
                                outBuf.position(bufferInfo.offset)
                                outBuf.get(chunk)
                                pcmByteStream.write(chunk)
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                sawOutputEos = true
                            }
                        }
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val newFmt = codec.outputFormat
                            if (newFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                sourceSampleRate = newFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            }
                            if (newFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                sourceChannels = newFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            }
                        }
                    }
                }
            } finally {
                runCatching { codec.stop() }
                runCatching { codec.release() }
            }

            val rawMono = bytesToMonoShorts(pcmByteStream.toByteArray(), sourceChannels)
            val resampled = resamplePcm(rawMono, sourceSampleRate, targetSampleRate)
            writePcmToWav(resampled, targetSampleRate, outputWavFile)
            return resampled
        } finally {
            runCatching { extractor.release() }
        }
    }

    /**
     * Decodes any audio file (WAV, MP3, AAC, OGG) into 24kHz mono 16-bit PCM.
     */
    fun decodeAudioFileToPcm24kMono(audioFile: File, targetSampleRate: Int = 24000): ShortArray {
        val bytes = audioFile.readBytes()
        if (bytes.size >= 44 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte()
        ) {
            parseWavToMonoPcm(bytes, targetSampleRate)?.let { return it }
        }

        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(audioFile.absolutePath)
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = fmt
                    break
                }
            }
            if (audioTrackIndex == -1 || audioFormat == null) return ShortArray(0)

            extractor.selectTrack(audioTrackIndex)
            val mime = audioFormat.getString(MediaFormat.KEY_MIME)!!
            var srcRate = if (audioFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) audioFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 24000
            var srcChannels = if (audioFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) audioFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 1

            val codec = MediaCodec.createDecoderByType(mime)
            val outStream = ByteArrayOutputStream()
            try {
                codec.configure(audioFormat, null, null, 0)
                codec.start()
                val info = MediaCodec.BufferInfo()
                var inEos = false
                var outEos = false
                while (!outEos) {
                    if (!inEos) {
                        val inIdx = codec.dequeueInputBuffer(10_000)
                        if (inIdx >= 0) {
                            val buf = codec.getInputBuffer(inIdx)!!
                            val sz = extractor.readSampleData(buf, 0)
                            if (sz < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inEos = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, sz, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                    val outIdx = codec.dequeueOutputBuffer(info, 10_000)
                    when {
                        outIdx >= 0 -> {
                            val outBuf = codec.getOutputBuffer(outIdx)
                            if (outBuf != null && info.size > 0) {
                                val chunk = ByteArray(info.size)
                                outBuf.position(info.offset)
                                outBuf.get(chunk)
                                outStream.write(chunk)
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                            if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outEos = true
                        }
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val nf = codec.outputFormat
                            if (nf.containsKey(MediaFormat.KEY_SAMPLE_RATE)) srcRate = nf.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            if (nf.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) srcChannels = nf.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                    }
                }
            } finally {
                runCatching { codec.stop() }
                runCatching { codec.release() }
            }

            val mono = bytesToMonoShorts(outStream.toByteArray(), srcChannels)
            return resamplePcm(mono, srcRate, targetSampleRate)
        } finally {
            runCatching { extractor.release() }
        }
    }

    fun parseWavToMonoPcm(wavBytes: ByteArray, targetSampleRate: Int = 24000): ShortArray? {
        if (wavBytes.size < 44) return null
        val bb = ByteBuffer.wrap(wavBytes).order(ByteOrder.LITTLE_ENDIAN)
        var pos = 12
        var channels = 1
        var sampleRate = 24000
        var bitsPerSample = 16
        var dataOffset = -1
        var dataSize = 0

        while (pos + 8 <= wavBytes.size) {
            val id = String(wavBytes, pos, 4, Charsets.US_ASCII)
            val chunkSize = bb.getInt(pos + 4)
            val chunkDataStart = pos + 8
            if (id == "fmt " && chunkDataStart + 16 <= wavBytes.size) {
                channels = bb.getShort(chunkDataStart + 2).toInt().coerceAtLeast(1)
                sampleRate = bb.getInt(chunkDataStart + 4).coerceAtLeast(8000)
                bitsPerSample = bb.getShort(chunkDataStart + 14).toInt()
            } else if (id == "data") {
                dataOffset = chunkDataStart
                dataSize = chunkSize.coerceAtMost(wavBytes.size - chunkDataStart)
                break
            }
            pos = chunkDataStart + chunkSize + (chunkSize % 2)
        }

        if (dataOffset < 0 || dataSize <= 0 || bitsPerSample != 16) return null
        val dataSlice = wavBytes.copyOfRange(dataOffset, dataOffset + dataSize)
        val mono = bytesToMonoShorts(dataSlice, channels)
        return resamplePcm(mono, sampleRate, targetSampleRate)
    }

    fun bytesToMonoShorts(pcmBytes: ByteArray, channels: Int): ShortArray {
        val ch = channels.coerceAtLeast(1)
        val totalFrames = pcmBytes.size / (2 * ch)
        val result = ShortArray(totalFrames)
        val bb = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN)
        for (frame in 0 until totalFrames) {
            var sum = 0
            for (c in 0 until ch) {
                sum += bb.short.toInt()
            }
            result[frame] = (sum / ch).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return result
    }

    fun resamplePcm(input: ShortArray, inputRate: Int, outputRate: Int): ShortArray {
        if (input.isEmpty() || inputRate <= 0 || outputRate <= 0 || inputRate == outputRate) {
            return input
        }
        val ratio = inputRate.toDouble() / outputRate.toDouble()
        val outLen = (input.size / ratio).roundToInt().coerceAtLeast(1)
        val out = ShortArray(outLen)
        for (i in 0 until outLen) {
            val srcPos = i * ratio
            val idx0 = srcPos.toInt().coerceIn(0, input.lastIndex)
            val idx1 = (idx0 + 1).coerceIn(0, input.lastIndex)
            val frac = srcPos - idx0
            val sample = input[idx0] * (1.0 - frac) + input[idx1] * frac
            out[i] = sample.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    /**
     * Fits a spoken PCM clip into [maxTargetSamples] while prioritizing natural speaking speed:
     * compresses at most up to [MAX_NATURAL_SPEED] (1.28x) so speech never sounds unnaturally fast,
     * and applies a smooth fade-out if a hard boundary is reached.
     */
    fun fitPcmToSlot(samples: ShortArray, maxTargetSamples: Int): ShortArray {
        if (samples.isEmpty() || maxTargetSamples <= 0 || samples.size <= maxTargetSamples) {
            return samples
        }
        val requiredRatio = samples.size.toDouble() / maxTargetSamples.toDouble()
        val appliedRatio = requiredRatio.coerceAtMost(MAX_NATURAL_SPEED)
        val resampledLen = (samples.size / appliedRatio).roundToInt().coerceAtLeast(1)
        val outLen = minOf(resampledLen, maxTargetSamples)
        val out = ShortArray(outLen)
        for (i in 0 until outLen) {
            val srcPos = i * appliedRatio
            val idx0 = srcPos.toInt().coerceIn(0, samples.lastIndex)
            val idx1 = (idx0 + 1).coerceIn(0, samples.lastIndex)
            val frac = srcPos - idx0
            val interpolated = samples[idx0] * (1.0 - frac) + samples[idx1] * frac
            out[i] = interpolated.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        // If still clamped by next dialogue boundary, apply smooth 30ms fade-out
        if (resampledLen > maxTargetSamples && outLen > 240) {
            val fadeLen = minOf(720, outLen / 4)
            for (k in 0 until fadeLen) {
                val idx = outLen - 1 - k
                val gain = k.toFloat() / fadeLen.toFloat()
                out[idx] = (out[idx] * gain).roundToInt().toShort()
            }
        }
        return out
    }

    /**
     * Trims leading and trailing digital silence from a Nara Mini V1 WAV clip so spoken Burmese
     * begins crisply at the original actor's startMs, while retaining smooth 6ms boundary fades.
     */
    fun trimSilenceWithFade(
        samples: ShortArray,
        sampleRate: Int = 24000,
        threshold: Int = 180
    ): ShortArray {
        if (samples.isEmpty()) return samples
        var firstIdx = -1
        for (i in samples.indices) {
            if (kotlin.math.abs(samples[i].toInt()) >= threshold) {
                firstIdx = i
                break
            }
        }
        if (firstIdx < 0) return samples

        var lastIdx = firstIdx
        for (i in samples.lastIndex downTo firstIdx) {
            if (kotlin.math.abs(samples[i].toInt()) >= threshold) {
                lastIdx = i
                break
            }
        }

        val pad = (sampleRate * 15) / 1000 // 15ms natural breath buffer
        val start = (firstIdx - pad).coerceAtLeast(0)
        val end = (lastIdx + pad).coerceAtMost(samples.lastIndex)
        if (start == 0 && end == samples.lastIndex) return samples

        val trimmed = samples.copyOfRange(start, end + 1)
        val fadeLen = minOf((sampleRate * 6) / 1000, trimmed.size / 6)
        for (k in 0 until fadeLen) {
            val gain = k.toFloat() / fadeLen.toFloat()
            trimmed[k] = (trimmed[k] * gain).roundToInt().toShort()
            val tailIdx = trimmed.lastIndex - k
            trimmed[tailIdx] = (trimmed[tailIdx] * gain).roundToInt().toShort()
        }
        return trimmed
    }

    /**
     * Normalizes voiceover loudness so different Nara character voices (shoon/thazin/ko-banyar/htet-myat)
     * sound balanced and clear throughout the recap without clipping.
     */
    fun normalizeVoiceoverRms(
        samples: ShortArray,
        targetRms: Double = 4200.0
    ): ShortArray {
        if (samples.isEmpty()) return samples
        var sumSq = 0.0
        for (s in samples) {
            val v = s.toDouble()
            sumSq += v * v
        }
        val rms = kotlin.math.sqrt(sumSq / samples.size.toDouble())
        if (rms < 120.0) return samples

        val gain = (targetRms / rms).coerceIn(0.65, 2.2)
        if (kotlin.math.abs(gain - 1.0) < 0.05) return samples

        return ShortArray(samples.size) { i ->
            (samples[i] * gain).roundToInt().coerceIn(-31_000, 31_000).toShort()
        }
    }

    /**
     * Builds a single continuous WAV file whose duration matches [totalDurationMs] to the millisecond,
     * containing Myanmar Voiceover audio synchronized to dialogue timestamps.
     */
    fun buildMasterVoiceoverWav(
        totalDurationMs: Long,
        clips: List<TimedPcmClip>,
        outputWavFile: File,
        sampleRate: Int = 24000,
        backgroundAudioPcm: ShortArray? = null,
        backgroundGain: Float = 0.0f
    ): Long {
        val safeDurationMs = totalDurationMs.coerceAtLeast(1000L)
        val totalSamples = ((safeDurationMs * sampleRate) / 1000L).toInt().coerceAtLeast(sampleRate)
        val mixBuffer = FloatArray(totalSamples)

        if (backgroundAudioPcm != null && backgroundAudioPcm.isNotEmpty()) {
            val copyLen = minOf(totalSamples, backgroundAudioPcm.size)
            for (i in 0 until copyLen) {
                mixBuffer[i] = backgroundAudioPcm[i] * backgroundGain
            }
        }

        val sortedClips = clips.sortedBy { it.startMs }
        for (i in sortedClips.indices) {
            val clip = sortedClips[i]
            val startSample = ((clip.startMs * sampleRate) / 1000L).toInt().coerceIn(0, totalSamples - 1)
            val nextStartSample = if (i + 1 < sortedClips.size) {
                ((sortedClips[i + 1].startMs * sampleRate) / 1000L).toInt().coerceAtLeast(startSample + 1)
            } else {
                totalSamples
            }
            val slotEndSample = minOf(
                totalSamples,
                maxOf(
                    ((clip.endMs * sampleRate) / 1000L).toInt() + (sampleRate / 4), // allow up to 250ms natural tail if free
                    startSample + (sampleRate / 3)
                ),
                nextStartSample
            )
            val availableSamples = (slotEndSample - startSample).coerceAtLeast(1)
            val trimmed = trimSilenceWithFade(clip.pcmSamples, sampleRate)
            val normalized = normalizeVoiceoverRms(trimmed)
            val fitted = fitPcmToSlot(normalized, availableSamples)

            // Duck background slightly during active speech
            for (j in fitted.indices) {
                val destIdx = startSample + j
                if (destIdx >= totalSamples) break
                val duckedBg = mixBuffer[destIdx] * 0.45f
                mixBuffer[destIdx] = duckedBg + fitted[j].toFloat()
            }
        }

        val finalPcm = ShortArray(totalSamples) { idx ->
            mixBuffer[idx].roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        writePcmToWav(finalPcm, sampleRate, outputWavFile)
        return (totalSamples * 1000L) / sampleRate
    }

    fun writePcmToWav(samples: ShortArray, sampleRate: Int, outputFile: File) {
        outputFile.parentFile?.mkdirs()
        val byteDataSize = samples.size * 2
        val totalDataLen = byteDataSize + 36
        val byteRate = sampleRate * 2 // 16-bit mono

        FileOutputStream(outputFile).use { fos ->
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            header.put("RIFF".toByteArray(Charsets.US_ASCII))
            header.putInt(totalDataLen)
            header.put("WAVE".toByteArray(Charsets.US_ASCII))
            header.put("fmt ".toByteArray(Charsets.US_ASCII))
            header.putInt(16) // Subchunk1Size for PCM
            header.putShort(1) // AudioFormat = PCM
            header.putShort(1) // NumChannels = 1
            header.putInt(sampleRate)
            header.putInt(byteRate)
            header.putShort(2) // BlockAlign = 2
            header.putShort(16) // BitsPerSample = 16
            header.put("data".toByteArray(Charsets.US_ASCII))
            header.putInt(byteDataSize)
            fos.write(header.array())

            val buf = ByteBuffer.allocate(8192).order(ByteOrder.LITTLE_ENDIAN)
            for (s in samples) {
                if (buf.remaining() < 2) {
                    fos.write(buf.array(), 0, buf.position())
                    buf.clear()
                }
                buf.putShort(s)
            }
            if (buf.position() > 0) {
                fos.write(buf.array(), 0, buf.position())
            }
            fos.flush()
        }
    }

    fun probeAudioFormatAndDuration(audioFile: File): AudioProbeResult {
        if (!audioFile.exists() || audioFile.length() < 44L) {
            return AudioProbeResult(0, 0, 0L, 0L)
        }
        val bytes = audioFile.readBytes()
        if (bytes.size >= 44 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte()
        ) {
            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            var pos = 12
            var channels = 1
            var sampleRate = 24000
            var bitsPerSample = 16
            var dataSize = 0
            while (pos + 8 <= bytes.size) {
                val id = String(bytes, pos, 4, Charsets.US_ASCII)
                val chunkSize = bb.getInt(pos + 4)
                val chunkStart = pos + 8
                if (id == "fmt " && chunkStart + 16 <= bytes.size) {
                    channels = bb.getShort(chunkStart + 2).toInt().coerceAtLeast(1)
                    sampleRate = bb.getInt(chunkStart + 4).coerceAtLeast(8000)
                    bitsPerSample = bb.getShort(chunkStart + 14).toInt().coerceAtLeast(8)
                } else if (id == "data") {
                    dataSize = chunkSize.coerceAtMost(bytes.size - chunkStart)
                    break
                }
                pos = chunkStart + chunkSize + (chunkSize % 2)
            }
            val bytesPerSec = sampleRate.toLong() * channels * (bitsPerSample / 8)
            val durMs = if (bytesPerSec > 0 && dataSize > 0) (dataSize * 1000L) / bytesPerSec else 0L
            return AudioProbeResult(sampleRate, channels, durMs, audioFile.length())
        }

        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(audioFile.absolutePath)
            val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val rate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull() ?: 24000
            AudioProbeResult(rate, 1, dur, audioFile.length())
        } catch (_: Throwable) {
            AudioProbeResult(0, 0, 0L, audioFile.length())
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun readWavDurationMs(wavFile: File): Long {
        if (!wavFile.exists() || wavFile.length() < 44) return 0L
        return probeAudioFormatAndDuration(wavFile).durationMs
    }
}
