package com.example.data

/**
 * Centralized API & Model Configuration matching official Groq & AssemblyAI documentation.
 * Avoids hardcoding deprecated models inside service methods and keeps Free Plan defaults explicit.
 */
object AiApiConfig {
    // Groq API (Free Plan Models — llama-3.3-70b-versatile was shut down 2026-08-16)
    const val GROQ_BASE_URL = "https://api.groq.com/openai/v1"
    const val GROQ_MODELS_ENDPOINT = "/models"
    const val GROQ_CHAT_COMPLETIONS_ENDPOINT = "/chat/completions"
    const val GROQ_AUDIO_TRANSCRIPTIONS_ENDPOINT = "/audio/transcriptions"

    const val GROQ_PRIMARY_MODEL = "openai/gpt-oss-120b"
    const val GROQ_FALLBACK_MODEL = "openai/gpt-oss-20b"
    const val GROQ_OPTIONAL_PREVIEW_MODEL = "qwen/qwen3.8-27b" // Optional preview; never primary

    val GROQ_CHAT_MODELS_PRIORITY = listOf(
        GROQ_PRIMARY_MODEL,
        GROQ_FALLBACK_MODEL
    )

    const val GROQ_STT_PRIMARY_MODEL = "whisper-large-v3"
    const val GROQ_STT_FALLBACK_MODEL = "whisper-large-v3-turbo"

    // AssemblyAI API (v2 Prerecorded STT)
    const val ASSEMBLY_BASE_URL = "https://api.assemblyai.com"
    const val ASSEMBLY_UPLOAD_ENDPOINT = "/v2/upload"
    const val ASSEMBLY_TRANSCRIPT_ENDPOINT = "/v2/transcript"
    const val ASSEMBLY_MODEL_UNIVERSAL_2 = "universal-2"

    // Transparent pricing/free allowance disclosure (never auto-upgrades to paid plan)
    const val ASSEMBLY_BASE_COST_NOTE = "Universal-2 Base: $0.15/hr (Free $50 Credit)"
    const val ASSEMBLY_DIARIZATION_COST_NOTE = "Speaker Diarization: +$0.02/hr add-on from Free Credits"
}
