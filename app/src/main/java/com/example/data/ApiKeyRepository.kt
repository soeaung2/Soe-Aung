package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.studioDataStore: DataStore<Preferences> by preferencesDataStore(name = "burmadub_studio_prefs")

class ApiKeyRepository(private val context: Context) {

    private object Keys {
        val GROQ_API_KEY = stringPreferencesKey("groq_api_key")
        val ASSEMBLY_API_KEY = stringPreferencesKey("assembly_api_key")
        val ASSEMBLY_SPEAKER_DIARIZATION = booleanPreferencesKey("assembly_speaker_diarization")
        val NARA_GRADIO_URL = stringPreferencesKey("nara_gradio_url")
        val NARA_HF_TOKEN = stringPreferencesKey("nara_hf_token")
        val NARA_NORMALIZE_NUMBERS = booleanPreferencesKey("nara_normalize_numbers")
        val STT_PROVIDER = stringPreferencesKey("stt_provider")
        val TRANSLATION_PROVIDER = stringPreferencesKey("translation_provider")
        val NARA_VOICE = stringPreferencesKey("nara_voice")
        val UI_LANGUAGE = stringPreferencesKey("ui_language")

        val SUB_TEXT_COLOR = intPreferencesKey("sub_text_color")
        val SUB_OUTLINE_COLOR = intPreferencesKey("sub_outline_color")
        val SUB_OUTLINE_WIDTH = floatPreferencesKey("sub_outline_width")
        val SUB_Y_FRAC = floatPreferencesKey("sub_y_frac")
        val SUB_BOLD = booleanPreferencesKey("sub_bold")
        val SUB_SIZE_SP = floatPreferencesKey("sub_size_sp")

        val BLUR_ENABLED = booleanPreferencesKey("blur_enabled")
        val BLUR_Y_FRAC = floatPreferencesKey("blur_y_frac")
        val BLUR_W_FRAC = floatPreferencesKey("blur_w_frac")
        val BLUR_H_FRAC = floatPreferencesKey("blur_h_frac")
        val BLUR_FROST = floatPreferencesKey("blur_frost")

        val WATERMARK_TEXT = stringPreferencesKey("watermark_text")
        val WATERMARK_X_FRAC = floatPreferencesKey("watermark_x_frac")
        val WATERMARK_Y_FRAC = floatPreferencesKey("watermark_y_frac")
        val WATERMARK_SIZE_SP = floatPreferencesKey("watermark_size_sp")
        val WATERMARK_ALPHA = floatPreferencesKey("watermark_alpha")
        val LOGO_URI = stringPreferencesKey("logo_uri")
        val LOGO_X_FRAC = floatPreferencesKey("logo_x_frac")
        val LOGO_Y_FRAC = floatPreferencesKey("logo_y_frac")
        val LOGO_SIZE_FRAC = floatPreferencesKey("logo_size_frac")
    }

    val apiKeysFlow: Flow<ApiKeysConfig> = context.studioDataStore.data.map { prefs ->
        ApiKeysConfig(
            groqApiKey = prefs[Keys.GROQ_API_KEY] ?: "",
            assemblyAiApiKey = prefs[Keys.ASSEMBLY_API_KEY] ?: "",
            assemblySpeakerDiarization = prefs[Keys.ASSEMBLY_SPEAKER_DIARIZATION] ?: false,
            naraGradioUrl = (prefs[Keys.NARA_GRADIO_URL] ?: ApiKeysConfig.DEFAULT_NARA_GRADIO_URL)
                .ifBlank { ApiKeysConfig.DEFAULT_NARA_GRADIO_URL },
            naraHfToken = prefs[Keys.NARA_HF_TOKEN] ?: "",
            naraNormalizeNumbers = prefs[Keys.NARA_NORMALIZE_NUMBERS] ?: true,
            sttProvider = prefs[Keys.STT_PROVIDER]?.let { name ->
                SttProvider.entries.firstOrNull { it.name == name }
            } ?: SttProvider.ASSEMBLY_AI,
            translationProvider = prefs[Keys.TRANSLATION_PROVIDER]?.let { name ->
                TranslationProvider.entries.firstOrNull { it.name == name }
            } ?: TranslationProvider.GROQ,
            naraVoice = prefs[Keys.NARA_VOICE]?.let { id ->
                NaraVoice.entries.firstOrNull { it.voiceId == id }
            } ?: NaraVoice.SHOON
        )
    }

