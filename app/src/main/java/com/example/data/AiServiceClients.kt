package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

class AiServiceClients(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()
) {

    /**
     * Transcribes [audioFile] using AssemblyAI (/v2/upload -> /v2/transcript with utterances/words).
     */
    suspend fun transcribeWithAssemblyAi(
        audioFile: File,
        apiKey: String,
        onStatus: (String) -> Unit = {}
    ): List<TimedSegment> = withContext(Dispatchers.IO) {
        require(apiKey.isNotBlank()) { "AssemblyAI API Key ဖြည့်သွင်းပေးပါ။" }

        onStatus("AssemblyAI သို့ အသံဖိုင် တင်နေသည်...")
        val uploadReq = Request.Builder()
            .url("https://api.assemblyai.com/v2/upload")
            .addHeader("authorization", apiKey.trim())
            .post(audioFile.asRequestBody("application/octet-stream".toMediaType()))
            .build()

        val uploadJson = executeJson(uploadReq, "AssemblyAI Upload")
        val uploadUrl = uploadJson.getString("upload_url")

        onStatus("AssemblyAI ဖြင့် စာသားနှင့် စက္ကန့် ခွဲခြမ်းစိတ်ဖြာနေသည်...")
        val transcriptBody = JSONObject().apply {
            put("audio_url", uploadUrl)
            put("speaker_labels", true)
            put("punctuate", true)
            put("format_text", true)
        }
        val createReq = Request.Builder()
            .url("https://api.assemblyai.com/v2/transcript")
            .addHeader("authorization", apiKey.trim())
            .post(transcriptBody.toString().toRequestBody("application/json".toMediaType()))
            .build()

        val createJson = executeJson(createReq, "AssemblyAI Transcript Start")
        val transcriptId = createJson.getString("id")

        var resultJson: JSONObject? = null
        repeat(120) { attempt ->
            val pollReq = Request.Builder()
                .url("https://api.assemblyai.com/v2/transcript/$transcriptId")
                .addHeader("authorization", apiKey.trim())
                .get()
                .build()
            val pollJson = executeJson(pollReq, "AssemblyAI Poll")
            when (val status = pollJson.optString("status")) {
                "completed" -> {
                    resultJson = pollJson
                    return@repeat
                }
                "error" -> throw IOException("AssemblyAI Error: ${pollJson.optString("error", "Unknown error")}")
                else -> {
                    if (attempt % 2 == 0) onStatus("AssemblyAI: $status...")
                    delay(1500)
                }
            }
        }

        val finalJson = resultJson ?: throw IOException("AssemblyAI transcription timed out.")
        parseAssemblySegments(finalJson)
    }

    internal fun parseAssemblySegments(json: JSONObject): List<TimedSegment> {
        val utterances = json.optJSONArray("utterances")
        val segments = mutableListOf<TimedSegment>()
        if (utterances != null && utterances.length() > 0) {
            for (i in 0 until utterances.length()) {
                val u = utterances.getJSONObject(i)
                val text = u.optString("text").trim()
                if (text.isNotEmpty()) {
                    segments += TimedSegment(
                        index = segments.size,
                        startMs = u.optLong("start", 0L),
                        endMs = u.optLong("end", 1000L),
                        originalText = text
                    )
                }
            }
        }

        if (segments.isNotEmpty()) return splitLongSegments(segments)

        val words = json.optJSONArray("words")
        if (words != null && words.length() > 0) {
            var currentStart = -1L
            var currentEnd = 0L
            val sb = StringBuilder()
            for (i in 0 until words.length()) {
                val w = words.getJSONObject(i)
                val wText = w.optString("text").trim()
                val wStart = w.optLong("start", 0L)
                val wEnd = w.optLong("end", wStart + 250L)
                if (currentStart < 0L) currentStart = wStart
                if (sb.isNotEmpty()) sb.append(' ')
                sb.append(wText)
                currentEnd = wEnd

                val endsSentence = wText.endsWith(".") || wText.endsWith("?") || wText.endsWith("!") || wText.endsWith("။")
                val tooLong = (currentEnd - currentStart) >= 4500L || sb.length >= 65
                if (endsSentence || tooLong || i == words.length() - 1) {
                    val line = sb.toString().trim()
                    if (line.isNotEmpty()) {
                        segments += TimedSegment(
                            index = segments.size,
                            startMs = currentStart,
                            endMs = maxOf(currentEnd, currentStart + 400L),
                            originalText = line
                        )
                    }
                    sb.clear()
                    currentStart = -1L
                }
            }
        }

        if (segments.isEmpty()) {
            val fullText = json.optString("text").trim()
            if (fullText.isNotEmpty()) {
                segments += TimedSegment(0, 0L, 4000L, fullText)
            }
        }
        return segments
    }

    /**
     * Transcribes [audioFile] using Groq Whisper (whisper-large-v3, verbose_json with segment timestamps).
     */
    suspend fun transcribeWithGroqWhisper(
        audioFile: File,
        apiKey: String
    ): List<TimedSegment> = withContext(Dispatchers.IO) {
        require(apiKey.isNotBlank()) { "Groq API Key ဖြည့်သွင်းပေးပါ။" }

        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("file", audioFile.name, audioFile.asRequestBody("audio/wav".toMediaType()))
            .addFormDataPart("model", "whisper-large-v3")
            .addFormDataPart("response_format", "verbose_json")
            .addFormDataPart("timestamp_granularities[]", "segment")
            .build()

        val req = Request.Builder()
            .url("https://api.groq.com/openai/v1/audio/transcriptions")
            .addHeader("Authorization", "Bearer ${apiKey.trim()}")
            .post(multipart)
            .build()

        val json = executeJson(req, "Groq Whisper")
        parseGroqWhisperSegments(json)
    }

    internal fun parseGroqWhisperSegments(json: JSONObject): List<TimedSegment> {
        val arr = json.optJSONArray("segments")
        val segments = mutableListOf<TimedSegment>()
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val text = obj.optString("text").trim()
                if (text.isNotEmpty()) {
                    val startMs = (obj.optDouble("start", 0.0) * 1000.0).toLong()
                    val endMs = (obj.optDouble("end", startMs / 1000.0 + 1.0) * 1000.0).toLong()
                    segments += TimedSegment(
                        index = segments.size,
                        startMs = startMs,
                        endMs = maxOf(endMs, startMs + 350L),
                        originalText = text
                    )
                }
            }
        }
        if (segments.isEmpty()) {
            val fullText = json.optString("text").trim()
            if (fullText.isNotEmpty()) {
                segments += TimedSegment(0, 0L, 4000L, fullText)
            }
        }
        return splitLongSegments(segments)
    }

    private fun splitLongSegments(input: List<TimedSegment>): List<TimedSegment> {
        val out = mutableListOf<TimedSegment>()
        for (seg in input) {
            val words = seg.originalText.split(Regex("\\s+")).filter { it.isNotBlank() }
            if (seg.durationMs <= 6000L || words.size <= 14) {
                out += seg.copy(index = out.size)
            } else {
                val chunkCount = ((words.size + 11) / 12).coerceAtLeast(2)
                val wordsPerChunk = (words.size + chunkCount - 1) / chunkCount
                val totalChars = words.sumOf { it.length }.coerceAtLeast(1)
                var cursorMs = seg.startMs
                var wordIdx = 0
                while (wordIdx < words.size) {
                    val endIdx = minOf(wordIdx + wordsPerChunk, words.size)
                    val slice = words.subList(wordIdx, endIdx)
                    val sliceChars = slice.sumOf { it.length }
                    val frac = sliceChars.toDouble() / totalChars.toDouble()
                    val nextMs = if (endIdx == words.size) seg.endMs else {
                        (cursorMs + (seg.durationMs * frac).toLong()).coerceIn(cursorMs + 300L, seg.endMs)
                    }
                    out += TimedSegment(
                        index = out.size,
                        startMs = cursorMs,
                        endMs = maxOf(nextMs, cursorMs + 300L),
                        originalText = slice.joinToString(" ")
                    )
                    cursorMs = nextMs
                    wordIdx = endIdx
                }
            }
        }
        return out
    }

    /**
     * Translates timed spoken dialogue into natural everyday Burmese (နေ့စဉ်သုံး မြန်မာစကား)
     * preserving meaning and pacing to match each segment's exact duration in seconds.
     */
    suspend fun translateToNaturalBurmese(
        segments: List<TimedSegment>,
        groqApiKey: String
    ): List<TimedSegment> = withContext(Dispatchers.IO) {
        require(groqApiKey.isNotBlank()) { "Groq API Key ဖြည့်သွင်းပေးပါ။" }
        if (segments.isEmpty()) return@withContext emptyList()

        val batchSize = 25
        val translatedMap = mutableMapOf<Int, String>()

        for (start in segments.indices step batchSize) {
            val batch = segments.subList(start, minOf(start + batchSize, segments.size))
            val inputArray = JSONArray()
            for (seg in batch) {
                inputArray.put(
                    JSONObject().apply {
                        put("index", seg.index)
                        put("seconds", String.format("%.2f", seg.durationMs / 1000.0))
                        put("text", seg.originalText)
                    }
                )
            }

            val systemPrompt = """
                You are an expert Burmese video dubbing translator.
                Translate ONLY the spoken meaning of each dialogue line into natural, everyday conversational Burmese (နေ့စဉ်သုံး မြန်မာစကား).
                Strict Rules:
                1. Use warm, natural everyday spoken Burmese particles and phrasing (e.g., တယ်, နေတယ်, နော်, ပေါ့, လေ, ဗျာ/ရှင့်, ပါ, မယ်) — NEVER use stiff textbook/literary Burmese (avoid သည်။ ၏။ ၌။).
                2. Keep each Burmese translation concise so a voice actor can speak it comfortably within the given "seconds" duration.
                3. Do not add explanations, notes, or extra commentary — translate only the meaning.
                4. Return ONLY valid JSON in this exact schema:
                {"translations": [{"index": 0, "burmese": "..."}]}
            """.trimIndent()

            val userPrompt = "Translate these timed lines into natural everyday spoken Burmese:\n$inputArray"

            val body = JSONObject().apply {
                put("model", "llama-3.3-70b-versatile")
                put("temperature", 0.25)
                put("response_format", JSONObject().put("type", "json_object"))
                put(
                    "messages",
                    JSONArray()
                        .put(JSONObject().put("role", "system").put("content", systemPrompt))
                        .put(JSONObject().put("role", "user").put("content", userPrompt))
                )
            }

            val req = Request.Builder()
                .url("https://api.groq.com/openai/v1/chat/completions")
                .addHeader("Authorization", "Bearer ${groqApiKey.trim()}")
                .post(body.toString().toRequestBody("application/json".toMediaType()))
                .build()

            val respJson = executeJson(req, "Groq Translation")
            val content = respJson
                .getJSONArray("choices")
                .getJSONObject(0)
                .getJSONObject("message")
                .getString("content")

            val parsed = JSONObject(content)
            val arr = parsed.optJSONArray("translations") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val item = arr.getJSONObject(i)
                val idx = item.optInt("index", -1)
                val burmese = item.optString("burmese").trim()
                if (idx >= 0 && burmese.isNotEmpty()) {
                    translatedMap[idx] = burmese
                }
            }
        }

        segments.map { seg ->
            seg.copy(burmeseText = translatedMap[seg.index] ?: seg.originalText)
        }
    }

    /**
     * Synthesizes natural Burmese voiceover using Nara Mini V1 TTS (nara-mini-1).
     * Supports both synchronous audio responses and asynchronous job polling.
     */
    suspend fun synthesizeNaraMiniV1(
        text: String,
        voiceId: String,
        naraApiKey: String,
        outputFile: File
    ): File = withContext(Dispatchers.IO) {
        require(naraApiKey.isNotBlank()) { "Nara Mini V1 TTS Key ဖြည့်သွင်းပေးပါ။" }
        outputFile.parentFile?.mkdirs()

        val payload = JSONObject().apply {
            put("text", text)
            put("model", "nara-mini-1")
        }

        val req = Request.Builder()
            .url("https://naraaudio.app/api/v1/text-to-speech/$voiceId")
            .addHeader("Authorization", "Bearer ${naraApiKey.trim()}")
            .addHeader("x-api-key", naraApiKey.trim())
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(req).execute().use { resp ->
            val contentType = resp.header("Content-Type") ?: ""
            val bodyBytes = resp.body?.bytes() ?: ByteArray(0)
            if (!resp.isSuccessful) {
                val errText = bodyBytes.toString(Charsets.UTF_8)
                throw IOException("Nara Mini V1 TTS error (${resp.code}): $errText")
            }

            if (contentType.startsWith("audio/") || contentType.contains("octet-stream")) {
                outputFile.writeBytes(bodyBytes)
                return@withContext outputFile
            }

            // Async job response
            val json = JSONObject(bodyBytes.toString(Charsets.UTF_8))
            val directUrl = json.optString("audio_url").takeIf { it.isNotBlank() }
            if (directUrl != null) {
                downloadBinary(directUrl, naraApiKey, outputFile)
                return@withContext outputFile
            }

            val jobId = json.optString("job_id").ifBlank { json.optString("id") }
            if (jobId.isBlank()) {
                throw IOException("Nara Mini V1 unexpected response: $json")
            }

            var audioReady = false
            var resolvedAudioUrl: String? = null
            repeat(60) {
                delay(750)
                val pollReq = Request.Builder()
                    .url("https://naraaudio.app/api/v1/jobs/$jobId")
                    .addHeader("Authorization", "Bearer ${naraApiKey.trim()}")
                    .addHeader("x-api-key", naraApiKey.trim())
                    .get()
                    .build()
                val jobJson = executeJson(pollReq, "Nara TTS Job")
                when (jobJson.optString("status")) {
                    "done", "completed", "succeeded" -> {
                        resolvedAudioUrl = jobJson.optString("audio_url").takeIf { it.isNotBlank() }
                        audioReady = true
                        return@repeat
                    }
                    "failed", "error" -> throw IOException("Nara Mini V1 TTS job failed: ${jobJson.optString("error")}")
                }
            }

            if (!audioReady) throw IOException("Nara Mini V1 TTS timed out.")
            val downloadUrl = resolvedAudioUrl ?: "https://naraaudio.app/api/v1/jobs/$jobId/audio"
            downloadBinary(downloadUrl, naraApiKey, outputFile)
            outputFile
        }
    }

    private fun downloadBinary(url: String, apiKey: String, outputFile: File) {
        val req = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer ${apiKey.trim()}")
            .addHeader("x-api-key", apiKey.trim())
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("Audio download error (${resp.code})")
            }
            val bytes = resp.body?.bytes() ?: throw IOException("Empty audio response")
            outputFile.writeBytes(bytes)
        }
    }

    private fun executeJson(request: Request, label: String): JSONObject {
        client.newCall(request).execute().use { resp ->
            val raw = resp.body?.string() ?: ""
            if (!resp.isSuccessful) {
                throw IOException("$label error (${resp.code}): $raw")
            }
            return JSONObject(raw)
        }
    }
}
