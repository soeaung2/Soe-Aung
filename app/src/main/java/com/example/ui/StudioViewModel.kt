package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.media.MediaPlayer
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import com.example.data.AiServiceClients
import com.example.data.ApiKeyRepository
import com.example.data.ApiKeysConfig
import com.example.data.ApiProvidersDiagnosticsState
import com.example.data.AppLanguage
import com.example.data.AudioPipeline
import com.example.data.BlurMaskConfig
import com.example.data.BrandingConfig
import com.example.data.DialogueTtsStatus
import com.example.data.EditorBottomTab
import com.example.data.EditorToolTab
import com.example.data.GeminiTranscriber
import com.example.data.GeminiTranslator
import com.example.data.NaraConnectionStatus
import com.example.data.NaraTtsDiagnosticsState
import com.example.data.NaraVoice
import com.example.data.ProcessStepState
import com.example.data.ProcessStepType
import com.example.data.ProviderConnectionStatus
import com.example.data.RECAP_PLAYBACK_SPEED
import com.example.data.VOICEOVER_SPEECH_TEMPO
import com.example.data.StepStatus
import com.example.data.SttProvider
import com.example.data.SubtitleStyleConfig
import com.example.data.TimedPcmClip
import com.example.data.TimedSegment
import com.example.data.TranslationProvider
import com.example.media.RenderOutput
import com.example.media.ThumbnailGenerator
import com.example.media.VideoRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class StudioUiState(
    val apiKeys: ApiKeysConfig = ApiKeysConfig(),
    val apiProvidersDiagnostics: ApiProvidersDiagnosticsState = ApiProvidersDiagnosticsState(),
    val naraDiagnostics: NaraTtsDiagnosticsState = NaraTtsDiagnosticsState(),
    val selectedVideoUri: Uri? = null,
    val videoDurationMs: Long = 0L,
    val subtitleStyle: SubtitleStyleConfig = SubtitleStyleConfig(),
    val blurMask: BlurMaskConfig = BlurMaskConfig(),
    val branding: BrandingConfig = BrandingConfig(),
    val activeBottomTab: EditorBottomTab = EditorBottomTab.SUBTITLES,
    val activeToolTab: EditorToolTab = EditorToolTab.NONE,
    val isRightPanelOpen: Boolean = false,
    val isSettingsOpen: Boolean = false,
    val settingsSavedToast: String? = null,
    val uiLanguage: AppLanguage = AppLanguage.EN,

    // Processing & Render state
    val isProcessing: Boolean = false,
    val overallPercent: Int = 0,
    val steps: List<ProcessStepState> = ProcessStepType.entries.map { ProcessStepState(it) },
    val timedSegments: List<TimedSegment> = emptyList(),
    val characterVoices: Map<String, String> = emptyMap(),
    val playingSegmentIndex: Int? = null,
    val hasPendingDialogueEdits: Boolean = false,
    val renderOutput: RenderOutput? = null,
    val processingError: String? = null,
    val isDownloadingToGallery: Boolean = false,
    val savedGalleryUri: Uri? = null,
    val galleryMessage: String? = null,

    // Result Screen: AI Story Thumbnail & TikTok Hashtags
    val shouldOpenResultScreen: Boolean = false,
    val bestSceneMs: Long = 0L,
    val thumbnailCaption: String = "",
    val thumbnailFilePath: String? = null,
    val thumbnailVersion: Int = 0,
    val hashtagsText: String = "",
    val isDownloadingThumbnail: Boolean = false,
    val savedThumbnailUri: Uri? = null,
    val thumbnailMessage: String? = null
)

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = ApiKeyRepository(application)
    private val aiClients = AiServiceClients()
    private val geminiTranscriber = GeminiTranscriber(aiClients)
    private val geminiTranslator = GeminiTranslator(aiClients)

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private var pipelineJob: Job? = null
    private var thumbnailRegenJob: Job? = null
    private var cachedSceneFrame: Bitmap? = null
    private var mediaPlayer: MediaPlayer? = null
    @Volatile
    private var keysModifiedInSession = false

    init {
        viewModelScope.launch {
            runCatching {
                repo.apiKeysFlow.collect { keys ->
                    if (!keysModifiedInSession) {
                        _uiState.update { it.copy(apiKeys = keys) }
                    }
                }
            }
        }
        viewModelScope.launch {
            runCatching {
                val savedSub = repo.subtitleStyleFlow.first()
                val savedBlur = repo.blurMaskFlow.first()
                val savedBranding = repo.brandingFlow.first()
                val savedLang = repo.uiLanguageFlow.first()
                _uiState.update {
                    it.copy(
                        subtitleStyle = savedSub,
                        blurMask = savedBlur,
                        branding = savedBranding,
                        uiLanguage = savedLang
                    )
                }
            }
        }
    }

    fun setUiLanguage(language: AppLanguage) {
        if (_uiState.value.uiLanguage == language) return
        val toast = studioStrings(language).languageSwitchedToast
        _uiState.update {
            it.copy(
                uiLanguage = language,
                settingsSavedToast = toast
            )
        }
        viewModelScope.launch {
            runCatching { repo.saveUiLanguage(language) }
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopAudioPlayback()
        cachedSceneFrame?.recycle()
        cachedSceneFrame = null
    }

    fun openSettings() {
        _uiState.update { it.copy(isSettingsOpen = true) }
    }

    fun closeSettings() {
        stopAudioPlayback()
        _uiState.update { it.copy(isSettingsOpen = false) }
    }

    fun saveAndChangeKeys(newConfig: ApiKeysConfig) {
        keysModifiedInSession = true
        _uiState.update {
            it.copy(
                apiKeys = newConfig,
                isSettingsOpen = false,
                settingsSavedToast = "API Settings များကို လုံခြုံစွာ သိမ်းဆည်းပြီးပါပြီ။"
            )
        }
        viewModelScope.launch {
            runCatching { repo.saveApiKeys(newConfig) }
        }
    }

    fun updateApiKeysAndSave(transform: (ApiKeysConfig) -> ApiKeysConfig, toastMessage: String = "API Settings ကို သိမ်းဆည်းပြီးပါပြီ။") {
        keysModifiedInSession = true
        val updated = transform(_uiState.value.apiKeys)
        _uiState.update {
            it.copy(
                apiKeys = updated,
                settingsSavedToast = toastMessage
            )
        }
        viewModelScope.launch {
            runCatching { repo.saveApiKeys(updated) }
        }
    }

    fun testGroqConnection(groqKey: String) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    apiProvidersDiagnostics = it.apiProvidersDiagnostics.copy(
                        isTestingGroq = true,
                        groqStatus = ProviderConnectionStatus.TESTING,
                        groqMessage = "Checking Groq /models (gpt-oss-120b & gpt-oss-20b)..."
                    )
                )
            }
            try {
                val res = aiClients.testGroqConnection(groqKey)
                _uiState.update {
                    it.copy(
                        apiProvidersDiagnostics = it.apiProvidersDiagnostics.copy(
                            isTestingGroq = false,
                            groqStatus = ProviderConnectionStatus.CONNECTED,
                            groqMessage = res.summaryMessage,
                            groqAvailableModels = res.modelCheck.allModelIds,
                            groqPrimaryAvailable = res.modelCheck.primaryAvailable,
                            groqFallbackAvailable = res.modelCheck.fallbackAvailable
                        )
                    )
                }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        apiProvidersDiagnostics = it.apiProvidersDiagnostics.copy(
                            isTestingGroq = false,
                            groqStatus = ProviderConnectionStatus.ERROR,
                            groqMessage = t.message ?: "Groq API ချိတ်ဆက်မှု မအောင်မြင်ပါ။",
                            groqAvailableModels = emptyList(),
                            groqPrimaryAvailable = false,
                            groqFallbackAvailable = false
                        )
                    )
                }
            }
        }
    }

    fun testAssemblyConnection(assemblyKey: String) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    apiProvidersDiagnostics = it.apiProvidersDiagnostics.copy(
                        isTestingAssembly = true,
                        assemblyStatus = ProviderConnectionStatus.TESTING,
                        assemblyMessage = "Connecting to AssemblyAI..."
                    )
                )
            }
            try {
                val msg = aiClients.testAssemblyConnection(assemblyKey)
                _uiState.update {
                    it.copy(
                        apiProvidersDiagnostics = it.apiProvidersDiagnostics.copy(
                            isTestingAssembly = false,
                            assemblyStatus = ProviderConnectionStatus.CONNECTED,
                            assemblyMessage = msg
                        )
                    )
                }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        apiProvidersDiagnostics = it.apiProvidersDiagnostics.copy(
                            isTestingAssembly = false,
                            assemblyStatus = ProviderConnectionStatus.ERROR,
                            assemblyMessage = t.message ?: "AssemblyAI ချိတ်ဆက်မှု မအောင်မြင်ပါ။"
                        )
                    )
                }
            }
        }
    }

    fun testAssemblyTranscription(assemblyKey: String, speakerDiarization: Boolean) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    apiProvidersDiagnostics = it.apiProvidersDiagnostics.copy(
                        isTestingAssemblyTranscript = true,
                        assemblyTranscriptTestStatus = ProviderConnectionStatus.TESTING,
                        assemblyTranscriptTestMessage = "Uploading probe & testing universal-2..."
                    )
                )
            }
            try {
                val res = aiClients.testAssemblyTranscription(
                    cacheDir = getApplication<Application>().cacheDir,
                    apiKey = assemblyKey,
                    speakerDiarization = speakerDiarization
                ) { statusMsg ->
                    _uiState.update {
                        it.copy(
                            apiProvidersDiagnostics = it.apiProvidersDiagnostics.copy(
                                assemblyTranscriptTestMessage = statusMsg
                            )
                        )
                    }
                }
                _uiState.update {
                    it.copy(
                        apiProvidersDiagnostics = it.apiProvidersDiagnostics.copy(
                            isTestingAssemblyTranscript = false,
                            assemblyTranscriptTestStatus = ProviderConnectionStatus.CONNECTED,
                            assemblyTranscriptTestMessage = res.summaryMessage
                        )
                    )
                }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        apiProvidersDiagnostics = it.apiProvidersDiagnostics.copy(
                            isTestingAssemblyTranscript = false,
                            assemblyTranscriptTestStatus = ProviderConnectionStatus.ERROR,
                            assemblyTranscriptTestMessage = t.message ?: "AssemblyAI Transcription Test မအောင်မြင်ပါ။"
                        )
                    )
                }
            }
        }
    }

    /**
     * PART 1, 2 & 6: Tests connection against Gradio /gradio_api/info, validates authentication,
     * and retrieves the live supported voice list without guessing.
     */
    fun testNaraConnection(gradioUrl: String, hfToken: String) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    naraDiagnostics = it.naraDiagnostics.copy(
                        isTestingConnection = true,
                        connectionStatus = NaraConnectionStatus.TESTING,
                        errorMessage = null
                    )
                )
            }
            try {
                val schema = aiClients.fetchNaraGradioSchema(gradioUrl, hfToken)
                _uiState.update { state ->
                    val currentVoice = state.apiKeys.naraVoice.voiceId
                    val validVoice = if (currentVoice in schema.supportedVoices) {
                        state.apiKeys.naraVoice
                    } else {
                        NaraVoice.fromId(schema.supportedVoices.first()) ?: state.apiKeys.naraVoice
                    }
                    state.copy(
                        apiKeys = state.apiKeys.copy(
                            naraGradioUrl = gradioUrl.trim().trimEnd('/'),
                            naraHfToken = hfToken.trim(),
                            naraVoice = validVoice
                        ),
                        naraDiagnostics = state.naraDiagnostics.copy(
                            isTestingConnection = false,
                            connectionStatus = NaraConnectionStatus.SCHEMA_VERIFIED,
                            schemaStatusMessage = "Schema OK: ${schema.endpointName} (${schema.parameterNames.joinToString(", ")}) • ${schema.authMode}",
                            availableVoices = schema.supportedVoices,
                            schemaInfo = schema,
                            errorMessage = null
                        )
                    )
                }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        naraDiagnostics = it.naraDiagnostics.copy(
                            isTestingConnection = false,
                            connectionStatus = NaraConnectionStatus.ERROR,
                            schemaStatusMessage = "Schema ရယူ၍မရပါ",
                            availableVoices = emptyList(),
                            schemaInfo = null,
                            errorMessage = t.message ?: "Nara Mini V1 Space သို့ ချိတ်ဆက်၍မရပါ။"
                        )
                    )
                }
            }
        }
    }

    /**
     * PART 3, 6 & 7: Sends real Burmese test text to Nara Mini V1, downloads actual WAV file,
     * verifies format & duration, plays it back, and ONLY then marks Nara Mini V1 as Connected.
     */
    fun testNaraVoice(
        gradioUrl: String,
        hfToken: String,
        voiceId: String,
        normalizeNumbers: Boolean
    ) {
        viewModelScope.launch {
            stopAudioPlayback()
            _uiState.update {
                it.copy(
                    naraDiagnostics = it.naraDiagnostics.copy(
                        isTestingVoice = true,
                        connectionStatus = NaraConnectionStatus.TESTING,
                        errorMessage = null,
                        testAudioPath = null,
                        testAudioDurationMs = 0L
                    )
                )
            }
            try {
                val schema = aiClients.fetchNaraGradioSchema(gradioUrl, hfToken)
                val outFile = File(getApplication<Application>().cacheDir, "nara_voice_test.wav")
                val testText = "မင်္ဂလာပါ။ ဒါကတော့ Nara Mini V1 မြန်မာစာ အသံစမ်းသပ်ချက် ဖြစ်ပါတယ်။"

                val result = aiClients.synthesizeWithNaraGradio(
                    gradioBaseUrl = gradioUrl,
                    hfToken = hfToken,
                    cachedSchema = schema,
                    text = testText,
                    voiceId = voiceId,
                    normalizeNumbers = normalizeNumbers,
                    outputFile = outFile
                )

                // Play back actual generated Burmese audio file to verify audio playback
                val playbackStarted = playLocalAudioFile(result.audioFile) {
                    _uiState.update { s ->
                        s.copy(naraDiagnostics = s.naraDiagnostics.copy(isPlayingTestAudio = false))
                    }
                }

                _uiState.update { state ->
                    state.copy(
                        naraDiagnostics = state.naraDiagnostics.copy(
                            isTestingVoice = false,
                            connectionStatus = NaraConnectionStatus.CONNECTED,
                            schemaStatusMessage = "Schema OK: ${schema.endpointName} • Audio ${result.sampleRateHz}Hz (${result.durationMs}ms)",
                            availableVoices = schema.supportedVoices,
                            schemaInfo = schema,
                            errorMessage = null,
                            testAudioPath = result.audioFile.absolutePath,
                            testAudioDurationMs = result.durationMs,
                            isPlayingTestAudio = playbackStarted
                        )
                    )
                }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        naraDiagnostics = it.naraDiagnostics.copy(
                            isTestingVoice = false,
                            connectionStatus = NaraConnectionStatus.ERROR,
                            errorMessage = t.message ?: "Nara Mini V1 အသံထုတ်ယူမှု မအောင်မြင်ပါ။",
                            testAudioPath = null,
                            testAudioDurationMs = 0L,
                            isPlayingTestAudio = false
                        )
                    )
                }
            }
        }
    }

    fun replayTestAudio() {
        val path = _uiState.value.naraDiagnostics.testAudioPath ?: return
        val file = File(path)
        if (!file.exists()) return
        val started = playLocalAudioFile(file) {
            _uiState.update { it.copy(naraDiagnostics = it.naraDiagnostics.copy(isPlayingTestAudio = false)) }
        }
        _uiState.update { it.copy(naraDiagnostics = it.naraDiagnostics.copy(isPlayingTestAudio = started)) }
    }

    private fun playLocalAudioFile(file: File, onComplete: () -> Unit): Boolean {
        stopAudioPlayback()
        return runCatching {
            mediaPlayer = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    onComplete()
                }
                prepare()
                start()
            }
            true
        }.getOrElse { false }
    }

    fun stopAudioPlayback() {
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        _uiState.update {
            it.copy(
                playingSegmentIndex = null,
                naraDiagnostics = it.naraDiagnostics.copy(isPlayingTestAudio = false)
            )
        }
    }

    fun clearToast() {
        _uiState.update { it.copy(settingsSavedToast = null, galleryMessage = null) }
    }

    fun selectVideo(uri: Uri) {
        _uiState.update {
            it.copy(
                selectedVideoUri = uri,
                renderOutput = null,
                savedGalleryUri = null,
                processingError = null
            )
        }
        viewModelScope.launch {
            val durationMs = withContext(Dispatchers.IO) {
                AudioPipeline.probeVideoDurationMs(getApplication(), uri)
            }
            _uiState.update {
                it.copy(videoDurationMs = durationMs)
            }
        }
    }

    fun selectBottomTab(tab: EditorBottomTab) {
        _uiState.update { state ->
            val mappedTool = when (tab) {
                EditorBottomTab.SUBTITLES -> EditorToolTab.SUBTITLE_STYLE
                EditorBottomTab.WATERMARK -> EditorToolTab.LOGO_WATERMARK
                EditorBottomTab.API_KEYS -> EditorToolTab.API_KEYS
                EditorBottomTab.VOICE -> EditorToolTab.NONE
            }
            val shouldClose = state.isRightPanelOpen && state.activeBottomTab == tab
            state.copy(
                activeBottomTab = tab,
                activeToolTab = if (shouldClose) EditorToolTab.NONE else mappedTool,
                isRightPanelOpen = !shouldClose
            )
        }
    }

    fun closeRightPanel() {
        _uiState.update { it.copy(isRightPanelOpen = false, activeToolTab = EditorToolTab.NONE) }
    }

    fun selectToolTab(tab: EditorToolTab) {
        if (tab == EditorToolTab.API_KEYS) {
            _uiState.update {
                it.copy(
                    isSettingsOpen = true,
                    activeBottomTab = EditorBottomTab.API_KEYS,
                    activeToolTab = EditorToolTab.NONE
                )
            }
            return
        }
        _uiState.update { current ->
            val next = if (current.activeToolTab == tab) EditorToolTab.NONE else tab
            val nextBottom = when (tab) {
                EditorToolTab.SUBTITLE_STYLE, EditorToolTab.ORIGINAL_BLUR -> EditorBottomTab.SUBTITLES
                EditorToolTab.LOGO_WATERMARK -> EditorBottomTab.WATERMARK
                else -> current.activeBottomTab
            }
            current.copy(
                activeToolTab = next,
                activeBottomTab = nextBottom,
                isRightPanelOpen = next != EditorToolTab.NONE
            )
        }
    }

    fun updateSubtitleStyle(transform: (SubtitleStyleConfig) -> SubtitleStyleConfig) {
        _uiState.update { state ->
            val updated = transform(state.subtitleStyle)
            viewModelScope.launch { repo.saveSubtitleStyle(updated) }
            state.copy(subtitleStyle = updated)
        }
    }

    fun updateBlurMask(transform: (BlurMaskConfig) -> BlurMaskConfig) {
        _uiState.update { state ->
            val updated = transform(state.blurMask)
            viewModelScope.launch { repo.saveBlurMask(updated) }
            state.copy(blurMask = updated)
        }
    }

    fun updateBranding(transform: (BrandingConfig) -> BrandingConfig) {
        _uiState.update { state ->
            val updated = transform(state.branding)
            viewModelScope.launch { repo.saveBranding(updated) }
            state.copy(branding = updated)
        }
    }

    fun selectLogoImage(uri: Uri) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val savedLogoUri = withContext(Dispatchers.IO) {
                runCatching {
                    val destFile = File(ctx.filesDir, "nt_recap_logo.png")
                    ctx.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(destFile).use { output ->
                            input.copyTo(output)
                            output.flush()
                        }
                    }
                    if (destFile.exists() && destFile.length() > 0L) {
                        Uri.fromFile(destFile).toString()
                    } else {
                        uri.toString()
                    }
                }.getOrElse { uri.toString() }
            }
            _uiState.update { state ->
                val updated = state.branding.copy(logoUriString = savedLogoUri)
                viewModelScope.launch { repo.saveBranding(updated) }
                state.copy(
                    branding = updated,
                    settingsSavedToast = "Circular Logo ထည့်သွင်းပြီးပါပြီ။"
                )
            }
        }
    }

    fun removeLogoImage() {
        val ctx = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                File(ctx.filesDir, "nt_recap_logo.png").delete()
            }
        }
        _uiState.update { state ->
            val updated = state.branding.copy(logoUriString = null)
            viewModelScope.launch { repo.saveBranding(updated) }
            state.copy(
                branding = updated,
                settingsSavedToast = "Logo ဖယ်ရှားပြီးပါပြီ။"
            )
        }
    }

    fun moveLogoByDelta(dxFraction: Float, dyFraction: Float) {
        _uiState.update { state ->
            val b = state.branding
            val updated = b.copy(
                logoXFraction = (b.logoXFraction + dxFraction).coerceIn(0.08f, 0.92f),
                logoYFraction = (b.logoYFraction + dyFraction).coerceIn(0.06f, 0.94f)
            )
            viewModelScope.launch { repo.saveBranding(updated) }
            state.copy(branding = updated)
        }
    }

    fun moveWatermarkByDelta(dxFraction: Float, dyFraction: Float) {
        _uiState.update { state ->
            val b = state.branding
            val updated = b.copy(
                watermarkXFraction = (b.watermarkXFraction + dxFraction).coerceIn(0.10f, 0.90f),
                watermarkYFraction = (b.watermarkYFraction + dyFraction).coerceIn(0.05f, 0.95f)
            )
            viewModelScope.launch { repo.saveBranding(updated) }
            state.copy(branding = updated)
        }
    }

    fun assignCharacterVoice(speaker: String, voiceId: String) {
        _uiState.update { state ->
            val newMap = state.characterVoices.toMutableMap().apply { put(speaker, voiceId) }
            val updatedSegments = state.timedSegments.map { seg ->
                if (seg.speaker == speaker) {
                    seg.copy(assignedVoiceId = voiceId, ttsStatus = DialogueTtsStatus.PENDING)
                } else seg
            }
            state.copy(
                characterVoices = newMap,
                timedSegments = updatedSegments,
                hasPendingDialogueEdits = true
            )
        }
    }

    fun updateSegmentBurmeseText(index: Int, newText: String) {
        _uiState.update { state ->
            val updated = state.timedSegments.map { seg ->
                if (seg.index == index) {
                    seg.copy(
                        burmeseText = newText,
                        ttsProsodyText = "",
                        ttsStatus = DialogueTtsStatus.PENDING
                    )
                } else seg
            }
            state.copy(timedSegments = updated, hasPendingDialogueEdits = true)
        }
    }

    fun assignSegmentVoice(index: Int, voiceId: String) {
        _uiState.update { state ->
            val updated = state.timedSegments.map { seg ->
                if (seg.index == index) {
                    seg.copy(assignedVoiceId = voiceId, ttsStatus = DialogueTtsStatus.PENDING)
                } else seg
            }
            state.copy(timedSegments = updated, hasPendingDialogueEdits = true)
        }
    }

    fun playSegmentAudio(index: Int) {
        val seg = _uiState.value.timedSegments.firstOrNull { it.index == index } ?: return
        val path = seg.ttsAudioPath ?: return
        val file = File(path)
        if (!file.exists()) return
        val started = playLocalAudioFile(file) {
            _uiState.update { it.copy(playingSegmentIndex = null) }
        }
        _uiState.update { it.copy(playingSegmentIndex = if (started) index else null) }
    }

    fun regenerateSingleSegment(index: Int) {
        val seg = _uiState.value.timedSegments.firstOrNull { it.index == index } ?: return
        val keys = _uiState.value.apiKeys
        viewModelScope.launch {
            updateSegmentState(index) { it.copy(ttsStatus = DialogueTtsStatus.GENERATING, ttsError = null) }
            try {
                val schema = _uiState.value.naraDiagnostics.schemaInfo
                    ?: aiClients.fetchNaraGradioSchema(keys.naraGradioUrl, keys.naraHfToken)
                val workDir = File(getApplication<Application>().cacheDir, "burmadub_work").apply { mkdirs() }
                val outFile = File(workDir, "tts_${seg.index}_${System.currentTimeMillis()}.wav")
                val result = aiClients.synthesizeWithNaraGradio(
                    gradioBaseUrl = keys.naraGradioUrl,
                    hfToken = keys.naraHfToken,
                    cachedSchema = schema,
                    text = seg.effectiveTtsText,
                    voiceId = seg.assignedVoiceId,
                    normalizeNumbers = keys.naraNormalizeNumbers,
                    outputFile = outFile
                )
                updateSegmentState(index) {
                    it.copy(
                        ttsAudioPath = result.audioFile.absolutePath,
                        ttsDurationMs = result.durationMs,
                        ttsStatus = DialogueTtsStatus.READY,
                        ttsError = null
                    )
                }
            } catch (t: Throwable) {
                updateSegmentState(index) {
                    it.copy(ttsStatus = DialogueTtsStatus.FAILED, ttsError = t.message)
                }
            }
        }
    }

    fun canStartProcessing(): Pair<Boolean, String?> {
        val state = _uiState.value
        if (state.selectedVideoUri == null) {
            return false to "ကျေးဇူးပြု၍ Video ဖိုင် အရင် Upload တင်ပေးပါ။"
        }
        val keys = state.apiKeys
        val needsGroq = keys.sttProvider == SttProvider.GROQ_WHISPER ||
            keys.translationProvider == TranslationProvider.GROQ
        if (needsGroq && keys.groqApiKey.isBlank()) {
            return false to "Setting ထဲတွင် Groq API Key ဖြည့်သွင်းပေးပါ (သို့) Gemini AI ကို ရွေးချယ်ပေးပါ။"
        }
        if (keys.sttProvider == SttProvider.ASSEMBLY_AI && keys.assemblyAiApiKey.isBlank()) {
            return false to "Setting ထဲတွင် AssemblyAI API Key (သို့) Gemini AI ကို ရွေးချယ်ပေးပါ။"
        }
        if (keys.naraGradioUrl.isBlank()) {
            return false to "Setting ထဲတွင် Nara Mini V1 Gradio URL ဖြည့်သွင်းပေးပါ။"
        }
        return true to null
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    fun startDubbingPipeline() {
        val state = _uiState.value
        val videoUri = state.selectedVideoUri ?: return
        val keys = state.apiKeys

        pipelineJob?.cancel()
        pipelineJob = viewModelScope.launch {
            val ctx = getApplication<Application>()
            val workDir = File(ctx.cacheDir, "burmadub_work").apply {
                if (exists()) deleteRecursively()
                mkdirs()
            }

            _uiState.update {
                it.copy(
                    isProcessing = true,
                    overallPercent = 0,
                    processingError = null,
                    renderOutput = null,
                    savedGalleryUri = null,
                    galleryMessage = null,
                    shouldOpenResultScreen = false,
                    bestSceneMs = 0L,
                    thumbnailCaption = "",
                    thumbnailFilePath = null,
                    hashtagsText = "",
                    savedThumbnailUri = null,
                    thumbnailMessage = null,
                    hasPendingDialogueEdits = false,
                    steps = ProcessStepType.entries.map { t -> ProcessStepState(t, StepStatus.PENDING) }
                )
            }

            var activeStep = ProcessStepType.UPLOAD
            try {
                // Step 1: UPLOAD (Stage & probe exact source video duration)
                activeStep = ProcessStepType.UPLOAD
                updateStep(activeStep, StepStatus.IN_PROGRESS, "ဗီဒီယို အချိန်အတိုင်းအတာ စစ်ဆေးနေသည်...")
                _uiState.update { it.copy(overallPercent = 4) }

                val fullDurationMs = withContext(Dispatchers.IO) {
                    AudioPipeline.probeVideoDurationMs(ctx, videoUri).coerceAtLeast(1000L)
                }
                _uiState.update { it.copy(videoDurationMs = fullDurationMs) }
                updateStep(activeStep, StepStatus.COMPLETED, "စုစုပေါင်း ${formatSec(fullDurationMs)} အဆင်သင့်ဖြစ်ပါပြီ")
                _uiState.update { it.copy(overallPercent = 12) }

                // Step 2: EXTRACT_AUDIO (with smooth creeping progress so bar never looks frozen)
                activeStep = ProcessStepType.EXTRACT_AUDIO
                updateStep(activeStep, StepStatus.IN_PROGRESS, "Transcribe အတွက် မူရင်းအသံဖိုင် ခွဲထုတ်နေသည်...")
                val extractedWav = File(workDir, "extracted_16k.wav")
                runWithSmoothProgress(startPercent = 12, maxPercent = 23, tickMs = 420L) {
                    withContext(Dispatchers.IO) {
                        AudioPipeline.extractAudioToWav(ctx, videoUri, extractedWav, fullDurationMs, 16000)
                    }
                }
                updateStep(activeStep, StepStatus.COMPLETED, "အသံဖိုင် (${formatSec(fullDurationMs)}) ထုတ်ယူပြီးပါပြီ")
                _uiState.update { it.copy(overallPercent = 24) }

                // Step 3: TRANSCRIBE (faster polling, live creeping %, + fast Groq Whisper fallback if queued > 18s or 429)
                activeStep = ProcessStepType.TRANSCRIBE
                updateStep(activeStep, StepStatus.IN_PROGRESS, "စကားပြောစာသားနှင့် အချိန်မှတ်တမ်း ဖော်နေသည်...")
                val rawSegments = runWithSmoothProgress(startPercent = 24, maxPercent = 39, tickMs = 450L) {
                    when (keys.sttProvider) {
                        SttProvider.ASSEMBLY_AI -> {
                            try {
                                val fastResult = kotlinx.coroutines.withTimeoutOrNull(
                                    if (keys.groqApiKey.isNotBlank()) 18_000L else 180_000L
                                ) {
                                    aiClients.transcribeWithAssemblyAi(
                                        audioFile = extractedWav,
                                        apiKey = keys.assemblyAiApiKey,
                                        speakerDiarization = keys.assemblySpeakerDiarization,
                                        onProgress = { frac ->
                                            val pct = (24 + (frac * 15f).toInt()).coerceIn(24, 39)
                                            _uiState.update { s ->
                                                if (pct > s.overallPercent && s.overallPercent < 40) {
                                                    s.copy(overallPercent = pct)
                                                } else s
                                            }
                                        },
                                        onStatus = { msg ->
                                            updateStep(ProcessStepType.TRANSCRIBE, StepStatus.IN_PROGRESS, msg)
                                        }
                                    )
                                }
                                if (fastResult != null) {
                                    fastResult
                                } else {
                                    updateStep(
                                        ProcessStepType.TRANSCRIBE,
                                        StepStatus.IN_PROGRESS,
                                        "ပိုမိုမြန်ဆန်စေရန် Fast AI စနစ်ဖြင့် ပြောင်းလဲ စာသားဖော်နေပါသည်..."
                                    )
                                    aiClients.transcribeWithGroqWhisper(
                                        audioFile = extractedWav,
                                        apiKey = keys.groqApiKey,
                                        preferFastModel = true
                                    )
                                }
                            } catch (t: Throwable) {
                                val isRateLimit = t.message?.contains("429") == true ||
                                    t.message?.contains("Too many requests", ignoreCase = true) == true
                                if (isRateLimit && keys.groqApiKey.isNotBlank()) {
                                    updateStep(
                                        ProcessStepType.TRANSCRIBE,
                                        StepStatus.IN_PROGRESS,
                                        "စကားပြောသံများကို မြန်ဆန်စွာ စာသားပြောင်းနိုင်ရန် အရန် AI စနစ်ဖြင့် ဆက်လက်လုပ်ဆောင်နေပါသည်..."
                                    )
                                    aiClients.transcribeWithGroqWhisper(
                                        audioFile = extractedWav,
                                        apiKey = keys.groqApiKey,
                                        preferFastModel = true
                                    )
                                } else {
                                    throw t
                                }
                            }
                        }
                        SttProvider.GROQ_WHISPER -> aiClients.transcribeWithGroqWhisper(
                            audioFile = extractedWav,
                            apiKey = keys.groqApiKey,
                            preferFastModel = true
                        )
                        SttProvider.GEMINI_AI -> geminiTranscriber.transcribeAudioWav(
                            audioFile = extractedWav,
                            videoDurationMs = fullDurationMs,
                            onProgress = { frac ->
                                val pct = (24 + (frac * 15f).toInt()).coerceIn(24, 39)
                                _uiState.update { s ->
                                    if (pct > s.overallPercent && s.overallPercent < 40) {
                                        s.copy(overallPercent = pct)
                                    } else s
                                }
                            },
                            onStatus = { msg ->
                                updateStep(ProcessStepType.TRANSCRIBE, StepStatus.IN_PROGRESS, msg)
                            }
                        )
                    }
                }
                if (rawSegments.isEmpty()) {
                    throw IllegalStateException("ဗီဒီယိုထဲတွင် စကားပြောသံ မတွေ့ရှိပါ။")
                }
                updateStep(activeStep, StepStatus.COMPLETED, "စာကြောင်း ${rawSegments.size} ကြောင်း ရရှိပါပြီ")
                _uiState.update { it.copy(overallPercent = 40) }

                // Step 4: TRANSLATE (Natural everyday Burmese + single consistent narrator voice)
                activeStep = ProcessStepType.TRANSLATE
                updateStep(activeStep, StepStatus.IN_PROGRESS, "နေ့စဉ်သုံး မြန်မာစကားသို့ ဘာသာပြန်နေသည်...")
                val (translatedSegments, schema) = runWithSmoothProgress(startPercent = 40, maxPercent = 51, tickMs = 500L) {
                    val translated = when (keys.translationProvider) {
                        TranslationProvider.GROQ -> aiClients.translateToNaturalBurmese(rawSegments, keys.groqApiKey)
                        TranslationProvider.GEMINI_AI -> geminiTranslator.translateToNaturalBurmese(
                            segments = rawSegments,
                            onProgress = { frac ->
                                val pct = (40 + (frac * 11f).toInt()).coerceIn(40, 51)
                                _uiState.update { s ->
                                    if (pct > s.overallPercent && s.overallPercent < 52) {
                                        s.copy(overallPercent = pct)
                                    } else s
                                }
                            },
                            onStatus = { msg ->
                                updateStep(ProcessStepType.TRANSLATE, StepStatus.IN_PROGRESS, msg)
                            }
                        )
                    }
                    val fetchedSchema = aiClients.fetchNaraGradioSchema(keys.naraGradioUrl, keys.naraHfToken)
                    translated to fetchedSchema
                }
                val supportedVoices = schema.supportedVoices
                val consistentVoice = resolveConsistentVoice(supportedVoices, keys.naraVoice.voiceId)

                // Use ONE consistent voice selected by the user across the entire video (no random male/female switching)
                val preparedSegments = translatedSegments
                    .sortedWith(compareBy({ it.startMs }, { it.index }))
                    .mapIndexed { idx, seg ->
                        seg.copy(index = idx, assignedVoiceId = consistentVoice)
                    }

                _uiState.update {
                    it.copy(
                        timedSegments = preparedSegments,
                        characterVoices = emptyMap(),
                        naraDiagnostics = it.naraDiagnostics.copy(
                            schemaInfo = schema,
                            availableVoices = supportedVoices,
                            connectionStatus = NaraConnectionStatus.SCHEMA_VERIFIED,
                            schemaStatusMessage = "Schema OK: ${schema.endpointName} • ${schema.authMode}",
                            errorMessage = null
                        )
                    )
                }
                updateStep(activeStep, StepStatus.COMPLETED, "မြန်မာဘာသာပြန် ${preparedSegments.size} ကြောင်း ပြင်ဆင်ပြီးပါပြီ")
                _uiState.update { it.copy(overallPercent = 52) }

                // Step 5-7: Generate Nara Mini V1 Audio + Sync + Render 720x1280 MP4
                synthesizeAndRenderSegments(
                    ctx = ctx,
                    videoUri = videoUri,
                    fullDurationMs = fullDurationMs,
                    workDir = workDir,
                    keys = keys,
                    schema = schema,
                    initialSegments = preparedSegments
                )
            } catch (t: Throwable) {
                updateStep(activeStep, StepStatus.FAILED, t.message ?: "Error occurred")
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        processingError = t.message ?: "ဗီဒီယို ထုတ်လုပ်ရာတွင် အမှားဖြစ်ပေါ်နေပါသည်။"
                    )
                }
            }
        }
    }

    /**
     * Re-synthesizes any modified/pending dialogue lines using Nara Mini V1, re-syncs the full
     * Myanmar-only voiceover WAV, and re-renders the 9:16 720x1280 MP4.
     */
    @androidx.annotation.OptIn(UnstableApi::class)
    fun rerenderVideoWithEditedDialogues() {
        val state = _uiState.value
        val videoUri = state.selectedVideoUri ?: return
        val keys = state.apiKeys
        val currentSegments = state.timedSegments
        if (currentSegments.isEmpty()) return

        pipelineJob?.cancel()
        pipelineJob = viewModelScope.launch {
            val ctx = getApplication<Application>()
            val workDir = File(ctx.cacheDir, "burmadub_work").apply { mkdirs() }
            val fullDurationMs = state.videoDurationMs.coerceAtLeast(1000L)

            _uiState.update {
                it.copy(
                    isProcessing = true,
                    overallPercent = 52,
                    processingError = null,
                    hasPendingDialogueEdits = false
                )
            }
            try {
                val schema = state.naraDiagnostics.schemaInfo
                    ?: aiClients.fetchNaraGradioSchema(keys.naraGradioUrl, keys.naraHfToken)
                synthesizeAndRenderSegments(
                    ctx = ctx,
                    videoUri = videoUri,
                    fullDurationMs = fullDurationMs,
                    workDir = workDir,
                    keys = keys,
                    schema = schema,
                    initialSegments = currentSegments
                )
            } catch (t: Throwable) {
                updateStep(ProcessStepType.RENDER_VIDEO, StepStatus.FAILED, t.message ?: "Error")
                _uiState.update {
                    it.copy(isProcessing = false, processingError = t.message)
                }
            }
        }
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    private suspend fun synthesizeAndRenderSegments(
        ctx: Application,
        videoUri: Uri,
        fullDurationMs: Long,
        workDir: File,
        keys: ApiKeysConfig,
        schema: com.example.data.GradioSchemaInfo,
        initialSegments: List<TimedSegment>
    ) {
        // Step 5: TIMELINE_CAPTION (Nara Mini V1 Gradio TTS per dialogue line + natural speed sync)
        updateStep(
            ProcessStepType.TIMELINE_CAPTION,
            StepStatus.IN_PROGRESS,
            "Nara Mini V1 ဖြင့် အသံထုတ်နေသည် (0/${initialSegments.size})..."
        )

        val timedClips = mutableListOf<TimedPcmClip>()
        val dubbedSegments = initialSegments.toMutableList()

        for ((idx, seg) in initialSegments.withIndex()) {
            val existingFile = seg.ttsAudioPath?.let { File(it) }
            val audioFile: File
            val measuredDurationMs: Long

            if (seg.ttsStatus == DialogueTtsStatus.READY && existingFile != null && existingFile.exists() && existingFile.length() > 44L) {
                audioFile = existingFile
                measuredDurationMs = seg.ttsDurationMs
            } else {
                updateSegmentState(seg.index) { it.copy(ttsStatus = DialogueTtsStatus.GENERATING, ttsError = null) }
                val ttsFile = File(workDir, "tts_${seg.index}_${System.currentTimeMillis()}.wav")
                val ttsText = seg.effectiveTtsText
                val result = try {
                    aiClients.synthesizeWithNaraGradio(
                        gradioBaseUrl = keys.naraGradioUrl,
                        hfToken = keys.naraHfToken,
                        cachedSchema = schema,
                        text = ttsText,
                        voiceId = seg.assignedVoiceId,
                        normalizeNumbers = keys.naraNormalizeNumbers,
                        outputFile = ttsFile
                    )
                } catch (_: Throwable) {
                    kotlinx.coroutines.delay(900L)
                    aiClients.synthesizeWithNaraGradio(
                        gradioBaseUrl = keys.naraGradioUrl,
                        hfToken = keys.naraHfToken,
                        cachedSchema = schema,
                        text = ttsText,
                        voiceId = seg.assignedVoiceId,
                        normalizeNumbers = keys.naraNormalizeNumbers,
                        outputFile = ttsFile
                    )
                }
                audioFile = result.audioFile
                measuredDurationMs = result.durationMs
            }

            val pcm24k = withContext(Dispatchers.IO) {
                AudioPipeline.decodeAudioFileToPcm24kMono(audioFile, 24000)
            }
            timedClips += TimedPcmClip(
                startMs = seg.startMs,
                endMs = seg.endMs,
                pcmSamples = pcm24k,
                emotion = seg.emotion,
                emotionalIntensity = seg.emotionalIntensity,
                hasPauseEllipsis = seg.effectiveTtsText.contains("...") || seg.effectiveTtsText.contains("…")
            )
            val updatedSeg = seg.copy(
                ttsAudioPath = audioFile.absolutePath,
                ttsDurationMs = measuredDurationMs,
                ttsStatus = DialogueTtsStatus.READY,
                ttsError = null
            )
            dubbedSegments[idx] = updatedSeg
            updateSegmentState(seg.index) { updatedSeg }

            val ttsProgress = 52 + (((idx + 1) * 26) / initialSegments.size.coerceAtLeast(1))
            updateStep(
                ProcessStepType.TIMELINE_CAPTION,
                StepStatus.IN_PROGRESS,
                "Nara Mini V1 အသံသွင်းနေသည် (${idx + 1}/${initialSegments.size})"
            )
            _uiState.update { it.copy(overallPercent = ttsProgress) }
        }

        val bgMusicWav = File(workDir, "bg_music_bed_24k.wav")
        val bgMusicPcm = withContext(Dispatchers.IO) {
            if (bgMusicWav.exists() && bgMusicWav.length() > 44L) {
                AudioPipeline.decodeAudioFileToPcm24kMono(bgMusicWav, 24000)
            } else {
                updateStep(
                    ProcessStepType.TIMELINE_CAPTION,
                    StepStatus.IN_PROGRESS,
                    "မူရင်းစကားပြောသံ ဖယ်ရှားပြီး Music နှင့် Background အသံများ ထိန်းသိမ်းနေသည်..."
                )
                val dialogueWindows = initialSegments.map { it.startMs to it.endMs }
                AudioPipeline.extractBackgroundMusicPcm(
                    context = ctx,
                    videoUri = videoUri,
                    videoDurationMs = fullDurationMs,
                    dialogueWindows = dialogueWindows,
                    outputBgWavFile = bgMusicWav,
                    targetSampleRate = 24000
                )
            }
        }

        val masterVoiceoverWav = File(workDir, "master_voiceover_full.wav")
        val seqAudioResult = withContext(Dispatchers.IO) {
            // Sequential non-overlapping Myanmar Voiceover + original dialogue-muted Music/SFX bed
            AudioPipeline.buildSequentialVoiceoverWav(
                totalDurationMs = fullDurationMs,
                clips = timedClips,
                outputWavFile = masterVoiceoverWav,
                sampleRate = 24000,
                backgroundAudioPcm = if (bgMusicPcm.isNotEmpty()) bgMusicPcm else null,
                backgroundGain = if (bgMusicPcm.isNotEmpty()) 0.55f else 0.0f,
                minGapMs = 95L,
                playbackSpeed = RECAP_PLAYBACK_SPEED.toDouble(),
                voiceTempo = VOICEOVER_SPEECH_TEMPO.toDouble()
            )
        }
        val windowByClipOrder = seqAudioResult.placedWindows.associateBy { it.segmentIndex }
        val syncedSegments = dubbedSegments.mapIndexedNotNull { idx, seg ->
            val placed = windowByClipOrder[idx]
            placed?.let {
                seg.copy(index = idx, startMs = it.actualStartMs, endMs = it.actualEndMs)
            }
        }

        _uiState.update {
            it.copy(
                timedSegments = syncedSegments,
                overallPercent = 80,
                naraDiagnostics = it.naraDiagnostics.copy(connectionStatus = NaraConnectionStatus.CONNECTED)
            )
        }
        updateStep(
            ProcessStepType.TIMELINE_CAPTION,
            StepStatus.COMPLETED,
            if (bgMusicPcm.isNotEmpty()) {
                "မြန်မာအသံ + မူရင်း Music/BG (${formatSec(seqAudioResult.totalDurationMs)}) ချိန်ကိုက်ပြီးပါပြီ"
            } else {
                "မြန်မာအသံ (${formatSec(seqAudioResult.totalDurationMs)}) အစီအစဉ်တကျ သွင်းပြီးပါပြီ"
            }
        )

        // Step 6: SUBTITLES
        updateStep(ProcessStepType.SUBTITLES, StepStatus.IN_PROGRESS, "မြန်မာစာတန်းထိုး Timeline ချိတ်ဆက်နေသည်...")
        _uiState.update { it.copy(overallPercent = 84) }
        updateStep(ProcessStepType.SUBTITLES, StepStatus.COMPLETED, "စာတန်းထိုး ${syncedSegments.size} ခု အသင့်ဖြစ်ပါပြီ")

        // Step 7: RENDER_VIDEO (9:16 uncropped 720x1280 MP4 + AI Thumbnail & Hashtags)
        updateStep(ProcessStepType.RENDER_VIDEO, StepStatus.IN_PROGRESS, "9:16 (720×1280) Render လုပ်နေသည် (0%)...")
        val outputMp4 = File(workDir, "nt_recap_9x16_720x1280.mp4")
        val currentSnapshot = _uiState.value
        val rendered = VideoRenderer.renderFullLengthVideo(
            context = ctx,
            sourceVideoUri = videoUri,
            masterVoiceoverWav = masterVoiceoverWav,
            expectedDurationMs = fullDurationMs,
            segments = syncedSegments,
            subtitleStyle = currentSnapshot.subtitleStyle,
            blurConfig = currentSnapshot.blurMask,
            brandingConfig = currentSnapshot.branding,
            outputMp4File = outputMp4,
            playbackSpeed = RECAP_PLAYBACK_SPEED,
            onProgressPercent = { renderPct ->
                val overall = 84 + ((renderPct * 12) / 100)
                updateStep(
                    ProcessStepType.RENDER_VIDEO,
                    StepStatus.IN_PROGRESS,
                    "9:16 (720×1280) Render လုပ်နေသည် ($renderPct%)"
                )
                _uiState.update { it.copy(overallPercent = overall.coerceIn(84, 96)) }
            }
        )

        updateStep(
            ProcessStepType.RENDER_VIDEO,
            StepStatus.IN_PROGRESS,
            "AI Thumbnail (9:16) နှင့် TikTok Hashtags ထုတ်လုပ်နေသည်..."
        )
        _uiState.update { it.copy(overallPercent = 97) }

        val marketing = if (keys.translationProvider == TranslationProvider.GEMINI_AI || keys.groqApiKey.isBlank()) {
            geminiTranslator.generateStoryThumbnailAndHashtags(
                segments = syncedSegments,
                videoDurationMs = fullDurationMs
            )
        } else {
            aiClients.generateStoryThumbnailAndHashtags(
                segments = syncedSegments,
                videoDurationMs = fullDurationMs,
                groqApiKey = keys.groqApiKey
            )
        }
        val sceneFrame = ThumbnailGenerator.extractSceneFrame(
            context = ctx,
            videoUri = videoUri,
            sceneMs = marketing.bestSceneMs
        )
        cachedSceneFrame?.recycle()
        cachedSceneFrame = sceneFrame

        val thumbOutFile = File(workDir, "nt_recap_thumbnail_9x16.png")
        withContext(Dispatchers.IO) {
            ThumbnailGenerator.generateAndSaveThumbnailFile(
                context = ctx,
                sceneFrame = sceneFrame,
                captionText = marketing.thumbnailCaption,
                branding = currentSnapshot.branding,
                outputFile = thumbOutFile
            )
        }

        updateStep(
            ProcessStepType.RENDER_VIDEO,
            StepStatus.COMPLETED,
            "720×1280 MP4 & 9:16 Thumbnail ပြီးစီးပါပြီ (${formatSec(rendered.durationMs)} • ${formatMb(rendered.fileSizeBytes)})"
        )
        _uiState.update {
            it.copy(
                isProcessing = false,
                overallPercent = 100,
                renderOutput = rendered,
                shouldOpenResultScreen = true,
                bestSceneMs = marketing.bestSceneMs,
                thumbnailCaption = marketing.thumbnailCaption,
                thumbnailFilePath = thumbOutFile.absolutePath,
                thumbnailVersion = it.thumbnailVersion + 1,
                hashtagsText = marketing.hashtags,
                savedThumbnailUri = null,
                thumbnailMessage = null
            )
        }
    }

    fun consumeOpenResultScreen() {
        _uiState.update { it.copy(shouldOpenResultScreen = false) }
    }

    fun updateThumbnailCaption(newCaption: String) {
        _uiState.update { it.copy(thumbnailCaption = newCaption, thumbnailMessage = null) }
        val currentPath = _uiState.value.thumbnailFilePath ?: return
        val brandingSnapshot = _uiState.value.branding
        val frame = cachedSceneFrame ?: return

        thumbnailRegenJob?.cancel()
        thumbnailRegenJob = viewModelScope.launch {
            val outFile = File(currentPath)
            withContext(Dispatchers.IO) {
                ThumbnailGenerator.generateAndSaveThumbnailFile(
                    context = getApplication(),
                    sceneFrame = frame,
                    captionText = newCaption,
                    branding = brandingSnapshot,
                    outputFile = outFile
                )
            }
            _uiState.update { it.copy(thumbnailVersion = it.thumbnailVersion + 1) }
        }
    }

    fun updateHashtagsText(newTags: String) {
        _uiState.update { it.copy(hashtagsText = newTags) }
    }

    fun downloadThumbnailToGallery() {
        val path = _uiState.value.thumbnailFilePath ?: return
        val thumbFile = File(path)
        viewModelScope.launch {
            _uiState.update { it.copy(isDownloadingThumbnail = true, thumbnailMessage = null) }
            try {
                val uri = ThumbnailGenerator.saveThumbnailToGallery(
                    context = getApplication(),
                    sourceImageFile = thumbFile,
                    displayName = "NT_Recap_Thumb_${System.currentTimeMillis()}.png"
                )
                _uiState.update {
                    it.copy(
                        isDownloadingThumbnail = false,
                        savedThumbnailUri = uri,
                        thumbnailMessage = "9:16 Thumbnail ကို Pictures/NT Recap ထဲသို့ သိမ်းဆည်းပြီးပါပြီ!"
                    )
                }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isDownloadingThumbnail = false,
                        thumbnailMessage = "Thumbnail သိမ်းဆည်းမှု မအောင်မြင်ပါ: ${t.message}"
                    )
                }
            }
        }
    }

    fun downloadRenderedVideoToGallery() {
        val rendered = _uiState.value.renderOutput ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isDownloadingToGallery = true, galleryMessage = null) }
            try {
                val uri = VideoRenderer.saveVideoToGallery(
                    context = getApplication(),
                    sourceMp4File = rendered.outputFile,
                    durationMs = rendered.durationMs,
                    displayName = "NT_Recap_${System.currentTimeMillis()}.mp4"
                )
                _uiState.update {
                    it.copy(
                        isDownloadingToGallery = false,
                        savedGalleryUri = uri,
                        galleryMessage = "Gallery (Movies/NT Recap) ထဲသို့ စက္ကန့်အပြည့် (${formatSec(rendered.durationMs)}) သိမ်းဆည်းပြီးပါပြီ!"
                    )
                }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isDownloadingToGallery = false,
                        galleryMessage = "Gallery သိမ်းဆည်းမှု မအောင်မြင်ပါ: ${t.message}"
                    )
                }
            }
        }
    }

    fun cancelProcessing() {
        pipelineJob?.cancel()
        _uiState.update { it.copy(isProcessing = false) }
    }

    private fun updateStep(type: ProcessStepType, status: StepStatus, detail: String) {
        _uiState.update { state ->
            state.copy(
                steps = state.steps.map { step ->
                    if (step.type == type) step.copy(status = status, detail = detail) else step
                }
            )
        }
    }

    /**
     * Runs a long-running pipeline block while smoothly advancing overallPercent between
     * [startPercent] and [maxPercent] so the progress bar never appears frozen during network waits.
     */
    private suspend fun <T> runWithSmoothProgress(
        startPercent: Int,
        maxPercent: Int,
        tickMs: Long = 450L,
        block: suspend () -> T
    ): T = kotlinx.coroutines.coroutineScope {
        val ticker = launch {
            var tick = 0
            while (true) {
                kotlinx.coroutines.delay(tickMs)
                tick++
                val nextPct = computeSmoothProgressPercent(startPercent, maxPercent, tick)
                _uiState.update { state ->
                    if (state.isProcessing && nextPct > state.overallPercent && state.overallPercent <= maxPercent) {
                        state.copy(overallPercent = nextPct)
                    } else {
                        state
                    }
                }
            }
        }
        try {
            block()
        } finally {
            ticker.cancel()
        }
    }

    private fun updateSegmentState(index: Int, transform: (TimedSegment) -> TimedSegment) {
        _uiState.update { state ->
            state.copy(
                timedSegments = state.timedSegments.map { seg ->
                    if (seg.index == index) transform(seg) else seg
                }
            )
        }
    }

    private fun formatSec(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val min = totalSec / 60L
        val sec = totalSec % 60L
        return if (min > 0) String.format("%d:%02d (%ds)", min, sec, totalSec) else "${totalSec}s"
    }

    private fun formatMb(bytes: Long): String {
        return String.format("%.1f MB", bytes / (1024.0 * 1024.0))
    }

    companion object {
        /**
         * Monotonically approaches [maxPercent] without stalling on early ticks or exceeding the cap.
         */
        fun computeSmoothProgressPercent(startPercent: Int, maxPercent: Int, tick: Int): Int {
            if (maxPercent <= startPercent || tick <= 0) return startPercent
            val span = maxPercent - startPercent
            val step = (tick * 0.18).let { x -> 1.0 - (1.0 / (1.0 + x)) }
            val computed = startPercent + kotlin.math.ceil(span * step).toInt()
            return computed.coerceIn(startPercent, maxPercent)
        }

        /**
         * Ensures the entire recap video uses ONE single consistent Nara voice selected by the user,
         * preventing jarring switches between female/male/high/low voices across lines.
         */
        fun resolveConsistentVoice(
            supportedVoices: List<String>,
            preferredVoiceId: String
        ): String {
            if (supportedVoices.isEmpty()) return preferredVoiceId.ifBlank { "shoon" }
            return preferredVoiceId.takeIf { it in supportedVoices } ?: supportedVoices.first()
        }
    }
}
