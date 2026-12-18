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

    data class PlacedClipWindow(
        val segmentIndex: Int,
        val actualStartMs: Long,
        val actualEndMs: Long
    )

    data class SequentialAudioResult(
        val totalDurationMs: Long,
        val placedWindows: List<PlacedClipWindow>
    )

    /**
     * Pitch-preserving WSOLA (Waveform Similarity Overlap-Add) time-scaling.
     * Adjusts playback duration without changing vocal pitch (no chipmunk/child-voice shift).
     */
    fun timeScalePreservePitch(
        samples: ShortArray,
        targetSamples: Int,
        sampleRate: Int = 24000
    ): ShortArray {
        if (samples.isEmpty() || targetSamples <= 0 || samples.size <= targetSamples) {
            return samples
        }
        val ratio = samples.size.toDouble() / targetSamples.toDouble()
        if (ratio <= 1.01) {
            return samples.copyOf(targetSamples)
        }

        val winLen = ((sampleRate * 24) / 1000).coerceIn(256, 1024)
        val overlap = winLen / 2
        val haOut = (winLen - overlap).coerceAtLeast(64)
        val searchRadius = ((sampleRate * 8) / 1000).coerceIn(32, 220)
        if (samples.size < winLen * 2) {
            val out = samples.copyOf(targetSamples)
            val fadeLen = minOf((sampleRate * 15) / 1000, out.size / 4)
            for (k in 0 until fadeLen) {
                val idx = out.lastIndex - k
                out[idx] = (out[idx] * (k.toFloat() / fadeLen)).roundToInt().toShort()
            }
            return out
        }

        // Precompute raised-cosine Hann window for crossfade region
        val hann = FloatArray(overlap) { i ->
            (0.5 * (1.0 - kotlin.math.cos(kotlin.math.PI * i / overlap))).toFloat()
        }

        val outBuf = FloatArray(targetSamples + winLen)
        // Copy first half-frame directly
        val firstCopy = minOf(winLen, samples.size, outBuf.size)
        for (i in 0 until firstCopy) {
            outBuf[i] = samples[i].toFloat()
        }

        var outPos = haOut
        while (outPos + overlap < targetSamples) {
            val nominalIn = (outPos * ratio).roundToInt()
            if (nominalIn + winLen >= samples.size) break

            val searchMin = (nominalIn - searchRadius).coerceAtLeast(0)
            val searchMax = (nominalIn + searchRadius).coerceAtMost(samples.size - winLen)

            var bestOffset = nominalIn.coerceIn(searchMin, searchMax)
            var bestCorr = Double.NEGATIVE_INFINITY
            // Find best phase-aligned offset matching current tail in outBuf[outPos..outPos+overlap)
            var cand = searchMin
            while (cand <= searchMax) {
                var corr = 0.0
                var k = 0
                while (k < overlap) {
                    corr += outBuf[outPos + k].toDouble() * samples[cand + k].toDouble()
                    k += 2
                }
                if (corr > bestCorr) {
                    bestCorr = corr
                    bestOffset = cand
                }
                cand += 2
            }

            // Hann overlap-add
            for (k in 0 until overlap) {
                val wIn = hann[k]
                val wOut = 1.0f - wIn
                outBuf[outPos + k] = outBuf[outPos + k] * wOut + samples[bestOffset + k] * wIn
            }
            val tailLen = minOf(haOut, winLen - overlap)
            for (k in 0 until tailLen) {
                val dest = outPos + overlap + k
                val src = bestOffset + overlap + k
                if (dest < outBuf.size && src < samples.size) {
                    outBuf[dest] = samples[src].toFloat()
                }
            }
            outPos += haOut
        }

        val out = ShortArray(targetSamples) { idx ->
            outBuf[idx].roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        val fadeLen = minOf((sampleRate * 15) / 1000, out.size / 6)
        for (k in 0 until fadeLen) {
            val idx = out.lastIndex - k
            out[idx] = (out[idx] * (k.toFloat() / fadeLen)).roundToInt().toShort()
        }
        return out
    }

    /**
     * Fits a spoken PCM clip into [maxTargetSamples] without changing pitch (no child/chipmunk shift),
     * capping speed adjustment at [MAX_NATURAL_SPEED] (1.28x).
     */
    fun fitPcmToSlot(samples: ShortArray, maxTargetSamples: Int, sampleRate: Int = 24000): ShortArray {
        if (samples.isEmpty() || maxTargetSamples <= 0 || samples.size <= maxTargetSamples) {
            return samples
        }
        val requiredRatio = samples.size.toDouble() / maxTargetSamples.toDouble()
        val appliedRatio = requiredRatio.coerceAtMost(MAX_NATURAL_SPEED)
        val scaledLen = (samples.size / appliedRatio).roundToInt().coerceAtLeast(1)
        val stretched = timeScalePreservePitch(samples, scaledLen, sampleRate)
        if (stretched.size <= maxTargetSamples) return stretched

        val out = stretched.copyOf(maxTargetSamples)
        val fadeLen = minOf(720, out.size / 4)
        for (k in 0 until fadeLen) {
            val idx = out.lastIndex - k
            out[idx] = (out[idx] * (k.toFloat() / fadeLen)).roundToInt().toShort()
        }
        return out
    }

    /**
     * Trims leading and trailing digital silence from a Nara Mini V1 WAV clip so spoken Burmese
     * begins crisply without dead gaps, while retaining smooth 6ms boundary fades.
     */
    fun trimSilenceWithFade(
        samples: ShortArray,
        sampleRate: Int = 24000,
        threshold: Int = 220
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

        val pad = (sampleRate * 10) / 1000 // 10ms crisp breath buffer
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
     * Adds subtle vocal articulation crispness ("သွက်လက်ထက်မြတ်တဲ့ အသံ") without harshness or hiss.
     */
    fun enhanceVocalPresence(samples: ShortArray): ShortArray {
        if (samples.size < 4) return samples
        val out = ShortArray(samples.size)
        out[0] = samples[0]
        var prev = samples[0].toFloat()
        for (i in 1 until samples.size) {
            val cur = samples[i].toFloat()
            val crisp = cur + 0.16f * (cur - prev)
            out[i] = crisp.roundToInt().coerceIn(-30_800, 30_800).toShort()
            prev = cur
        }
        return out
    }

    /**
     * Smoothly boosts & levels voiceover loudness for loud, clear, punchy phone-speaker playback
     * while soft-limiting peaks safely below Short.MAX_VALUE (zero digital clipping).
     */
    fun normalizeVoiceoverRms(
        samples: ShortArray,
        targetRms: Double = 7600.0
    ): ShortArray {
        if (samples.isEmpty()) return samples
        var sumSq = 0.0
        for (s in samples) {
            val v = s.toDouble()
            sumSq += v * v
        }
        val rms = kotlin.math.sqrt(sumSq / samples.size.toDouble())
        if (rms < 120.0) return samples

        val gain = (targetRms / rms).coerceIn(0.80, 2.35)
        if (kotlin.math.abs(gain - 1.0) < 0.05) return samples

        val knee = 23_500.0
        val maxOut = 30_800.0
        return ShortArray(samples.size) { i ->
            val raw = samples[i] * gain
            val absRaw = kotlin.math.abs(raw)
            val limited = if (absRaw <= knee) {
                raw
            } else {
                val excess = absRaw - knee
                val compressed = knee + (maxOut - knee) * kotlin.math.tanh(excess / (maxOut - knee))
                if (raw >= 0.0) compressed else -compressed
            }
            limited.roundToInt().coerceIn(-30_800, 30_800).toShort()
        }
    }

    /**
     * Places voiceover clips strictly ONE SENTENCE AFTER ANOTHER (never overlapping).
     * When [playbackSpeed] > 1.0 (e.g. 1.35x recap pacing), scales output timeline, sentence timestamps,
     * gaps, and speech speed uniformly using pitch-preserving WSOLA (no child/chipmunk pitch shift)
     * so audio, video frames, and Burmese subtitles stay 100% locked together.
     */
    fun buildSequentialVoiceoverWav(
        totalDurationMs: Long,
        clips: List<TimedPcmClip>,
        outputWavFile: File,
        sampleRate: Int = 24000,
        backgroundAudioPcm: ShortArray? = null,
        backgroundGain: Float = 0.0f,
        minGapMs: Long = 180L,
        playbackSpeed: Double = 1.0,
        voiceTempo: Double = 1.0
    ): SequentialAudioResult {
        val safeSpeed = playbackSpeed.coerceIn(0.8, 2.0)
        val safeVoiceTempo = voiceTempo.coerceIn(0.9, 1.35)
        val effectiveSpeechBaseScale = safeSpeed * safeVoiceTempo
        val scaledDurationMs = kotlin.math.round(totalDurationMs.toDouble() / safeSpeed).toLong().coerceAtLeast(1000L)
        val totalSamples = ((scaledDurationMs * sampleRate) / 1000L).toInt().coerceAtLeast(sampleRate)
        val voiceBuffer = FloatArray(totalSamples)
        val bgEnvelope = FloatArray(totalSamples) { 1.0f }

        val indexedSorted = clips.mapIndexed { idx, clip -> idx to clip }
            .sortedWith(compareBy({ it.second.startMs }, { it.first }))

        val prepared = indexedSorted.map { (origIdx, clip) ->
            val trimmed = trimSilenceWithFade(clip.pcmSamples, sampleRate)
            val crisp = enhanceVocalPresence(trimmed)
            val normalized = normalizeVoiceoverRms(crisp)
            Triple(origIdx, clip, normalized)
        }

        var gapSamples = (((minGapMs / safeSpeed).roundToInt().toLong() * sampleRate) / 1000L)
            .toInt()
            .coerceAtLeast(0)

        var probeCursor = 0
        for (i in prepared.indices) {
            val (_, clip, pcm) = prepared[i]
            val scaledDesiredMs = kotlin.math.round(clip.startMs.toDouble() / safeSpeed).toLong()
            val desiredStart = ((scaledDesiredMs * sampleRate) / 1000L).toInt().coerceIn(0, totalSamples - 1)
            val start = if (i == 0) desiredStart else maxOf(desiredStart, probeCursor + gapSamples)
            val baseScaledLen = (pcm.size / effectiveSpeechBaseScale).roundToInt().coerceAtLeast(1)
            probeCursor = start + baseScaledLen
        }

        var extraOverflowScale = 1.0
        var anchorAtZero = false
        if (probeCursor > totalSamples && prepared.isNotEmpty()) {
            val tightGapMs = if (prepared.size >= 18) 28L else 45L
            gapSamples = ((tightGapMs * sampleRate) / 1000L).toInt()
            val totalClipSamplesAtSpeed = prepared.sumOf { (it.third.size / effectiveSpeechBaseScale).roundToInt() }.coerceAtLeast(1)
            val totalGaps = gapSamples * (prepared.size - 1)
            val firstDesiredMs = kotlin.math.round(prepared.first().second.startMs.toDouble() / safeSpeed).toLong()
            val firstDesired = ((firstDesiredMs * sampleRate) / 1000L).toInt().coerceIn(0, totalSamples - 1)

            val remainingFromFirst = (totalSamples - firstDesired - totalGaps).coerceAtLeast(totalSamples / 2)
            val rawRatioFromFirst = totalClipSamplesAtSpeed.toDouble() / remainingFromFirst.toDouble()
            if (rawRatioFromFirst <= 1.15) {
                extraOverflowScale = rawRatioFromFirst.coerceAtLeast(1.0)
            } else {
                anchorAtZero = true
                val fullAvailable = (totalSamples - totalGaps).coerceAtLeast(1)
                extraOverflowScale = (totalClipSamplesAtSpeed.toDouble() / fullAvailable.toDouble()).coerceIn(1.0, 1.42)
            }
        }

        val combinedTimeScale = (effectiveSpeechBaseScale * extraOverflowScale).coerceAtLeast(1.0)
        // Compute remaining projected duration per clip so trailing sentences (e.g. final 15s) are NEVER starved
        val nominalScaledLengths = IntArray(prepared.size) { i ->
            val pcm = prepared[i].third
            if (pcm.isEmpty()) 0 else (pcm.size / combinedTimeScale).roundToInt().coerceAtLeast(1)
        }
        val suffixRemainingLen = IntArray(prepared.size + 1)
        for (i in prepared.lastIndex downTo 0) {
            suffixRemainingLen[i] = suffixRemainingLen[i + 1] + nominalScaledLengths[i]
        }

        var cursorSample = 0
        val placedWindows = mutableListOf<PlacedClipWindow>()
        val duckRampSamples = ((sampleRate * 45) / 1000).coerceAtLeast(1)
        val duckFloor = 0.28f

        for (i in prepared.indices) {
            val (origIdx, clip, pcm) = prepared[i]
            if (pcm.isEmpty() || cursorSample >= totalSamples - 1) continue

            val scaledDesiredMs = kotlin.math.round(clip.startMs.toDouble() / safeSpeed).toLong()
            val rawDesired = ((scaledDesiredMs * sampleRate) / 1000L).toInt().coerceIn(0, totalSamples - 1)
            val desiredStart = if (anchorAtZero && i == 0) {
                minOf(rawDesired, totalSamples / 10)
            } else {
                rawDesired
            }

            // Guarantee enough timeline room stays free for ALL subsequent clips
            val remainingClipsCount = prepared.size - 1 - i
            val minTailSlotSamples = (sampleRate * 3) / 10 // reserve >=300ms minimum per remaining clip
            val reservedAfterCurrent = remainingClipsCount * (gapSamples + minTailSlotSamples)
            val latestAllowedStart = (totalSamples - minTailSlotSamples - reservedAfterCurrent).coerceAtLeast(cursorSample)
            val startSample = if (i == 0) {
                minOf(desiredStart, latestAllowedStart)
            } else {
                val seqStart = cursorSample + gapSamples
                if (desiredStart > seqStart && desiredStart <= latestAllowedStart) desiredStart else seqStart.coerceAtMost(latestAllowedStart)
            }
            if (startSample >= totalSamples - 1) break

            val remainingAudioSamples = (totalSamples - startSample - (remainingClipsCount * gapSamples)).coerceAtLeast(1)
            val remainingNominal = suffixRemainingLen[i].coerceAtLeast(1)
            val adaptiveTargetLen = if (remainingNominal > remainingAudioSamples) {
                // Proportionally compress current clip so every trailing line fits up to the video end
                ((nominalScaledLengths[i].toDouble() / remainingNominal.toDouble()) * remainingAudioSamples.toDouble())
                    .roundToInt()
                    .coerceAtLeast(minOf(minTailSlotSamples, remainingAudioSamples))
            } else {
                nominalScaledLengths[i]
            }

            val scaledPcm = if (adaptiveTargetLen < pcm.size) {
                timeScalePreservePitch(pcm, adaptiveTargetLen, sampleRate)
            } else {
                pcm
            }

            val maxAllowedHere = (totalSamples - startSample - reservedAfterCurrent).coerceAtLeast(1)
            val remainingSamples = (totalSamples - startSample).coerceAtLeast(1)
            val capHere = if (remainingClipsCount > 0) minOf(remainingSamples, maxOf(adaptiveTargetLen, maxAllowedHere)) else remainingSamples
            val finalPcm = if (scaledPcm.size <= capHere) {
                scaledPcm
            } else {
                val clamped = scaledPcm.copyOf(capHere)
                val fadeLen = minOf((sampleRate * 25) / 1000, clamped.size / 4)
                for (k in 0 until fadeLen) {
                    val idx = clamped.lastIndex - k
                    clamped[idx] = (clamped[idx] * (k.toFloat() / fadeLen)).roundToInt().toShort()
                }
                clamped
            }

            for (j in finalPcm.indices) {
                val destIdx = startSample + j
                if (destIdx >= totalSamples) break
                voiceBuffer[destIdx] += finalPcm[j].toFloat()
            }

            val endSample = (startSample + finalPcm.size).coerceAtMost(totalSamples)
            // Smooth 45ms sidechain ducking envelope around Burmese speech (zero clicks)
            val envFrom = (startSample - duckRampSamples).coerceAtLeast(0)
            val envTo = (endSample + duckRampSamples).coerceAtMost(totalSamples)
            for (k in envFrom until envTo) {
                val targetEnv = when {
                    k < startSample -> {
                        val t = (k - envFrom).toFloat() / duckRampSamples.toFloat()
                        1.0f - (1.0f - duckFloor) * t
                    }
                    k >= endSample -> {
                        val t = (k - endSample).toFloat() / duckRampSamples.toFloat()
                        duckFloor + (1.0f - duckFloor) * t
                    }
                    else -> duckFloor
                }
                if (targetEnv < bgEnvelope[k]) {
                    bgEnvelope[k] = targetEnv
                }
            }

            cursorSample = endSample
            placedWindows += PlacedClipWindow(
                segmentIndex = origIdx,
                actualStartMs = (startSample * 1000L) / sampleRate,
                actualEndMs = (endSample * 1000L) / sampleRate
            )
        }

        val bgBuf = backgroundAudioPcm
        val hasBg = bgBuf != null && bgBuf.isNotEmpty() && backgroundGain > 0f
        val finalPcm = ShortArray(totalSamples) { idx ->
            val bgSample = if (bgBuf != null && hasBg && idx < bgBuf.size) {
                bgBuf[idx].toFloat() * backgroundGain * bgEnvelope[idx]
            } else 0f
            val mixed = bgSample + voiceBuffer[idx]
            val absMixed = kotlin.math.abs(mixed)
            val limited = if (absMixed <= 28_000f) {
                mixed
            } else {
                val maxOut = 31_200f
                val compressed = 28_000f + (maxOut - 28_000f) * kotlin.math.tanh(((absMixed - 28_000f) / (maxOut - 28_000f)).toDouble()).toFloat()
                if (mixed >= 0f) compressed else -compressed
            }
            limited.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        writePcmToWav(finalPcm, sampleRate, outputWavFile)
        return SequentialAudioResult(
            totalDurationMs = (totalSamples * 1000L) / sampleRate,
            placedWindows = placedWindows
        )
    }

    /**
     * Extracts original Music & Background Sound Effects while muting ONLY the original Dialogue:
     * - Stereo tracks: subtracts center channel (L - R) where lead dialogue sits while retaining low bass (<165Hz)
     *   and restoring full stereo BGM/SFX during non-dialogue intervals.
     * - Mono/dual-mono tracks: preserves full music/SFX outside spoken dialogue windows and attenuates
     *   midrange vocal frequencies during original dialogue intervals.
     */
    fun extractBackgroundMusicPcm(
        context: Context,
        videoUri: Uri,
        videoDurationMs: Long,
        dialogueWindows: List<Pair<Long, Long>>,
        outputBgWavFile: File? = null,
        targetSampleRate: Int = 24000
    ): ShortArray {
        val decoded = decodeVideoAudioStereo24k(context, videoUri, targetSampleRate) ?: return ShortArray(0)
        val (left, right) = decoded
        if (left.isEmpty()) return ShortArray(0)

        val bgPcm = isolateBackgroundMusicBed(
            left = left,
            right = right,
            sampleRate = targetSampleRate,
            dialogueWindows = dialogueWindows
        )
        val targetLen = ((videoDurationMs * targetSampleRate) / 1000L).toInt().coerceAtLeast(bgPcm.size)
        val sized = if (bgPcm.size == targetLen) bgPcm else bgPcm.copyOf(targetLen)
        if (outputBgWavFile != null) {
            writePcmToWav(sized, targetSampleRate, outputBgWavFile)
        }
        return sized
    }

    internal fun isolateBackgroundMusicBed(
        left: FloatArray,
        right: FloatArray?,
        sampleRate: Int,
        dialogueWindows: List<Pair<Long, Long>>
    ): ShortArray {
        val n = left.size
        if (n == 0) return ShortArray(0)

        val speechActivity = FloatArray(n)
        val rampSamples = ((sampleRate * 60) / 1000).coerceAtLeast(1)
        for ((rawStart, rawEnd) in dialogueWindows) {
            val startIdx = ((rawStart.coerceAtLeast(0L) * sampleRate) / 1000L).toInt().coerceIn(0, n)
            val endIdx = ((rawEnd.coerceAtLeast(rawStart) * sampleRate) / 1000L).toInt().coerceIn(startIdx, n)
            val fadeInStart = (startIdx - rampSamples).coerceAtLeast(0)
            val fadeOutEnd = (endIdx + rampSamples).coerceAtMost(n)
            for (i in fadeInStart until fadeOutEnd) {
                val act = when {
                    i < startIdx -> (i - fadeInStart).toFloat() / rampSamples.toFloat()
                    i >= endIdx -> 1.0f - ((i - endIdx).toFloat() / rampSamples.toFloat())
                    else -> 1.0f
                }.coerceIn(0f, 1f)
                if (act > speechActivity[i]) speechActivity[i] = act
            }
        }

        val rArr = if (right != null && right.size == n) right else null
        var midSq = 0.0
        var sideSq = 0.0
        val mid = FloatArray(n)
        val side = FloatArray(n)

        if (rArr != null) {
            for (i in 0 until n) {
                val m = 0.5f * (left[i] + rArr[i])
                val s = 0.5f * (left[i] - rArr[i])
                mid[i] = m
                side[i] = s
                midSq += m * m
                sideSq += s * s
            }
        } else {
            for (i in 0 until n) {
                val m = left[i]
                mid[i] = m
                midSq += m * m
            }
        }

        val midRms = kotlin.math.sqrt(midSq / n.toDouble())
        val sideRms = kotlin.math.sqrt(sideSq / n.toDouble())
        val isTrueStereo = rArr != null && sideRms >= midRms * 0.14 && sideRms > 45.0

        // Retain deep sub-bass / kick (<115Hz) from Mid while keeping male/female vocal fundamentals muted
        val rcTerm = 2.0 * kotlin.math.PI * 115.0
        val lpAlpha = (rcTerm / (sampleRate.toDouble() + rcTerm)).toFloat()
        var lpState = 0f

        val rawOut = FloatArray(n)
        var outSq = 0.0
        for (i in 0 until n) {
            lpState += lpAlpha * (mid[i] - lpState)
            val speechFactor = speechActivity[i]
            val sampleVal = if (isTrueStereo) {
                val vocalCanceled = side[i] * 0.78f + lpState * 0.40f
                val fullMusic = mid[i] * 0.65f + side[i] * 0.85f
                vocalCanceled * speechFactor + fullMusic * (1.0f - speechFactor)
            } else {
                val vocalSuppressedMono = lpState * 0.36f
                val fullMusicMono = mid[i] * 0.78f
                vocalSuppressedMono * speechFactor + fullMusicMono * (1.0f - speechFactor)
            }
            rawOut[i] = sampleVal
            outSq += sampleVal * sampleVal
        }

        val outRms = kotlin.math.sqrt(outSq / n.toDouble())
        val normGain = if (outRms > 30.0) (2400.0 / outRms).coerceIn(0.45, 1.15).toFloat() else 1.0f
        return ShortArray(n) { i ->
            (rawOut[i] * normGain).roundToInt().coerceIn(-20_000, 20_000).toShort()
        }
    }

    private fun decodeVideoAudioStereo24k(
        context: Context,
        videoUri: Uri,
        targetSampleRate: Int = 24000
    ): Pair<FloatArray, FloatArray?>? {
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
            if (audioTrackIndex == -1 || audioFormat == null) return null

            extractor.selectTrack(audioTrackIndex)
            val mime = audioFormat.getString(MediaFormat.KEY_MIME) ?: return null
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

            val pcmBytes = pcmByteStream.toByteArray()
            val ch = sourceChannels.coerceAtLeast(1)
            val totalFrames = pcmBytes.size / (2 * ch)
            if (totalFrames <= 0) return null

            val bb = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN)
            val leftRaw = FloatArray(totalFrames)
            val rightRaw = if (ch >= 2) FloatArray(totalFrames) else null
            for (frame in 0 until totalFrames) {
                leftRaw[frame] = bb.short.toFloat()
                if (ch >= 2) {
                    rightRaw!![frame] = bb.short.toFloat()
                    for (extra in 2 until ch) {
                        bb.short
                    }
                }
            }
            val leftResampled = resampleFloatPcm(leftRaw, sourceSampleRate, targetSampleRate)
            val rightResampled = rightRaw?.let { resampleFloatPcm(it, sourceSampleRate, targetSampleRate) }
            return leftResampled to rightResampled
        } catch (_: Throwable) {
            return null
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun resampleFloatPcm(input: FloatArray, inputRate: Int, outputRate: Int): FloatArray {
        if (input.isEmpty() || inputRate <= 0 || outputRate <= 0 || inputRate == outputRate) return input
        val ratio = inputRate.toDouble() / outputRate.toDouble()
        val outLen = (input.size / ratio).roundToInt().coerceAtLeast(1)
        return FloatArray(outLen) { i ->
            val srcPos = i * ratio
            val idx0 = srcPos.toInt().coerceIn(0, input.lastIndex)
            val idx1 = (idx0 + 1).coerceIn(0, input.lastIndex)
            val frac = (srcPos - idx0).toFloat()
            input[idx0] * (1.0f - frac) + input[idx1] * frac
        }
    }

    /**
     * Builds a single continuous WAV file whose duration matches [totalDurationMs] to the millisecond,
     * containing sequential, non-overlapping Myanmar Voiceover audio at natural pitch.
     */
    fun buildMasterVoiceoverWav(
        totalDurationMs: Long,
        clips: List<TimedPcmClip>,
        outputWavFile: File,
        sampleRate: Int = 24000,
        backgroundAudioPcm: ShortArray? = null,
        backgroundGain: Float = 0.0f
    ): Long {
        return buildSequentialVoiceoverWav(
            totalDurationMs = totalDurationMs,
            clips = clips,
            outputWavFile = outputWavFile,
            sampleRate = sampleRate,
            backgroundAudioPcm = backgroundAudioPcm,
            backgroundGain = backgroundGain
        ).totalDurationMs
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
