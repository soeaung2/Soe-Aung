package com.example

import com.example.data.AudioPipeline
import com.example.data.TimedPcmClip
import com.example.data.TimedSegment
import com.example.ui.StudioViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.math.abs

class AudioAndAiUnitTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `master voiceover WAV always preserves full video duration never truncated to 3 seconds`() {
        val fullVideoDurationMs = 28_400L // 28.4 seconds
        val sampleRate = 24000

        // Simulate two timed Burmese TTS clips inside a 28.4s video
        val clip1Pcm = ShortArray(sampleRate * 2) { 1200 } // 2s clip at 1.0s..3.0s
        val clip2Pcm = ShortArray(sampleRate * 4) { 2400 } // 4s clip at 20.0s..23.0s

        val outWav = File(tempFolder.root, "master_full.wav")
        val builtDurationMs = AudioPipeline.buildMasterVoiceoverWav(
            totalDurationMs = fullVideoDurationMs,
            clips = listOf(
                TimedPcmClip(startMs = 1_000L, endMs = 3_000L, pcmSamples = clip1Pcm),
                TimedPcmClip(startMs = 20_000L, endMs = 23_000L, pcmSamples = clip2Pcm)
            ),
            outputWavFile = outWav,
            sampleRate = sampleRate,
            backgroundAudioPcm = null,
            backgroundGain = 0.0f
        )

        val probed = AudioPipeline.probeAudioFormatAndDuration(outWav)
        assertTrue("WAV file must exist", outWav.exists())
        assertTrue("Built duration must match full 28.4s video, not 3s", abs(builtDurationMs - fullVideoDurationMs) <= 10L)
        assertTrue("WAV header duration must match full 28.4s video", abs(probed.durationMs - fullVideoDurationMs) <= 10L)
        assertEquals(24000, probed.sampleRateHz)
        assertEquals(1, probed.channels)