    suspend fun saveApiKeys(config: ApiKeysConfig) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.GROQ_API_KEY] = config.groqApiKey.trim()
            prefs[Keys.ASSEMBLY_API_KEY] = config.assemblyAiApiKey.trim()
            prefs[Keys.ASSEMBLY_SPEAKER_DIARIZATION] = config.assemblySpeakerDiarization
            prefs[Keys.NARA_GRADIO_URL] = config.naraGradioUrl.trim().trimEnd('/')
                .ifBlank { ApiKeysConfig.DEFAULT_NARA_GRADIO_URL }
            prefs[Keys.NARA_HF_TOKEN] = config.naraHfToken.trim()
            prefs[Keys.NARA_NORMALIZE_NUMBERS] = config.naraNormalizeNumbers
            prefs[Keys.STT_PROVIDER] = config.sttProvider.name
            prefs[Keys.TRANSLATION_PROVIDER] = config.translationProvider.name
            prefs[Keys.NARA_VOICE] = config.naraVoice.voiceId
        }
    }

    val subtitleStyleFlow: Flow<SubtitleStyleConfig> = context.studioDataStore.data.map { prefs ->
        val default = SubtitleStyleConfig()
        SubtitleStyleConfig(
            textColorArgb = prefs[Keys.SUB_TEXT_COLOR] ?: default.textColorArgb,
            outlineColorArgb = prefs[Keys.SUB_OUTLINE_COLOR] ?: default.outlineColorArgb,
            outlineWidthPx = prefs[Keys.SUB_OUTLINE_WIDTH] ?: default.outlineWidthPx,
            verticalPositionFraction = prefs[Keys.SUB_Y_FRAC] ?: default.verticalPositionFraction,
            isBold = prefs[Keys.SUB_BOLD] ?: default.isBold,
            fontSizeSp = (prefs[Keys.SUB_SIZE_SP] ?: default.fontSizeSp).coerceIn(10f, 26f)
        )
    }

    suspend fun saveSubtitleStyle(style: SubtitleStyleConfig) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.SUB_TEXT_COLOR] = style.textColorArgb
            prefs[Keys.SUB_OUTLINE_COLOR] = style.outlineColorArgb
            prefs[Keys.SUB_OUTLINE_WIDTH] = style.outlineWidthPx
            prefs[Keys.SUB_Y_FRAC] = style.verticalPositionFraction
            prefs[Keys.SUB_BOLD] = style.isBold
            prefs[Keys.SUB_SIZE_SP] = style.fontSizeSp
        }
    }

    val blurMaskFlow: Flow<BlurMaskConfig> = context.studioDataStore.data.map { prefs ->
        val default = BlurMaskConfig()
        BlurMaskConfig(
            enabled = prefs[Keys.BLUR_ENABLED] ?: default.enabled,
            verticalPositionFraction = prefs[Keys.BLUR_Y_FRAC] ?: default.verticalPositionFraction,
            widthFraction = prefs[Keys.BLUR_W_FRAC] ?: default.widthFraction,
            heightFraction = prefs[Keys.BLUR_H_FRAC] ?: default.heightFraction,
            frostIntensity = prefs[Keys.BLUR_FROST] ?: default.frostIntensity
        )
    }

    suspend fun saveBlurMask(blur: BlurMaskConfig) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.BLUR_ENABLED] = blur.enabled
            prefs[Keys.BLUR_Y_FRAC] = blur.verticalPositionFraction
            prefs[Keys.BLUR_W_FRAC] = blur.widthFraction
            prefs[Keys.BLUR_H_FRAC] = blur.heightFraction
            prefs[Keys.BLUR_FROST] = blur.frostIntensity
        }
    }

    val brandingFlow: Flow<BrandingConfig> = context.studioDataStore.data.map { prefs ->
        val default = BrandingConfig()
        BrandingConfig(
            logoUriString = prefs[Keys.LOGO_URI]?.takeIf { it.isNotBlank() },
            logoXFraction = prefs[Keys.LOGO_X_FRAC] ?: default.logoXFraction,
            logoYFraction = prefs[Keys.LOGO_Y_FRAC] ?: default.logoYFraction,
            logoSizeFraction = prefs[Keys.LOGO_SIZE_FRAC] ?: default.logoSizeFraction,
            watermarkText = prefs[Keys.WATERMARK_TEXT] ?: default.watermarkText,
            watermarkXFraction = prefs[Keys.WATERMARK_X_FRAC] ?: default.watermarkXFraction,
            watermarkYFraction = prefs[Keys.WATERMARK_Y_FRAC] ?: default.watermarkYFraction,
            watermarkSizeSp = prefs[Keys.WATERMARK_SIZE_SP] ?: default.watermarkSizeSp,
            watermarkAlpha = prefs[Keys.WATERMARK_ALPHA] ?: default.watermarkAlpha
        )
    }

    suspend fun saveBranding(branding: BrandingConfig) {
        context.studioDataStore.edit { prefs ->
            if (branding.logoUriString.isNullOrBlank()) {
                prefs.remove(Keys.LOGO_URI)
            } else {
                prefs[Keys.LOGO_URI] = branding.logoUriString
            }
            prefs[Keys.LOGO_X_FRAC] = branding.logoXFraction
            prefs[Keys.LOGO_Y_FRAC] = branding.logoYFraction
            prefs[Keys.LOGO_SIZE_FRAC] = branding.logoSizeFraction
            prefs[Keys.WATERMARK_TEXT] = branding.watermarkText
            prefs[Keys.WATERMARK_X_FRAC] = branding.watermarkXFraction
            prefs[Keys.WATERMARK_Y_FRAC] = branding.watermarkYFraction
            prefs[Keys.WATERMARK_SIZE_SP] = branding.watermarkSizeSp
            prefs[Keys.WATERMARK_ALPHA] = branding.watermarkAlpha
        }
    }

    val watermarkTextFlow: Flow<String> = context.studioDataStore.data.map { prefs ->
        prefs[Keys.WATERMARK_TEXT] ?: "NT Recap"
    }

    suspend fun saveWatermarkText(text: String) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.WATERMARK_TEXT] = text
        }
    }

    val uiLanguageFlow: Flow<AppLanguage> = context.studioDataStore.data.map { prefs ->
        prefs[Keys.UI_LANGUAGE]?.let { code ->
            AppLanguage.entries.firstOrNull { it.name == code || it.code == code }
        } ?: AppLanguage.EN
    }

    suspend fun saveUiLanguage(language: AppLanguage) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.UI_LANGUAGE] = language.name
        }
    }
}
