package com.example.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

private const val TAG = "GeminiTranslator"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

/**
 * Natural spoken Burmese translation and story marketing generation via Firebase AI Logic (Gemini).
 * Uses App Check attestation — requires NO Gemini API key and NO user billing setup.
 */
class GeminiTranslator(
    private val aiClients: AiServiceClients = AiServiceClients()
) {
    private val translationSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "story_context" to Schema.obj(
                    properties = mapOf(
                        "setting_and_time" to Schema.string(description = "Scene setting and time period"),
                        "genre_and_mood" to Schema.string(description = "Drama genre and emotional mood"),
                        "emotional_arc" to Schema.string(description = "Overall emotional arc of the scene"),
                        "plot_and_relationships" to Schema.string(description = "Character relationships and plot summary"),
                        "character_glossary" to Schema.string(description = "Consistent character names and pronouns"),
                        "burmese_tone_register" to Schema.string(description = "Spoken Burmese pronoun and tone register")
                    ),
                    optionalProperties = listOf(
                        "setting_and_time",
                        "genre_and_mood",
                        "emotional_arc",
                        "plot_and_relationships",
                        "character_glossary",
                        "burmese_tone_register"
                    )
                ),
                "translations" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "index" to Schema.integer(description = "Exact integer index copied from input segment"),
                            "speaker_gender" to Schema.string(description = "Inferred speaker gender: male, female, or neutral"),
                            "emotion" to Schema.string(description = "One of: commanding, sad, pleading, warm, sarcastic, urgent, shocked, question, quiet_resolve, neutral"),
                            "intensity" to Schema.double(description = "Emotional intensity between 0.35 and 1.0"),
                            "burmese" to Schema.string(description = "Natural everyday spoken Burmese subtitle line"),
                            "tts_text" to Schema.string(description = "Expressive spoken Burmese line shaped with breath pauses for TTS")
                        ),
                        optionalProperties = listOf("speaker_gender", "emotion", "intensity", "tts_text")
                    ),
                    description = "1-to-1 translated spoken Burmese dialogue lines matching exact input indices"
                )
            ),
            optionalProperties = listOf("story_context")
        )
    }

    private val marketingSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "best_scene_ms" to Schema.integer(description = "Timestamp in milliseconds of the most dramatic scene"),
                "thumbnail_caption" to Schema.string(description = "Short punchy spoken Burmese hook (5 to 12 words)"),
                "tiktok_hashtags" to Schema.string(description = "8 to 12 relevant Burmese and English TikTok hashtags separated by spaces")
            )
        )
    }

    private fun buildTranslationConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = translationSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun buildMarketingConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = marketingSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryTranslationModel: GenerativeModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400.
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            systemInstruction = content { text(aiClients.buildBurmeseTranslationSystemPrompt()) },
            generationConfig = buildTranslationConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackTranslationModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            systemInstruction = content { text(aiClients.buildBurmeseTranslationSystemPrompt()) },
            generationConfig = buildTranslationConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val primaryMarketingModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = buildMarketingConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackMarketingModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = buildMarketingConfig(ThinkingLevel.MINIMAL)
        )
    }

    suspend fun translateToNaturalBurmese(
        segments: List<TimedSegment>,
        batchSize: Int = 20,
        onProgress: (Float) -> Unit = {},
        onStatus: (String) -> Unit = {}
    ): List<TimedSegment> = withContext(Dispatchers.IO) {
        if (segments.isEmpty()) return@withContext emptyList()

        val effectiveBatchSize = batchSize.coerceIn(1, 25)
        val totalBatches = ((segments.size + effectiveBatchSize - 1) / effectiveBatchSize).coerceAtLeast(1)
        val translatedMap = mutableMapOf<Int, AiServiceClients.TranslatedLineData>()
        val fullStoryDigest = aiClients.buildStoryOverviewDigest(segments)
        var discoveredStoryContext: String? = null

        try {
            var batchIdx = 0
            for (start in segments.indices step effectiveBatchSize) {
                currentCoroutineContext().ensureActive()
                val end = minOf(start + effectiveBatchSize, segments.size)
                val batch = segments.subList(start, end)
                batchIdx++

                val label = if (totalBatches > 1) {
                    "Gemini AI ($batchIdx/$totalBatches) ဖြင့် မြန်မာဘာသာပြန်နေသည်..."
                } else {
                    "Gemini AI (API Key/Billing မလို) ဖြင့် မြန်မာဘာသာပြန်နေသည်..."
                }
                onStatus(label)
                onProgress(((batchIdx - 1).toFloat() / totalBatches.toFloat()).coerceIn(0.05f, 0.85f))

                val userPrompt = aiClients.buildTranslationBatchUserPrompt(
                    batch = batch,
                    allSegments = segments,
                    startPos = start,
                    endPos = end,
                    fullStoryDigest = if (segments.size > effectiveBatchSize && start == 0) fullStoryDigest else "",
                    discoveredStoryContext = discoveredStoryContext,
                    translatedMap = translatedMap,
                    isRetry = false
                )

                val jsonText = streamWithFallback(
                    primary = primaryTranslationModel,
                    fallback = fallbackTranslationModel,
                    prompt = userPrompt
                )

                if (jsonText.isBlank()) {
                    throw IOException("Gemini AI မှ ဘာသာပြန်စာသား ပြန်လည်မရရှိပါ။")
                }

                if (discoveredStoryContext.isNullOrBlank()) {
                    discoveredStoryContext = extractStoryContextRaw(jsonText)
                }

                val parsedItems = parseGeminiTranslationJson(jsonText)
                aiClients.mergeBatchTranslations(batch, parsedItems, translatedMap)
                onProgress((batchIdx.toFloat() / totalBatches.toFloat()).coerceIn(0.10f, 0.90f))
            }

            // Recovery pass for any missed tail indices or untranslated English lines
            repeat(2) {
                val pending = segments.filter { seg ->
                    val resolved = translatedMap[seg.index]
                    resolved == null || aiClients.isUntranslatedEnglishLeak(seg.originalText, resolved.burmese)
                }
                if (pending.isEmpty()) return@repeat

                onStatus("Gemini AI ဖြင့် ကျန်ရှိသော စာကြောင်း ${pending.size} ကြောင်း ပြန်လည်ဘာသာပြန်နေသည်...")
                for (rStart in pending.indices step 10) {
                    currentCoroutineContext().ensureActive()
                    val rEnd = minOf(rStart + 10, pending.size)
                    val retryBatch = pending.subList(rStart, rEnd)
                    val retryPrompt = aiClients.buildTranslationBatchUserPrompt(
                        batch = retryBatch,
                        allSegments = segments,
                        startPos = 0,
                        endPos = 0,
                        fullStoryDigest = fullStoryDigest,
                        discoveredStoryContext = discoveredStoryContext,
                        translatedMap = translatedMap,
                        isRetry = true
                    )
                    val retryJson = runCatching {
                        streamWithFallback(
                            primary = primaryTranslationModel,
                            fallback = fallbackTranslationModel,
                            prompt = retryPrompt
                        )
                    }.getOrElse { err ->
                        if (err is CancellationException && err !is TimeoutCancellationException) throw err
                        Log.w(TAG, "Gemini translation retry batch failed", err)
                        ""
                    }
                    if (retryJson.isBlank()) continue
                    val retryItems = runCatching { parseGeminiTranslationJson(retryJson) }.getOrNull().orEmpty()
                    aiClients.mergeBatchTranslations(retryBatch, retryItems, translatedMap)
                }
            }

            onProgress(1.0f)
            segments.map { seg ->
                val resolved = translatedMap[seg.index]
                if (resolved != null) {
                    seg.copy(
                        burmeseText = resolved.burmese,
                        speakerGender = resolved.speakerGender,
                        emotion = resolved.emotion,
                        emotionalIntensity = resolved.intensity,
                        ttsProsodyText = resolved.ttsText
                    )
                } else {
                    val inferred = aiClients.inferEmotionFallback(seg.originalText, seg.originalText)
                    seg.copy(
                        burmeseText = seg.originalText,
                        emotion = inferred,
                        emotionalIntensity = 0.65f,
                        ttsProsodyText = seg.originalText
                    )
                }
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini translation timed out after fallback attempt", e)
            throw IOException("Gemini AI ဘာသာပြန် အချိန်ကျော်သွားပါသည်။ ကျေးဇူးပြု၍ ထပ်မံကြိုးစားပါ။", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini translation failed", e)
            throw IOException(e.localizedMessage ?: "Gemini AI ဘာသာပြန် မအောင်မြင်ပါ။", e)
        }
    }

    suspend fun generateStoryThumbnailAndHashtags(
        segments: List<TimedSegment>,
        videoDurationMs: Long
    ): StoryMarketingResult = withContext(Dispatchers.IO) {
        val fallbackSceneMs = aiClients.computeFallbackSceneMs(segments, videoDurationMs)
        val fallbackCaption = aiClients.buildFallbackCaption(segments)
        val fallbackTags = "#NTRecap #MyanmarMovieRecap #MovieRecap #TikTokMyanmar #မြန်မာဇာတ်ကား #ဇာတ်လမ်းအကျဉ်း #fyp #foryou"
        if (segments.isEmpty()) {
            return@withContext StoryMarketingResult(fallbackSceneMs, fallbackCaption, fallbackTags)
        }

        val transcriptSummary = JSONArray().apply {
            segments.take(60).forEach { seg ->
                put(
                    JSONObject().apply {
                        put("start_ms", seg.startMs)
                        put("end_ms", seg.endMs)
                        put("original", seg.originalText.take(140))
                        put("burmese", seg.burmeseText.take(140))
                    }
                )
            }
        }

        val prompt = """
            You are a viral Myanmar Movie/Video Recap TikTok creator for NT Recap.
            Read the entire timed story transcript to understand the plot, climax, and emotional hook.
            Rules:
            - best_scene_ms MUST be a millisecond integer between 500 and ${(videoDurationMs - 500L).coerceAtLeast(1000L)} matching a dramatic turning point.
            - thumbnail_caption MUST be natural spoken Burmese summarizing the main hook without spoilers (5 to 12 words).
            - tiktok_hashtags MUST fit the actual story genre and mood, all starting with '#' (8 to 12 Burmese + English hashtags separated by spaces).
            - Return only raw JSON matching the schema.

            Video duration: ${videoDurationMs}ms
            Timed story lines:
            $transcriptSummary
        """.trimIndent()

        return@withContext try {
            val jsonText = streamWithFallback(
                primary = primaryMarketingModel,
                fallback = fallbackMarketingModel,
                prompt = prompt
            )
            if (jsonText.isBlank()) {
                StoryMarketingResult(fallbackSceneMs, fallbackCaption, fallbackTags)
            } else {
                parseGeminiStoryMarketingJson(
                    jsonString = jsonText,
                    videoDurationMs = videoDurationMs,
                    fallbackSceneMs = fallbackSceneMs,
                    fallbackCaption = fallbackCaption,
                    fallbackTags = fallbackTags
                )
            }
        } catch (e: CancellationException) {
            if (e is TimeoutCancellationException) {
                Log.e(TAG, "Gemini marketing generation timed out", e)
                StoryMarketingResult(fallbackSceneMs, fallbackCaption, fallbackTags)
            } else {
                throw e
            }
        } catch (e: Exception) {
            Log.e(TAG, "Gemini marketing generation failed", e)
            StoryMarketingResult(fallbackSceneMs, fallbackCaption, fallbackTags)
        }
    }

    private suspend fun streamWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        prompt: String
    ): String = runWithFallback(primary, fallback) { model ->
        val buffer = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                buffer.append(delta)
            }
        }
        buffer.toString()
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model $PRIMARY_MODEL timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model $PRIMARY_MODEL hit transient error; falling back to $FALLBACK_MODEL", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    companion object {
        internal fun parseGeminiTranslationJson(jsonString: String): List<AiServiceClients.ParsedTranslationItem> {
            val root = JSONObject(jsonString)
            val arr = root.optJSONArray("translations") ?: return emptyList()
            val out = mutableListOf<AiServiceClients.ParsedTranslationItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val index = obj.optInt("index", -1)
                val burmese = obj.optString("burmese", "").trim()
                if (index < 0 || burmese.isEmpty()) continue
                val gender = obj.optString("speaker_gender", "neutral").trim().lowercase()
                    .takeIf { it in setOf("male", "female", "neutral") } ?: "neutral"
                val emotion = VoiceEmotion.fromRaw(obj.optString("emotion", "neutral"))
                val intensity = obj.optDouble("intensity", 0.65).toFloat().let {
                    if (it.isNaN()) 0.65f else it.coerceIn(0.35f, 1.0f)
                }
                val ttsText = obj.optString("tts_text", "").trim()
                out += AiServiceClients.ParsedTranslationItem(
                    index = index,
                    burmese = burmese,
                    speakerGender = gender,
                    emotion = emotion,
                    intensity = intensity,
                    ttsText = ttsText
                )
            }
            return out
        }

        internal fun parseGeminiStoryMarketingJson(
            jsonString: String,
            videoDurationMs: Long,
            fallbackSceneMs: Long,
            fallbackCaption: String,
            fallbackTags: String
        ): StoryMarketingResult {
            val root = JSONObject(jsonString)
            val minMs = 400L.coerceAtMost(videoDurationMs / 2)
            val maxMs = (videoDurationMs - 400L).coerceAtLeast(minMs)
            val sceneMs = root.optLong("best_scene_ms", fallbackSceneMs).coerceIn(minMs, maxMs)
            val caption = root.optString("thumbnail_caption", "").trim().ifBlank { fallbackCaption }
            val rawTags = root.optString("tiktok_hashtags", "").trim()
            val tags = rawTags.ifBlank { fallbackTags }
            return StoryMarketingResult(
                bestSceneMs = sceneMs,
                thumbnailCaption = caption,
                hashtags = tags
            )
        }

        private fun extractStoryContextRaw(jsonString: String): String? {
            val root = runCatching { JSONObject(jsonString) }.getOrNull() ?: return null
            val ctxObj = root.optJSONObject("story_context") ?: return null
            return ctxObj.toString().takeIf { it.length > 4 }
        }
    }
}