        // Verify original background audio is removed (silent gaps are strictly 0) and dubbed voiceover sits at exact timestamps
        val decoded = AudioPipeline.decodeAudioFileToPcm24kMono(outWav, sampleRate)
        assertEquals((fullVideoDurationMs * sampleRate / 1000L).toInt(), decoded.size)
        assertEquals(0, decoded[100].toInt()) // silent before clip 1 (original audio removed)
        assertTrue("Clip 1 audio present at 1.5s", abs(decoded[(1.5 * sampleRate).toInt()].toInt()) > 500)
        assertEquals(0, decoded[(10.0 * sampleRate).toInt()].toInt()) // 10s silent gap (no original background leak)
        assertTrue("Clip 2 audio present at 21s", abs(decoded[(21.0 * sampleRate).toInt()].toInt()) > 1000)
    }

    @Test
    fun `fitPcmToSlot caps compression at natural speaking speed and never chipmunks`() {
        assertEquals(1.28, AudioPipeline.MAX_NATURAL_SPEED, 0.001)
        val input2Sec = ShortArray(48_000) { i -> ((i % 100) * 80).toShort() }
        // Target 1.0s (required ratio 2.0x > 1.28x): applied ratio is capped at 1.28x + clamped smoothly to 24_000 samples
        val fitted = AudioPipeline.fitPcmToSlot(input2Sec, 24_000)
        assertEquals(24_000, fitted.size)
        // Target 1.67s (40_000 samples, required ratio 1.2x <= 1.28x): fits cleanly at 1.2x natural speed
        val fittedNatural = AudioPipeline.fitPcmToSlot(input2Sec, 40_000)
        assertEquals(40_000, fittedNatural.size)
    }

    @Test
    fun `probeAudioFormatAndDuration rejects corrupt or tiny files`() {
        val corruptFile = File(tempFolder.root, "corrupt.wav").apply { writeBytes(ByteArray(16)) }
        val result = AudioPipeline.probeAudioFormatAndDuration(corruptFile)
        assertEquals(0L, result.durationMs)
        assertEquals(0, result.sampleRateHz)
    }

    @Test
    fun `wav write and parse roundtrip preserves audio samples`() {
        val wavFile = File(tempFolder.root, "roundtrip.wav")
        val input = ShortArray(2400) { i -> ((i % 200) * 50).toShort() }
        AudioPipeline.writePcmToWav(input, 24000, wavFile)
        val parsed = AudioPipeline.parseWavToMonoPcm(wavFile.readBytes(), 24000)
        assertNotNull(parsed)
        assertEquals(input.size, parsed!!.size)
        assertEquals(input[500], parsed[500])
    }

    @Test
    fun `trimSilenceWithFade removes leading and trailing silence for crisp actor sync`() {
        val sampleRate = 24000
        val leadingSilence = ShortArray(sampleRate / 2) { 0 } // 500ms silence
        val activeSpeech = ShortArray(sampleRate / 2) { 4500 } // 500ms speech
        val trailingSilence = ShortArray(sampleRate / 2) { 0 } // 500ms silence
        val full = leadingSilence + activeSpeech + trailingSilence

        val trimmed = AudioPipeline.trimSilenceWithFade(full, sampleRate)
        assertTrue("Trimmed clip should strip most silence", trimmed.size < full.size - (sampleRate / 2))
        assertTrue("Trimmed clip retains spoken energy", trimmed.any { abs(it.toInt()) > 3000 })
    }

    @Test
    fun `normalizeVoiceoverRms balances soft character audio cleanly without clipping`() {
        val quiet = ShortArray(4800) { i -> if (i % 2 == 0) 900 else -900 }
        val normalized = AudioPipeline.normalizeVoiceoverRms(quiet)
        val maxAmp = normalized.maxOf { abs(it.toInt()) }
        assertTrue("Quiet speech RMS should increase gently ($maxAmp)", maxAmp > 1250)
        assertTrue("Peak must remain safely below Short.MAX_VALUE ($maxAmp)", maxAmp <= 31_000)
    }

    @Test
    fun `resolveConsistentVoice keeps one uniform narrator voice across entire video`() {
        val voices = listOf("shoon", "thazin", "ko-banyar", "htet-myat")
        assertEquals("ko-banyar", StudioViewModel.resolveConsistentVoice(voices, "ko-banyar"))
        assertEquals("shoon", StudioViewModel.resolveConsistentVoice(voices, "unknown-voice"))
    }

    @Test
    fun `buildSequentialVoiceoverWav never overlaps sentences and plays one after another`() {
        val sampleRate = 24000
        // Clip 1 starts at 1.0s and runs 3.5s (ends at 4.5s)
        val clip1 = ShortArray((sampleRate * 3.5).toInt()) { 3000 }
        // Clip 2 original timestamp is 2.5s (would overlap clip 1 if not serialized!)
        val clip2 = ShortArray(sampleRate * 2) { 3500 }

        val outWav = File(tempFolder.root, "sequential_no_overlap.wav")
        val res = AudioPipeline.buildSequentialVoiceoverWav(
            totalDurationMs = 15_000L,
            clips = listOf(
                TimedPcmClip(startMs = 1_000L, endMs = 3_000L, pcmSamples = clip1),
                TimedPcmClip(startMs = 2_500L, endMs = 4_500L, pcmSamples = clip2)
            ),
            outputWavFile = outWav,
            sampleRate = sampleRate,
            minGapMs = 140L
        )

        assertEquals(2, res.placedWindows.size)
        val first = res.placedWindows[0]
        val second = res.placedWindows[1]
        assertTrue("First clip finishes around 4.5s (${first.actualEndMs}ms)", first.actualEndMs >= 4_400L)
        assertTrue(
            "Second clip (${second.actualStartMs}ms) MUST start AFTER first (${first.actualEndMs}ms) + gap",
            second.actualStartMs >= first.actualEndMs + 130L
        )
    }

    @Test
    fun `timeScalePreservePitch keeps adult vocal pitch without turning into child voice`() {
        val sampleRate = 24000
        val inputFreqHz = 160.0
        val twoSeconds = ShortArray(sampleRate * 2) { i ->
            (kotlin.math.sin(2.0 * kotlin.math.PI * inputFreqHz * i / sampleRate) * 6000.0).toInt().toShort()
        }

        val scaled = AudioPipeline.timeScalePreservePitch(twoSeconds, (sampleRate * 1.6).toInt(), sampleRate)
        assertEquals((sampleRate * 1.6).toInt(), scaled.size)

        // Measure dominant frequency in middle half-second via zero-crossings
        val midStart = sampleRate / 2
        val midEnd = midStart + (sampleRate / 2)
        var risingZeroCrossings = 0
        for (i in midStart until midEnd - 1) {
            if (scaled[i] <= 0 && scaled[i + 1] > 0) risingZeroCrossings++
        }
        val measuredHz = risingZeroCrossings * 2.0
        assertTrue(
            "Pitch must stay close to ${inputFreqHz}Hz (no child/chipmunk shift), measured=${measuredHz}Hz",
            abs(measuredHz - inputFreqHz) <= 15.0
        )
    }

    @Test
    fun `buildSequentialVoiceoverWav at 1_35x scales timeline, timestamps, and speech cleanly without overlap`() {
        val sampleRate = 24000
        val clip1 = ShortArray((sampleRate * 2.7).toInt()) { 3000 }
        val clip2 = ShortArray((sampleRate * 2.7).toInt()) { 3200 }

        val outWav = File(tempFolder.root, "sequential_135x.wav")
        val res = AudioPipeline.buildSequentialVoiceoverWav(
            totalDurationMs = 13_500L,
            clips = listOf(
                TimedPcmClip(startMs = 1_350L, endMs = 4_050L, pcmSamples = clip1),
                TimedPcmClip(startMs = 5_400L, endMs = 8_100L, pcmSamples = clip2)
            ),
            outputWavFile = outWav,
            sampleRate = sampleRate,
            minGapMs = 140L,
            playbackSpeed = 1.35
        )

        assertTrue("13500ms / 1.35 should equal ~10000ms (got ${res.totalDurationMs}ms)", abs(res.totalDurationMs - 10_000L) <= 20L)
        assertEquals(2, res.placedWindows.size)
        val first = res.placedWindows[0]
        val second = res.placedWindows[1]
        assertTrue("First start scaled to ~1000ms (${first.actualStartMs}ms)", abs(first.actualStartMs - 1000L) <= 25L)
        assertTrue("First duration scaled to ~2000ms (${first.actualEndMs - first.actualStartMs}ms)", abs((first.actualEndMs - first.actualStartMs) - 2000L) <= 80L)
        assertTrue("Second clip (${second.actualStartMs}ms) must not overlap first (${first.actualEndMs}ms)", second.actualStartMs >= first.actualEndMs + 80L)
    }

    @Test
    fun `crisp energetic voiceover boosts loudness and speaking pace while keeping video at 1_0x`() {
        val sampleRate = 24000
        val clip1 = ShortArray(sampleRate * 2) { i ->
            (kotlin.math.sin(2.0 * kotlin.math.PI * 180.0 * i / sampleRate) * 2800.0).toInt().toShort()
        }
        val outWav = File(tempFolder.root, "crisp_energetic.wav")
        val res = AudioPipeline.buildSequentialVoiceoverWav(
            totalDurationMs = 10_000L,
            clips = listOf(TimedPcmClip(startMs = 500L, endMs = 2500L, pcmSamples = clip1)),
            outputWavFile = outWav,
            sampleRate = sampleRate,
            minGapMs = 95L,
            playbackSpeed = 1.0,
            voiceTempo = 1.15
        )
        assertTrue("Video duration remains 1.0x (~10000ms, got ${res.totalDurationMs}ms)", abs(res.totalDurationMs - 10_000L) <= 20L)
        assertEquals(1, res.placedWindows.size)
        val placedDurMs = res.placedWindows[0].actualEndMs - res.placedWindows[0].actualStartMs
        assertTrue("Voiceover duration should be brisker (~1739ms vs 2000ms, got ${placedDurMs}ms)", placedDurMs in 1600L..1860L)

        val decoded = AudioPipeline.decodeAudioFileToPcm24kMono(outWav, sampleRate)
        val activeSlice = decoded.sliceArray((0.7 * sampleRate).toInt() until (2.0 * sampleRate).toInt())
        val peak = activeSlice.maxOf { abs(it.toInt()) }
        assertTrue("Voiceover should be noticeably louder and crisp without clipping ($peak)", peak in 6000..30_800)
    }

    @Test
    fun `isolateBackgroundMusicBed mutes center-panned dialogue while preserving stereo background music`() {
        val sampleRate = 24000
        val totalSamples = sampleRate * 4 // 4s
        val left = FloatArray(totalSamples)
        val right = FloatArray(totalSamples)

        for (i in 0 until totalSamples) {
            // Stereo music/SFX: opposite/wide phase across L & R
            val musicL = (kotlin.math.sin(2.0 * kotlin.math.PI * 520.0 * i / sampleRate) * 2400.0).toFloat()
            val musicR = (-kotlin.math.sin(2.0 * kotlin.math.PI * 520.0 * i / sampleRate) * 2400.0).toFloat()
            // Centered spoken dialogue ONLY during 1.0s..2.5s (1000Hz identical on L & R)
            val speech = if (i in sampleRate until (sampleRate * 5) / 2) {
                (kotlin.math.sin(2.0 * kotlin.math.PI * 1000.0 * i / sampleRate) * 6500.0).toFloat()
            } else 0f
            left[i] = musicL + speech
            right[i] = musicR + speech
        }

        val bg = AudioPipeline.isolateBackgroundMusicBed(
            left = left,
            right = right,
            sampleRate = sampleRate,
            dialogueWindows = listOf(1000L to 2500L)
        )
        assertEquals(totalSamples, bg.size)

        // Check speech window (1.2s..2.2s): 520Hz music survives while centered 1000Hz dialogue is canceled!
        // Measure zero-crossings per second: 520Hz -> ~1040 ZC/s vs 1000Hz -> ~2000 ZC/s (or rising crossings ~520 vs ~1000)
        var risingCrossings = 0
        val startCheck = (sampleRate * 1.2).toInt()
        val endCheck = (sampleRate * 2.2).toInt()
        var maxInSpeechWindow = 0
        for (i in startCheck until endCheck - 1) {
            if (bg[i] <= 0 && bg[i + 1] > 0) risingCrossings++
            val a = abs(bg[i].toInt())
            if (a > maxInSpeechWindow) maxInSpeechWindow = a
        }
        assertTrue("Preserved stereo background music must be clearly audible ($maxInSpeechWindow)", maxInSpeechWindow > 1500)
        assertTrue("Dominant frequency in dialogue window must stay ~520Hz BGM, not 1000Hz dialogue (got ${risingCrossings}Hz)", risingCrossings in 480..580)
    }

    @Test
    fun `buildSequentialVoiceoverWav fits 100 percent of dense dialogue clips without dropping trailing sentences`() {
        val sampleRate = 24000
        // 24 clips * 1.1s = 26.4s raw speech packed into a 20.0s video
        val denseClips = (0 until 24).map { idx ->
            val start = idx * 800L
            val pcm = ShortArray((sampleRate * 1.1).toInt()) { 2800 }
            TimedPcmClip(startMs = start, endMs = start + 800L, pcmSamples = pcm)
        }
        val outWav = File(tempFolder.root, "dense_tail_safe.wav")
        val res = AudioPipeline.buildSequentialVoiceoverWav(
            totalDurationMs = 20_000L,
            clips = denseClips,
            outputWavFile = outWav,
            sampleRate = sampleRate,
            minGapMs = 95L,
            playbackSpeed = 1.0,
            voiceTempo = 1.15
        )
        assertEquals("Every single clip including final tail lines must be placed", 24, res.placedWindows.size)
        for (i in 1 until res.placedWindows.size) {
            assertTrue(
                "Clips must stay sequential without overlap (${res.placedWindows[i - 1].actualEndMs} <= ${res.placedWindows[i].actualStartMs})",
                res.placedWindows[i].actualStartMs >= res.placedWindows[i - 1].actualEndMs
            )
        }
        assertTrue("Last clip must fit inside 20s video (${res.placedWindows.last().actualEndMs}ms)", res.placedWindows.last().actualEndMs <= 20_000L)
    }

    @Test
    fun `default BlurMaskConfig aligns with SubtitleStyleConfig to cover burned-in captions`() {
        val sub = com.example.data.SubtitleStyleConfig()
        val blur = com.example.data.BlurMaskConfig()
        assertEquals(sub.verticalPositionFraction, blur.verticalPositionFraction, 0.01f)
        assertTrue("Blur height must generously span caption zone (${blur.heightFraction})", blur.heightFraction >= 0.14f)
        assertTrue("Blur width must span subtitle width (${blur.widthFraction})", blur.widthFraction >= 0.88f)
    }

    @Test
    fun `shapeExpressiveProsody creates natural pitch rise and fall contour across sentence without changing duration`() {
        val sampleRate = 24000
        val inputFreqHz = 180.0
        val input = ShortArray(sampleRate * 2) { i ->
            (kotlin.math.sin(2.0 * kotlin.math.PI * inputFreqHz * i / sampleRate) * 6500.0).toInt().toShort()
        }

        fun measureHz(arr: ShortArray, fromIdx: Int, toIdx: Int): Double {
            var crossings = 0
            for (i in fromIdx until toIdx - 1) {
                if (arr[i] <= 0 && arr[i + 1] > 0) crossings++
            }
            val sec = (toIdx - fromIdx).toDouble() / sampleRate.toDouble()
            return crossings / sec
        }

        val targetSamples = (sampleRate * 1.8).toInt()
        val questionOut = AudioPipeline.shapeExpressiveProsody(
            samples = input,
            targetSamples = targetSamples,
            sampleRate = sampleRate,
            emotion = com.example.data.VoiceEmotion.QUESTION,
            intensity = 0.9f
        )
        assertEquals(targetSamples, questionOut.size)
        val qStartHz = measureHz(questionOut, (targetSamples * 0.12).toInt(), (targetSamples * 0.35).toInt())
        val qTailHz = measureHz(questionOut, (targetSamples * 0.72).toInt(), (targetSamples * 0.94).toInt())
        assertTrue("Question inflection must rise cleanly at sentence tail ($qStartHz Hz -> $qTailHz Hz)", qTailHz > qStartHz + 6.0)

        val sadOut = AudioPipeline.shapeExpressiveProsody(
            samples = input,
            targetSamples = targetSamples,
            sampleRate = sampleRate,
            emotion = com.example.data.VoiceEmotion.SAD,
            intensity = 0.9f
        )
        assertEquals(targetSamples, sadOut.size)
        val sStartHz = measureHz(sadOut, (targetSamples * 0.12).toInt(), (targetSamples * 0.35).toInt())
        val sTailHz = measureHz(sadOut, (targetSamples * 0.72).toInt(), (targetSamples * 0.94).toInt())
        assertTrue("Sad inflection must gently fall at sentence tail ($sStartHz Hz -> $sTailHz Hz)", sTailHz < sStartHz - 4.0)
    }

    @Test
    fun `buildSequentialVoiceoverWav varies pace, loudness contrast, and pauses by emotion cleanly`() {
        val sampleRate = 24000
        val urgentSrc = ShortArray(sampleRate * 2) { i ->
            (kotlin.math.sin(2.0 * kotlin.math.PI * 190.0 * i / sampleRate) * 3000.0).toInt().toShort()
        }
        val sadSrc = ShortArray(sampleRate * 2) { i ->
            (kotlin.math.sin(2.0 * kotlin.math.PI * 190.0 * i / sampleRate) * 3000.0).toInt().toShort()
        }

        val outWav = File(tempFolder.root, "emotional_contrast.wav")
        val res = AudioPipeline.buildSequentialVoiceoverWav(
            totalDurationMs = 10_000L,
            clips = listOf(
                TimedPcmClip(
                    startMs = 200L,
                    endMs = 2200L,
                    pcmSamples = urgentSrc,
                    emotion = com.example.data.VoiceEmotion.URGENT,
                    emotionalIntensity = 0.95f
                ),
                TimedPcmClip(
                    startMs = 2300L,
                    endMs = 4300L,
                    pcmSamples = sadSrc,
                    emotion = com.example.data.VoiceEmotion.SAD,
                    emotionalIntensity = 0.90f,
                    hasPauseEllipsis = true
                )
            ),
            outputWavFile = outWav,
            sampleRate = sampleRate,
            minGapMs = 100L,
            playbackSpeed = 1.0,
            voiceTempo = 1.15
        )

        assertEquals(2, res.placedWindows.size)
        val urgentWin = res.placedWindows[0]
        val sadWin = res.placedWindows[1]
        val urgentDur = urgentWin.actualEndMs - urgentWin.actualStartMs
        val sadDur = sadWin.actualEndMs - sadWin.actualStartMs
        assertTrue("Urgent line ($urgentDur ms) must speak noticeably faster than Sad line ($sadDur ms)", urgentDur < sadDur - 150L)
        assertTrue("Emotional transition into Sad/ellipsis line gets generous breath pause (${sadWin.actualStartMs - urgentWin.actualEndMs}ms)", (sadWin.actualStartMs - urgentWin.actualEndMs) >= 165L)

        val decoded = AudioPipeline.decodeAudioFileToPcm24kMono(outWav, sampleRate)
        fun sliceRms(startMs: Long, endMs: Long): Double {
            val s0 = ((startMs + 150L) * sampleRate / 1000L).toInt().coerceIn(0, decoded.lastIndex)
            val s1 = ((endMs - 150L) * sampleRate / 1000L).toInt().coerceIn(s0 + 1, decoded.size)
            var sum = 0.0
            for (k in s0 until s1) sum += decoded[k].toDouble() * decoded[k].toDouble()
            return kotlin.math.sqrt(sum / (s1 - s0).coerceAtLeast(1))
        }
        val urgentRms = sliceRms(urgentWin.actualStartMs, urgentWin.actualEndMs)
        val sadRms = sliceRms(sadWin.actualStartMs, sadWin.actualEndMs)
        assertTrue("Urgent line RMS ($urgentRms) must have stronger dynamic punch than tender Sad line ($sadRms)", urgentRms > sadRms + 1200.0)
    }
}
