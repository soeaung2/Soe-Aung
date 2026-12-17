package com.example.data

import android.graphics.Color as AndroidColor

enum class SttProvider(val displayName: String) {
    ASSEMBLY_AI("AssemblyAI"),
    GROQ_WHISPER("Groq Whisper")
}

enum class NaraVoice(val voiceId: String, val displayName: String) {
    SHOON("shoon", "Shoon (Female)"),
    THAZIN("thazin", "Thazin (Female)"),
    KO_BANYAR("ko-banyar", "Ko Banyar (Male)"),
    HTET_MYAT("htet-myat", "Htet Myat (Male)")
}

data class ApiKeysConfig(
    val groqApiKey: String = "",
    val assemblyAiApiKey: String = "",
    val naraApiKey: String = "",
    val sttProvider: SttProvider = SttProvider.ASSEMBLY_AI,
    val naraVoice: NaraVoice = NaraVoice.SHOON
) {
    companion object {
        const val GROQ_KEY_URL = "https://console.groq.com/keys"
        const val ASSEMBLY_KEY_URL = "https://www.assemblyai.com/app/account"
        const val NARA_KEY_URL = "https://naraaudio.app/developers"
    }

    fun hasRequiredKeys(): Boolean {
        val hasStt = when (sttProvider) {
            SttProvider.ASSEMBLY_AI -> assemblyAiApiKey.isNotBlank() || groqApiKey.isNotBlank()
            SttProvider.GROQ_WHISPER -> groqApiKey.isNotBlank()
        }
        return hasStt && groqApiKey.isNotBlank() && naraApiKey.isNotBlank()
    }
}

data class SubtitleStyleConfig(
    val textColorArgb: Int = AndroidColor.WHITE,
    val outlineColorArgb: Int = AndroidColor.BLACK,
    val outlineWidthPx: Float = 8f,
    val verticalPositionFraction: Float = 0.78f, // 0f = top, 1f = bottom
    val isBold: Boolean = true,
    val fontSizeSp: Float = 22f
)

data class BlurMaskConfig(
    val enabled: Boolean = true,
    val verticalPositionFraction: Float = 0.85f, // 0f = top, 1f = bottom
    val widthFraction: Float = 0.86f,
    val heightFraction: Float = 0.10f,
    val frostIntensity: Float = 0.42f // translucent frosted glass intensity
)

data class BrandingConfig(
    val logoUriString: String? = null,
    val logoXFraction: Float = 0.12f,
    val logoYFraction: Float = 0.08f,
    val logoSizeFraction: Float = 0.14f, // relative to 9:16 width
    val watermarkText: String = "NT Recap",
    val watermarkXFraction: Float = 0.82f,
    val watermarkYFraction: Float = 0.08f,
    val watermarkSizeSp: Float = 15f,
    val watermarkColorArgb: Int = AndroidColor.WHITE,
    val watermarkAlpha: Float = 0.85f
)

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
    RENDER_VIDEO("Render Video", "9:16 ဗီဒီယို အပြည့်အစုံ ထုတ်လုပ်နေသည်")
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

data class TimedSegment(
    val index: Int,
    val startMs: Long,
    val endMs: Long,
    val originalText: String,
    val burmeseText: String = "",
    val ttsAudioPath: String? = null
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(150L)
}
