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
        assertTrue("Quiet speech RMS should increase noticeably ($maxAmp)", maxAmp > 1500)
        assertTrue("Peak must remain safely below Short.MAX_VALUE ($maxAmp)", maxAmp <= 31_000)
    }

    @Test
    fun `assignCharacterVoicesByGender matches female and male Nara voices cleanly`() {
        val segments = listOf(
            TimedSegment(0, 0L, 2000L, "Hello sir.", "မင်္ဂလာပါရှင့်။", speaker = "Speaker A", speakerGender = "female"),
            TimedSegment(1, 2200L, 4500L, "Good morning.", "မင်္ဂလာပါဗျာ။", speaker = "Speaker B", speakerGender = "male"),
            TimedSegment(2, 4800L, 6500L, "I'm ready.", "အသင့်ဖြစ်ပါပြီ။", speaker = "Speaker C", speakerGender = "female")
        )
        val map = StudioViewModel.assignCharacterVoicesByGender(
            segments = segments,
            supportedVoices = listOf("shoon", "thazin", "ko-banyar", "htet-myat"),
            defaultVoice = "shoon"
        )
        assertEquals("shoon", map["Speaker A"])
        assertEquals("ko-banyar", map["Speaker B"])
        assertEquals("thazin", map["Speaker C"])
    }
}
