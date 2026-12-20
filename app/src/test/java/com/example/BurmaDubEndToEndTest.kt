package com.example

import android.app.Application
import android.content.Context
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.example.data.BrandingConfig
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
import com.example.media.ThumbnailGenerator
import com.example.ui.StudioUiState
import com.example.ui.StudioViewModel
import com.example.ui.components.SettingsSheet
import com.example.ui.screens.EditorScreen
import com.example.ui.screens.ProcessingScreen
import com.example.ui.screens.ResultScreen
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
import com.example.data.AiApiConfig
import com.example.data.ApiHttpException
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BurmaDubEndToEndTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w412dp-h915dp-xxhdpi")
    fun `editor screen shows large left preview, 4 bottom shortcuts, and opens corresponding right-side feature panel`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val logoFile = File(context.cacheDir, "test_circle_logo.png").apply { writeBytes(ByteArray(64)) }

        composeRule.setContent {
            var state by remember {
                mutableStateOf(
                    StudioUiState(
                        selectedVideoUri = Uri.parse("content://media/external/video/media/42"),
                        branding = BrandingConfig(logoUriString = Uri.fromFile(logoFile).toString())
                    )
                )
            }
            BurmaDubTheme(darkTheme = false) {
                EditorScreen(
                    uiState = state,
                    onVideoPicked = {},
                    onSelectBottomTab = { tab ->
                        val sameTabOpen = state.isRightPanelOpen && state.activeBottomTab == tab
                        state = state.copy(
                            activeBottomTab = tab,
                            isRightPanelOpen = !sameTabOpen
                        )
                    },
                    onCloseRightPanel = {
                        state = state.copy(isRightPanelOpen = false)
                    },
                    onUpdateSubtitle = {},
                    onUpdateBlur = {},
                    onUpdateBranding = {},
                    onLogoPicked = {},
                    onRemoveLogo = {},
                    onMoveLogoDelta = { _, _ -> },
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
                    canStartCheck = { false to "API keys required" },
                    onClearToast = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("brand_title").assertTextContains("NT Recap")
        composeRule.onNodeWithTag("left_preview_pane").assertIsDisplayed()
        composeRule.onNodeWithTag("start_button").assertIsDisplayed()
        composeRule.onNodeWithTag("change_video_button").assertIsDisplayed()
        composeRule.onNodeWithTag("draggable_circular_logo").assertExists()

        // All 4 bottom shortcuts must be visible
        composeRule.onNodeWithTag("editor_bottom_nav").assertIsDisplayed()
        composeRule.onNodeWithTag("bottom_nav_SUBTITLES").assertIsDisplayed()
        composeRule.onNodeWithTag("bottom_nav_VOICE").assertIsDisplayed()
        composeRule.onNodeWithTag("bottom_nav_WATERMARK").assertIsDisplayed()
        composeRule.onNodeWithTag("bottom_nav_API_KEYS").assertIsDisplayed()

        // Right panel starts closed so the left preview takes the full width
        composeRule.onNodeWithTag("right_feature_panel").assertDoesNotExist()

        // Tapping each shortcut reveals its matching feature panel on the right side
        composeRule.onNodeWithTag("bottom_nav_SUBTITLES").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("right_feature_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("subtitle_settings_section").assertIsDisplayed()

        composeRule.onNodeWithTag("bottom_nav_VOICE").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("voice_settings_section").assertIsDisplayed()

        composeRule.onNodeWithTag("bottom_nav_WATERMARK").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("watermark_settings_section").assertIsDisplayed()

        composeRule.onNodeWithTag("bottom_nav_API_KEYS").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("groq_key_input").assertIsDisplayed()

        // Close button dismisses right panel cleanly
        composeRule.onNodeWithTag("right_panel_close_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("right_feature_panel").assertDoesNotExist()

        // Tapping Start with missing keys (and video selected) opens API Keys right panel
        composeRule.onNodeWithTag("start_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("right_feature_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("groq_key_input").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-xxhdpi")
    fun `editor screen shows only compact Upload Video button before video is uploaded`() {
        composeRule.setContent {
            BurmaDubTheme(darkTheme = false) {
                EditorScreen(
                    uiState = StudioUiState(selectedVideoUri = null),
                    onVideoPicked = {},
                    onSelectBottomTab = {},
                    onCloseRightPanel = {},
                    onUpdateSubtitle = {},
                    onUpdateBlur = {},
                    onUpdateBranding = {},
                    onLogoPicked = {},
                    onRemoveLogo = {},
                    onMoveLogoDelta = { _, _ -> },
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

        composeRule.onNodeWithTag("welcome_home_content").assertIsDisplayed()
        composeRule.onNodeWithTag("welcome_guide_card").assertIsDisplayed()
        composeRule.onNodeWithTag("language_toggle_button").assertIsDisplayed()
        composeRule.onNodeWithTag("upload_video_button").assertIsDisplayed().assertTextContains("Upload Video")
        composeRule.onNodeWithTag("upload_video_dropzone").assertDoesNotExist()
        composeRule.onNodeWithTag("change_video_button").assertDoesNotExist()
        composeRule.onNodeWithTag("preview_play_pause").assertDoesNotExist()
        composeRule.onNodeWithTag("preview_timeline_slider").assertDoesNotExist()
        composeRule.onNodeWithTag("start_button").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-xxhdpi")
    fun `editor screen switches welcome copy and buttons between English and Myanmar`() {
        var currentLang = com.example.data.AppLanguage.EN
        composeRule.setContent {
            val langState = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(currentLang) }
            BurmaDubTheme(darkTheme = false) {
                EditorScreen(
                    uiState = StudioUiState(selectedVideoUri = null, uiLanguage = langState.value),
                    onVideoPicked = {},
                    onSelectBottomTab = {},
                    onCloseRightPanel = {},
                    onUpdateSubtitle = {},
                    onUpdateBlur = {},
                    onUpdateBranding = {},
                    onLogoPicked = {},
                    onRemoveLogo = {},
                    onMoveLogoDelta = { _, _ -> },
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
                    onSelectLanguage = {
                        currentLang = it
                        langState.value = it
                    },
                    onClearToast = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("upload_video_button").assertTextContains("Upload Video")
        composeRule.onNodeWithTag("start_button").assertTextContains("Start")

        composeRule.onNodeWithTag("language_toggle_button").performClick()
        composeRule.waitForIdle()

        assertEquals(com.example.data.AppLanguage.MY, currentLang)
        composeRule.onNodeWithTag("upload_video_button").assertTextContains("ဗီဒီယိုတင်မည်")
        composeRule.onNodeWithTag("start_button").assertTextContains("စတင်မည်")
    }

    @Test
    fun `settings sheet hides advanced studio controls by default and expands them on toggle`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val logoFile = File(context.cacheDir, "settings_circle_logo.png").apply { writeBytes(ByteArray(64)) }

        composeRule.setContent {
            BurmaDubTheme(darkTheme = false) {
                SettingsSheet(
                    currentKeys = ApiKeysConfig(),
                    naraDiagnostics = NaraTtsDiagnosticsState(),
                    branding = BrandingConfig(logoUriString = Uri.fromFile(logoFile).toString()),
                    onDismiss = {},
                    onSaveAndChange = {},
                    onTestNaraConnection = { _, _ -> },
                    onTestNaraVoice = { _, _, _, _ -> },
                    onReplayTestAudio = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Hidden by default inside SettingsSheet
        composeRule.onNodeWithTag("subtitle_settings_section").assertDoesNotExist()
        composeRule.onNodeWithTag("voice_settings_section").assertDoesNotExist()
        composeRule.onNodeWithTag("watermark_settings_section").assertDoesNotExist()

        // Expanding reveals all controls while preserving live DataStore callbacks
        composeRule.onNodeWithTag("advanced_studio_options_toggle").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("subtitle_settings_section").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("voice_settings_section").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("watermark_settings_section").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("pick_logo_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("remove_logo_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("watermark_name_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("watermark_size_slider").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("watermark_alpha_slider").performScrollTo().assertIsDisplayed()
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
        assertTrue(vm.uiState.value.isRightPanelOpen)
        vm.moveWatermarkByDelta(-0.30f, 0.60f)
        vm.updateBranding { it.copy(watermarkText = "NT Recap Official") }

        assertEquals("NT Recap Official", vm.uiState.value.branding.watermarkText)
        assertTrue(vm.uiState.value.branding.watermarkXFraction in 0.10f..0.90f)
        assertTrue(vm.uiState.value.branding.watermarkYFraction in 0.05f..0.95f)

        // Tapping the active tab again closes the right-side panel; tapping another opens it
        vm.selectBottomTab(EditorBottomTab.WATERMARK)
        assertFalse(vm.uiState.value.isRightPanelOpen)
        vm.selectBottomTab(EditorBottomTab.VOICE)
        assertTrue(vm.uiState.value.isRightPanelOpen)
        assertEquals(EditorBottomTab.VOICE, vm.uiState.value.activeBottomTab)
        vm.closeRightPanel()
        assertFalse(vm.uiState.value.isRightPanelOpen)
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

        // Card B: AssemblyAI (Auth + Diarization Switch + Separate Transcription Test)
        composeRule.onNodeWithTag("assembly_key_input").performScrollTo().performTextInput("aai_test_456")
        composeRule.onNodeWithTag("assembly_connection_status").performScrollTo().assertTextContains("Not Tested", substring = true)
        composeRule.onNodeWithTag("assembly_test_connection_button").performScrollTo().performClick()
        assertEquals("aai_test_456", testedAssemblyKey)
        composeRule.onNodeWithTag("assembly_diarization_switch").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("assembly_transcript_test_status").performScrollTo().assertTextContains("Not Tested", substring = true)
        composeRule.onNodeWithTag("assembly_test_transcription_button").performScrollTo().assertIsDisplayed()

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
    fun `processing screen shows percentage, 7 checkmarks, 720x1280 download, and hides Speaker A B dialogue UI`() {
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
                assignedVoiceId = "shoon",
                ttsDurationMs = 1600L,
                ttsStatus = DialogueTtsStatus.READY
            )
        )

        val state = StudioUiState(
            overallPercent = 100,
            steps = completedSteps,
            timedSegments = dialogueSegments,
            characterVoices = emptyMap(),
            renderOutput = RenderOutput(
                outputFile = dummyMp4,
                durationMs = 45_000L,
                fileSizeBytes = 12_500_000L
            )
        )

        var downloadClicked = false
        composeRule.setContent {
            BurmaDubTheme(darkTheme = false) {
                ProcessingScreen(
                    uiState = state,
                    onBackClick = {},
                    onRetryClick = {},
                    onOpenSettingsClick = {},
                    onDownloadVideoClick = { downloadClicked = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("overall_percent_text").assertIsDisplayed()
        composeRule.onNodeWithText("100%").assertIsDisplayed()

        // 7 technical pipeline step cards are HIDDEN by default while running in background
        composeRule.onNodeWithTag("step_card_UPLOAD").assertDoesNotExist()
        composeRule.onNodeWithTag("step_card_TRANSCRIBE").assertDoesNotExist()
        composeRule.onNodeWithTag("step_card_RENDER_VIDEO").assertDoesNotExist()

        // Expanding details toggle reveals all 7 completed background steps
        composeRule.onNodeWithTag("processing_details_toggle").performScrollTo().performClick()
        composeRule.waitForIdle()
        ProcessStepType.entries.forEach { stepType ->
            composeRule.onNodeWithTag("step_card_${stepType.name}").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("step_check_${stepType.name}").assertExists()
        }

        // Speaker A/B and dialogue translation cards must NEVER clutter the Processing UI
        composeRule.onNodeWithTag("dialogue_voice_editor_section").assertDoesNotExist()
        composeRule.onNodeWithText("Speaker A", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Speaker B", substring = true).assertDoesNotExist()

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

    @Test
    fun `Groq API checks models, uses gpt-oss-120b, auto-falls back to gpt-oss-20b on 404, and strips speaker labels`() = runBlocking {
        val attemptedModels = CopyOnWriteArrayList<String>()
        var authHeaderSeen: String? = null
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/models") { ex ->
            authHeaderSeen = ex.requestHeaders.getFirst("Authorization")
            val body = JSONObject().put(
                "data",
                JSONArray()
                    .put(JSONObject().put("id", AiApiConfig.GROQ_PRIMARY_MODEL))
                    .put(JSONObject().put("id", AiApiConfig.GROQ_FALLBACK_MODEL))
                    .put(JSONObject().put("id", AiApiConfig.GROQ_OPTIONAL_PREVIEW_MODEL))
            ).toString().toByteArray()
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
        server.createContext("/chat/completions") { ex ->
            val reqJson = JSONObject(ex.requestBody.bufferedReader().readText())
            val model = reqJson.getString("model")
            attemptedModels += model
            if (model == AiApiConfig.GROQ_PRIMARY_MODEL) {
                val err = """{"error":{"message":"model_not_found","code":"model_not_found"}}""".toByteArray()
                ex.sendResponseHeaders(404, err.size.toLong())
                ex.responseBody.use { it.write(err) }
            } else {
                val innerContent = JSONObject().put(
                    "translations",
                    JSONArray()
                        .put(JSONObject().put("index", 0).put("speaker_gender", "female").put("burmese", "Speaker A: ရှင် ဘယ်သွားမလို့လဲ။"))
                        .put(JSONObject().put("index", 1).put("speaker_gender", "male").put("burmese", "ငါ အိမ်ပြန်တော့မယ်ဗျာ။"))
                ).toString()
                val chatResp = JSONObject().put(
                    "choices",
                    JSONArray().put(
                        JSONObject().put(
                            "message",
                            JSONObject().put("role", "assistant").put("content", "```json\n$innerContent\n```")
                        )
                    )
                ).toString().toByteArray()
                ex.responseHeaders.add("Content-Type", "application/json")
                ex.sendResponseHeaders(200, chatResp.size.toLong())
                ex.responseBody.use { it.write(chatResp) }
            }
        }
        server.start()
        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val clients = AiServiceClients(groqBaseUrl = baseUrl)

            val conn = clients.testGroqConnection("gsk_live_test")
            assertEquals("Bearer gsk_live_test", authHeaderSeen)
            assertTrue(conn.modelCheck.primaryAvailable)
            assertTrue(conn.modelCheck.fallbackAvailable)
            assertTrue(conn.summaryMessage.contains(AiApiConfig.GROQ_PRIMARY_MODEL))

            val input = listOf(
                TimedSegment(0, 500L, 2100L, "Where are you going?", speaker = "Speaker A"),
                TimedSegment(1, 2400L, 4200L, "I am going home.", speaker = "Speaker B")
            )
            val translated = clients.translateToNaturalBurmese(input, "gsk_live_test")

            assertEquals(listOf(AiApiConfig.GROQ_PRIMARY_MODEL, AiApiConfig.GROQ_FALLBACK_MODEL), attemptedModels.toList())
            assertFalse("Must never use decommissioned llama-3.3-70b-versatile", attemptedModels.contains("llama-3.3-70b-versatile"))
            assertEquals(500L, translated[0].startMs)
            assertEquals(2100L, translated[0].endMs)
            assertEquals("female", translated[0].speakerGender)
            assertEquals("male", translated[1].speakerGender)
            assertEquals("ရှင် ဘယ်သွားမလို့လဲ။", translated[0].burmeseText)
            assertEquals("ငါ အိမ်ပြန်တော့မယ်ဗျာ။", translated[1].burmeseText)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `safe JSON repair recovers fenced or truncated Groq JSON and rejects unrepairable output`() {
        val clients = AiServiceClients()
        val fencedWithTrailingComma = """
            ```json
            {"translations": [
              {"index": 0, "speaker_gender": "male", "burmese": "ဟုတ်ကဲ့ပါဗျာ။",},
              {"index": 1, "speaker_gender": "female", "burmese": "ကျေးဇူးတင်ပါတယ်ရှင့်။",},
            ]}
            ```
        """.trimIndent()
        val parsed = clients.parseAndRepairTranslationJson(fencedWithTrailingComma)
        assertEquals(2, parsed.size)
        assertEquals("ဟုတ်ကဲ့ပါဗျာ။", parsed[0].burmese)
        assertEquals("female", parsed[1].speakerGender)

        val truncatedArray = """{"translations":[{"index":0,"speaker_gender":"male","burmese":"လာခဲ့ပါ။"},{"index":1,"burmese":"trunc"""
        val salvaged = clients.parseAndRepairTranslationJson(truncatedArray)
        assertEquals(1, salvaged.size)
        assertEquals("လာခဲ့ပါ။", salvaged[0].burmese)

        try {
            clients.parseAndRepairTranslationJson("not json at all without items")
            fail("Must throw explicit IOException on unrepairable content")
        } catch (expected: IOException) {
            assertTrue(expected.message!!.contains("JSON"))
        }

        val err401 = clients.buildClassifiedHttpException("Groq", "Groq Models", 401, "Invalid API key")
        val err402 = clients.buildClassifiedHttpException("AssemblyAI", "AssemblyAI", 402, "Out of free credits")
        val err429 = clients.buildClassifiedHttpException("AssemblyAI", "AssemblyAI Poll", 429, "Too many requests")
        assertTrue(err401.message!!.contains("401"))
        assertTrue(err402.message!!.contains("402"))
        assertTrue(err429.message!!.contains("429"))
    }

    @Test
    fun `AssemblyAI uses raw Authorization header, speech_models universal-2, language_detection, speaker toggle, and Retry-After`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val authHeaders = CopyOnWriteArrayList<String>()
        var capturedTranscriptPayload: JSONObject? = null
        var pollCount = 0

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/v2/upload") { ex ->
            authHeaders += ex.requestHeaders.getFirst("authorization").orEmpty()
            val body = JSONObject().put("upload_url", "https://cdn.assemblyai.com/upload/sample123").toString().toByteArray()
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
        server.createContext("/v2/transcript") { ex ->
            authHeaders += ex.requestHeaders.getFirst("authorization").orEmpty()
            val path = ex.requestURI.path
            if (ex.requestMethod.equals("POST", ignoreCase = true) && path == "/v2/transcript") {
                capturedTranscriptPayload = JSONObject(ex.requestBody.bufferedReader().readText())
                val created = JSONObject().put("id", "tx_uni2_001").put("status", "queued").toString().toByteArray()
                ex.responseHeaders.add("Content-Type", "application/json")
                ex.sendResponseHeaders(200, created.size.toLong())
                ex.responseBody.use { it.write(created) }
            } else if (path == "/v2/transcript/tx_uni2_001") {
                pollCount++
                if (pollCount == 1) {
                    val rateBody = """{"error":"Too many requests. Try again later."}""".toByteArray()
                    ex.responseHeaders.add("Retry-After", "1")
                    ex.sendResponseHeaders(429, rateBody.size.toLong())
                    ex.responseBody.use { it.write(rateBody) }
                } else {
                    val completed = JSONObject().apply {
                        put("id", "tx_uni2_001")
                        put("status", "completed")
                        put("language_code", "my")
                        put("text", "မင်္ဂလာပါ နေကောင်းလား")
                        put(
                            "utterances",
                            JSONArray()
                                .put(JSONObject().put("speaker", "A").put("start", 200L).put("end", 1600L).put("text", "မင်္ဂလာပါ"))
                                .put(JSONObject().put("speaker", "B").put("start", 1900L).put("end", 3500L).put("text", "နေကောင်းလား"))
                        )
                    }.toString().toByteArray()
                    ex.responseHeaders.add("Content-Type", "application/json")
                    ex.sendResponseHeaders(200, completed.size.toLong())
                    ex.responseBody.use { it.write(completed) }
                }
            } else {
                val listResp = JSONObject().put("transcripts", JSONArray()).toString().toByteArray()
                ex.responseHeaders.add("Content-Type", "application/json")
                ex.sendResponseHeaders(200, listResp.size.toLong())
                ex.responseBody.use { it.write(listResp) }
            }
        }
        server.start()
        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val clients = AiServiceClients(assemblyBaseUrl = baseUrl)

            val connMsg = clients.testAssemblyConnection("aai_raw_key_999")
            assertTrue(connMsg.contains(AiApiConfig.ASSEMBLY_MODEL_UNIVERSAL_2))

            val testResult = clients.testAssemblyTranscription(
                cacheDir = context.cacheDir,
                apiKey = "aai_raw_key_999",
                speakerDiarization = true
            )
            assertEquals("tx_uni2_001", testResult.transcriptId)
            assertEquals("my", testResult.detectedLanguage)
            assertTrue(testResult.summaryMessage.contains(AiApiConfig.ASSEMBLY_MODEL_UNIVERSAL_2))

            assertTrue(authHeaders.isNotEmpty())
            assertTrue("AssemblyAI Authorization must NOT have Bearer prefix", authHeaders.all { it == "aai_raw_key_999" })

            val payload = capturedTranscriptPayload!!
            assertEquals("https://cdn.assemblyai.com/upload/sample123", payload.getString("audio_url"))
            assertEquals(true, payload.getBoolean("language_detection"))
            assertEquals(true, payload.getBoolean("speaker_labels"))
            val speechModels = payload.getJSONArray("speech_models")
            assertEquals(1, speechModels.length())
            assertEquals(AiApiConfig.ASSEMBLY_MODEL_UNIVERSAL_2, speechModels.getString(0))
            assertTrue("429 Retry-After retry should have occurred", pollCount >= 2)

            pollCount = 0
            val sampleAudio = File(context.cacheDir, "friendly_429_test.wav").apply { writeBytes(ByteArray(256)) }
            val statuses = mutableListOf<String>()
            clients.transcribeWithAssemblyAi(
                audioFile = sampleAudio,
                apiKey = "aai_raw_key_999",
                speakerDiarization = false,
                onStatus = { msg -> statuses.add(msg) }
            )
            assertTrue("Wait reason must reassure user without raw HTTP 429", statuses.none { it.contains("HTTP 429") })
            assertTrue("Wait reason must mention friendly AI Server queue", statuses.any { it.contains("AI Server") })
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `parseStoryMarketingJson extracts best scene timestamp, Burmese caption, and TikTok hashtags`() {
        val clients = AiServiceClients()
        val segments = listOf(
            TimedSegment(0, 1000L, 4000L, "He opened the secret door.", "သူ လျှို့ဝှက်တံခါးကို ဖွင့်လိုက်တယ်"),
            TimedSegment(1, 5000L, 9000L, "Everything changed forever.", "အရာအားလုံး ပြောင်းလဲသွားခဲ့တယ်")
        )
        val rawJson = """
            ```json
            {
              "best_scene_ms": 6200,
              "thumbnail_caption": "တံခါးနောက်ကွယ်က မထင်မှတ်ထားတဲ့ အမှန်တရား",
              "tiktok_hashtags": "#NTRecap #MovieRecap #မြန်မာဇာတ်ကား #fyp"
            }
            ```
        """.trimIndent()

        val parsed = clients.parseStoryMarketingJson(rawJson, 12_000L, segments)
        assertEquals(6200L, parsed.bestSceneMs)
        assertEquals("တံခါးနောက်ကွယ်က မထင်မှတ်ထားတဲ့ အမှန်တရား", parsed.thumbnailCaption)
        assertTrue(parsed.hashtags.contains("#NTRecap"))
        assertTrue(parsed.hashtags.contains("#မြန်မာဇာတ်ကား"))
    }

    @Test
    fun `ThumbnailGenerator renders 1080x1920 9x16 PNG file with Top-Center caption`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fallbackScene = runBlocking {
            ThumbnailGenerator.extractSceneFrame(
                context = context,
                videoUri = Uri.parse("file:///nonexistent/video.mp4"),
                sceneMs = 3000L
            )
        }
        val outFile = File(context.cacheDir, "test_thumb_9x16.png")
        ThumbnailGenerator.generateAndSaveThumbnailFile(
            context = context,
            sceneFrame = fallbackScene,
            captionText = "မထင်မှတ်ထားတဲ့ ဇာတ်သိမ်း",
            branding = BrandingConfig(watermarkText = "NT Recap"),
            outputFile = outFile
        )
        assertTrue("Thumbnail PNG must exist", outFile.exists())
        assertTrue("Thumbnail PNG must be non-empty", outFile.length() > 1000L)
        fallbackScene.recycle()
    }

    @Test
    fun `ResultScreen displays 9x16 video download, editable Top-Center thumbnail caption, and TikTok hashtags Copy All`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dummyMp4 = File(context.cacheDir, "result_video_30s.mp4").apply { writeBytes(ByteArray(2048)) }
        val dummyThumb = File(context.cacheDir, "result_thumb_9x16.png").apply {
            val scene = android.graphics.Bitmap.createBitmap(160, 90, android.graphics.Bitmap.Config.ARGB_8888)
            ThumbnailGenerator.generateAndSaveThumbnailFile(
                context = context,
                sceneFrame = scene,
                captionText = "အံ့သြစရာ ဇာတ်ကွက်",
                branding = BrandingConfig(),
                outputFile = this
            )
            scene.recycle()
        }

        var videoDownloaded = false
        var thumbDownloaded = false
        var editedCaption = ""

        composeRule.setContent {
            var uiState by remember {
                mutableStateOf(
                    StudioUiState(
                        renderOutput = RenderOutput(
                            outputFile = dummyMp4,
                            durationMs = 30_000L,
                            fileSizeBytes = 6_200_000L
                        ),
                        bestSceneMs = 5_000L,
                        thumbnailCaption = "အံ့သြစရာ ဇာတ်ကွက်",
                        thumbnailFilePath = dummyThumb.absolutePath,
                        thumbnailVersion = 1,
                        hashtagsText = "#NTRecap #MovieRecap #TikTokMyanmar #fyp"
                    )
                )
            }
            BurmaDubTheme(darkTheme = false) {
                ResultScreen(
                    uiState = uiState,
                    onBackToEditor = {},
                    onDownloadVideoClick = { videoDownloaded = true },
                    onUpdateThumbnailCaption = {
                        editedCaption = it
                        uiState = uiState.copy(thumbnailCaption = it)
                    },
                    onDownloadThumbnailClick = { thumbDownloaded = true },
                    onUpdateHashtags = { uiState = uiState.copy(hashtagsText = it) }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("result_screen_title").assertTextContains("Recap Ready")
        composeRule.onNodeWithTag("video_download_button").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(videoDownloaded)

        // Caption and hashtag text editors are HIDDEN by default
        composeRule.onNodeWithTag("thumbnail_caption_input").assertDoesNotExist()
        composeRule.onNodeWithTag("tiktok_hashtags_input").assertDoesNotExist()

        // Thumbnail preview & download remain directly available; caption editor opens on toggle
        composeRule.onNodeWithTag("thumbnail_preview_image").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("thumbnail_edit_toggle").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("thumbnail_caption_input").performScrollTo().performTextInput("!")
        assertTrue("Edited caption should reflect typed input: $editedCaption", editedCaption.contains("!"))

        composeRule.onNodeWithTag("thumbnail_download_button").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(thumbDownloaded)

        // Hashtags Copy All works directly without exposing the editor; edit toggle reveals field
        composeRule.onNodeWithTag("copy_hashtags_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("hashtags_copied_badge").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("hashtags_edit_toggle").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tiktok_hashtags_input").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `deduplicateAndStabilizeSegments removes consecutive repeats and fixes overlapping timestamps`() {
        val clients = AiServiceClients()
        val raw = listOf(
            TimedSegment(0, 1000L, 3500L, "He ran away.", ""),
            TimedSegment(1, 2000L, 3600L, "He ran away!", ""),
            TimedSegment(2, 3200L, 5000L, "Then he hid inside.", "")
        )
        val stabilized = clients.deduplicateAndStabilizeSegments(raw)
        assertEquals(2, stabilized.size)
        assertEquals("He ran away.", stabilized[0].originalText)
        assertEquals("Then he hid inside.", stabilized[1].originalText)
        assertTrue(
            "Second segment must start strictly after first (${stabilized[0].endMs} <= ${stabilized[1].startMs})",
            stabilized[1].startMs >= stabilized[0].endMs + 20L
        )
    }

    @Test
    fun `normalizeBurmeseScript fixes calques, repeated sentences, and Myanmar punctuation`() {
        val clients = AiServiceClients()
        val raw = "သူမ ကိုယ်ဝန်ထမ်း နေခဲ့တယ် ။ သူမ ကိုယ်ဝန်ထမ်း နေခဲ့တယ် ။"
        val clean = clients.normalizeBurmeseScript(raw)
        assertEquals("သူမ ကိုယ်ဝန်ဆောင် နေခဲ့တယ်။", clean)
    }

    @Test
    fun `RECAP_PLAYBACK_SPEED is restored to normal 1_0x and 9x16 Thumbnail outputs exact 1080x1920 for portrait and landscape`() {
        assertEquals(1.0f, com.example.data.RECAP_PLAYBACK_SPEED, 0.001f)
        val context = ApplicationProvider.getApplicationContext<Context>()

        val portraitScene = android.graphics.Bitmap.createBitmap(540, 960, android.graphics.Bitmap.Config.ARGB_8888).apply {
            eraseColor(AndroidColor.rgb(65, 135, 195))
        }
        val portraitOut = File(context.cacheDir, "portrait_thumb_9x16.png")
        ThumbnailGenerator.generateAndSaveThumbnailFile(
            context = context,
            sceneFrame = portraitScene,
            captionText = "မထင်မှတ်ထားတဲ့ ဇာတ်သိမ်း",
            branding = BrandingConfig(watermarkText = "NT Recap"),
            outputFile = portraitOut
        )
        assertTrue(portraitOut.exists() && portraitOut.length() > 1000L)

        val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(portraitOut.absolutePath, opts)
        assertEquals(1080, opts.outWidth)
        assertEquals(1920, opts.outHeight)
        portraitScene.recycle()

        val landscapeScene = android.graphics.Bitmap.createBitmap(1280, 720, android.graphics.Bitmap.Config.ARGB_8888).apply {
            eraseColor(AndroidColor.rgb(90, 145, 200))
        }
        val renderedLandscape = ThumbnailGenerator.renderThumbnail9x16Bitmap(
            context = context,
            sceneFrame = landscapeScene,
            captionText = "အံ့သြစရာ အလှည့်အပြောင်း",
            branding = BrandingConfig(watermarkText = "NT Recap"),
            width = 1080,
            height = 1920
        )
        assertEquals(1080, renderedLandscape.width)
        assertEquals(1920, renderedLandscape.height)
        landscapeScene.recycle()
        renderedLandscape.recycle()
    }

    @Test
    fun `translateToNaturalBurmese shares story_context, full plot digest, and prior Burmese lines across batches`() = runBlocking {
        val capturedUserPrompts = mutableListOf<String>()
        val server = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/models") { ex ->
            val body = JSONObject().put(
                "data",
                JSONArray().put(JSONObject().put("id", AiApiConfig.GROQ_PRIMARY_MODEL))
            ).toString().toByteArray()
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
        server.createContext("/chat/completions") { ex ->
            val reqJson = JSONObject(ex.requestBody.bufferedReader().readText())
            val messages = reqJson.getJSONArray("messages")
            val userMsg = messages.getJSONObject(1).getString("content")
            capturedUserPrompts += userMsg

            val respPayload = if (capturedUserPrompts.size == 1) {
                JSONObject()
                    .put(
                        "story_context",
                        JSONObject()
                            .put("setting_and_time", "Rainy night hospital emergency")
                            .put("genre_and_mood", "Tense family thriller")
                            .put("plot_and_relationships", "Sister searching for missing brother")
                            .put("burmese_tone_register", "Urgent intimate spoken Burmese")
                    )
                    .put(
                        "translations",
                        JSONArray()
                            .put(JSONObject().put("index", 0).put("speaker_gender", "female").put("burmese", "မောင်လေး ဘယ်ရောက်သွားတာလဲ။"))
                            .put(JSONObject().put("index", 1).put("speaker_gender", "male").put("burmese", "အစ်မ မစိုးရိမ်ပါနဲ့၊ ကျွန်တော် ရှာနေပြီ။"))
                    ).toString()
            } else {
                JSONObject().put(
                    "translations",
                    JSONArray()
                        .put(JSONObject().put("index", 2).put("speaker_gender", "female").put("burmese", "ဒါပေမဲ့ အချိန်သိပ်မကျန်တော့ဘူး။"))
                ).toString()
            }
            val chatResp = JSONObject().put(
                "choices",
                JSONArray().put(
                    JSONObject().put(
                        "message",
                        JSONObject().put("role", "assistant").put("content", respPayload)
                    )
                )
            ).toString().toByteArray()
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(200, chatResp.size.toLong())
            ex.responseBody.use { it.write(chatResp) }
        }
        server.start()
        try {
            val clients = AiServiceClients(groqBaseUrl = "http://127.0.0.1:${server.address.port}")
            val segments = listOf(
                TimedSegment(0, 0L, 2000L, "Where did my brother go?", speaker = "Speaker A"),
                TimedSegment(1, 2200L, 4500L, "Don't worry sis, I'm searching.", speaker = "Speaker B"),
                TimedSegment(2, 4700L, 7000L, "But we don't have much time left!", speaker = "Speaker A")
            )
            val result = clients.translateToNaturalBurmese(segments, "gsk_context_test", batchSize = 2)
            assertEquals(2, capturedUserPrompts.size)
            assertTrue("Batch 1 must receive FULL STORY OVERVIEW including index 2", capturedUserPrompts[0].contains("FULL STORY OVERVIEW") && capturedUserPrompts[0].contains("[2|Speaker A]"))
            assertTrue("Batch 2 must receive ESTABLISHED STORY CONTEXT", capturedUserPrompts[1].contains("Rainy night hospital emergency"))
            assertTrue("Batch 2 must receive previously translated Burmese line for flow", capturedUserPrompts[1].contains("ကျွန်တော် ရှာနေပြီ"))
            assertEquals("ဒါပေမဲ့ အချိန်သိပ်မကျန်တော့ဘူး။", result[2].burmeseText)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `translateToNaturalBurmese remaps 0-based batch indices and retries dropped tail lines without English leak`() = runBlocking {
        var callIndex = 0
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/models") { ex ->
            val body = JSONObject().put("data", JSONArray().put(JSONObject().put("id", AiApiConfig.GROQ_PRIMARY_MODEL))).toString().toByteArray()
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
        server.createContext("/chat/completions") { ex ->
            callIndex++
            val payload = when (callIndex) {
                1 -> JSONObject().put(
                    "translations",
                    JSONArray()
                        .put(JSONObject().put("index", 0).put("speaker_gender", "male").put("burmese", "မင်း ရူးနေလား။"))
                        .put(JSONObject().put("index", 1).put("speaker_gender", "male").put("burmese", "ငါ မင်းကို စိတ်မပျက်စေရပါဘူး။"))
                ).toString()
                2 -> JSONObject().put(
                    "translations",
                    // Intentionally renumbered starting at 0 AND missing segment 3 (the tail)!
                    JSONArray()
                        .put(JSONObject().put("index", 0).put("speaker_gender", "male").put("burmese", "မင်းရဲ့ ရွက်လှေအသစ် ရောက်လာပြီ။"))
                ).toString()
                else -> JSONObject().put(
                    "translations",
                    // Recovery pass translates missing tail index 3
                    JSONArray()
                        .put(JSONObject().put("index", 3).put("speaker_gender", "male").put("burmese", "ဒီနေရာကို မင်း ပိုင်တာလား။"))
                ).toString()
            }
            val chatResp = JSONObject().put(
                "choices",
                JSONArray().put(JSONObject().put("message", JSONObject().put("role", "assistant").put("content", payload)))
            ).toString().toByteArray()
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(200, chatResp.size.toLong())
            ex.responseBody.use { it.write(chatResp) }
        }
        server.start()
        try {
            val clients = AiServiceClients(groqBaseUrl = "http://127.0.0.1:${server.address.port}")
            val segments = listOf(
                TimedSegment(0, 0L, 1800L, "Are you crazy?"),
                TimedSegment(1, 2000L, 4200L, "I won't let you down, sir."),
                TimedSegment(2, 4400L, 6800L, "Your new yacht has arrived."),
                TimedSegment(3, 7000L, 9500L, "Do you own this place?")
            )
            val result = clients.translateToNaturalBurmese(segments, "gsk_tail_test", batchSize = 2)
            assertEquals("မင်း ရူးနေလား။", result[0].burmeseText)
            assertEquals("ငါ မင်းကို စိတ်မပျက်စေရပါဘူး။", result[1].burmeseText)
            assertEquals("မင်းရဲ့ ရွက်လှေအသစ် ရောက်လာပြီ။", result[2].burmeseText)
            assertEquals("ဒီနေရာကို မင်း ပိုင်တာလား။", result[3].burmeseText)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `mergeFragmentedSegments joins mid-sentence shards and normalizeBurmeseScript fixes calque typos`() {
        val clients = AiServiceClients()
        val shards = listOf(
            TimedSegment(0, 1000L, 1800L, "See you at", speaker = "Speaker A"),
            TimedSegment(1, 1850L, 2700L, "the top, bro.", speaker = "Speaker A"),
            TimedSegment(2, 3200L, 4800L, "What did you do?", speaker = "Speaker A")
        )
        val merged = clients.deduplicateAndStabilizeSegments(shards)
        assertEquals(2, merged.size)
        assertEquals("See you at the top, bro.", merged[0].originalText)
        assertEquals("What did you do?", merged[1].originalText)

        assertEquals(
            "ကိုယ်ပိုင်စားဖိုမှူး က ချောကလက် ရေကူးကန် ထဲမှာ စက်ကို ပြန်လည်ပတ် စေတယ်။",
            clients.normalizeBurmeseScript("ပုဂ္ဂိုလ်ရေးကျွမ်းလျင် က ချောကလက် လေယာဉ်ကန် ထဲမှာ စက်ကို ပြန်လေလည်ပတ် စေတယ်။")
        )
    }

    @Test
    fun `translateToNaturalBurmese extracts emotion, intensity, and expressive ttsProsodyText while keeping clean subtitles`() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/models") { ex ->
            val body = JSONObject().put("data", JSONArray().put(JSONObject().put("id", AiApiConfig.GROQ_PRIMARY_MODEL))).toString().toByteArray()
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
        server.createContext("/chat/completions") { ex ->
            val payload = JSONObject()
                .put(
                    "story_context",
                    JSONObject()
                        .put("setting_and_time", "Family dining hall confrontation")
                        .put("emotional_arc", "From humiliation to quiet devotion and pleading regret")
                )
                .put(
                    "translations",
                    JSONArray()
                        .put(
                            JSONObject()
                                .put("index", 0)
                                .put("speaker_gender", "male")
                                .put("emotion", "pleading")
                                .put("intensity", 0.9)
                                .put("burmese", "နေပါဦး ကျွန်တော့်ကို ရှင်းပြခွင့်ပေးပါ။")
                                .put("tts_text", "နေပါဦး... နေပါဦး ကျွန်တော့်ကို ရှင်းပြခွင့်ပေးပါ။")
                        )
                        .put(
                            JSONObject()
                                .put("index", 1)
                                .put("speaker_gender", "female")
                                .put("emotion", "neutral")
                                .put("intensity", 0.75)
                                .put("burmese", "ခင်ဗျား ဘာလို့ ဒီလောက် ရက်စက်တာလဲ။")
                        )
                ).toString()
            val chatResp = JSONObject().put(
                "choices",
                JSONArray().put(JSONObject().put("message", JSONObject().put("role", "assistant").put("content", payload)))
            ).toString().toByteArray()
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(200, chatResp.size.toLong())
            ex.responseBody.use { it.write(chatResp) }
        }
        server.start()
        try {
            val clients = AiServiceClients(groqBaseUrl = "http://127.0.0.1:${server.address.port}")
            val segments = listOf(
                TimedSegment(0, 0L, 2600L, "Wait, please let me explain!"),
                TimedSegment(1, 2800L, 5400L, "Why are you being so cruel?")
            )
            val result = clients.translateToNaturalBurmese(segments, "gsk_emotion_test")
            assertEquals(com.example.data.VoiceEmotion.PLEADING, result[0].emotion)
            assertEquals(0.9f, result[0].emotionalIntensity, 0.01f)
            assertEquals("နေပါဦး ကျွန်တော့်ကို ရှင်းပြခွင့်ပေးပါ။", result[0].burmeseText)
            assertTrue("TTS text should retain emotional pause ellipses", result[0].effectiveTtsText.contains("..."))

            // Segment 1 marked neutral by mock should auto-infer QUESTION and convert trailing ။ to ? for TTS inflection
            assertEquals(com.example.data.VoiceEmotion.QUESTION, result[1].emotion)
            assertEquals("ခင်ဗျား ဘာလို့ ဒီလောက် ရက်စက်တာလဲ။", result[1].burmeseText)
            assertTrue("Question TTS text should end with ? for rising intonation", result[1].effectiveTtsText.endsWith("?"))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `computeSmoothProgressPercent advances monotonically and caps cleanly at maxPercent`() {
        val values = (0..40).map { tick ->
            StudioViewModel.computeSmoothProgressPercent(startPercent = 24, maxPercent = 39, tick = tick)
        }
        assertEquals(24, values.first())
        assertTrue("Progress must advance beyond startPercent during long waits", values.last() > values.first())
        assertTrue("Progress must stay monotonic", values.zipWithNext().all { (a, b) -> b >= a })
        assertTrue("Progress must never exceed maxPercent", values.all { it in 24..39 })
    }

    @Test
    fun `transcribeWithGroqWhisper prefers fast whisper-large-v3-turbo model first`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sampleAudio = File(context.cacheDir, "fast_whisper_test.wav").apply { writeBytes(ByteArray(256)) }
        val requestedBodies = CopyOnWriteArrayList<String>()

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/audio/transcriptions") { ex ->
            val bodyStr = ex.requestBody.bufferedReader().readText()
            requestedBodies += bodyStr
            val resp = JSONObject().put(
                "segments",
                JSONArray().put(
                    JSONObject().put("start", 0.5).put("end", 2.0).put("text", "Hello fast whisper.")
                )
            ).toString().toByteArray()
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(200, resp.size.toLong())
            ex.responseBody.use { it.write(resp) }
        }
        server.start()
        try {
            val clients = AiServiceClients(groqBaseUrl = "http://127.0.0.1:${server.address.port}")
            val segments = clients.transcribeWithGroqWhisper(
                audioFile = sampleAudio,
                apiKey = "gsk_fast_stt",
                preferFastModel = true
            )
            assertEquals(1, segments.size)
            assertEquals("Hello fast whisper.", segments.first().originalText)
            assertEquals(1, requestedBodies.size)
            assertTrue(
                "Fast mode must request ${AiApiConfig.GROQ_STT_FALLBACK_MODEL} first",
                requestedBodies.first().contains(AiApiConfig.GROQ_STT_FALLBACK_MODEL)
            )
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `GeminiTranscriber parses structured JSON segments with time offsets and allows STT without API key or billing`() {
        val rawJson = """
            {
              "segments": [
                {"start_ms": 200, "end_ms": 2100, "speaker": "Speaker A", "language": "en", "text": "Wait, don't open that door!"},
                {"start_ms": 2400, "end_ms": 4800, "speaker": "Speaker B", "language": "en", "text": "It's already too late."}
              ]
            }
        """.trimIndent()

        val parsed = com.example.data.GeminiTranscriber.parseGeminiTranscriptJson(
            jsonString = rawJson,
            timeOffsetMs = 10_000L,
            defaultDurationMs = 10_000L
        )
        assertEquals(2, parsed.size)
        assertEquals(10_200L, parsed[0].startMs)
        assertEquals(12_100L, parsed[0].endMs)
        assertEquals("Speaker A", parsed[0].speaker)
        assertEquals("en", parsed[0].detectedLanguage)
        assertEquals("Wait, don't open that door!", parsed[0].originalText)

        assertEquals(12_400L, parsed[1].startMs)
        assertEquals(14_800L, parsed[1].endMs)

        val geminiConfig = ApiKeysConfig(
            groqApiKey = "gsk_translate_only",
            assemblyAiApiKey = "",
            sttProvider = SttProvider.GEMINI_AI
        )
        assertTrue("Gemini AI STT must not require AssemblyAI or Gemini API key", geminiConfig.hasRequiredKeys())
    }

    @Test
    fun `GeminiTranslator parses structured Burmese JSON, marketing JSON, and allows zero-key mode with Gemini STT`() {
        val rawTranslationJson = """
            {
              "story_context": {
                "setting_and_time": "Modern hospital hallway",
                "genre_and_mood": "Emotional family drama"
              },
              "translations": [
                {
                  "index": 3,
                  "speaker_gender": "male",
                  "emotion": "pleading",
                  "intensity": 0.88,
                  "burmese": "နေပါဦး ကျွန်တော့်ကို ရှင်းပြခွင့်ပေးပါ။",
                  "tts_text": "နေပါဦး... ကျွန်တော့်ကို ရှင်းပြခွင့်ပေးပါ!"
                },
                {
                  "index": 4,
                  "speaker_gender": "female",
                  "emotion": "sad",
                  "intensity": 0.72,
                  "burmese": "အခုမှတော့ နောက်ကျသွားပါပြီရှင်။",
                  "tts_text": "အခုမှတော့... နောက်ကျသွားပါပြီရှင်..."
                }
              ]
            }
        """.trimIndent()

        val items = com.example.data.GeminiTranslator.parseGeminiTranslationJson(rawTranslationJson)
        assertEquals(2, items.size)
        assertEquals(3, items[0].index)
        assertEquals("male", items[0].speakerGender)
        assertEquals(com.example.data.VoiceEmotion.PLEADING, items[0].emotion)
        assertEquals(0.88f, items[0].intensity, 0.01f)
        assertEquals("နေပါဦး ကျွန်တော့်ကို ရှင်းပြခွင့်ပေးပါ။", items[0].burmese)
        assertEquals("နေပါဦး... ကျွန်တော့်ကို ရှင်းပြခွင့်ပေးပါ!", items[0].ttsText)
        assertEquals(4, items[1].index)
        assertEquals(com.example.data.VoiceEmotion.SAD, items[1].emotion)

        val marketingJson = """
            {
              "best_scene_ms": 999999,
              "thumbnail_caption": "နောက်ဆုံးအချိန်မှ သိလိုက်ရတဲ့ အမှန်တရား",
              "tiktok_hashtags": "#NTRecap #MyanmarMovieRecap #fyp"
            }
        """.trimIndent()
        val marketing = com.example.data.GeminiTranslator.parseGeminiStoryMarketingJson(
            jsonString = marketingJson,
            videoDurationMs = 30_000L,
            fallbackSceneMs = 10_000L,
            fallbackCaption = "fallback",
            fallbackTags = "#fallback"
        )
        assertEquals(29_600L, marketing.bestSceneMs)
        assertEquals("နောက်ဆုံးအချိန်မှ သိလိုက်ရတဲ့ အမှန်တရား", marketing.thumbnailCaption)
        assertEquals("#NTRecap #MyanmarMovieRecap #fyp", marketing.hashtags)

        val zeroKeyGeminiConfig = ApiKeysConfig(
            groqApiKey = "",
            assemblyAiApiKey = "",
            sttProvider = SttProvider.GEMINI_AI,
            translationProvider = com.example.data.TranslationProvider.GEMINI_AI
        )
        assertTrue(
            "Both Gemini AI STT and Translate must require zero Groq/AssemblyAI/Gemini API keys",
            zeroKeyGeminiConfig.hasRequiredKeys()
        )

        val groqTranslateMissingKey = ApiKeysConfig(
            groqApiKey = "",
            assemblyAiApiKey = "",
            sttProvider = SttProvider.GEMINI_AI,
            translationProvider = com.example.data.TranslationProvider.GROQ
        )
        assertFalse(
            "Groq translation mode must still require Groq API key",
            groqTranslateMissingKey.hasRequiredKeys()
        )
    }
}
