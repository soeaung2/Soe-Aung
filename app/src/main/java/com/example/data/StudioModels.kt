package com.example.data

import android.graphics.Color as AndroidColor

const val RECAP_PLAYBACK_SPEED = 1.0f
const val VOICEOVER_SPEECH_TEMPO = 1.15f

enum class SttProvider(val displayName: String) {
    ASSEMBLY_AI("AssemblyAI"),
    GROQ_WHISPER("Groq Whisper"),
    GEMINI_AI("Gemini AI")
}

enum class TranslationProvider(val displayName: String) {
    GROQ("Groq"),
    GEMINI_AI("Gemini AI")
}

enum class AppLanguage(val code: String, val chipLabel: String) {
    EN("en", "EN"),
    MY("my", "မြန်မာ")
}

enum class NaraVoice(val voiceId: String, val displayName: String) {
    SHOON("shoon", "Shoon (Female)"),
    THAZIN("thazin", "Thazin (Female)"),
    KO_BANYAR("ko-banyar", "Ko Banyar (Male)"),
    HTET_MYAT("htet-myat", "Htet Myat (Male)");

    companion object {
        fun fromId(id: String): NaraVoice? = entries.firstOrNull { it.voiceId == id }
    }
}

data class ApiKeysConfig(
    val groqApiKey: String = "",
    val assemblyAiApiKey: String = "",
    val assemblySpeakerDiarization: Boolean = false,
    val naraGradioUrl: String = DEFAULT_NARA_GRADIO_URL,
    val naraHfToken: String = "",
    val naraNormalizeNumbers: Boolean = true,
    val sttProvider: SttProvider = SttProvider.ASSEMBLY_AI,
    val translationProvider: TranslationProvider = TranslationProvider.GROQ,
    val naraVoice: NaraVoice = NaraVoice.SHOON
) {
    companion object {
        const val DEFAULT_NARA_GRADIO_URL = "https://hugging-apps-nara-mini-v1-tts.hf.space"
        const val NARA_SPACE_URL = "https://huggingface.co/spaces/hugging-apps/nara-mini-v1-tts"
        const val GROQ_KEY_URL = "https://console.groq.com/keys"
        const val ASSEMBLY_KEY_URL = "https://www.assemblyai.com/app/account"
        const val NARA_KEY_URL = "https://huggingface.co/settings/tokens"
    }

    fun hasRequiredKeys(): Boolean {
        val hasStt = when (sttProvider) {
            SttProvider.ASSEMBLY_AI -> assemblyAiApiKey.isNotBlank()
            SttProvider.GROQ_WHISPER -> groqApiKey.isNotBlank()
            SttProvider.GEMINI_AI -> true // Powered by Firebase AI Logic (no API key or billing required)
        }
        val hasTranslate = when (translationProvider) {
            TranslationProvider.GROQ -> groqApiKey.isNotBlank()
            TranslationProvider.GEMINI_AI -> true // Powered by Firebase AI Logic (no API key or billing required)
        }
        return hasStt && hasTranslate && naraGradioUrl.trim().startsWith("http")
    }
}

data class GradioSchemaInfo(
    val endpointName: String,
    val parameterNames: List<String>,
    val supportedVoices: List<String>,
    val supportsNormalizeNumbers: Boolean,
    val authMode: String
)

enum class NaraConnectionStatus(val label: String) {
    NOT_TESTED("Not Tested"),
    TESTING("Testing..."),
    SCHEMA_VERIFIED("Schema Ready (Run Test Voice)"),
    CONNECTED("Connected ✓"),
    ERROR("Connection Error")
}

data class NaraTtsDiagnosticsState(
    val connectionStatus: NaraConnectionStatus = NaraConnectionStatus.NOT_TESTED,
    val schemaStatusMessage: String = "Schema မစစ်ဆေးရသေးပါ (/gradio_api/info)",
    val availableVoices: List<String> = emptyList(),
    val schemaInfo: GradioSchemaInfo? = null,
    val errorMessage: String? = null,
    val testAudioPath: String? = null,
    val testAudioDurationMs: Long = 0L,
    val isTestingConnection: Boolean = false,
    val isTestingVoice: Boolean = false,
    val isPlayingTestAudio: Boolean = false
)

data class SubtitleStyleConfig(
    val textColorArgb: Int = AndroidColor.WHITE,
    val outlineColorArgb: Int = AndroidColor.BLACK,
    val outlineWidthPx: Float = 6f,
    val verticalPositionFraction: Float = 0.78f,
    val isBold: Boolean = true,
    val fontSizeSp: Float = 15f
)

data class BlurMaskConfig(
    val enabled: Boolean = true,
    val verticalPositionFraction: Float = 0.78f,
    val widthFraction: Float = 0.90f,
    val heightFraction: Float = 0.15f,
    val frostIntensity: Float = 0.62f
)

data class BrandingConfig(
    val logoUriString: String? = null,
    val logoXFraction: Float = 0.12f,
    val logoYFraction: Float = 0.08f,
    val logoSizeFraction: Float = 0.14f,
    val watermarkText: String = "NT Recap",
    val watermarkXFraction: Float = 0.80f,
    val watermarkYFraction: Float = 0.08f,
    val watermarkSizeSp: Float = 12f,
    val watermarkColorArgb: Int = AndroidColor.WHITE,
    val watermarkAlpha: Float = 0.85f
)

data class StoryMarketingResult(
    val bestSceneMs: Long,
    val thumbnailCaption: String,
    val hashtags: String
)

