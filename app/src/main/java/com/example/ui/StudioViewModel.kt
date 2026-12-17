package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import com.example.data.AiServiceClients
import com.example.data.ApiKeyRepository
import com.example.data.ApiKeysConfig
import com.example.data.AudioPipeline
import com.example.data.BlurMaskConfig
import com.example.data.BrandingConfig
import com.example.data.EditorToolTab
import com.example.data.ProcessStepState
import com.example.data.ProcessStepType
import com.example.data.StepStatus
import com.example.data.SttProvider
import com.example.data.SubtitleStyleConfig
import com.example.data.TimedPcmClip
import com.example.data.TimedSegment
import com.example.media.RenderOutput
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

data class StudioUiState(
    val apiKeys: ApiKeysConfig = ApiKeysConfig(),
    val selectedVideoUri: Uri? = null,
    val videoDurationMs: Long = 0L,
    val subtitleStyle: SubtitleStyleConfig = SubtitleStyleConfig(),
    val blurMask: BlurMaskConfig = BlurMaskConfig(),
    val branding: BrandingConfig = BrandingConfig(),
    val activeToolTab: EditorToolTab = EditorToolTab.NONE,
    val isSettingsOpen: Boolean = false,
    val settingsSavedToast: String? = null,

    // Processing & Render state
    val isProcessing: Boolean = false,
    val overallPercent: Int = 0,
    val steps: List<ProcessStepState> = ProcessStepType.entries.map { ProcessStepState(it) },
    val timedSegments: List<TimedSegment> = emptyList(),
    val renderOutput: RenderOutput? = null,
    val processingError: String? = null,
    val isDownloadingToGallery: Boolean = false,
    val savedGalleryUri: Uri? = null,
    val galleryMessage: String? = null
)

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = ApiKeyRepository(application)
    private val aiClients = AiServiceClients()

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private var pipelineJob: Job? = null

    init {
        viewModelScope.launch {
            repo.apiKeysFlow.collect { keys ->
                _uiState.update { it.copy(apiKeys = keys) }
            }
        }
        viewModelScope.launch {
            val savedSub = repo.subtitleStyleFlow.first()
            val savedBlur = repo.blurMaskFlow.first()
            val savedWatermark = repo.watermarkTextFlow.first()
            _uiState.update {
                it.copy(
                    subtitleStyle = savedSub,
                    blurMask = savedBlur,
                    branding = it.branding.copy(watermarkText = savedWatermark)
                )
            }
        }
    }

    fun openSettings() {
        _uiState.update { it.copy(isSettingsOpen = true) }
    }

    fun closeSettings() {
        _uiState.update { it.copy(isSettingsOpen = false) }
    }

    fun saveAndChangeKeys(newConfig: ApiKeysConfig) {
        viewModelScope.launch {
            repo.saveApiKeys(newConfig)
            _uiState.update {
                it.copy(
                    apiKeys = newConfig,
                    isSettingsOpen = false,
                    settingsSavedToast = "API Keys များကို သိမ်းဆည်းပြီးပါပြီ။"
                )
            }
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

    fun selectToolTab(tab: EditorToolTab) {
        if (tab == EditorToolTab.API_KEYS) {
            _uiState.update { it.copy(isSettingsOpen = true, activeToolTab = EditorToolTab.NONE) }
            return
        }
        _uiState.update { current ->
            val next = if (current.activeToolTab == tab) EditorToolTab.NONE else tab
            current.copy(activeToolTab = next)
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
            if (updated.watermarkText != state.branding.watermarkText) {
                viewModelScope.launch { repo.saveWatermarkText(updated.watermarkText) }
            }
            state.copy(branding = updated)
        }
    }

    fun moveLogoByDelta(dxFraction: Float, dyFraction: Float) {
        _uiState.update { state ->
            val b = state.branding
            state.copy(
                branding = b.copy(
                    logoXFraction = (b.logoXFraction + dxFraction).coerceIn(0.08f, 0.92f),
                    logoYFraction = (b.logoYFraction + dyFraction).coerceIn(0.06f, 0.94f)
                )
            )
        }
    }

    fun moveWatermarkByDelta(dxFraction: Float, dyFraction: Float) {
        _uiState.update { state ->
            val b = state.branding
            state.copy(
                branding = b.copy(
                    watermarkXFraction = (b.watermarkXFraction + dxFraction).coerceIn(0.10f, 0.90f),
                    watermarkYFraction = (b.watermarkYFraction + dyFraction).coerceIn(0.05f, 0.95f)
                )
            )
        }
    }

    fun canStartProcessing(): Pair<Boolean, String?> {
        val state = _uiState.value
        if (state.selectedVideoUri == null) {
            return false to "ကျေးဇူးပြု၍ Video ဖိုင် အရင် Upload တင်ပေးပါ။"
        }
        val keys = state.apiKeys
        if (keys.groqApiKey.isBlank()) {
            return false to "Setting ထဲတွင် Groq API Key ဖြည့်သွင်းပေးပါ။"
        }
        if (keys.sttProvider == SttProvider.ASSEMBLY_AI && keys.assemblyAiApiKey.isBlank()) {
            return false to "Setting ထဲတွင် AssemblyAI API Key (သို့) Groq Whisper ကို ရွေးချယ်ပေးပါ။"
        }
        if (keys.naraApiKey.isBlank()) {
            return false to "Setting ထဲတွင် Nara Mini V1 TTS Key ဖြည့်သွင်းပေးပါ။"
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
                    steps = ProcessStepType.entries.map { t -> ProcessStepState(t, StepStatus.PENDING) }
                )
            }

            var activeStep = ProcessStepType.UPLOAD
            try {
                // Step 1: UPLOAD (Stage & validate source video + exact duration)
                activeStep = ProcessStepType.UPLOAD
                updateStep(activeStep, StepStatus.IN_PROGRESS, "ဗီဒီယို အချိန်အတိုင်းအတာ စစ်ဆေးနေသည်...")
                _uiState.update { it.copy(overallPercent = 4) }

                val fullDurationMs = withContext(Dispatchers.IO) {
                    AudioPipeline.probeVideoDurationMs(ctx, videoUri).coerceAtLeast(1000L)
                }
                _uiState.update { it.copy(videoDurationMs = fullDurationMs) }
                updateStep(activeStep, StepStatus.COMPLETED, "စုစုပေါင်း ${formatSec(fullDurationMs)} အဆင်သင့်ဖြစ်ပါပြီ")
                _uiState.update { it.copy(overallPercent = 12) }

                // Step 2: EXTRACT_AUDIO
                activeStep = ProcessStepType.EXTRACT_AUDIO
                updateStep(activeStep, StepStatus.IN_PROGRESS, "မူရင်းအသံဖိုင် ခွဲထုတ်နေသည်...")
                val extractedWav = File(workDir, "extracted_16k.wav")
                val bgPcm24k = withContext(Dispatchers.IO) {
                    val pcm16k = AudioPipeline.extractAudioToWav(ctx, videoUri, extractedWav, fullDurationMs, 16000)
                    AudioPipeline.resamplePcm(pcm16k, 16000, 24000)
                }
                updateStep(activeStep, StepStatus.COMPLETED, "အသံဖိုင် (${formatSec(fullDurationMs)}) ထုတ်ယူပြီးပါပြီ")
                _uiState.update { it.copy(overallPercent = 25) }

                // Step 3: TRANSCRIBE
                activeStep = ProcessStepType.TRANSCRIBE
                updateStep(activeStep, StepStatus.IN_PROGRESS, "${keys.sttProvider.displayName} ဖြင့် စာသားဖော်နေသည်...")
                val rawSegments = when (keys.sttProvider) {
                    SttProvider.ASSEMBLY_AI -> aiClients.transcribeWithAssemblyAi(extractedWav, keys.assemblyAiApiKey) { msg ->
                        updateStep(ProcessStepType.TRANSCRIBE, StepStatus.IN_PROGRESS, msg)
                    }
                    SttProvider.GROQ_WHISPER -> aiClients.transcribeWithGroqWhisper(extractedWav, keys.groqApiKey)
                }
                if (rawSegments.isEmpty()) {
                    throw IllegalStateException("ဗီဒီယိုထဲတွင် စကားပြောသံ မတွေ့ရှိပါ။")
                }
                updateStep(activeStep, StepStatus.COMPLETED, "စာကြောင်း ${rawSegments.size} ကြောင်း ရရှိပါပြီ")
                _uiState.update { it.copy(overallPercent = 42) }

                // Step 4: TRANSLATE (Natural everyday Burmese preserving original spoken meaning)
                activeStep = ProcessStepType.TRANSLATE
                updateStep(activeStep, StepStatus.IN_PROGRESS, "နေ့စဉ်သုံး မြန်မာစကားသို့ ဘာသာပြန်နေသည်...")
                val translatedSegments = aiClients.translateToNaturalBurmese(rawSegments, keys.groqApiKey)
                _uiState.update { it.copy(timedSegments = translatedSegments) }
                updateStep(activeStep, StepStatus.COMPLETED, "မြန်မာဘာသာပြန် ${translatedSegments.size} ကြောင်း ပြီးစီးပါပြီ")
                _uiState.update { it.copy(overallPercent = 56) }

                // Step 5: TIMELINE_CAPTION (Nara Mini V1 TTS + Exact Timestamp Audio Sync)
                activeStep = ProcessStepType.TIMELINE_CAPTION
                updateStep(activeStep, StepStatus.IN_PROGRESS, "Nara Mini V1 ဖြင့် အသံသွင်းနေသည် (0/${translatedSegments.size})...")
                val timedClips = mutableListOf<TimedPcmClip>()
                val dubbedSegments = translatedSegments.toMutableList()

                for ((idx, seg) in translatedSegments.withIndex()) {
                    val ttsFile = File(workDir, "tts_$idx.audio")
                    aiClients.synthesizeNaraMiniV1(
                        text = seg.burmeseText,
                        voiceId = keys.naraVoice.voiceId,
                        naraApiKey = keys.naraApiKey,
                        outputFile = ttsFile
                    )
                    val pcm24k = withContext(Dispatchers.IO) {
                        AudioPipeline.decodeAudioFileToPcm24kMono(ttsFile, 24000)
                    }
                    timedClips += TimedPcmClip(seg.startMs, seg.endMs, pcm24k)
                    dubbedSegments[idx] = seg.copy(ttsAudioPath = ttsFile.absolutePath)

                    val ttsProgress = 56 + (((idx + 1) * 20) / translatedSegments.size.coerceAtLeast(1))
                    updateStep(
                        activeStep,
                        StepStatus.IN_PROGRESS,
                        "Nara Mini V1 အသံသွင်းနေသည် (${idx + 1}/${translatedSegments.size})"
                    )
                    _uiState.update { it.copy(overallPercent = ttsProgress) }
                }

                val masterVoiceoverWav = File(workDir, "master_voiceover_full.wav")
                val masterWavDurationMs = withContext(Dispatchers.IO) {
                    AudioPipeline.buildMasterVoiceoverWav(
                        totalDurationMs = fullDurationMs,
                        clips = timedClips,
                        outputWavFile = masterVoiceoverWav,
                        sampleRate = 24000,
                        backgroundAudioPcm = bgPcm24k,
                        backgroundGain = 0.09f
                    )
                }
                _uiState.update { it.copy(timedSegments = dubbedSegments, overallPercent = 78) }
                updateStep(
                    activeStep,
                    StepStatus.COMPLETED,
                    "စက္ကန့်အပြည့် (${formatSec(masterWavDurationMs)}) အသံပေါင်းစည်းပြီးပါပြီ"
                )

                // Step 6: SUBTITLES
                activeStep = ProcessStepType.SUBTITLES
                updateStep(activeStep, StepStatus.IN_PROGRESS, "မြန်မာစာတန်းထိုး Timeline ချိတ်ဆက်နေသည်...")
                _uiState.update { it.copy(overallPercent = 82) }
                updateStep(activeStep, StepStatus.COMPLETED, "စာတန်းထိုး ${dubbedSegments.size} ခု အသင့်ဖြစ်ပါပြီ")

                // Step 7: RENDER_VIDEO (Full-duration 9:16 MP4 export via Media3 Transformer)
                activeStep = ProcessStepType.RENDER_VIDEO
                updateStep(activeStep, StepStatus.IN_PROGRESS, "9:16 ဗီဒီယို Render လုပ်နေသည် (0%)...")
                val outputMp4 = File(workDir, "burmadub_final_9x16.mp4")
                val currentSnapshot = _uiState.value
                val rendered = VideoRenderer.renderFullLengthVideo(
                    context = ctx,
                    sourceVideoUri = videoUri,
                    masterVoiceoverWav = masterVoiceoverWav,
                    expectedDurationMs = fullDurationMs,
                    segments = dubbedSegments,
                    subtitleStyle = currentSnapshot.subtitleStyle,
                    blurConfig = currentSnapshot.blurMask,
                    brandingConfig = currentSnapshot.branding,
                    outputMp4File = outputMp4,
                    onProgressPercent = { renderPct ->
                        val overall = 82 + ((renderPct * 18) / 100)
                        updateStep(
                            ProcessStepType.RENDER_VIDEO,
                            StepStatus.IN_PROGRESS,
                            "9:16 ဗီဒီယို Render လုပ်နေသည် ($renderPct%)"
                        )
                        _uiState.update { it.copy(overallPercent = overall.coerceIn(82, 99)) }
                    }
                )

                updateStep(
                    ProcessStepType.RENDER_VIDEO,
                    StepStatus.COMPLETED,
                    "ပြီးစီးပါပြီ (${formatSec(rendered.durationMs)} • ${formatMb(rendered.fileSizeBytes)})"
                )
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        overallPercent = 100,
                        renderOutput = rendered
                    )
                }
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

    fun downloadRenderedVideoToGallery() {
        val rendered = _uiState.value.renderOutput ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isDownloadingToGallery = true, galleryMessage = null) }
            try {
                val uri = VideoRenderer.saveVideoToGallery(
                    context = getApplication(),
                    sourceMp4File = rendered.outputFile,
                    durationMs = rendered.durationMs
                )
                _uiState.update {
                    it.copy(
                        isDownloadingToGallery = false,
                        savedGalleryUri = uri,
                        galleryMessage = "Gallery (Movies/BurmaDub) ထဲသို့ စက္ကန့်အပြည့် (${formatSec(rendered.durationMs)}) သိမ်းဆည်းပြီးပါပြီ!"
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

    private fun formatSec(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val min = totalSec / 60L
        val sec = totalSec % 60L
        return if (min > 0) String.format("%d:%02d (%ds)", min, sec, totalSec) else "${totalSec}s"
    }

    private fun formatMb(bytes: Long): String {
        return String.format("%.1f MB", bytes / (1024.0 * 1024.0))
    }
}
