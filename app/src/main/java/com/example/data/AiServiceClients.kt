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
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

data class NaraSynthesisResult(
    val audioFile: File,
    val durationMs: Long,
    val sampleRateHz: Int,
    val fileSizeBytes: Long
)

class AiServiceClients(
    // Intentionally NO HTTP header/body logger so HF Tokens and API Keys are never logged.
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()
) {

    /**
     * PART 1 & 2: Fetches live Gradio API Schema from GET {baseUrl}/gradio_api/info.
     * Supports both Public Spaces and Private Spaces (via Authorization: Bearer <HF_TOKEN>).
     * Never guesses endpoints or parameters; throws real Connection/Auth errors on failure.
     */
    suspend fun fetchNaraGradioSchema(
        gradioBaseUrl: String,
        hfToken: String
    ): GradioSchemaInfo = withContext(Dispatchers.IO) {
        val normalizedBase = gradioBaseUrl.trim().trimEnd('/')
        if (!normalizedBase.startsWith("http://") && !normalizedBase.startsWith("https://")) {
            throw IOException("Gradio Service URL သည် https:// ဖြင့် စတင်ရပါမည်။")
        }

        val reqBuilder = Request.Builder()
            .url("$normalizedBase/gradio_api/info")
            .get()
        if (hfToken.isNotBlank()) {
            reqBuilder.addHeader("Authorization", "Bearer ${hfToken.trim()}")
        }

        client.newCall(reqBuilder.build()).execute().use { resp ->
            val raw = resp.body?.string() ?: ""
            if (resp.code == 401 || resp.code == 403) {
                if (hfToken.isBlank()) {
                    throw IOException("Private Hugging Face Space ဖြစ်သောကြောင့် HF Token ဖြည့်သွင်းပေးပါ (HTTP ${resp.code})။")
                } else {
                    throw IOException("HF Token မှားယွင်းနေပါသည် (သို့) Space ဝင်ရောက်ခွင့် မရှိပါ (HTTP ${resp.code})။")
                }
            }
            if (!resp.isSuccessful) {
                throw IOException("Gradio Schema မရယူနိုင်ပါ (HTTP ${resp.code}): ${raw.take(200)}")
            }

            val root = runCatching { JSONObject(raw) }.getOrElse {
                throw IOException("Gradio /gradio_api/info JSON ဖတ်၍မရပါ။")
            }
            parseGradioInfoJson(root, hasToken = hfToken.isNotBlank())
        }
    }

    internal fun parseGradioInfoJson(root: JSONObject, hasToken: Boolean): GradioSchemaInfo {
        val namedEndpoints = root.optJSONObject("named_endpoints")
            ?: throw IOException("Gradio Schema ထဲတွင် named_endpoints မတွေ့ရှိပါ။")

        // Prefer exact "/generate" endpoint, or discover an endpoint accepting text & voice
        var selectedEndpointName: String? = null
        var selectedObj: JSONObject? = null
        if (namedEndpoints.has("/generate")) {
            selectedEndpointName = "/generate"
            selectedObj = namedEndpoints.getJSONObject("/generate")
        } else {
            val keys = namedEndpoints.keys()
            while (keys.hasNext()) {
                val ep = keys.next()
                val obj = namedEndpoints.optJSONObject(ep) ?: continue
                val params = obj.optJSONArray("parameters") ?: continue
                val names = (0 until params.length()).mapNotNull {
                    params.optJSONObject(it)?.optString("parameter_name")
                }
                if ("text" in names && "voice" in names) {
                    selectedEndpointName = ep
                    selectedObj = obj
                    break
                }
            }
        }

        val epName = selectedEndpointName
            ?: throw IOException("Schema ထဲတွင် Nara Mini V1 TTS Endpoint (/generate) မတွေ့ရှိပါ။")
        val epObj = selectedObj!!
        val paramsArr = epObj.optJSONArray("parameters")
            ?: throw IOException("Endpoint $epName တွင် parameters မပါဝင်ပါ။")

        val paramNames = mutableListOf<String>()
        val supportedVoices = mutableListOf<String>()
        var supportsNormalizeNumbers = false

        for (i in 0 until paramsArr.length()) {
            val p = paramsArr.getJSONObject(i)
            val pName = p.optString("parameter_name").ifBlank { p.optString("label").lowercase() }
            paramNames += pName

            if (pName == "voice") {
                val typeObj = p.optJSONObject("type")
                val enumArr = typeObj?.optJSONArray("enum")
                if (enumArr != null) {
                    for (vIdx in 0 until enumArr.length()) {
                        val v = enumArr.optString(vIdx).trim()
                        if (v.isNotEmpty()) supportedVoices += v
                    }
                }
            } else if (pName == "normalize_numbers") {
                supportsNormalizeNumbers = true
            }
        }

        if (supportedVoices.isEmpty()) {
            throw IOException("Gradio Schema ထဲတွင် ပံ့ပိုးထားသော Voice စာရင်း မတွေ့ရှိပါ။")
        }

        val authMode = if (hasToken) "Authenticated (HF Token)" else "Public Space (No Token Needed)"
        return GradioSchemaInfo(
            endpointName = epName,
            parameterNames = paramNames,
            supportedVoices = supportedVoices,
            supportsNormalizeNumbers = supportsNormalizeNumbers,
            authMode = authMode
        )
    }

    /**
     * PART 3: Generates real Burmese speech via Nara Mini V1 Gradio Space,
     * streams SSE until completion, downloads the temporary WAV file before expiration,
     * and verifies format + actual audio duration. Never returns mock/placeholder audio.
     */
    suspend fun synthesizeWithNaraGradio(
        gradioBaseUrl: String,
        hfToken: String,
        cachedSchema: GradioSchemaInfo?,
        text: String,
        voiceId: String,
        normalizeNumbers: Boolean,
        outputFile: File
    ): NaraSynthesisResult = withContext(Dispatchers.IO) {
        val cleanText = text.trim()
        require(cleanText.isNotEmpty()) { "အသံထုတ်ရန် မြန်မာစာသား မပါဝင်ပါ။" }

        val normalizedBase = gradioBaseUrl.trim().trimEnd('/')
        val schema = cachedSchema ?: fetchNaraGradioSchema(normalizedBase, hfToken)

        val resolvedVoice = if (voiceId in schema.supportedVoices) {
            voiceId
        } else {
            throw IOException("ရွေးချယ်ထားသော Voice '$voiceId' ကို Space Schema (${schema.supportedVoices}) မှ မပံ့ပိုးပါ။")
        }

        val dataArray = JSONArray()
        for (param in schema.parameterNames) {
            when (param) {
                "text" -> dataArray.put(cleanText)
                "voice" -> dataArray.put(resolvedVoice)
                "normalize_numbers" -> dataArray.put(normalizeNumbers)
                else -> dataArray.put(JSONObject.NULL)
            }
        }

        val epPath = if (schema.endpointName.startsWith("/")) schema.endpointName else "/${schema.endpointName}"
        val postUrl = "$normalizedBase/gradio_api/call$epPath"
        val postBody = JSONObject().put("data", dataArray).toString()

        val postReqBuilder = Request.Builder()
            .url(postUrl)
            .post(postBody.toRequestBody("application/json".toMediaType()))
        if (hfToken.isNotBlank()) {
            postReqBuilder.addHeader("Authorization", "Bearer ${hfToken.trim()}")
        }

        val eventId = client.newCall(postReqBuilder.build()).execute().use { resp ->
            val bodyStr = resp.body?.string() ?: ""
            if (resp.code == 401 || resp.code == 403) {
                throw IOException(
                    if (hfToken.isBlank()) "Private Space ဖြစ်သောကြောင့် HF Token ဖြည့်သွင်းပေးပါ (HTTP ${resp.code})"
                    else "HF Token ခွင့်ပြုချက် မအောင်မြင်ပါ (HTTP ${resp.code})"
                )
            }
            if (!resp.isSuccessful) {
                throw IOException("Nara Mini V1 Call Error (HTTP ${resp.code}): ${bodyStr.take(200)}")
            }
            val json = JSONObject(bodyStr)
            json.optString("event_id").ifBlank {
                throw IOException("Gradio မှ event_id ပြန်မလာပါ: $bodyStr")
            }
        }

        // Stream SSE from GET /gradio_api/call{epPath}/{eventId}
        val sseUrl = "$normalizedBase/gradio_api/call$epPath/$eventId"
        val sseReqBuilder = Request.Builder().url(sseUrl).get()
        if (hfToken.isNotBlank()) {
            sseReqBuilder.addHeader("Authorization", "Bearer ${hfToken.trim()}")
        }

        var completedDataPayload: String? = null
        var errorPayload: String? = null

        client.newCall(sseReqBuilder.build()).execute().use { sseResp ->
            if (!sseResp.isSuccessful) {
                val errBody = sseResp.body?.string() ?: ""
                throw IOException("Gradio SSE Stream Error (HTTP ${sseResp.code}): ${errBody.take(200)}")
            }
            val source = sseResp.body?.byteStream()
                ?: throw IOException("Gradio SSE response stream is empty.")

            BufferedReader(InputStreamReader(source, Charsets.UTF_8)).use { reader ->
                var currentEvent = ""
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.startsWith("event:")) {
                        currentEvent = line.removePrefix("event:").trim()
                    } else if (line.startsWith("data:")) {
                        val dataLine = line.removePrefix("data:").trim()
                        if (currentEvent == "complete") {
                            completedDataPayload = dataLine
                            break
                        } else if (currentEvent == "error") {
                            errorPayload = dataLine
                            break
                        }
                    }
                }
            }
        }

        if (errorPayload != null) {
            throw IOException("Nara Mini V1 TTS Generation Error: $errorPayload")
        }
        val finalPayload = completedDataPayload
            ?: throw IOException("Nara Mini V1 TTS မှ Audio Output ပြန်မရရှိပါ။")

        val fileUrl = extractGradioAudioUrl(finalPayload, normalizedBase)
        outputFile.parentFile?.mkdirs()
        downloadBinary(fileUrl, hfToken, outputFile)

        // Verify downloaded audio file format and real duration (never fake success!)
        val meta = AudioPipeline.probeAudioFormatAndDuration(outputFile)
        if (meta.durationMs <= 0L || meta.fileSizeBytes <= 44L) {
            outputFile.delete()
            throw IOException("Download လုပ်ထားသော အသံဖိုင် ပျက်စီးနေပါသည် (0ms)။")
        }

        NaraSynthesisResult(
            audioFile = outputFile,
            durationMs = meta.durationMs,
            sampleRateHz = meta.sampleRateHz,
            fileSizeBytes = meta.fileSizeBytes
        )
    }

    internal fun extractGradioAudioUrl(sseDataJson: String, normalizedBaseUrl: String): String {
        val arr = JSONArray(sseDataJson)
        if (arr.length() == 0) {
            throw IOException("Gradio complete payload တွင် audio file မပါဝင်ပါ။")
        }
        val first = arr.optJSONObject(0)
            ?: throw IOException("Gradio complete payload format မှားယွင်းနေပါသည်: $sseDataJson")

        val directUrl = first.optString("url").takeIf { it.isNotBlank() && it != "null" }
        if (directUrl != null) {
            return if (directUrl.startsWith("http")) directUrl else "$normalizedBaseUrl/${directUrl.trimStart('/')}"
        }

        val path = first.optString("path").takeIf { it.isNotBlank() && it != "null" }
            ?: throw IOException("Gradio FileData တွင် url နှင့် path မပါဝင်ပါ။")
        return "$normalizedBaseUrl/gradio_api/file=$path"
    }

    /**
     * Verifies Groq API key live via GET /openai/v1/models.
     */
    suspend fun testGroqConnection(apiKey: String): String = withContext(Dispatchers.IO) {
        val trimmed = apiKey.trim()
        if (trimmed.isBlank()) {
            throw IOException("Groq API Key ဖြည့်သွင်းပေးပါ။")
        }
        val req = Request.Builder()
            .url("https://api.groq.com/openai/v1/models")
            .addHeader("Authorization", "Bearer $trimmed")
            .get()
            .build()
        val json = executeJson(req, "Groq Connection")
        val count = json.optJSONArray("data")?.length() ?: 0
        "Connected ✓ ($count models available)"
    }

    /**
     * Verifies AssemblyAI API key live via GET /v2/transcript?limit=1.
     */
    suspend fun testAssemblyConnection(apiKey: String): String = withContext(Dispatchers.IO) {
        val trimmed = apiKey.trim()
        if (trimmed.isBlank()) {
            throw IOException("AssemblyAI API Key ဖြည့်သွင်းပေးပါ။")
        }
        val req = Request.Builder()
            .url("https://api.assemblyai.com/v2/transcript?limit=1")
            .addHeader("authorization", trimmed)
            .get()
            .build()
        executeJson(req, "AssemblyAI Connection")
        "Connected ✓ (AssemblyAI ready)"
    }

    /**
     * Transcribes [audioFile] using AssemblyAI (/v2/upload -> /v2/transcript with utterances/words).
     * Handles HTTP 429 rate-limiting cleanly with Retry-After / exponential backoff.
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

        val uploadJson = executeJsonWithRetry(uploadReq, "AssemblyAI Upload", onRetryWait = onStatus)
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

        val createJson = executeJsonWithRetry(createReq, "AssemblyAI Transcript Start", onRetryWait = onStatus)
        val transcriptId = createJson.getString("id")

        // Give AssemblyAI initial processing time before polling to minimize 429 rate limits
        delay(2200)

        var resultJson: JSONObject? = null
        repeat(120) { attempt ->
            val pollReq = Request.Builder()
                .url("https://api.assemblyai.com/v2/transcript/$transcriptId")
                .addHeader("authorization", apiKey.trim())
                .get()
                .build()
            val pollJson = executeJsonWithRetry(pollReq, "AssemblyAI Poll", onRetryWait = onStatus)
            when (val status = pollJson.optString("status")) {
                "completed" -> {
                    resultJson = pollJson
                    return@repeat
                }
                "error" -> throw IOException("AssemblyAI Error: ${pollJson.optString("error", "Unknown error")}")
                else -> {
                    if (attempt % 2 == 0) onStatus("AssemblyAI: $status...")
                    val pollDelayMs = if (attempt < 8) 2500L else 3800L
                    delay(pollDelayMs)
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
                val rawSpeaker = u.optString("speaker", "A").trim().ifBlank { "A" }
                val speakerLabel = if (rawSpeaker.startsWith("Speaker", ignoreCase = true)) rawSpeaker else "Speaker $rawSpeaker"
                if (text.isNotEmpty()) {
                    segments += TimedSegment(
                        index = segments.size,
                        startMs = u.optLong("start", 0L),
                        endMs = u.optLong("end", 1000L),
                        originalText = text,
                        speaker = speakerLabel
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
                            originalText = line,
                            speaker = "Speaker A"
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
                segments += TimedSegment(0, 0L, 4000L, fullText, speaker = "Speaker A")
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
                        originalText = text,
                        speaker = "Speaker A"
                    )
                }
            }
        }
        if (segments.isEmpty()) {
            val fullText = json.optString("text").trim()
            if (fullText.isNotEmpty()) {
                segments += TimedSegment(0, 0L, 4000L, fullText, speaker = "Speaker A")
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
                        originalText = slice.joinToString(" "),
                        speaker = seg.speaker,
                        assignedVoiceId = seg.assignedVoiceId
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
                        put("speaker", seg.speaker)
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

    private fun downloadBinary(url: String, hfToken: String, outputFile: File) {
        val reqBuilder = Request.Builder().url(url).get()
        if (hfToken.isNotBlank()) {
            reqBuilder.addHeader("Authorization", "Bearer ${hfToken.trim()}")
        }
        client.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("Gradio Audio download error (HTTP ${resp.code})")
            }
            val stream = resp.body?.byteStream() ?: throw IOException("Empty audio download stream")
            FileOutputStream(outputFile).use { out ->
                stream.copyTo(out)
                out.flush()
            }
        }
    }

    private suspend fun executeJsonWithRetry(
        request: Request,
        label: String,
        maxRetries: Int = 5,
        onRetryWait: (String) -> Unit = {}
    ): JSONObject {
        var attempt = 0
        while (true) {
            var retryDelayMs: Long? = null
            var errorMsg: String? = null
            client.newCall(request).execute().use { resp ->
                val raw = resp.body?.string() ?: ""
                if (resp.isSuccessful) {
                    return JSONObject(raw)
                }
                if ((resp.code == 429 || resp.code == 503 || resp.code == 502) && attempt < maxRetries) {
                    val retryAfterSec = resp.header("Retry-After")?.toLongOrNull()
                    retryDelayMs = if (retryAfterSec != null && retryAfterSec > 0) {
                        (retryAfterSec * 1000L).coerceIn(2000L, 25_000L)
                    } else {
                        ((attempt + 1) * 4000L).coerceAtMost(20_000L)
                    }
                    errorMsg = "$label (${resp.code})"
                } else {
                    throw IOException("$label error (${resp.code}): $raw")
                }
            }
            if (retryDelayMs != null) {
                attempt++
                val sec = (retryDelayMs / 1000L).coerceAtLeast(1L)
                onRetryWait("${errorMsg ?: label} — ${sec}s စောင့်ပြီး ပြန်စမ်းနေသည် ($attempt/$maxRetries)...")
                delay(retryDelayMs)
            }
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