enum class ProviderConnectionStatus(val label: String) {
    NOT_TESTED("Not Tested"),
    TESTING("Testing..."),
    CONNECTED("Connected ✓"),
    ERROR("Connection Error")
}

data class ApiProvidersDiagnosticsState(
    val groqStatus: ProviderConnectionStatus = ProviderConnectionStatus.NOT_TESTED,
    val groqMessage: String = "Not tested yet",
    val groqAvailableModels: List<String> = emptyList(),
    val groqPrimaryAvailable: Boolean = false,
    val groqFallbackAvailable: Boolean = false,
    val isTestingGroq: Boolean = false,
    val assemblyStatus: ProviderConnectionStatus = ProviderConnectionStatus.NOT_TESTED,
    val assemblyMessage: String = "Not tested yet",
    val isTestingAssembly: Boolean = false,
    val assemblyTranscriptTestStatus: ProviderConnectionStatus = ProviderConnectionStatus.NOT_TESTED,
    val assemblyTranscriptTestMessage: String = "Transcription not tested yet",
    val isTestingAssemblyTranscript: Boolean = false
)

enum class EditorBottomTab(val label: String) {
    SUBTITLES("Subtitles"),
    VOICE("Voice"),
    WATERMARK("Watermark"),
    API_KEYS("API Keys")
}

enum class EditorToolTab {
    NONE,
    SUBTITLE_STYLE,
    ORIGINAL_BLUR,
    API_KEYS,
    LOGO_WATERMARK
}

enum class ProcessStepType(val title: String, val burmeseHint: String) {
    UPLOAD("Upload", "ဗီဒီယိုဖိုင် ပြင်ဆင်နေသည်"),
    EXTRACT_AUDIO("Extract Audio", "အသံဖိုင် ခွဲထုတ်နေသည်"),
    TRANSCRIBE("Transcribe", "စကားပြောစာသားနှင့် စက္ကန့်မှတ်တမ်း ယူနေသည်"),
    TRANSLATE("Translate", "နေ့စဉ်သုံး မြန်မာစကားသို့ ဘာသာပြန်နေသည်"),
    TIMELINE_CAPTION("Timeline & Caption", "Nara Mini V1 ဖြင့် အချိန်ကိုက် အသံသွင်းနေသည်"),
    SUBTITLES("Subtitles", "မြန်မာစာတန်းထိုး အလွှာ ပြင်ဆင်နေသည်"),
    RENDER_VIDEO("Render Video", "9:16 (720×1280) ဗီဒီယို ထုတ်လုပ်နေသည်")
}

enum class StepStatus {
    PENDING,
    IN_PROGRESS,
    COMPLETED,
    FAILED
}

data class ProcessStepState(
    val type: ProcessStepType,
    val status: StepStatus = StepStatus.PENDING,
    val detail: String = ""
)

enum class DialogueTtsStatus(val label: String) {
    PENDING("Pending"),
    GENERATING("Generating..."),
    READY("Ready ✓"),
    FAILED("Failed")
}

enum class VoiceEmotion(val tag: String) {
    NEUTRAL("neutral"),
    COMMANDING("commanding"),
    SAD("sad"),
    PLEADING("pleading"),
    WARM("warm"),
    SARCASTIC("sarcastic"),
    URGENT("urgent"),
    SHOCKED("shocked"),
    QUESTION("question"),
    QUIET_RESOLVE("quiet_resolve");

    companion object {
        fun fromRaw(raw: String): VoiceEmotion {
            val normalized = raw.trim().lowercase().replace('-', '_').replace(' ', '_')
            return when (normalized) {
                "commanding", "authoritative", "firm", "angry", "stern", "cold", "fierce" -> COMMANDING
                "sad", "heartbroken", "sorrow", "grief", "remorseful", "crying", "hurt", "melancholy" -> SAD
                "pleading", "desperate", "begging", "anxious", "apologetic" -> PLEADING
                "warm", "tender", "loving", "devoted", "affectionate", "gentle", "happy", "hopeful" -> WARM
                "sarcastic", "smug", "cynical", "mocking", "bitter", "scornful" -> SARCASTIC
                "urgent", "tense", "panicked", "excited", "dramatic", "intense" -> URGENT
                "shocked", "surprised", "disbelief", "stunned", "startled" -> SHOCKED
                "question", "curious", "confrontational", "suspicious", "doubting" -> QUESTION
                "quiet_resolve", "determined", "calm_resolve", "resolute", "dignified", "proud" -> QUIET_RESOLVE
                else -> NEUTRAL
            }
        }
    }
}

data class TimedSegment(
    val index: Int,
    val startMs: Long,
    val endMs: Long,
    val originalText: String,
    val burmeseText: String = "",
    val speaker: String = "Speaker A",
    val speakerGender: String = "neutral",
    val detectedLanguage: String = "",
    val assignedVoiceId: String = "shoon",
    val ttsAudioPath: String? = null,
    val ttsDurationMs: Long = 0L,
    val ttsStatus: DialogueTtsStatus = DialogueTtsStatus.PENDING,
    val ttsError: String? = null,
    val emotion: VoiceEmotion = VoiceEmotion.NEUTRAL,
    val emotionalIntensity: Float = 0.65f,
    val ttsProsodyText: String = ""
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(150L)
    val effectiveTtsText: String get() = ttsProsodyText.ifBlank { burmeseText }
}
