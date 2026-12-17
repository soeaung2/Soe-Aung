package com.example

import com.example.data.AudioPipeline
import com.example.data.TimedPcmClip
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
        val clip2Pcm = ShortArray(sampleRate * 4) { 2400 } // 4s clip at 20.0s..23.0s (compressed to fit slot)

        val outWav = File(tempFolder.root, "master_full.wav")
        val builtDurationMs = AudioPipeline.buildMasterVoiceoverWav(
            totalDurationMs = fullVideoDurationMs,
            clips = listOf(
                TimedPcmClip(startMs = 1_000L, endMs = 3_000L, pcmSamples = clip1Pcm),
                TimedPcmClip(startMs = 20_000L, endMs = 23_000L, pcmSamples = clip2Pcm)
            ),
            outputWavFile = outWav,
            sampleRate = sampleRate
        )

        val probedWavDurationMs = AudioPipeline.readWavDurationMs(outWav)
        assertTrue("WAV file must exist", outWav.exists())
        assertTrue("Built duration must match full 28.4s video, not 3s", abs(builtDurationMs - fullVideoDurationMs) <= 10L)
        assertTrue("WAV header duration must match full 28.4s video", abs(probedWavDurationMs - fullVideoDurationMs) <= 10L)

        // Verify audio energy actually sits at 1s and 20s timestamps and silent gaps remain quiet
        val decoded = AudioPipeline.decodeAudioFileToPcm24kMono(outWav, sampleRate)
        assertEquals((fullVideoDurationMs * sampleRate / 1000L).toInt(), decoded.size)
        assertEquals(0, decoded[100].toInt()) // 0.004s silent before clip 1
        assertTrue("Clip 1 audio present at 1.5s", abs(decoded[(1.5 * sampleRate).toInt()].toInt()) > 500)
        assertEquals(0, decoded[(10.0 * sampleRate).toInt()].toInt()) // 10s silent gap
        assertTrue("Clip 2 audio present at 21s", abs(decoded[(21.0 * sampleRate).toInt()].toInt()) > 1000)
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
}
