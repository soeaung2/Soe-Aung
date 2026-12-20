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
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

data class NaraSynthesisResult(
    val audioFile: File,
    val durationMs: Long,
    val sampleRateHz: Int,
    val fileSizeBytes: Long
)

data class GroqModelCheckResult(
    val allModelIds: List<String>,
    val primaryAvailable: Boolean,
    val fallbackAvailable: Boolean,
    val optionalPreviewAvailable: Boolean,
    val orderedCandidates: List<String>
)

data class GroqConnectionResult(
    val summaryMessage: String,
    val modelCheck: GroqModelCheckResult
)

data class AssemblyTranscriptionTestResult(
    val summaryMessage: String,
    val detectedLanguage: String,
    val transcriptId: String
)

class ApiHttpException(
    val statusCode: Int,
    val provider: String,
    val responseBody: String,
    message: String
) : IOException(message) {
    val isModelNotFound: Boolean
        get() = statusCode == 404 ||
            responseBody.contains("model_not_found", ignoreCase = true) ||
            responseBody.contains("decommissioned", ignoreCase = true)
}

class AiServiceClients(
    // Intentionally NO HTTP header/body logger so HF Tokens and API Keys are never logged.
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build(),
    private val groqBaseUrl: String = AiApiConfig.GROQ_BASE_URL,
    private val assemblyBaseUrl: String = AiApiConfig.ASSEMBLY_BASE_URL
) {

    private val cleanGroqBaseUrl: String
        get() = groqBaseUrl.trim().trimEnd('/')

    private val cleanAssemblyBaseUrl: String
        get() = assemblyBaseUrl.trim().trimEnd('/')

    /**
     * PART 1 & 2 (Nara Mini V1 TTS): Fetches live Gradio API Schema from GET {baseUrl}/gradio_api/info.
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
     * Generates real Burmese speech via Nara Mini V1 Gradio Space,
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
     * PART 1 & 4: Checks Groq /models endpoint for Free Plan model availability:
     * Primary: openai/gpt-oss-120b
     * Fallback: openai/gpt-oss-20b
     * Optional Preview (never primary): qwen/qwen3.8-27b
     */
    suspend fun fetchGroqAvailableModels(apiKey: String): GroqModelCheckResult = withContext(Dispatchers.IO) {
        val trimmed = apiKey.trim()
        if (trimmed.isBlank()) {
            throw IOException("Groq API Key ဖြည့်သွင်းပေးပါ။")
        }
        val req = Request.Builder()
            .url("$cleanGroqBaseUrl${AiApiConfig.GROQ_MODELS_ENDPOINT}")
            .addHeader("Authorization", "Bearer $trimmed")
            .get()
            .build()

        val json = executeJsonWithRetry(req, provider = "Groq", label = "Groq Models")
        val arr = json.optJSONArray("data") ?: JSONArray()
        val ids = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val id = arr.optJSONObject(i)?.optString("id")?.trim().orEmpty()
            if (id.isNotEmpty()) ids += id
        }

        val idSet = ids.toSet()
        val primaryOk = AiApiConfig.GROQ_PRIMARY_MODEL in idSet
        val fallbackOk = AiApiConfig.GROQ_FALLBACK_MODEL in idSet
        val previewOk = AiApiConfig.GROQ_OPTIONAL_PREVIEW_MODEL in idSet

        val candidates = buildList {
            if (primaryOk) add(AiApiConfig.GROQ_PRIMARY_MODEL)
            if (fallbackOk) add(AiApiConfig.GROQ_FALLBACK_MODEL)
            // Keep priority defaults if server did not list standard models explicitly
            if (isEmpty()) {
                addAll(AiApiConfig.GROQ_CHAT_MODELS_PRIORITY)
            }
        }

        GroqModelCheckResult(
            allModelIds = ids,
            primaryAvailable = primaryOk,
            fallbackAvailable = fallbackOk,
            optionalPreviewAvailable = previewOk,
            orderedCandidates = candidates
        )
    }

    /**
     * PART 4: Real Groq connection test checking key auth + primary/fallback model readiness.
     */
    suspend fun testGroqConnection(apiKey: String): GroqConnectionResult = withContext(Dispatchers.IO) {
        val check = fetchGroqAvailableModels(apiKey)
        val primaryTag = if (check.primaryAvailable) "${AiApiConfig.GROQ_PRIMARY_MODEL} ✓" else "${AiApiConfig.GROQ_PRIMARY_MODEL} ✗"
        val fallbackTag = if (check.fallbackAvailable) "${AiApiConfig.GROQ_FALLBACK_MODEL} ✓" else "${AiApiConfig.GROQ_FALLBACK_MODEL} ✗"
        val summary = "Connected ✓ (${check.allModelIds.size} models • $primaryTag • $fallbackTag)"
        GroqConnectionResult(summaryMessage = summary, modelCheck = check)
    }

    /**
     * PART 4: Verifies AssemblyAI API key authentication via GET /v2/transcript?limit=1.
     */
    suspend fun testAssemblyConnection(apiKey: String): String = withContext(Dispatchers.IO) {
        val trimmed = apiKey.trim()
        if (trimmed.isBlank()) {
            throw IOException("AssemblyAI API Key ဖြည့်သွင်းပေးပါ။")
        }
        val req = Request.Builder()
            .url("$cleanAssemblyBaseUrl${AiApiConfig.ASSEMBLY_TRANSCRIPT_ENDPOINT}?limit=1")
            .addHeader("authorization", trimmed)
            .get()
            .build()
        executeJsonWithRetry(req, provider = "AssemblyAI", label = "AssemblyAI Connection")
        "Connected ✓ (Auth OK • ${AiApiConfig.ASSEMBLY_MODEL_UNIVERSAL_2} ready)"
    }

    /**
     * PART 3 & 4: Real end-to-end AssemblyAI transcription test:
     * generates a tiny 1-second 16kHz PCM WAV sample -> /v2/upload -> POST /v2/transcript (universal-2)
     * -> polls until completed or explicit error. Never fakes success.
     */
    suspend fun testAssemblyTranscription(
        cacheDir: File,
        apiKey: String,
        speakerDiarization: Boolean,
        onStatus: (String) -> Unit = {}
    ): AssemblyTranscriptionTestResult = withContext(Dispatchers.IO) {
        val trimmed = apiKey.trim()
        if (trimmed.isBlank()) {
            throw IOException("AssemblyAI API Key ဖြည့်သွင်းပေးပါ။")
        }
        val testWav = File(cacheDir, "assemblyai_probe_sample.wav")
        try {
            val sampleRate = 16000
            val samples = ShortArray(sampleRate) { i ->
                // Clean 440Hz low-amplitude tone probe (~1s WAV for real upload/job verification)
                (sin(2.0 * PI * 440.0 * i / sampleRate) * 2800.0).roundToInt().toShort()
            }
            AudioPipeline.writePcmToWav(samples, sampleRate, testWav)

            val execution = executeAssemblyTranscriptionJob(
                audioFile = testWav,
                apiKey = trimmed,
                speakerDiarization = speakerDiarization,
                onStatus = onStatus
            )
            val langDisplay = execution.detectedLanguage.ifBlank { "auto" }
            val previewText = execution.segments.firstOrNull()?.originalText
                ?: execution.rawText.ifBlank { "completed cleanly (empty speech on tone)" }
            AssemblyTranscriptionTestResult(
                summaryMessage = "Transcript OK ✓ (${AiApiConfig.ASSEMBLY_MODEL_UNIVERSAL_2}, lang=$langDisplay, $previewText)",
                detectedLanguage = langDisplay,
                transcriptId = execution.transcriptId
            )
        } finally {
            runCatching { testWav.delete() }
        }
    }

    private data class AssemblyJobOutcome(
        val transcriptId: String,
        val detectedLanguage: String,
        val rawText: String,
        val segments: List<TimedSegment>
    )

    /**
     * PART 3: Transcribes [audioFile] using official AssemblyAI v2 Prerecorded API:
     * - Authorization: <raw key> (NO Bearer prefix)
     * - speech_models: ["universal-2"]
     * - language_detection: true
     * - speaker_labels: <speakerDiarization>
     */
    suspend fun transcribeWithAssemblyAi(
        audioFile: File,
        apiKey: String,
        speakerDiarization: Boolean = true,
        onProgress: (Float) -> Unit = {},
        onStatus: (String) -> Unit = {}
    ): List<TimedSegment> = withContext(Dispatchers.IO) {
        val outcome = executeAssemblyTranscriptionJob(
            audioFile = audioFile,
            apiKey = apiKey,
            speakerDiarization = speakerDiarization,
            onProgress = onProgress,
            onStatus = onStatus
        )
        outcome.segments
    }

    private suspend fun executeAssemblyTranscriptionJob(
        audioFile: File,
        apiKey: String,
        speakerDiarization: Boolean,
        onProgress: (Float) -> Unit = {},
        onStatus: (String) -> Unit
    ): AssemblyJobOutcome {
        val trimmed = apiKey.trim()
        require(trimmed.isNotBlank()) { "AssemblyAI API Key ဖြည့်သွင်းပေးပါ။" }

        onProgress(0.08f)
        onStatus("အသံဖိုင်ကို AI စနစ်သို့ ပေးပို့နေပါသည်...")
        val uploadReq = Request.Builder()
            .url("$cleanAssemblyBaseUrl${AiApiConfig.ASSEMBLY_UPLOAD_ENDPOINT}")
            .addHeader("authorization", trimmed)
            .post(audioFile.asRequestBody("application/octet-stream".toMediaType()))
            .build()

        val uploadJson = executeJsonWithRetry(uploadReq, provider = "AssemblyAI", label = "AssemblyAI Upload", maxRetries = 5, onRetryWait = onStatus)
        val uploadUrl = uploadJson.optString("upload_url").ifBlank {
            throw IOException("AssemblyAI Upload error: response missing upload_url")
        }

        onProgress(0.28f)
        onStatus("စကားပြောသံများကို AI ဖြင့် စတင်နားထောင် ခွဲခြမ်းစိတ်ဖြာနေပါသည်...")
        val transcriptBody = JSONObject().apply {
            put("audio_url", uploadUrl)
            put("speech_models", JSONArray().put(AiApiConfig.ASSEMBLY_MODEL_UNIVERSAL_2))
            put("language_detection", true)
            put("speaker_labels", speakerDiarization)
            put("punctuate", true)
            put("format_text", true)
        }
        val createReq = Request.Builder()
            .url("$cleanAssemblyBaseUrl${AiApiConfig.ASSEMBLY_TRANSCRIPT_ENDPOINT}")
            .addHeader("authorization", trimmed)
            .post(transcriptBody.toString().toRequestBody("application/json".toMediaType()))
            .build()

        val createJson = executeJsonWithRetry(createReq, provider = "AssemblyAI", label = "AssemblyAI Transcript Start", maxRetries = 5, onRetryWait = onStatus)
        val transcriptId = createJson.optString("id").ifBlank {
            throw IOException("AssemblyAI Transcript Start error: missing job id")
        }

        onProgress(0.36f)
        delay(350)

        var resultJson: JSONObject? = null
        val startWaitMs = System.currentTimeMillis()
        repeat(180) { attempt ->
            val pollReq = Request.Builder()
                .url("$cleanAssemblyBaseUrl${AiApiConfig.ASSEMBLY_TRANSCRIPT_ENDPOINT}/$transcriptId")
                .addHeader("authorization", trimmed)
                .get()
                .build()
            val pollJson = executeJsonWithRetry(pollReq, provider = "AssemblyAI", label = "AssemblyAI Poll", maxRetries = 5, onRetryWait = onStatus)
            when (val status = pollJson.optString("status")) {
                "completed" -> {
                    onProgress(1.0f)
                    resultJson = pollJson
                    return@repeat
                }
                "error" -> throw IOException("AssemblyAI Error: ${pollJson.optString("error", "Unknown error")}")
                else -> {
                    val elapsedSec = ((System.currentTimeMillis() - startWaitMs) / 1000L).coerceAtLeast(0L)
                    // Smooth asymptotic progress between 0.36f and 0.94f while server processes
                    val asymptotic = 0.36f + 0.58f * (1f - 1f / (1f + attempt * 0.14f))
                    onProgress(asymptotic.coerceIn(0.36f, 0.94f))
                    if (attempt % 2 == 0) {
                        val friendlyMsg = when (status) {
                            "queued" -> "စကားသံများကို စတင်နားထောင်ရန် အလှည့်စောင့်နေပါသည်... (${elapsedSec}s)"
                            else -> "စကားပြောသံများကို AI ဖြင့် တိကျစွာ စာသားပြောင်းနေပါသည်... (${elapsedSec}s)"
                        }
                        onStatus(friendlyMsg)
                    }
                    val pollDelayMs = if (attempt < 25) 550L else 950L
                    delay(pollDelayMs)
                }
            }
        }

        val finalJson = resultJson ?: throw IOException("AssemblyAI transcription timed out (job $transcriptId).")
        val segments = parseAssemblySegments(finalJson)
        return AssemblyJobOutcome(
            transcriptId = transcriptId,
            detectedLanguage = finalJson.optString("language_code", "").trim(),
            rawText = finalJson.optString("text", "").trim(),
            segments = segments
        )
    }

    internal fun parseAssemblySegments(json: JSONObject): List<TimedSegment> {
        val detectedLang = json.optString("language_code", "").trim()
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
                        speaker = speakerLabel,
                        detectedLanguage = detectedLang
                    )
                }
            }
        }

        if (segments.isNotEmpty()) return deduplicateAndStabilizeSegments(splitLongSegments(segments))

        val words = json.optJSONArray("words")
        if (words != null && words.length() > 0) {
            var currentStart = -1L
            var currentEnd = 0L
            val sb = StringBuilder()
            var currentSpeaker = "A"
            for (i in 0 until words.length()) {
                val w = words.getJSONObject(i)
                val wText = w.optString("text").trim()
                val wStart = w.optLong("start", 0L)
                val wEnd = w.optLong("end", wStart + 250L)
                val wSpk = w.optString("speaker", "").trim()
                if (currentStart < 0L) {
                    currentStart = wStart
                    if (wSpk.isNotEmpty()) currentSpeaker = wSpk
                }
                if (sb.isNotEmpty()) sb.append(' ')
                sb.append(wText)
                currentEnd = wEnd

                val endsSentence = wText.endsWith(".") || wText.endsWith("?") || wText.endsWith("!") || wText.endsWith("။")
                val tooLong = (currentEnd - currentStart) >= 4500L || sb.length >= 65
                if (endsSentence || tooLong || i == words.length() - 1) {
                    val line = sb.toString().trim()
                    if (line.isNotEmpty()) {
                        val spkLabel = if (currentSpeaker.startsWith("Speaker", ignoreCase = true)) currentSpeaker else "Speaker $currentSpeaker"
                        segments += TimedSegment(
                            index = segments.size,
                            startMs = currentStart,
                            endMs = maxOf(currentEnd, currentStart + 400L),
                            originalText = line,
                            speaker = spkLabel,
                            detectedLanguage = detectedLang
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
                segments += TimedSegment(0, 0L, 4000L, fullText, speaker = "Speaker A", detectedLanguage = detectedLang)
            }
        }
        return deduplicateAndStabilizeSegments(segments)
    }

    /**
     * Transcribes [audioFile] using Groq Whisper with automatic 404 model fallback:
     * Primary: whisper-large-v3 -> Fallback: whisper-large-v3-turbo.
     */
    suspend fun transcribeWithGroqWhisper(
        audioFile: File,
        apiKey: String,
        preferFastModel: Boolean = true
    ): List<TimedSegment> = withContext(Dispatchers.IO) {
        val trimmed = apiKey.trim()
        require(trimmed.isNotBlank()) { "Groq API Key ဖြည့်သွင်းပေးပါ။" }

        val sttCandidates = if (preferFastModel) {
            listOf(
                AiApiConfig.GROQ_STT_FALLBACK_MODEL, // whisper-large-v3-turbo (much faster)
                AiApiConfig.GROQ_STT_PRIMARY_MODEL   // whisper-large-v3 fallback
            )
        } else {
            listOf(
                AiApiConfig.GROQ_STT_PRIMARY_MODEL,
                AiApiConfig.GROQ_STT_FALLBACK_MODEL
            )
        }
        var lastError: Throwable? = null
        for ((idx, modelId) in sttCandidates.withIndex()) {
            val multipart = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("file", audioFile.name, audioFile.asRequestBody("audio/wav".toMediaType()))
                .addFormDataPart("model", modelId)
                .addFormDataPart("response_format", "verbose_json")
                .addFormDataPart("timestamp_granularities[]", "segment")
                .build()

            val req = Request.Builder()
                .url("$cleanGroqBaseUrl${AiApiConfig.GROQ_AUDIO_TRANSCRIPTIONS_ENDPOINT}")
                .addHeader("Authorization", "Bearer $trimmed")
                .post(multipart)
                .build()

            try {
                val json = executeJsonWithRetry(req, provider = "Groq", label = "Groq Whisper ($modelId)")
                return@withContext parseGroqWhisperSegments(json)
            } catch (e: ApiHttpException) {
                lastError = e
                if (e.isModelNotFound && idx < sttCandidates.lastIndex) {
                    continue
                }
                throw e
            }
        }
        throw (lastError ?: IOException("Groq Whisper transcription failed."))
    }

    internal fun parseGroqWhisperSegments(json: JSONObject): List<TimedSegment> {
        val detectedLang = json.optString("language", "").trim()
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
                        speaker = "Speaker A",
                        detectedLanguage = detectedLang
                    )
                }
            }
        }
        if (segments.isEmpty()) {
            val fullText = json.optString("text").trim()
            if (fullText.isNotEmpty()) {
                segments += TimedSegment(0, 0L, 4000L, fullText, speaker = "Speaker A", detectedLanguage = detectedLang)
            }
        }
        return deduplicateAndStabilizeSegments(splitLongSegments(segments))
    }

    internal fun deduplicateAndStabilizeSegments(input: List<TimedSegment>): List<TimedSegment> {
        if (input.isEmpty()) return emptyList()
        val sorted = input.sortedWith(compareBy({ it.startMs }, { it.index }))
        val deduped = mutableListOf<TimedSegment>()
        for (seg in sorted) {
            val textClean = seg.originalText.trim()
            if (textClean.isEmpty()) continue
            val norm = textClean.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), "")
            val prev = deduped.lastOrNull()
            if (prev != null) {
                val prevNorm = prev.originalText.trim().lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), "")
                val overlapsTime = seg.startMs < prev.endMs
                val closeDuplicate = norm.isNotEmpty() && norm == prevNorm && (overlapsTime || seg.startMs - prev.endMs <= 2500L)
                if (closeDuplicate) continue
            }
            val safeStart = if (prev != null && seg.startMs < prev.endMs) prev.endMs + 20L else seg.startMs.coerceAtLeast(0L)
            val safeEnd = maxOf(seg.endMs, safeStart + 250L)
            deduped += seg.copy(
                index = deduped.size,
                startMs = safeStart,
                endMs = safeEnd,
                originalText = textClean
            )
        }
        return mergeFragmentedSegments(deduped)
    }

    /**
     * Merges tiny mid-sentence STT shards (e.g. "...now", "no, not me") into natural complete
     * spoken clauses BEFORE translation so Burmese subtitles and TTS don't stutter or wrap orphans.
     */
    internal fun mergeFragmentedSegments(input: List<TimedSegment>): List<TimedSegment> {
        if (input.size <= 1) return input.mapIndexed { idx, s -> s.copy(index = idx) }
        val merged = mutableListOf<TimedSegment>()
        for (seg in input) {
            val prev = merged.lastOrNull()
            if (prev != null && shouldMergeFragment(prev, seg)) {
                val joinedText = "${prev.originalText.trim()} ${seg.originalText.trim()}".replace(Regex("\\s+"), " ").trim()
                merged[merged.lastIndex] = prev.copy(
                    endMs = maxOf(prev.endMs, seg.endMs),
                    originalText = joinedText
                )
            } else {
                merged += seg
            }
        }
        return merged.mapIndexed { idx, seg -> seg.copy(index = idx) }
    }

    private fun shouldMergeFragment(prev: TimedSegment, next: TimedSegment): Boolean {
        if (prev.speaker != next.speaker) return false
        val prevText = prev.originalText.trim()
        val nextText = next.originalText.trim()
        if (prevText.isEmpty() || nextText.isEmpty()) return false
        val prevEndsSentence = prevText.endsWith(".") || prevText.endsWith("?") || prevText.endsWith("!") || prevText.endsWith("။")
        if (prevEndsSentence) return false

        val gapMs = next.startMs - prev.endMs
        if (gapMs > 380L) return false

        val prevWords = prevText.split(Regex("\\s+")).count { it.isNotBlank() }
        val nextWords = nextText.split(Regex("\\s+")).count { it.isNotBlank() }
        val combinedDuration = next.endMs - prev.startMs
        return (prevWords <= 4 || nextWords <= 3) && (prevWords + nextWords <= 14) && combinedDuration <= 5500L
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
                    val nominalEnd = minOf(wordIdx + wordsPerChunk, words.size)
                    val endIdx = if (nominalEnd >= words.size) {
                        words.size
                    } else {
                        // Prefer splitting at natural sentence/clause punctuation near nominalEnd
                        val searchLow = (nominalEnd - 3).coerceAtLeast(wordIdx + 3)
                        val searchHigh = (nominalEnd + 3).coerceAtMost(words.size - 2)
                        var puncCut = -1
                        for (k in searchLow..searchHigh) {
                            val w = words[k - 1]
                            if (w.endsWith(".") || w.endsWith("?") || w.endsWith("!") || w.endsWith(",") || w.endsWith(";")) {
                                puncCut = k
                                break
                            }
                        }
                        if (puncCut > wordIdx) puncCut else nominalEnd
                    }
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
                        speakerGender = seg.speakerGender,
                        detectedLanguage = seg.detectedLanguage,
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
     * PART 1 & 2: Translates timed spoken dialogue into natural everyday Burmese (နေ့စဉ်သုံး မြန်မာစကား)
     * using centralized Free Plan Groq models (`openai/gpt-oss-120b` -> fallback `openai/gpt-oss-20b`),
     * enforcing story-context awareness, batch index integrity, and missing/English-leak retries.
     */
    suspend fun translateToNaturalBurmese(
        segments: List<TimedSegment>,
        groqApiKey: String,
        batchSize: Int = 25
    ): List<TimedSegment> = withContext(Dispatchers.IO) {
        val trimmedKey = groqApiKey.trim()
        require(trimmedKey.isNotBlank()) { "Groq API Key ဖြည့်သွင်းပေးပါ။" }
        if (segments.isEmpty()) return@withContext emptyList()

        // PART 1: Verify available models from /models before chat completions
        val candidateModels = runCatching {
            fetchGroqAvailableModels(trimmedKey).orderedCandidates
        }.getOrElse { err ->
            if (err is ApiHttpException && err.statusCode in listOf(401, 402, 403)) {
                throw err
            }
            AiApiConfig.GROQ_CHAT_MODELS_PRIORITY
        }

        val effectiveBatchSize = batchSize.coerceIn(1, 30)
        val translatedMap = mutableMapOf<Int, TranslatedLineData>() // global seg.index -> TranslatedLineData
        val fullStoryDigest = buildStoryOverviewDigest(segments)
        var discoveredStoryContext: String? = null

        val systemPrompt = buildBurmeseTranslationSystemPrompt()

        for (start in segments.indices step effectiveBatchSize) {
            val end = minOf(start + effectiveBatchSize, segments.size)
            val batch = segments.subList(start, end)
            val respContent = requestBatchTranslation(
                trimmedKey = trimmedKey,
                candidateModels = candidateModels,
                systemPrompt = systemPrompt,
                batch = batch,
                allSegments = segments,
                startPos = start,
                endPos = end,
                fullStoryDigest = if (segments.size > effectiveBatchSize && start == 0) fullStoryDigest else "",
                discoveredStoryContext = discoveredStoryContext,
                translatedMap = translatedMap,
                isRetry = false
            )

            if (discoveredStoryContext.isNullOrBlank()) {
                discoveredStoryContext = extractStoryContextSummary(respContent)
            }

            val repairedItems = parseAndRepairTranslationJson(respContent)
            mergeBatchTranslations(batch, repairedItems, translatedMap)
        }

        // Targeted recovery pass: catch any missing tail indices or untranslated English lines
        repeat(2) {
            val pending = segments.filter { seg ->
                val resolved = translatedMap[seg.index]
                resolved == null || isUntranslatedEnglishLeak(seg.originalText, resolved.burmese)
            }
            if (pending.isEmpty()) return@repeat

            val retryBatchSize = 10
            for (rStart in pending.indices step retryBatchSize) {
                val rEnd = minOf(rStart + retryBatchSize, pending.size)
                val retryBatch = pending.subList(rStart, rEnd)
                val retryContent = runCatching {
                    requestBatchTranslation(
                        trimmedKey = trimmedKey,
                        candidateModels = candidateModels,
                        systemPrompt = systemPrompt,
                        batch = retryBatch,
                        allSegments = segments,
                        startPos = 0,
                        endPos = 0,
                        fullStoryDigest = fullStoryDigest,
                        discoveredStoryContext = discoveredStoryContext,
                        translatedMap = translatedMap,
                        isRetry = true
                    )
                }.getOrNull() ?: continue

                val retryItems = runCatching { parseAndRepairTranslationJson(retryContent) }.getOrNull().orEmpty()
                mergeBatchTranslations(retryBatch, retryItems, translatedMap)
            }
        }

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
                val inferred = inferEmotionFallback(seg.originalText, seg.originalText)
                seg.copy(
                    burmeseText = seg.originalText,
                    emotion = inferred,
                    emotionalIntensity = 0.65f,
                    ttsProsodyText = seg.originalText
                )
            }
        }
    }

    private suspend fun requestBatchTranslation(
        trimmedKey: String,
        candidateModels: List<String>,
        systemPrompt: String,
        batch: List<TimedSegment>,
        allSegments: List<TimedSegment>,
        startPos: Int,
        endPos: Int,
        fullStoryDigest: String,
        discoveredStoryContext: String?,
        translatedMap: Map<Int, TranslatedLineData>,
        isRetry: Boolean
    ): String {
        val userPrompt = buildTranslationBatchUserPrompt(
            batch = batch,
            allSegments = allSegments,
            startPos = startPos,
            endPos = endPos,
            fullStoryDigest = fullStoryDigest,
            discoveredStoryContext = discoveredStoryContext,
            translatedMap = translatedMap,
            isRetry = isRetry
        )

        val respJson = executeGroqChatWithFallback(
            apiKey = trimmedKey,
            candidateModels = candidateModels,
            systemPrompt = systemPrompt,
            userPrompt = userPrompt
        )

        return respJson
            .optJSONArray("choices")
            ?.optJSONObject(0)
            ?.optJSONObject("message")
            ?.optString("content")
            ?.trim()
            .orEmpty()
    }

    internal fun buildBurmeseTranslationSystemPrompt(): String = """
        You are an award-winning Burmese movie-dubbing scriptwriter, drama dramaturge, and vocal director for NT Recap.
        Before translating a single word, feel the FULL story's human heartache, tension, pride, tenderness, betrayal, urgency, and life moments so EVERY Burmese line sounds like a real human living through that scene — NEVER flat, robotic, or textbook-translated.

        Follow ALL 16 strict emotional, story-context, linguistic, and timing rules:
        1. DEEP HUMAN LIFE EMOTION & SUBTEXT (လူ့ဘဝစိတ်ခံစားချက်နှင့် ဇာတ်လမ်းရသ): Feel what the character truly feels beneath the words — wounded dignity, quiet devotion, stinging sarcasm, breathless pleading, panic, heartbreak, remorse, or cold command. Express it with living Burmese emotional nuance and particles:
           - Pain, betrayal & dignity: "ကျွန်တော့် ဂုဏ်သိက္ခာကို ထိန်းသိမ်းဖို့...", "အဲဒါကပဲ ခင်ဗျားရဲ့ အသနားစရာ အကောင်းဆုံး အချက်ပဲ", "ရက်စက်လိုက်တာဗျာ"
           - Quiet love & loyalty: "သူတို့ ရယ်ချင်ရင် ရယ်ပါစေ… ကျွန်မ ခင်ပွန်းရဲ့ မေတ္တာပဲ လိုအပ်ပါတယ်", "စိတ်မပူပါနဲ့နော်"
           - Desperate pleading & repetition: "နေပါဦး… နေပါဦး ကျွန်တော့်ကို ရှင်းပြခွင့်ပေးပါ", "တောင်းပန်ပါတယ်ဗျာ"
           - Sharp command & confrontation: "အခုချက်ချင်း ထွက်သွားစမ်း", "မင်း ရူးနေလား?"
           Use heartfelt human particles naturally (ပါပဲ၊ လေ၊ နော်၊ မိတယ်၊ စမ်း၊ ပေါ့၊ တော့၊ ရဲ့၊ ဗျာ၊ ရှင့်).
        2. FULL STORY & SCENE UNDERSTANDING (ဇာတ်လမ်းအခြေအနေနှင့် အချိန်အခါ): Understand the exact setting, stakes, and what happens at each timestamp. Match emotional shifts as the scene turns from calm to shock or heartbreak.
        3. PLOT & EVENT ACCURACY (ဖြစ်ရပ်နှင့် သဘောသဘာဝ): Resolve pronouns, sarcasm, foreshadowing, and figurative lines from the full plot arc.
        4. CHARACTER RELATIONSHIPS & REGISTER (နာမ် / နာမ်စား / အခေါ်အဝေါ်): Keep pronouns consistent across the entire video:
           - Male buddies / "bro" / close friends: ငါ/မင်း/ဟေ့ကောင်/သူငယ်ချင်း/ညီလေး/အစ်ကို — NEVER romantic "မောင်" between male buddies!
           - Husband/wife, lovers, family: ခင်ပွန်း/ဇနီး/မောင်/အစ်ကို/ညီမလေး/အမေ/အဖေ matching genuine family intimacy.
           - Boss / strangers / rivals / workplace: ကျွန်တော်/ကျွန်မ/ခင်ဗျား/ရှင်/ဆရာ/သူဌေး.
           Keep character names & nicknames consistent in "character_glossary".
        5. VOICE-ACTOR CADENCE & PROSODY PUNCTUATION (အသံအနိမ့်အမြင့် အတက်အကျ ပေါ်လွင်စေရန်):
           - In "burmese" (for clean subtitles), write vivid natural Burmese with clean punctuation (။ ? ! ၊).
           - In "tts_text" (for expressive TTS voice acting), shape natural breath pauses (၊), emotional hesitation (...), rising questions (?), and sharp emphasis (!) so the voice rises and falls naturally instead of rushing flatly.
        6. PER-LINE EMOTION & INTENSITY METADATA: For EVERY line, tag "emotion" using ONE of:
           "commanding", "sad", "pleading", "warm", "sarcastic", "urgent", "shocked", "question", "quiet_resolve", "neutral"
           and "intensity" from 0.35 (soft/quiet) to 1.0 (peak drama/confrontation).
        7. MYANMAR ORTHOGRAPHY (ဗျည်း၊ သရ၊ အသတ်၊ သတ်ပုံ): Spell every Burmese word strictly in standard Myanmar Unicode (zero typos like "ပြန်လေလည်" -> write "ပြန်လည်ပတ်").
        8. SPOKEN GRAMMAR & SYNTAX (သဒ္ဒါ): Use crisp spoken Burmese SOV grammar. NEVER use stiff bookish endings (forbidden: သည်။ ၏။ ၌။ ၍။).
        9. CONJUNCTIONS & COHESIVE FLOW (စကားဆက်): Link neighboring lines smoothly (ဒါပေမဲ့၊ ပြီးတော့၊ ဒါကြောင့်၊ အဲဒီနောက်၊ ဆိုတော့၊ တကယ်တော့).
        10. IDIOMATIC VOCABULARY (ဝေါဟာရ): Translate idioms by real meaning — NEVER literal calques:
            - "Are you crazy?" -> "ရူးနေလား?"
            - "personal chef" -> "ကိုယ်ပိုင်စားဖိုမှူး"
            - "chocolate pool" -> "ချောကလက်ရေကူးကန်"
            - "carrying a baby / pregnant" -> "ကိုယ်ဝန်ဆောင်တာ"
        11. CRITICAL INDEX RULE: Copy the EXACT integer "index" from each input object into your output (NEVER renumber from 0 on later batches!) and output ALL items 1-to-1.
        12. 100% MYANMAR SCRIPT: Translate EVERY line into spoken Burmese script — NEVER leave English sentences untranslated.
        13. Respect exact start_ms/end_ms scene timing; NEVER merge or split indices. Keep phrasing speakable within "seconds".
        14. NEVER include speaker labels (e.g. "Speaker A:", "Bob:") inside "burmese" or "tts_text".
        15. Infer character "speaker_gender" ("female", "male", or "neutral") in JSON metadata ONLY.
        16. Return ONLY valid JSON matching this schema (no markdown fences, no commentary):
        {
          "story_context": {
            "setting_and_time": "...",
            "genre_and_mood": "...",
            "emotional_arc": "...",
            "plot_and_relationships": "...",
            "character_glossary": "...",
            "burmese_tone_register": "..."
          },
          "translations": [
            {
              "index": <exact input index>,
              "speaker_gender": "male",
              "emotion": "pleading",
              "intensity": 0.85,
              "burmese": "...",
              "tts_text": "..."
            }
          ]
        }
    """.trimIndent()

    internal fun buildTranslationBatchUserPrompt(
        batch: List<TimedSegment>,
        allSegments: List<TimedSegment>,
        startPos: Int,
        endPos: Int,
        fullStoryDigest: String,
        discoveredStoryContext: String?,
        translatedMap: Map<Int, TranslatedLineData>,
        isRetry: Boolean
    ): String {
        val inputArray = JSONArray()
        for (seg in batch) {
            inputArray.put(
                JSONObject().apply {
                    put("index", seg.index)
                    put("speaker", seg.speaker)
                    put("start_ms", seg.startMs)
                    put("end_ms", seg.endMs)
                    put("seconds", String.format("%.2f", seg.durationMs / 1000.0))
                    put("text", seg.originalText)
                }
            )
        }

        val prevTail = if (!isRetry && startPos > 0) {
            allSegments.subList((startPos - 3).coerceAtLeast(0), startPos).mapNotNull { prev ->
                val prevData = translatedMap[prev.index] ?: return@mapNotNull null
                JSONObject().apply {
                    put("index", prev.index)
                    put("speaker", prev.speaker)
                    put("emotion", prevData.emotion.tag)
                    put("original", prev.originalText)
                    put("burmese", prevData.burmese)
                }
            }
        } else emptyList()

        val upcomingTail = if (!isRetry && endPos in 1 until allSegments.size) {
            allSegments.subList(endPos, minOf(endPos + 2, allSegments.size)).map { nxt ->
                JSONObject().apply {
                    put("index", nxt.index)
                    put("text", nxt.originalText)
                }
            }
        } else emptyList()

        return buildString {
            if (isRetry) {
                append("RECOVERY PASS: These specific indices were missing or left in English. Translate EVERY SINGLE ONE below into natural spoken Myanmar script and preserve their EXACT original \"index\" values (${batch.joinToString(",") { it.index.toString() }}).\n")
            } else {
                append("Translate batch indices ${batch.first().index}..${batch.last().index} into vivid, context-accurate everyday spoken Burmese that matches the original story's setting, mood, and events. Preserve each exact \"index\" integer (${batch.first().index}..${batch.last().index}).\n")
            }
            if (fullStoryDigest.isNotBlank()) {
                append("\nFULL STORY OVERVIEW (for complete plot, climax, and tone context):\n")
                append(fullStoryDigest)
                append("\n")
            }
            if (!discoveredStoryContext.isNullOrBlank()) {
                append("\nESTABLISHED STORY CONTEXT (maintain consistency):\n")
                append(discoveredStoryContext)
                append("\n")
            }
            if (prevTail.isNotEmpty()) {
                append("\nRECENT PREVIOUS LINES ALREADY TRANSLATED (preserve pronouns, tone, and conjunction flow):\n")
                append(JSONArray(prevTail).toString())
                append("\n")
            }
            if (upcomingTail.isNotEmpty()) {
                append("\nUPCOMING NEXT LINES (for smooth transition & foreshadowing awareness — DO NOT include these indices in output):\n")
                append(JSONArray(upcomingTail).toString())
                append("\n")
            }
            append("\nLINES TO TRANSLATE NOW:\n")
            append(inputArray.toString())
        }
    }

    internal data class TranslatedLineData(
        val burmese: String,
        val speakerGender: String,
        val emotion: VoiceEmotion,
        val intensity: Float,
        val ttsText: String
    )

    internal fun mergeBatchTranslations(
        batch: List<TimedSegment>,
        repairedItems: List<ParsedTranslationItem>,
        translatedMap: MutableMap<Int, TranslatedLineData>
    ) {
        if (batch.isEmpty() || repairedItems.isEmpty()) return
        val batchByIndex = batch.associateBy { it.index }
        val hasDirectMatch = repairedItems.any { it.index in batchByIndex }

        fun storeResolved(targetSeg: TimedSegment, item: ParsedTranslationItem) {
            val cleanText = normalizeBurmeseScript(stripSpeakerPrefix(item.burmese))
            if (cleanText.isEmpty()) return
            val resolvedEmotion = if (item.emotion != VoiceEmotion.NEUTRAL) {
                item.emotion
            } else {
                inferEmotionFallback(targetSeg.originalText, cleanText)
            }
            val resolvedIntensity = item.intensity.coerceIn(0.35f, 1.0f)
            val cleanedProvidedTts = stripSpeakerPrefix(item.ttsText)
                .replace(Regex("\\s+"), " ")
                .trim()
            val expressiveTts = buildExpressiveTtsText(
                burmeseText = cleanedProvidedTts.ifBlank { cleanText },
                emotion = resolvedEmotion,
                intensity = resolvedIntensity,
                originalText = targetSeg.originalText
            )
            translatedMap[targetSeg.index] = TranslatedLineData(
                burmese = cleanText,
                speakerGender = item.speakerGender,
                emotion = resolvedEmotion,
                intensity = resolvedIntensity,
                ttsText = expressiveTts
            )
        }

        if (hasDirectMatch) {
            for (item in repairedItems) {
                val targetSeg = batchByIndex[item.index] ?: continue
                storeResolved(targetSeg, item)
            }
            return
        }

        // LLM renumbered batch items relative to 0 (or 1-based) instead of global indices:
        // remap safely onto batch[relIdx].index without ever clobbering earlier batches!
        val allInZeroBasedRange = repairedItems.all { it.index in batch.indices }
        if (allInZeroBasedRange) {
            for (item in repairedItems) {
                storeResolved(batch[item.index], item)
            }
            return
        }

        // Fallback sequential positional alignment when LLM returned exact count with shifted indices
        if (repairedItems.size == batch.size) {
            for (i in batch.indices) {
                storeResolved(batch[i], repairedItems[i])
            }
        }
    }

    internal fun inferEmotionFallback(originalText: String, burmeseText: String): VoiceEmotion {
        val orig = originalText.trim()
        val bur = burmeseText.trim()
        val origLower = orig.lowercase()
        return when {
            orig.endsWith("?") || bur.endsWith("?") ||
                bur.endsWith("လား။") || bur.endsWith("လဲ။") ||
                bur.contains("လား?") || bur.contains("လဲ?") -> VoiceEmotion.QUESTION

            origLower.contains("wait") || origLower.contains("please") || origLower.contains("forgive") ||
                origLower.contains("sorry") || origLower.contains("beg") ||
                bur.contains("နေပါဦး") || bur.contains("တောင်းပန်") || bur.contains("ခွင့်လွှတ်") ||
                bur.contains("သနား") || bur.contains("ကယ်") -> VoiceEmotion.PLEADING

            origLower.contains("love") || origLower.contains("husband") || origLower.contains("wife") ||
                origLower.contains("don't worry") || origLower.contains("wipe") ||
                bur.contains("မေတ္တာ") || bur.contains("ချစ်") || bur.contains("ခင်ပွန်း") ||
                bur.contains("စိတ်မပူ") || bur.contains("ဂရုစိုက်") -> VoiceEmotion.WARM

            origLower.contains("pathetic") || origLower.contains("bank account") || origLower.contains("joke") ||
                origLower.contains("really?") || bur.contains("သနားစရာ") || bur.contains("ဟုတ်လို့လား") ||
                bur.contains("ရယ်စရာ") -> VoiceEmotion.SARCASTIC

            origLower.contains("cry") || origLower.contains("tears") || origLower.contains("miss") ||
                origLower.contains("regret") || origLower.contains("broke") || origLower.contains("pain") ||
                bur.contains("ဝမ်းနည်း") || bur.contains("ငို") || bur.contains("မျက်ရည်") ||
                bur.contains("နောင်တ") || bur.contains("နာကျင်") -> VoiceEmotion.SAD

            origLower.contains("hurry") || origLower.contains("run") || origLower.contains("quick") ||
                origLower.contains("now!") || origLower.contains("stop!") ||
                bur.contains("မြန်မြန်") || bur.contains("အခုချက်ချင်း") || bur.contains("ပြေး") -> VoiceEmotion.URGENT

            origLower.contains("take off") || origLower.contains("get out") || origLower.contains("shut up") ||
                origLower.contains("listen") || bur.endsWith("စမ်း။") || bur.endsWith("စမ်း!") ||
                bur.contains("ချွတ်လိုက်စမ်း") || bur.contains("ထွက်သွား") -> VoiceEmotion.COMMANDING

            origLower.contains("what?!") || origLower.contains("no way") || origLower.contains("impossible") ||
                orig.endsWith("!") || bur.endsWith("!") || bur.contains("ဟင်") ||
                bur.contains("မဖြစ်နိုင်") -> VoiceEmotion.SHOCKED

            bur.contains("ဂုဏ်သိက္ခာ") || bur.contains("ဆုံးဖြတ်") || bur.contains("ဘယ်တော့မှ") ->
                VoiceEmotion.QUIET_RESOLVE

            else -> VoiceEmotion.NEUTRAL
        }
    }

    /**
     * Shapes punctuation and natural breath pauses on the text sent to Nara Mini V1 TTS
     * so the synthesizer produces rising questions, emphatic attacks, and heartfelt pauses,
     * while leaving the on-screen subtitle [TimedSegment.burmeseText] clean and readable.
     */
    internal fun buildExpressiveTtsText(
        burmeseText: String,
        emotion: VoiceEmotion,
        intensity: Float,
        originalText: String = ""
    ): String {
        var s = burmeseText.trim()
        if (s.isEmpty()) return s

        // Normalize ellipsis into clean breath pauses for TTS
        s = s.replace("…", "... ")
            .replace(Regex("\\.{3,}"), "... ")
            .replace(Regex("\\s+"), " ")
            .trim()

        // Ensure spoken connectors breathe softly with Myanmar comma (၊) inside longer lines
        if (!s.contains("၊") && !s.contains("...") && s.length > 26) {
            val clauseConnectors = listOf(" ဒါပေမဲ့ ", " ဒါကြောင့် ", " ပြီးတော့ ", " ဆိုတော့ ", " တကယ်တော့ ", " အဲဒါကြောင့် ")
            for (conn in clauseConnectors) {
                if (s.contains(conn)) {
                    s = s.replaceFirst(conn, "၊$conn")
                    break
                }
            }
        }

        when (emotion) {
            VoiceEmotion.QUESTION -> {
                if (s.endsWith("။")) s = s.dropLast(1) + "?"
                else if (!s.endsWith("?") && !s.endsWith("!")) s += "?"
            }
            VoiceEmotion.COMMANDING, VoiceEmotion.URGENT, VoiceEmotion.SHOCKED -> {
                if (intensity >= 0.6f && s.endsWith("။")) {
                    s = s.dropLast(1) + "!"
                }
            }
            VoiceEmotion.PLEADING, VoiceEmotion.SAD, VoiceEmotion.QUIET_RESOLVE -> {
                // Soft emotional hesitation after opening pleas/interjections
                val softOpeners = listOf("နေပါဦး ", "တောင်းပန်ပါတယ် ", "တကယ်တော့ ", "ဒါပေမဲ့ ", "ဝမ်းနည်းပါတယ် ")
                for (opener in softOpeners) {
                    if (s.startsWith(opener) && !s.startsWith("${opener.trim()}...")) {
                        s = "${opener.trim()}... ${s.removePrefix(opener).trimStart()}"
                        break
                    }
                }
                if (emotion == VoiceEmotion.SAD && s.endsWith("။") && intensity >= 0.72f) {
                    s = s.dropLast(1) + "..."
                }
            }
            VoiceEmotion.SARCASTIC -> {
                if (originalText.trim().endsWith("?") && s.endsWith("။")) {
                    s = s.dropLast(1) + "?"
                } else if (s.endsWith("။") && intensity >= 0.75f) {
                    s = s.dropLast(1) + "!"
                }
            }
            VoiceEmotion.WARM, VoiceEmotion.NEUTRAL -> {
                if ((originalText.trim().endsWith("?") || s.endsWith("လား။") || s.endsWith("လဲ။")) && s.endsWith("။")) {
                    s = s.dropLast(1) + "?"
                }
            }
        }

        return s.replace(Regex("\\s+"), " ").trim()
    }

    internal fun isUntranslatedEnglishLeak(originalText: String, candidateBurmese: String): Boolean {
        val clean = candidateBurmese.trim()
        if (clean.isEmpty()) return true
        val hasMyanmarScript = clean.any { it in '\u1000'..'\u109F' }
        if (hasMyanmarScript) return false
        val asciiWords = Regex("[A-Za-z]{2,}").findAll(originalText).count()
        return asciiWords >= 1
    }

    internal fun buildStoryOverviewDigest(segments: List<TimedSegment>, maxChars: Int = 2600): String {
        if (segments.isEmpty()) return ""
        val sb = StringBuilder()
        for (seg in segments) {
            val line = "[${seg.index}|${seg.speaker}] ${seg.originalText.trim()}\n"
            if (sb.length + line.length > maxChars) {
                val tailNote = "...(${segments.size - seg.index} lines remaining; final line [${segments.last().index}]: ${segments.last().originalText.take(120)})"
                if (sb.length + tailNote.length <= maxChars + 180) sb.append(tailNote)
                break
            }
            sb.append(line)
        }
        return sb.toString().trim()
    }

    internal fun extractStoryContextSummary(rawContent: String): String? {
        val cleaned = rawContent.trim()
            .replace(Regex("^```(?:json)?\\s*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s*```$"), "")
            .replace(Regex(",\\s*([}\\]])"), "$1")
            .trim()
        val objSlice = extractBracketSlice(cleaned, '{', '}') ?: return null
        val obj = runCatching { JSONObject(objSlice) }.getOrNull() ?: return null
        val ctxObj = obj.optJSONObject("story_context") ?: return null
        return ctxObj.toString().takeIf { it.length > 4 }
    }

    internal fun normalizeBurmeseScript(text: String): String {
        var s = text
            .replace(Regex("\\s+"), " ")
            .replace(Regex("\\s*([။၊])\\s*"), "$1 ")
            .replace(Regex("[။]{2,}"), "။")
            .replace(Regex("[၊]{2,}"), "၊")
            .replace("ကိုယ်ဝန်ထမ်း", "ကိုယ်ဝန်ဆောင်")
            .replace("ပြန်လေလည်ပတ်", "ပြန်လည်ပတ်")
            .replace("ပုဂ္ဂိုလ်ရေးကျွမ်းလျင်", "ကိုယ်ပိုင်စားဖိုမှူး")
            .replace("လေယာဉ်ကန်", "ရေကူးကန်")
            .trim()
        // Guard against accidental verbatim sentence doubling inside a single segment
        val sentences = s.split("။").map { it.trim() }.filter { it.isNotEmpty() }
        if (sentences.size >= 2) {
            val deduped = mutableListOf<String>()
            for (part in sentences) {
                if (deduped.lastOrNull() != part) deduped += part
            }
            s = deduped.joinToString("။ ") + if (s.endsWith("။")) "။" else ""
        }
        return s.trim()
    }

    suspend fun generateStoryThumbnailAndHashtags(
        segments: List<TimedSegment>,
        videoDurationMs: Long,
        groqApiKey: String
    ): StoryMarketingResult = withContext(Dispatchers.IO) {
        val trimmedKey = groqApiKey.trim()
        val fallbackSceneMs = computeFallbackSceneMs(segments, videoDurationMs)
        val fallbackCaption = buildFallbackCaption(segments)
        val fallbackTags = "#NTRecap #MyanmarMovieRecap #MovieRecap #TikTokMyanmar #မြန်မာဇာတ်ကား #ဇာတ်လမ်းအကျဉ်း #fyp #foryou"

        if (trimmedKey.isBlank() || segments.isEmpty()) {
            return@withContext StoryMarketingResult(fallbackSceneMs, fallbackCaption, fallbackTags)
        }

        val candidateModels = runCatching {
            fetchGroqAvailableModels(trimmedKey).orderedCandidates
        }.getOrElse { AiApiConfig.GROQ_CHAT_MODELS_PRIORITY }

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

        val systemPrompt = """
            You are a viral Myanmar Movie/Video Recap TikTok creator for NT Recap.
            Read the entire timed story transcript to understand the plot, climax, and emotional hook.
            Return ONLY valid JSON matching this schema (no markdown fences, no extra text):
            {
              "best_scene_ms": 12500,
              "thumbnail_caption": "Short punchy Burmese hook (5 to 12 words, spoken Myanmar, exciting cliffhanger)",
              "tiktok_hashtags": "#NTRecap #မြန်မာဇာတ်ကား #MovieRecap ... (8 to 12 relevant Burmese + English TikTok hashtags separated by spaces)"
            }
            Rules:
            - best_scene_ms MUST be a millisecond integer between 500 and ${(videoDurationMs - 500L).coerceAtLeast(1000L)} matching a dramatic turning point.
            - thumbnail_caption MUST be natural spoken Burmese summarizing the main hook without spoilers.
            - tiktok_hashtags MUST fit the actual story genre and mood, all starting with '#'.
        """.trimIndent()

        val userPrompt = "Video duration: ${videoDurationMs}ms\nTimed story lines:\n$transcriptSummary"

        return@withContext runCatching {
            val respJson = executeGroqChatWithFallback(
                apiKey = trimmedKey,
                candidateModels = candidateModels,
                systemPrompt = systemPrompt,
                userPrompt = userPrompt
            )
            val content = respJson
                .optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                ?.trim()
                .orEmpty()
            parseStoryMarketingJson(content, videoDurationMs, segments)
        }.getOrElse {
            StoryMarketingResult(fallbackSceneMs, fallbackCaption, fallbackTags)
        }
    }

    internal fun parseStoryMarketingJson(
        rawContent: String,
        videoDurationMs: Long,
        segments: List<TimedSegment>
    ): StoryMarketingResult {
        val cleaned = rawContent.trim()
            .replace(Regex("^```(?:json)?\\s*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s*```$"), "")
            .replace(Regex(",\\s*([}\\]])"), "$1")
            .trim()
        val objSlice = extractBracketSlice(cleaned, '{', '}') ?: cleaned
        val obj = JSONObject(objSlice)

        val minMs = 400L.coerceAtMost(videoDurationMs / 2)
        val maxMs = (videoDurationMs - 400L).coerceAtLeast(minMs)
        val parsedSceneMs = obj.optLong("best_scene_ms", computeFallbackSceneMs(segments, videoDurationMs))
            .coerceIn(minMs, maxMs)

        val caption = obj.optString("thumbnail_caption", "").trim()
            .ifBlank { buildFallbackCaption(segments) }

        val tagsVal = obj.opt("tiktok_hashtags")
        val rawTags = if (tagsVal is JSONArray) {
            (0 until tagsVal.length()).mapNotNull { tagsVal.optString(it).trim().takeIf(String::isNotEmpty) }.joinToString(" ")
        } else {
            obj.optString("tiktok_hashtags", "").trim()
        }
        val normalizedTags = rawTags
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .map { if (it.startsWith("#")) it else "#$it" }
            .distinct()
            .joinToString(" ")
            .ifBlank { "#NTRecap #MyanmarMovieRecap #MovieRecap #မြန်မာဇာတ်ကား #fyp" }

        return StoryMarketingResult(
            bestSceneMs = parsedSceneMs,
            thumbnailCaption = caption,
            hashtags = normalizedTags
        )
    }

    internal fun computeFallbackSceneMs(segments: List<TimedSegment>, videoDurationMs: Long): Long {
        if (segments.isEmpty()) return (videoDurationMs * 0.42f).toLong().coerceAtLeast(500L)
        val midSeg = segments[(segments.size * 2) / 5]
        return ((midSeg.startMs + midSeg.endMs) / 2L).coerceIn(400L, (videoDurationMs - 400L).coerceAtLeast(400L))
    }

    internal fun buildFallbackCaption(segments: List<TimedSegment>): String {
        val sample = segments.firstOrNull { it.burmeseText.isNotBlank() }?.burmeseText?.trim().orEmpty()
        return if (sample.isNotEmpty()) sample.take(48) else "မထင်မှတ်ထားတဲ့ ဇာတ်သိမ်း"
    }

    private suspend fun executeGroqChatWithFallback(
        apiKey: String,
        candidateModels: List<String>,
        systemPrompt: String,
        userPrompt: String
    ): JSONObject {
        val modelsToTry = candidateModels.ifEmpty { AiApiConfig.GROQ_CHAT_MODELS_PRIORITY }
        var lastError: Throwable? = null

        for ((idx, modelId) in modelsToTry.withIndex()) {
            val body = JSONObject().apply {
                put("model", modelId)
                put("temperature", 0.2)
                put("max_completion_tokens", 4096)
                put("response_format", JSONObject().put("type", "json_object"))
                put(
                    "messages",
                    JSONArray()
                        .put(JSONObject().put("role", "system").put("content", systemPrompt))
                        .put(JSONObject().put("role", "user").put("content", userPrompt))
                )
            }

            val req = Request.Builder()
                .url("$cleanGroqBaseUrl${AiApiConfig.GROQ_CHAT_COMPLETIONS_ENDPOINT}")
                .addHeader("Authorization", "Bearer $apiKey")
                .post(body.toString().toRequestBody("application/json".toMediaType()))
                .build()

            try {
                return executeJsonWithRetry(req, provider = "Groq", label = "Groq Translation ($modelId)")
            } catch (e: ApiHttpException) {
                lastError = e
                // Automatic fallback on HTTP 404 or model_not_found/decommissioned
                if (e.isModelNotFound && idx < modelsToTry.lastIndex) {
                    continue
                }
                throw e
            }
        }

        throw (lastError ?: IOException("Groq Translation failed for all configured models ($modelsToTry)."))
    }

    internal data class ParsedTranslationItem(
        val index: Int,
        val burmese: String,
        val speakerGender: String,
        val emotion: VoiceEmotion = VoiceEmotion.NEUTRAL,
        val intensity: Float = 0.65f,
        val ttsText: String = ""
    )

    /**
     * PART 2: Safe JSON Repair for Groq JSON output:
     * - Strips markdown code fences (```json ... ```)
     * - Extracts outermost JSON object or array
     * - Repairs trailing commas or clipped array tail if partially truncated
     * - Fails explicitly with IOException if JSON cannot be salvaged cleanly
     */
    internal fun parseAndRepairTranslationJson(rawContent: String): List<ParsedTranslationItem> {
        var cleaned = rawContent.trim()
        if (cleaned.isEmpty()) {
            throw IOException("Groq မှ ဘာသာပြန် JSON စာသား ဗလာဖြစ်နေပါသည်။")
        }

        // Strip markdown fences like ```json ... ```
        cleaned = cleaned
            .replace(Regex("^```(?:json)?\\s*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s*```$"), "")
            .trim()

        // Remove trailing commas before } or ]
        cleaned = cleaned.replace(Regex(",\\s*([}\\]])"), "$1")

        // Try direct JSONObject parse, or extract {...} slice
        val objCandidate = extractBracketSlice(cleaned, '{', '}')
        if (objCandidate != null) {
            runCatching { JSONObject(objCandidate) }.getOrNull()?.let { obj ->
                val arr = obj.optJSONArray("translations")
                    ?: obj.optJSONArray("items")
                    ?: obj.optJSONArray("data")
                if (arr != null && arr.length() > 0) {
                    return extractItemsFromArray(arr)
                }
            }
        }

        // Try top-level array parse or extract [...] slice
        val arrCandidate = extractBracketSlice(cleaned, '[', ']')
        if (arrCandidate != null) {
            runCatching { JSONArray(arrCandidate) }.getOrNull()?.let { arr ->
                val items = extractItemsFromArray(arr)
                if (items.isNotEmpty()) return items
            }
        }

        // Attempt tail salvage for truncated JSON array containing complete item objects
        val salvaged = salvageItemObjects(cleaned)
        if (salvaged.isNotEmpty()) {
            return salvaged
        }

        throw IOException("Groq ဘာသာပြန် JSON Format ကို ပြုပြင်ဖတ်ရှု၍မရပါ။")
    }

    private fun extractBracketSlice(text: String, openChar: Char, closeChar: Char): String? {
        val start = text.indexOf(openChar)
        val end = text.lastIndexOf(closeChar)
        return if (start >= 0 && end > start) text.substring(start, end + 1) else null
    }

    private fun extractItemsFromArray(arr: JSONArray): List<ParsedTranslationItem> {
        val out = mutableListOf<ParsedTranslationItem>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val idx = item.optInt("index", -1)
            val burmese = item.optString("burmese").trim()
            val gender = normalizeGender(item.optString("speaker_gender", "neutral"))
            val emotion = VoiceEmotion.fromRaw(item.optString("emotion", "neutral"))
            val intensity = item.optDouble("intensity", 0.65).toFloat().coerceIn(0.35f, 1.0f)
            val ttsText = item.optString("tts_text", "").trim()
            if (idx >= 0 && burmese.isNotEmpty()) {
                out += ParsedTranslationItem(
                    index = idx,
                    burmese = burmese,
                    speakerGender = gender,
                    emotion = emotion,
                    intensity = intensity,
                    ttsText = ttsText
                )
            }
        }
        return out
    }

    private fun salvageItemObjects(cleaned: String): List<ParsedTranslationItem> {
        val out = mutableListOf<ParsedTranslationItem>()
        val regex = Regex("\\{[^{}]*\"index\"\\s*:\\s*(\\d+)[^{}]*\\}")
        for (match in regex.findAll(cleaned)) {
            val obj = runCatching { JSONObject(match.value) }.getOrNull() ?: continue
            val idx = obj.optInt("index", -1)
            val burmese = obj.optString("burmese").trim()
            val gender = normalizeGender(obj.optString("speaker_gender", "neutral"))
            val emotion = VoiceEmotion.fromRaw(obj.optString("emotion", "neutral"))
            val intensity = obj.optDouble("intensity", 0.65).toFloat().coerceIn(0.35f, 1.0f)
            val ttsText = obj.optString("tts_text", "").trim()
            if (idx >= 0 && burmese.isNotEmpty()) {
                out += ParsedTranslationItem(
                    index = idx,
                    burmese = burmese,
                    speakerGender = gender,
                    emotion = emotion,
                    intensity = intensity,
                    ttsText = ttsText
                )
            }
        }
        return out
    }

    private fun normalizeGender(raw: String): String {
        return when (raw.trim().lowercase()) {
            "female", "f", "woman", "girl" -> "female"
            "male", "m", "man", "boy" -> "male"
            else -> "neutral"
        }
    }

    internal fun stripSpeakerPrefix(text: String): String {
        return text
            .trim()
            .replace(Regex("^\\[?(?:Speaker\\s*[A-Za-z0-9]+|Narrator|Male|Female)\\]?\\s*:\\s*", RegexOption.IGNORE_CASE), "")
            .trim()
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
        provider: String,
        label: String,
        maxRetries: Int = 3,
        onRetryWait: (String) -> Unit = {}
    ): JSONObject {
        var attempt = 0
        while (true) {
            var retryDelayMs: Long? = null
            var retryCode = 0

            client.newCall(request).execute().use { resp ->
                val raw = resp.body?.string() ?: ""
                if (resp.isSuccessful) {
                    return runCatching { JSONObject(raw) }.getOrElse {
                        throw IOException("$label returned invalid JSON.")
                    }
                }

                val isRetryable = resp.code == 429 || resp.code in 500..599
                if (isRetryable && attempt < maxRetries) {
                    val retryAfterSec = resp.header("Retry-After")?.trim()?.toLongOrNull()
                    retryDelayMs = if (retryAfterSec != null && retryAfterSec > 0) {
                        (retryAfterSec * 1000L).coerceIn(1000L, 25_000L)
                    } else {
                        ((attempt + 1) * 3000L).coerceAtMost(15_000L)
                    }
                    retryCode = resp.code
                } else {
                    throw buildClassifiedHttpException(
                        provider = provider,
                        label = label,
                        statusCode = resp.code,
                        rawBody = raw
                    )
                }
            }

            if (retryDelayMs != null) {
                attempt++
                val sec = (retryDelayMs / 1000L).coerceAtLeast(1L)
                val friendlyWaitReason = if (retryCode == 429) {
                    "လက်ရှိတွင် AI Server အသုံးပြုသူများပြားနေ၍ အလှည့်ကျ စောင့်ဆိုင်းပေးနေပါသည် — ${sec}s အတွင်း အလိုအလျောက် ဆက်လက်လုပ်ဆောင်ပါမည် ($attempt/$maxRetries)..."
                } else {
                    "AI Server ခေတ္တပြန်လည်ချိတ်ဆက်နေပါသည် — ${sec}s အတွင်း အလိုအလျောက် ပြန်စမ်းပေးပါမည် ($attempt/$maxRetries)..."
                }
                onRetryWait(friendlyWaitReason)
                delay(retryDelayMs)
            }
        }
    }

    internal fun buildClassifiedHttpException(
        provider: String,
        label: String,
        statusCode: Int,
        rawBody: String
    ): ApiHttpException {
        val snippet = rawBody.take(220).replace(Regex("\\s+"), " ").trim()
        val reason = when (statusCode) {
            401 -> "$provider API Key မှားယွင်းနေပါသည် (HTTP 401 Unauthorized)"
            402 -> "$provider Free Credit / Quota ကုန်ဆုံးနေပါသည် (HTTP 402 — Paid Upgrade မလုပ်ပါ)"
            403 -> "$provider ဝင်ရောက်ခွင့် ပိတ်ပင်ခံရပါသည် (HTTP 403 Forbidden)"
            404 -> "$label Model သို့မဟုတ် Endpoint မတွေ့ရှိပါ (HTTP 404 Not Found)"
            429 -> "$provider Rate Limit ကျော်လွန်နေပါသည် (HTTP 429 Too Many Requests)"
            in 500..599 -> "$provider Server ယာယီမအားလပ်ပါ (HTTP $statusCode)"
            else -> "$label Error (HTTP $statusCode)"
        }
        val fullMsg = if (snippet.isNotEmpty()) "$reason: $snippet" else reason
        return ApiHttpException(
            statusCode = statusCode,
            provider = provider,
            responseBody = rawBody,
            message = fullMsg
        )
    }
}
