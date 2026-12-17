package com.example

import android.app.Application
import android.content.Context
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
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
import com.example.data.EditorToolTab
import com.example.data.ProcessStepState
import com.example.data.ProcessStepType
import com.example.data.StepStatus
import com.example.data.SttProvider
import com.example.media.RenderOutput
import com.example.ui.StudioUiState
import com.example.ui.StudioViewModel
import com.example.ui.components.SettingsSheet
import com.example.ui.screens.EditorScreen
import com.example.ui.screens.ProcessingScreen
import com.example.ui.theme.BurmaDubTheme
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BurmaDubEndToEndTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `editor screen displays upload prompt, four tiles, and reveals live tool panels only on tap`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = StudioViewModel(app)

        composeRule.setContent {
            BurmaDubTheme(darkTheme = true) {
                EditorScreen(
                    uiState = StudioUiState(),
                    onVideoPicked = {},
                    onLogoPicked = {},
                    onSelectToolTab = vm::selectToolTab,
                    onUpdateSubtitle = vm::updateSubtitleStyle,
                    onUpdateBlur = vm::updateBlurMask,
                    onUpdateBranding = vm::updateBranding,
                    onMoveLogoDelta = vm::moveLogoByDelta,
                    onMoveWatermarkDelta = vm::moveWatermarkByDelta,
                    onOpenSettings = {},
                    onStartClick = {},
                    canStartCheck = { false to "Video required" },
                    onClearToast = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Verify upload dropzone, 4 tiles, and Start button exist
        composeRule.onNodeWithTag("upload_video_dropzone").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("tile_subtitle_color").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("tile_original_blur").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("tile_change_key").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("tile_logo_watermark").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("start_button").assertIsDisplayed()

        // Subtitle controls must NOT be visible before tapping the tile
        composeRule.onNodeWithTag("sub_bold_switch").assertDoesNotExist()
    }

    @Test
    fun `tapping each editor tile updates ViewModel live for subtitle outline, frosted blur, and draggable logo watermark`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = StudioViewModel(app)

        // 1. Subtitle style tile -> reveals outline color, bold font, position slider
        vm.selectToolTab(EditorToolTab.SUBTITLE_STYLE)
        assertEquals(EditorToolTab.SUBTITLE_STYLE, vm.uiState.value.activeToolTab)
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

        // 2. Original blur tile -> translucent frosted blur position & size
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

        // 3. Logo & Watermark -> draggable anywhere inside 9:16 bounds & editable name
        vm.selectToolTab(EditorToolTab.LOGO_WATERMARK)
        vm.moveLogoByDelta(0.40f, 0.50f)
        vm.moveWatermarkByDelta(-0.30f, 0.60f)
        vm.updateBranding { it.copy(watermarkText = "YangonClips") }

        assertEquals("YangonClips", vm.uiState.value.branding.watermarkText)
        assertTrue(vm.uiState.value.branding.logoXFraction in 0.08f..0.92f)
        assertTrue(vm.uiState.value.branding.logoYFraction in 0.06f..0.94f)
        assertTrue(vm.uiState.value.branding.watermarkXFraction in 0.10f..0.90f)
        assertTrue(vm.uiState.value.branding.watermarkYFraction in 0.05f..0.95f)
    }

    @Test
    fun `settings sheet allows entering Groq, AssemblyAI, Nara Mini V1 keys with Get Key links and Save and Change`() {
        var savedConfig: ApiKeysConfig? = null

        composeRule.setContent {
            BurmaDubTheme(darkTheme = true) {
                SettingsSheet(
                    currentKeys = ApiKeysConfig(),
                    onDismiss = {},
                    onSaveAndChange = { savedConfig = it }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("groq_get_key_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("groq_key_input").performScrollTo().performTextInput("gsk_test_123")

        composeRule.onNodeWithTag("assembly_get_key_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("assembly_key_input").performScrollTo().performTextInput("aai_test_456")

        composeRule.onNodeWithTag("nara_get_key_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("nara_key_input").performScrollTo().performTextInput("nara_sk_test_789")

        composeRule.onNodeWithTag("save_and_change_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals("gsk_test_123", savedConfig?.groqApiKey)
        assertEquals("aai_test_456", savedConfig?.assemblyAiApiKey)
        assertEquals("nara_sk_test_789", savedConfig?.naraApiKey)
        assertTrue(savedConfig?.hasRequiredKeys() == true)
    }

    @Test
    fun `processing screen shows percentage progress, all 7 steps with checkmarks, and full-duration download button`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dummyMp4 = File(context.cacheDir, "test_full_45s.mp4").apply { writeBytes(ByteArray(2048)) }

        val completedSteps = ProcessStepType.entries.map {
            ProcessStepState(type = it, status = StepStatus.COMPLETED, detail = "Done")
        }
        val state = StudioUiState(
            overallPercent = 100,
            steps = completedSteps,
            renderOutput = RenderOutput(
                outputFile = dummyMp4,
                durationMs = 45_000L, // 45 seconds full video!
                fileSizeBytes = 12_500_000L
            )
        )

        var downloadClicked = false
        composeRule.setContent {
            BurmaDubTheme(darkTheme = true) {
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

        // All 7 steps and checkmarks must be displayed
        ProcessStepType.entries.forEach { stepType ->
            composeRule.onNodeWithTag("step_card_${stepType.name}").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("step_check_${stepType.name}").assertExists()
        }

        // Video download button must reflect full 45s duration, never 3s
        composeRule.onNodeWithTag("video_download_button")
            .assertIsDisplayed()
            .assertTextContains("Video Download (45s)")
            .performClick()
        assertTrue(downloadClicked)
    }

    @Test
    fun `canStartProcessing requires video and non-blank Groq and Nara keys`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = StudioViewModel(app)

        // Missing video
        assertFalse(vm.canStartProcessing().first)

        // Select video + save keys via ViewModel
        vm.selectVideo(Uri.parse("content://media/external/video/media/99"))
        vm.saveAndChangeKeys(
            ApiKeysConfig(
                groqApiKey = "gsk_ok",
                assemblyAiApiKey = "aai_ok",
                naraApiKey = "nara_sk_ok",
                sttProvider = SttProvider.ASSEMBLY_AI
            )
        )

        // Pump main looper & IO datastore briefly
        val deadline = System.currentTimeMillis() + 3000L
        while (!vm.canStartProcessing().first && System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
        }
        assertTrue(vm.canStartProcessing().first)
    }

    @Test
    fun `assemblyai and groq whisper json parsing preserves exact millisecond timestamps`() {
        val clients = AiServiceClients()
        val assemblyJson = JSONObject().apply {
            put(
                "utterances",
                JSONArray().apply {
                    put(JSONObject().put("start", 450L).put("end", 3200L).put("text", "Hello everyone, welcome back."))
                    put(JSONObject().put("start", 3500L).put("end", 7800L).put("text", "Today we will test this camera."))
                }
            )
        }
        val assemblySegments = clients.parseAssemblySegments(assemblyJson)
        assertEquals(2, assemblySegments.size)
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
}
