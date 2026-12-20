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
import org.json.JSONObject
import java.io.File
import java.io.IOException

private const val TAG = "GeminiTranscriber"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val SAMPLE_RATE_HZ = 16000
private const val MAX_CHUNK_DURATION_MS = 210_000L // 3.5 min (~6.7 MB WAV, comfortably under 20 MB inline limit)
private const val MAX_INLINE_WAV_BYTES = 14L * 1024L * 1024L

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
 * Audio transcription via Firebase AI Logic (Gemini).
 * Uses App Check attestation — requires NO Gemini API key and NO user billing setup.
 */
class GeminiTranscriber(
    private val aiClients: AiServiceClients = AiServiceClients()
) {
    private val transcriptSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "segments" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "start_ms" to Schema.integer(description = "Segment start timestamp in milliseconds relative to this audio clip"),
                            "end_ms" to Schema.integer(description = "Segment end timestamp in milliseconds relative to this audio clip"),
                            "speaker" to Schema.string(description = "Speaker label such as Speaker A or Speaker B"),
                            "language" to Schema.string(description = "Detected ISO language code such as en, zh, ko, ja, th, or my"),
                            "text" to Schema.string(description = "Accurate verbatim spoken transcript for this time range")
                        ),
                        optionalProperties = listOf("speaker", "language")
                    ),
                    description = "Chronologically ordered spoken dialogue segments with millisecond timestamps"
                )
            )
        )
    }

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = transcriptSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400.
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = buildConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = buildConfig(ThinkingLevel.MINIMAL)
        )
    }

    suspend fun transcribeAudioWav(
        audioFile: File,
        videoDurationMs: Long = 0L,
        onProgress: (Float) -> Unit = {},
        onStatus: (String) -> Unit = {}
    ): List<TimedSegment> = withContext(Dispatchers.IO) {
        require(audioFile.exists() && audioFile.length() > 44L) {
            "Transcribe လုပ်ရန် အသံဖိုင် မပြည့်စုံပါ။"
        }

        val chunkFiles = splitWavIfNeeded(audioFile)
        val cleanupChunks = chunkFiles.filter { it.first.absolutePath != audioFile.absolutePath }
        try {
            val allSegments = mutableListOf<TimedSegment>()
            chunkFiles.forEachIndexed { idx, (chunkFile, offsetMs) ->
                currentCoroutineContext().ensureActive()
                val label = if (chunkFiles.size > 1) {
                    "Gemini AI (${idx + 1}/${chunkFiles.size}) ဖြင့် အသံကို စာသားပြောင်းနေသည်..."
                } else {
                    "Gemini AI (API Key/Billing မလို) ဖြင့် အသံကို စာသားပြောင်းနေသည်..."
                }
                onStatus(label)
                onProgress((idx.toFloat() / chunkFiles.size.toFloat()).coerceIn(0.05f, 0.90f))

                val wavBytes = chunkFile.readBytes()
                val chunkDurationMs = AudioPipeline.readWavDurationMs(chunkFile)
                    .takeIf { it > 0L }
                    ?: (videoDurationMs - offsetMs).coerceAtLeast(1000L)

                val prompt = content {
                    inlineData(wavBytes, "audio/wav")
                    text(
                        """
                        Transcribe ALL spoken dialogue in this audio clip accurately in its original spoken language.
                        Rules:
                        - Split into natural sentence or phrase segments (about 1.5s to 7s each) suitable for video subtitles.
                        - Provide accurate start_ms and end_ms timestamps in milliseconds from the beginning of this clip (0 to ${chunkDurationMs}).
                        - Do NOT translate; keep the original spoken words verbatim.
                        - Do NOT repeat identical consecutive lines.
                        - If there is no speech, return an empty segments array.
                        - Return only raw JSON matching the schema.
                        """.trimIndent()
                    )
                }

                val jsonText = runWithFallback { model ->
                    val buffer = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                        }
                    }
                    buffer.toString()
                }

                if (jsonText.isBlank()) {
                    throw IOException("Gemini AI မှ စာသား ပြန်လည်မရရှိပါ။")
                }

                allSegments += parseGeminiTranscriptJson(
                    jsonString = jsonText,
                    timeOffsetMs = offsetMs,
                    defaultDurationMs = chunkDurationMs
                )
                onProgress(((idx + 1).toFloat() / chunkFiles.size.toFloat()).coerceIn(0.10f, 0.98f))
            }

            onProgress(1.0f)
            aiClients.deduplicateAndStabilizeSegments(allSegments)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini transcription timed out after fallback attempt", e)
            throw IOException("Gemini AI Transcribe အချိန်ကျော်သွားပါသည်။ ကျေးဇူးပြု၍ ထပ်မံကြိုးစားပါ။", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini transcription failed", e)
            throw IOException(e.localizedMessage ?: "Gemini AI Transcribe မအောင်မြင်ပါ။", e)
        } finally {
            cleanupChunks.forEach { (file, _) -> runCatching { file.delete() } }
        }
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
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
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
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    private fun splitWavIfNeeded(sourceWav: File): List<Pair<File, Long>> {
        if (sourceWav.length() <= MAX_INLINE_WAV_BYTES) {
            return listOf(sourceWav to 0L)
        }

        val fullPcm = AudioPipeline.decodeAudioFileToPcm24kMono(sourceWav, SAMPLE_RATE_HZ)
        if (fullPcm.isEmpty()) {
            return listOf(sourceWav to 0L)
        }

        val chunkSamples = ((MAX_CHUNK_DURATION_MS * SAMPLE_RATE_HZ) / 1000L).toInt()
        val result = mutableListOf<Pair<File, Long>>()
        var startSample = 0
        var chunkIdx = 0
        while (startSample < fullPcm.size) {
            val endSample = (startSample + chunkSamples).coerceAtMost(fullPcm.size)
            val slice = fullPcm.copyOfRange(startSample, endSample)
            val chunkFile = File(sourceWav.parentFile, "gemini_chunk_$chunkIdx.wav")
            AudioPipeline.writePcmToWav(slice, SAMPLE_RATE_HZ, chunkFile)
            val offsetMs = (startSample.toLong() * 1000L) / SAMPLE_RATE_HZ.toLong()
            result += chunkFile to offsetMs
            startSample = endSample
            chunkIdx++
        }
        return result
    }

    companion object {
        fun parseGeminiTranscriptJson(
            jsonString: String,
            timeOffsetMs: Long = 0L,
            defaultDurationMs: Long = 0L
        ): List<TimedSegment> {
            val root = JSONObject(jsonString)
            val arr = root.optJSONArray("segments") ?: return emptyList()
            val out = mutableListOf<TimedSegment>()
            var lastEnd = timeOffsetMs
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val text = obj.optString("text", "").trim()
                if (text.isBlank()) continue
                val rawStart = obj.optLong("start_ms", -1L)
                val rawEnd = obj.optLong("end_ms", -1L)
                val startMs = if (rawStart >= 0L) timeOffsetMs + rawStart else lastEnd
                val fallbackEnd = if (defaultDurationMs > 0L) {
                    (startMs + 2500L).coerceAtMost(timeOffsetMs + defaultDurationMs)
                } else {
                    startMs + 2500L
                }
                val endMs = if (rawEnd > rawStart && rawStart >= 0L) {
                    timeOffsetMs + rawEnd
                } else {
                    fallbackEnd
                }.coerceAtLeast(startMs + 250L)
                lastEnd = endMs

                val speaker = obj.optString("speaker", "").trim().ifBlank { "Speaker A" }
                val language = obj.optString("language", "").trim()
                out += TimedSegment(
                    index = i,
                    startMs = startMs,
                    endMs = endMs,
                    originalText = text,
                    speaker = speaker,
                    detectedLanguage = language
                )
            }
            return out
        }
    }
}
