package com.example

import android.app.Application
import android.content.Context
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.AiServiceClients
import com.example.data.ApiKeysConfig
import com.example.data.ApiProvidersDiagnosticsState
import com.example.data.AudioPipeline
import com.example.data.DialogueTtsStatus
import com.example.data.EditorBottomTab
import com.example.data.EditorToolTab
import com.example.data.NaraConnectionStatus
import com.example.data.NaraTtsDiagnosticsState
import com.example.data.ProcessStepState
import com.example.data.ProcessStepType
import com.example.data.ProviderConnectionStatus
import com.example.data.StepStatus
import com.example.data.SttProvider
import com.example.data.TimedSegment
import com.example.media.RenderOutput
import com.example.ui.StudioUiState
import com.example.ui.StudioViewModel
import com.example.ui.components.SettingsSheet
import com.example.ui.screens.EditorScreen
import com.example.ui.screens.ProcessingScreen
import com.example.ui.theme.BurmaDubTheme
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BurmaDubEndToEndTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `editor screen shows NT Recap header, sticky 9x16 preview, bottom navigation, and removes logo upload`() {
        var selectedBottomTab: EditorBottomTab? = null
        val state = StudioUiState(activeBottomTab = EditorBottomTab.WATERMARK)

        composeRule.setContent {
            BurmaDubTheme(darkTheme = false) {
                EditorScreen(
                    uiState = state,
                    onVideoPicked = {},
                    onSelectBottomTab = { selectedBottomTab = it },
                    onUpdateSubtitle = {},
                    onUpdateBlur = {},
                    onUpdateBranding = {},
                    onMoveWatermarkDelta = { _, _ -> },
                    onSelectSttProvider = {},
                    onSelectNaraVoice = {},
                    onToggleNormalizeNumbers = {},
                    onSaveGroqKey = {},
                    onTestGroqConnection = {},
                    onSaveAssemblyKey = {},
                    onTestAssemblyConnection = {},
                    onSaveNaraSettings = { _, _, _, _ -> },
                    onTestNaraConnection = { _, _ -> },
                    onTestNaraVoice = { _, _, _, _ -> },
                    onReplayTestAudio = {},
                    onSaveAllKeys = {},
                    onOpenSettings = {},
                    onStartClick = {},
                    canStartCheck = { false to "Video required" },
                    onClearToast = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("brand_title").assertTextContains("NT Recap")
        composeRule.onNodeWithTag("upload_video_dropzone").assertIsDisplayed()
        composeRule.onNodeWithTag("start_button").assertIsDisplayed()
        composeRule.onNodeWithTag("editor_bottom_nav").assertIsDisplayed()

        // Logo upload & logo placeholder must be completely absent
        composeRule.onNodeWithTag("pick_logo_button").assertDoesNotExist()
        composeRule.onNodeWithTag("draggable_circular_logo").assertDoesNotExist()

        // Watermark text controls must be visible on WATERMARK tab
        composeRule.onNodeWithTag("watermark_settings_section").assertExists()
        composeRule.onNodeWithTag("watermark_name_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("watermark_size_slider").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("watermark_alpha_slider").performScrollTo().assertIsDisplayed()

        // Bottom navigation switches tabs cleanly
        composeRule.onNodeWithTag("bottom_nav_VOICE").performClick()
        assertEquals(EditorBottomTab.VOICE, selectedBottomTab)
        composeRule.onNodeWithTag("bottom_nav_API_KEYS").performClick()
        assertEquals(EditorBottomTab.API_KEYS, selectedBottomTab)
    }

    @Test
    fun `tapping editor controls updates ViewModel live for subtitle outline, frosted blur, and NT Recap watermark`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = StudioViewModel(app)

        vm.selectToolTab(EditorToolTab.SUBTITLE_STYLE)
        assertEquals(EditorToolTab.SUBTITLE_STYLE, vm.uiState.value.activeToolTab)
        assertEquals(EditorBottomTab.SUBTITLES, vm.uiState.value.activeBottomTab)
        vm.updateSubtitleStyle {
            it.copy(
                textColorArgb = AndroidColor.YELLOW,
                outlineColorArgb = AndroidColor.RED,
                isBold = true,
                verticalPositionFraction = 0.65f
            )
        }
        assertEquals(AndroidColor.YELLOW, vm.uiState.value.subtitleStyle.textColorArgb)
        assertEquals(AndroidColor.RED, vm.uiState.value.subtitleStyle.outlineColorArgb)
        assertTrue(vm.uiState.value.subtitleStyle.isBold)
        assertEquals(0.65f, vm.uiState.value.subtitleStyle.verticalPositionFraction, 0.001f)

        vm.selectToolTab(EditorToolTab.ORIGINAL_BLUR)
        assertEquals(EditorToolTab.ORIGINAL_BLUR, vm.uiState.value.activeToolTab)
        vm.updateBlurMask {
            it.copy(
                enabled = true,
                verticalPositionFraction = 0.88f,
                widthFraction = 0.90f,
                heightFraction = 0.14f,
                frostIntensity = 0.55f
            )
        }
        assertEquals(0.88f, vm.uiState.value.blurMask.verticalPositionFraction, 0.001f)
        assertEquals(0.90f, vm.uiState.value.blurMask.widthFraction, 0.001f)

        vm.selectBottomTab(EditorBottomTab.WATERMARK)
        assertEquals(EditorBottomTab.WATERMARK, vm.uiState.value.activeBottomTab)
        vm.moveWatermarkByDelta(-0.30f, 0.60f)
        vm.updateBranding { it.copy(watermarkText = "NT Recap Official") }

        assertEquals("NT Recap Official", vm.uiState.value.branding.watermarkText)
        assertTrue(vm.uiState.value.branding.watermarkXFraction in 0.10f..0.90f)
        assertTrue(vm.uiState.value.branding.watermarkYFraction in 0.05f..0.95f)
    }

    @Test
    fun `settings sheet shows three separate API cards with Save, Test Connection, Connection Status, and Nara Test Voice`() {
        var savedConfig: ApiKeysConfig? = null
        var testedGroqKey: String? = null
        var testedAssemblyKey: String? = null
        var testedNaraUrl: String? = null
        var testedNaraToken: String? = null
        var testedNaraVoiceId: String? = null

        val providersDiag = ApiProvidersDiagnosticsState(
            groqStatus = ProviderConnectionStatus.CONNECTED,
            groqMessage = "Connected ✓ (12 models available)",
            assemblyStatus = ProviderConnectionStatus.NOT_TESTED,
            assemblyMessage = "Not tested yet"
        )
        val naraDiag = NaraTtsDiagnosticsState(
            connectionStatus = NaraConnectionStatus.SCHEMA_VERIFIED,
            schemaStatusMessage = "Schema OK: /generate (text, voice, normalize_numbers)",
            availableVoices = listOf("shoon", "thazin")
        )

        composeRule.setContent {
            BurmaDubTheme(darkTheme = false) {
                SettingsSheet(
                    currentKeys = ApiKeysConfig(),
                    providersDiagnostics = providersDiag,
                    naraDiagnostics = naraDiag,
                    onDismiss = {},
                    onSaveAndChange = { savedConfig = it },
                    onSaveGroqKey = {},
                    onTestGroqConnection = { testedGroqKey = it },
                    onSaveAssemblyKey = {},
                    onTestAssemblyConnection = { testedAssemblyKey = it },
                    onSaveNaraSettings = { _, _, _, _ -> },
                    onTestNaraConnection = { url, token ->
                        testedNaraUrl = url
                        testedNaraToken = token
                    },
                    onTestNaraVoice = { url, token, voiceId, _ ->
                        testedNaraUrl = url
                        testedNaraToken = token
                        testedNaraVoiceId = voiceId
                    },
                    onReplayTestAudio = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Card A: Groq API
        composeRule.onNodeWithTag("groq_key_input").performScrollTo().performTextInput("gsk_test_123")
        composeRule.onNodeWithTag("groq_connection_status").performScrollTo().assertTextContains("Connected", substring = true)
        composeRule.onNodeWithTag("groq_test_connection_button").performScrollTo().performClick()
        assertEquals("gsk_test_123", testedGroqKey)

        // Card B: AssemblyAI
        composeRule.onNodeWithTag("assembly_key_input").performScrollTo().performTextInput("aai_test_456")
        composeRule.onNodeWithTag("assembly_connection_status").performScrollTo().assertTextContains("Not Tested", substring = true)
        composeRule.onNodeWithTag("assembly_test_connection_button").performScrollTo().performClick()
        assertEquals("aai_test_456", testedAssemblyKey)

        // Card C: Nara Mini V1 TTS
        composeRule.onNodeWithTag("nara_gradio_url_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("nara_hf_token_input").performScrollTo().performTextInput("hf_secret_token")
        composeRule.onNodeWithTag("nara_connection_status").performScrollTo().assertTextContains("Schema Ready", substring = true)
        composeRule.onNodeWithTag("nara_schema_status").performScrollTo().assertTextContains("/generate", substring = true)

        composeRule.onNodeWithTag("nara_voice_chip_shoon").performScrollTo().assertIsEnabled()
        composeRule.onNodeWithTag("nara_voice_chip_thazin").performScrollTo().assertIsEnabled()
        composeRule.onNodeWithTag("nara_voice_chip_ko-banyar").performScrollTo().assertIsNotEnabled()

        composeRule.onNodeWithTag("nara_test_connection_button").performScrollTo().performClick()
        assertEquals(ApiKeysConfig.DEFAULT_NARA_GRADIO_URL, testedNaraUrl)
        assertEquals("hf_secret_token", testedNaraToken)

        composeRule.onNodeWithTag("nara_voice_chip_thazin").performScrollTo().performClick()
        composeRule.onNodeWithTag("nara_test_voice_button").performScrollTo().performClick()
        assertEquals("thazin", testedNaraVoiceId)

        composeRule.onNodeWithTag("save_and_change_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals("gsk_test_123", savedConfig?.groqApiKey)
        assertEquals("aai_test_456", savedConfig?.assemblyAiApiKey)
        assertEquals(ApiKeysConfig.DEFAULT_NARA_GRADIO_URL, savedConfig?.naraGradioUrl)
        assertEquals("hf_secret_token", savedConfig?.naraHfToken)
        assertTrue(savedConfig?.hasRequiredKeys() == true)
    }

    @Test
    fun `settings sheet surfaces connection errors visibly without faking success`() {
        val errorDiag = NaraTtsDiagnosticsState(
            connectionStatus = NaraConnectionStatus.ERROR,
            schemaStatusMessage = "Schema ရယူ၍မရပါ",
            errorMessage = "Private Hugging Face Space ဖြစ်သောကြောင့် HF Token ဖြည့်သွင်းပေးပါ (HTTP 401)။"
        )

        composeRule.setContent {
            BurmaDubTheme(darkTheme = false) {
                SettingsSheet(
                    currentKeys = ApiKeysConfig(),
                    naraDiagnostics = errorDiag,
                    onDismiss = {},
                    onSaveAndChange = {},
                    onTestNaraConnection = { _, _ -> },
                    onTestNaraVoice = { _, _, _, _ -> },
                    onReplayTestAudio = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("nara_connection_status").performScrollTo().assertTextContains("Connection Error", substring = true)
        composeRule.onNodeWithTag("nara_error_message").performScrollTo().assertTextContains("HTTP 401", substring = true)
    }

    @Test
    fun `processing screen shows percentage, 7 checkmarks, character dialogue voice editor, and 720x1280 download`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dummyMp4 = File(context.cacheDir, "test_full_45s.mp4").apply { writeBytes(ByteArray(2048)) }

        val completedSteps = ProcessStepType.entries.map {
            ProcessStepState(type = it, status = StepStatus.COMPLETED, detail = "Done")
        }
        val dialogueSegments = listOf(
            TimedSegment(
                index = 0,
                startMs = 500L,
                endMs = 3100L,
                originalText = "Hello there!",
                burmeseText = "မင်္ဂလာပါ။",
                speaker = "Speaker A",
                assignedVoiceId = "shoon",
                ttsDurationMs = 1400L,
                ttsStatus = DialogueTtsStatus.READY
            ),
            TimedSegment(
                index = 1,
                startMs = 3500L,
                endMs = 6400L,
                originalText = "How are you?",
                burmeseText = "နေကောင်းလားဗျာ။",
                speaker = "Speaker B",
                assignedVoiceId = "ko-banyar",
                ttsDurationMs = 1600L,
                ttsStatus = DialogueTtsStatus.READY
            )
        )

        val state = StudioUiState(
            overallPercent = 100,
            steps = completedSteps,
            timedSegments = dialogueSegments,
            characterVoices = mapOf("Speaker A" to "shoon", "Speaker B" to "ko-banyar"),
            renderOutput = RenderOutput(
                outputFile = dummyMp4,
                durationMs = 45_000L,
                fileSizeBytes = 12_500_000L
            )
        )

        var downloadClicked = false
        var selectedVoiceForB: String? = null
        composeRule.setContent {
            BurmaDubTheme(darkTheme = false) {
                ProcessingScreen(
                    uiState = state,
                    onBackClick = {},
                    onRetryClick = {},
                    onOpenSettingsClick = {},
                    onDownloadVideoClick = { downloadClicked = true },
                    onAssignCharacterVoice = { spk, voice ->
                        if (spk == "Speaker B") selectedVoiceForB = voice
                    }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("overall_percent_text").assertIsDisplayed()
        composeRule.onNodeWithText("100%").assertIsDisplayed()

        ProcessStepType.entries.forEach { stepType ->
            composeRule.onNodeWithTag("step_card_${stepType.name}").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("step_check_${stepType.name}").assertExists()
        }

        composeRule.onNodeWithTag("dialogue_voice_editor_section").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("char_voice_Speaker B_htet-myat").performScrollTo().performClick()
        assertEquals("htet-myat", selectedVoiceForB)
        composeRule.onNodeWithTag("dialogue_status_0").performScrollTo().assertTextContains("Ready", substring = true)
        composeRule.onNodeWithTag("dialogue_text_1").performScrollTo().assertTextContains("နေကောင်းလားဗျာ။", substring = true)

        composeRule.onNodeWithTag("video_download_button")
            .assertIsDisplayed()
            .assertTextContains("Video Download (45s)")
            .performClick()
        assertTrue(downloadClicked)
    }

    @Test
    fun `canStartProcessing validates video, Groq key, and Gradio URL`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = StudioViewModel(app)

        assertFalse(vm.canStartProcessing().first)

        vm.selectVideo(Uri.parse("content://media/external/video/media/99"))
        vm.saveAndChangeKeys(
            ApiKeysConfig(
                groqApiKey = "gsk_ok",
                assemblyAiApiKey = "aai_ok",
                naraGradioUrl = ApiKeysConfig.DEFAULT_NARA_GRADIO_URL,
                naraHfToken = "",
                sttProvider = SttProvider.ASSEMBLY_AI
            )
        )

        val deadline = System.currentTimeMillis() + 3000L
        while (!vm.canStartProcessing().first && System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
        }
        assertTrue(vm.canStartProcessing().first)
    }

    @Test
    fun `parseGradioInfoJson discovers exact generate endpoint and supported Burmese voices without guessing`() {
        val clients = AiServiceClients()
        val gradioInfoJson = JSONObject().apply {
            put(
                "named_endpoints",
                JSONObject().put(
                    "/generate",
                    JSONObject().put(
                        "parameters",
                        JSONArray()
                            .put(JSONObject().put("parameter_name", "text"))
                            .put(
                                JSONObject()
                                    .put("parameter_name", "voice")
                                    .put(
                                        "type",
                                        JSONObject().put(
                                            "enum",
                                            JSONArray()
                                                .put("shoon")
                                                .put("thazin")
                                                .put("ko-banyar")
                                                .put("htet-myat")
                                        )
                                    )
                            )
                            .put(JSONObject().put("parameter_name", "normalize_numbers"))
                    )
                )
            )
        }

        val parsed = clients.parseGradioInfoJson(gradioInfoJson, hasToken = false)
        assertEquals("/generate", parsed.endpointName)
        assertEquals(listOf("text", "voice", "normalize_numbers"), parsed.parameterNames)
        assertEquals(listOf("shoon", "thazin", "ko-banyar", "htet-myat"), parsed.supportedVoices)
        assertTrue(parsed.supportsNormalizeNumbers)
        assertTrue(parsed.authMode.contains("Public Space"))

        val ssePayload = """[{"path":"/tmp/gradio/abc/audio.wav","url":"https://hugging-apps-nara-mini-v1-tts.hf.space/gradio_api/file=/tmp/gradio/abc/audio.wav"}]"""
        val resolvedUrl = clients.extractGradioAudioUrl(ssePayload, "https://hugging-apps-nara-mini-v1-tts.hf.space")
        assertEquals("https://hugging-apps-nara-mini-v1-tts.hf.space/gradio_api/file=/tmp/gradio/abc/audio.wav", resolvedUrl)
    }

    @Test
    fun `fetchNaraGradioSchema and API test connections validate inputs cleanly`() = runBlocking {
        val clients = AiServiceClients()
        try {
            clients.fetchNaraGradioSchema("not-a-valid-url", "")
            fail("Expected IOException for invalid Gradio URL")
        } catch (expected: IOException) {
            assertTrue(expected.message!!.contains("https://"))
        }

        try {
            clients.testGroqConnection("")
            fail("Expected IOException for blank Groq key")
        } catch (expected: IOException) {
            assertTrue(expected.message!!.contains("Groq"))
        }

        try {
            clients.testAssemblyConnection("")
            fail("Expected IOException for blank AssemblyAI key")
        } catch (expected: IOException) {
            assertTrue(expected.message!!.contains("AssemblyAI"))
        }
    }

    @Test
    fun `assemblyai and groq whisper json parsing preserves exact millisecond timestamps and speaker labels`() {
        val clients = AiServiceClients()
        val assemblyJson = JSONObject().apply {
            put(
                "utterances",
                JSONArray().apply {
                    put(JSONObject().put("speaker", "A").put("start", 450L).put("end", 3200L).put("text", "Hello everyone, welcome back."))
                    put(JSONObject().put("speaker", "B").put("start", 3500L).put("end", 7800L).put("text", "Today we will test this camera."))
                }
            )
        }
        val assemblySegments = clients.parseAssemblySegments(assemblyJson)
        assertEquals(2, assemblySegments.size)
        assertEquals("Speaker A", assemblySegments[0].speaker)
        assertEquals("Speaker B", assemblySegments[1].speaker)
        assertEquals(450L, assemblySegments[0].startMs)
        assertEquals(7800L, assemblySegments[1].endMs)

        val longText = (1..26).joinToString(" ") { "word$it" }
        val groqJson = JSONObject().apply {
            put(
                "segments",
                JSONArray().apply {
                    put(JSONObject().put("start", 1.25).put("end", 12.75).put("text", longText))
                }
            )
        }
        val groqSegments = clients.parseGroqWhisperSegments(groqJson)
        assertTrue("Long segment should be split into manageable subtitle cues", groqSegments.size >= 2)
        assertEquals(1250L, groqSegments.first().startMs)
        assertEquals(12750L, groqSegments.last().endMs)
    }

    @Test
    fun `LIVE Nara Mini V1 Gradio schema discovery and real Burmese TTS WAV synthesis succeeds end to end`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val clients = AiServiceClients()

        val schema = clients.fetchNaraGradioSchema(
            gradioBaseUrl = ApiKeysConfig.DEFAULT_NARA_GRADIO_URL,
            hfToken = ""
        )
        assertEquals("/generate", schema.endpointName)
        assertEquals(listOf("text", "voice", "normalize_numbers"), schema.parameterNames)
        assertTrue(
            "Schema must expose all 4 Burmese voices",
            schema.supportedVoices.containsAll(listOf("shoon", "thazin", "ko-banyar", "htet-myat"))
        )

        val outWav = File(context.cacheDir, "live_nara_burmese_e2e.wav")
        val synthesis = clients.synthesizeWithNaraGradio(
            gradioBaseUrl = ApiKeysConfig.DEFAULT_NARA_GRADIO_URL,
            hfToken = "",
            cachedSchema = schema,
            text = "မင်္ဂလာပါ။ ဒါကတော့ NT Recap မြန်မာအသံ စမ်းသပ်ချက် ဖြစ်ပါတယ်။",
            voiceId = "shoon",
            normalizeNumbers = true,
            outputFile = outWav
        )

        assertTrue("Real WAV file must be downloaded", synthesis.audioFile.exists())
        assertTrue("Audio size must exceed WAV header (${synthesis.fileSizeBytes})", synthesis.fileSizeBytes > 4000L)
        assertTrue("Audio duration must be > 500ms (${synthesis.durationMs}ms)", synthesis.durationMs > 500L)
        assertEquals(24000, synthesis.sampleRateHz)

        val pcm = AudioPipeline.decodeAudioFileToPcm24kMono(synthesis.audioFile, 24000)
        assertTrue("PCM samples must contain audible speech waveform", pcm.any { abs(it.toInt()) > 300 })

        val masterWav = File(context.cacheDir, "live_master_voiceover.wav")
        val totalDuration = AudioPipeline.buildMasterVoiceoverWav(
            totalDurationMs = 28_400L,
            clips = listOf(com.example.data.TimedPcmClip(startMs = 1_500L, endMs = 4_500L, pcmSamples = pcm)),
            outputWavFile = masterWav,
            sampleRate = 24000,
            backgroundAudioPcm = null,
            backgroundGain = 0.0f
        )
        assertTrue(abs(totalDuration - 28_400L) <= 10L)
        assertTrue(abs(AudioPipeline.readWavDurationMs(masterWav) - 28_400L) <= 10L)
    }
}
