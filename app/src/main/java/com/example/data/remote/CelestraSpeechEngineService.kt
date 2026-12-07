package com.example.data.remote

import com.example.BuildConfig
import com.example.util.CelestraPersonalityEngine
import com.example.util.LanguageCapabilityEntry
import com.example.util.NativePronunciationPlan
import com.example.util.VoiceSettingsState
import com.example.voice.CELESTRA_VOICE
import com.example.voice.Delivery
import com.example.voice.Emotion
import com.example.voice.SpeechProviderRateLimitException
import com.example.voice.SpeechProviderTransientException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.Base64
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Custom rhythm profiles matching CELESTRA's local & specialized pronunciation rules:
 * - [NAIJA_SLOW_STRETCH] for Nigerian Pidgin, Yoruba, Igbo, Hausa, Urhobo, and Nigerian English
 * - [AMERICAN_FAST_MELT] for natural conversational English melt cadences
 * - [EXPRESSIVE_NATURAL] / [CALM_STEADY] for expressive or calm multilingual delivery
 */
enum class SpeechRhythmProfile(val wireId: String) {
    NAIJA_SLOW_STRETCH("naija_slow_stretch"),
    AMERICAN_FAST_MELT("american_fast_melt"),
    EXPRESSIVE_NATURAL("expressive_natural"),
    CALM_STEADY("calm_steady")
}

data class SpeechEngineRequest(
    val text: String,
    val voiceIdentity: String = CELESTRA_VOICE.identity,
    val languageCode: String = "auto",
    val languageName: String = "English",
    val bcp47Tag: String = "en-US",
    val dialectLabel: String? = null,
    val rhythmProfile: SpeechRhythmProfile = SpeechRhythmProfile.EXPRESSIVE_NATURAL,
    val emotion: Emotion = Emotion.HAPPY,
    val delivery: Delivery = Delivery.CONVERSATIONAL,
    val speed: Float = 1.0f,
    val expressiveness: Float = 0.72f,
    val laughter: Boolean = false,
    val laughterStyle: String? = null,
    val pronunciationHint: String? = null
)

data class SpeechEngineAudioResult(
    val audioBytes: ByteArray,
    val mimeType: String,
    val resolvedLanguage: String,
    val resolvedRhythm: String,
    val emotion: String,
    val replyText: String?,
    val durationMs: Long,
    val engineSource: String,
    val sttLatencyMs: Long? = null,
    val llmLatencyMs: Long? = null,
    val ttsLatencyMs: Long? = null
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SpeechEngineAudioResult) return false
        return audioBytes.contentEquals(other.audioBytes) &&
            mimeType == other.mimeType &&
            resolvedLanguage == other.resolvedLanguage &&
            resolvedRhythm == other.resolvedRhythm &&
            emotion == other.emotion &&
            replyText == other.replyText &&
            durationMs == other.durationMs &&
            engineSource == other.engineSource &&
            sttLatencyMs == other.sttLatencyMs &&
            llmLatencyMs == other.llmLatencyMs &&
            ttsLatencyMs == other.ttsLatencyMs
    }

    override fun hashCode(): Int {
        var result = audioBytes.contentHashCode()
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + resolvedLanguage.hashCode()
        result = 31 * result + resolvedRhythm.hashCode()
        result = 31 * result + emotion.hashCode()
        result = 31 * result + (replyText?.hashCode() ?: 0)
        result = 31 * result + durationMs.hashCode()
        result = 31 * result + engineSource.hashCode()
        result = 31 * result + (sttLatencyMs?.hashCode() ?: 0)
        result = 31 * result + (llmLatencyMs?.hashCode() ?: 0)
        result = 31 * result + (ttsLatencyMs?.hashCode() ?: 0)
        return result
    }
}

data class SpeechEngineStatus(
    val ready: Boolean,
    val engine: String,
    val mode: String,
    val identity: String,
    val memoryEntries: Int,
    val activeCalls: Int
)

data class VoiceEngineLatencyMetrics(
    val sttMs: Long? = null,
    val llmMs: Long? = null,
    val ttsMs: Long? = null,
    val totalMs: Long? = null,
    val engine: String = "celestra-speech-engine",
    val status: String = "optimal"
)

data class EternalChatResult(
    val id: String,
    val answer: String,
    val qualityScore: Double,
    val modelCount: Int,
    val modelFailures: Int,
    val agreementIndicator: Double,
    val latencySeconds: Double,
    val version: String
)

data class EternalMemoryItem(
    val content: String,
    val category: String,
    val importance: Double
)

data class EternalEvolutionStatus(
    val engine: String,
    val version: String,
    val conversations: Int,
    val memories: Int,
    val feedbackEntries: Int,
    val learnedLessons: Int,
    val experiments: Int
)

/**
 * Service module integrating `CELESTRA_SPEECH_ENGINE_URL` (via `.env` / AI Studio Secrets ->
 * `BuildConfig.CELESTRA_SPEECH_ENGINE_URL`) for high-fidelity text-to-speech, custom rhythm,
 * laughter, and language-specific pronunciation models.
 *
 * Designed as an engine adapter inside CELESTRA's ONE authoritative speech pipeline
 * (`FirebaseUnifiedSpeechProvider` -> `UnifiedVoiceController`) with zero competing voice selectors.
 */
class CelestraSpeechEngineService(
    private val baseUrlProvider: () -> String = { resolveConfiguredBaseUrl() },
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()
) {
    fun getConfiguredBaseUrl(): String? {
        val raw = baseUrlProvider().trim().trimEnd('/')
        if (raw.isBlank() ||
            raw == PLACEHOLDER_URL ||
            (!raw.startsWith("https://") && !raw.startsWith("http://"))
        ) {
            return null
        }
        return raw
    }

    fun isConfigured(): Boolean = getConfiguredBaseUrl() != null

    suspend fun synthesizeSpeech(@Suppress("UNUSED_PARAMETER") request: SpeechEngineRequest): SpeechEngineAudioResult {
        throw SpeechProviderTransientException(
            "External speech synthesis endpoint (/api/voice/speak) is permanently disconnected. CELESTRA speaks exclusively through its built-in Settings voice engine."
        )
    }

    suspend fun checkStatus(): Result<SpeechEngineStatus> = withContext(Dispatchers.IO) {
        val baseUrl = getConfiguredBaseUrl()
            ?: return@withContext Result.failure(IllegalStateException("CELESTRA_SPEECH_ENGINE_URL is not configured"))

        runCatching {
            val req = Request.Builder()
                .url("$baseUrl/api/voice/status")
                .get()
                .build()
            httpClient.newCall(req).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IllegalStateException("Speech status HTTP ${response.code}")
                }
                val json = if (raw.isNotBlank()) JSONObject(raw) else JSONObject()
                val statusText = json.optString("status", "")
                SpeechEngineStatus(
                    ready = json.optBoolean("ready", statusText.contains("ready", ignoreCase = true) || response.isSuccessful),
                    engine = json.optString("engine", "celestra-speech-engine"),
                    mode = json.optString("mode", "self-hosted"),
                    identity = json.optString("identity", CELESTRA_VOICE.identity),
                    memoryEntries = json.optInt("memory_entries", 0),
                    activeCalls = json.optInt("active_calls", 0)
                )
            }
        }
    }

    suspend fun teachPronunciation(word: String, pronunciation: String): Result<Boolean> =
        withContext(Dispatchers.IO) {
            val baseUrl = getConfiguredBaseUrl()
                ?: return@withContext Result.failure(IllegalStateException("CELESTRA_SPEECH_ENGINE_URL is not configured"))
            val cleanWord = word.trim()
            val cleanPron = pronunciation.trim()
            if (cleanWord.isBlank() || cleanPron.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Word and pronunciation are both required"))
            }

            runCatching {
                val payload = JSONObject().apply {
                    put("word", cleanWord)
                    put("pronunciation", cleanPron)
                }
                val req = Request.Builder()
                    .url("$baseUrl/api/voice/teach")
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .build()
                httpClient.newCall(req).execute().use { response ->
                    val raw = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        throw IllegalStateException("Teach endpoint HTTP ${response.code}")
                    }
                    val json = if (raw.isNotBlank()) JSONObject(raw) else JSONObject()
                    json.optBoolean("success", true)
                }
            }
        }

    suspend fun fetchLatencyMetrics(): Result<VoiceEngineLatencyMetrics> = withContext(Dispatchers.IO) {
        val baseUrl = getConfiguredBaseUrl()
            ?: return@withContext Result.failure(IllegalStateException("CELESTRA_SPEECH_ENGINE_URL is not configured"))

        runCatching {
            val req = Request.Builder()
                .url("$baseUrl/api/metrics/latency")
                .get()
                .build()
            httpClient.newCall(req).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IllegalStateException("Latency metrics HTTP ${response.code}")
                }
                val json = if (raw.isNotBlank()) JSONObject(raw) else JSONObject()
                VoiceEngineLatencyMetrics(
                    sttMs = json.optNullableLatencyMs("stt_ms"),
                    llmMs = json.optNullableLatencyMs("llm_ms"),
                    ttsMs = json.optNullableLatencyMs("tts_ms"),
                    totalMs = json.optNullableLatencyMs("total_ms"),
                    engine = json.optString("engine", "celestra-speech-engine"),
                    status = json.optString("status", "optimal")
                )
            }
        }
    }

    suspend fun chatEternal(
        question: String,
        userId: String = "default",
        history: List<Pair<String, String>> = emptyList()
    ): Result<EternalChatResult> = withContext(Dispatchers.IO) {
        val baseUrl = getConfiguredBaseUrl()
            ?: return@withContext Result.failure(IllegalStateException("CELESTRA_SPEECH_ENGINE_URL is not configured"))
        val cleanQuestion = question.trim()
        if (cleanQuestion.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Question cannot be empty"))
        }

        runCatching {
            val historyArray = JSONArray().apply {
                history.takeLast(12).forEach { (role, content) ->
                    if ((role == "user" || role == "assistant") && content.isNotBlank()) {
                        put(JSONObject().apply {
                            put("role", role)
                            put("content", content.take(5000))
                        })
                    }
                }
            }
            val payload = JSONObject().apply {
                put("question", cleanQuestion.take(12000))
                put("user_id", userId.ifBlank { "default" }.take(100))
                put("history", historyArray)
            }
            val req = Request.Builder()
                .url("$baseUrl/api/chat")
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()
            httpClient.newCall(req).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IllegalStateException("Eternal chat HTTP ${response.code}: ${extractErrorMessage(raw)}")
                }
                val json = JSONObject(raw)
                EternalChatResult(
                    id = json.optString("id"),
                    answer = json.optString("answer"),
                    qualityScore = json.optDouble("quality_score", 0.0),
                    modelCount = json.optInt("model_count", 1),
                    modelFailures = json.optInt("model_failures", 0),
                    agreementIndicator = json.optDouble("agreement_indicator", 0.5),
                    latencySeconds = json.optDouble("latency_seconds", 0.0),
                    version = json.optString("version", "14.0 ETERNAL")
                )
            }
        }
    }

    suspend fun submitEternalFeedback(
        conversationId: String,
        score: Int,
        comment: String = ""
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        val baseUrl = getConfiguredBaseUrl()
            ?: return@withContext Result.failure(IllegalStateException("CELESTRA_SPEECH_ENGINE_URL is not configured"))
        val cleanConvId = conversationId.trim()
        if (cleanConvId.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Conversation ID is required"))
        }

        runCatching {
            val payload = JSONObject().apply {
                put("conversation_id", cleanConvId.take(120))
                put("score", score.coerceIn(1, 5))
                put("comment", comment.trim().take(2000))
            }
            val req = Request.Builder()
                .url("$baseUrl/api/feedback")
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()
            httpClient.newCall(req).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IllegalStateException("Feedback endpoint HTTP ${response.code}")
                }
                val json = if (raw.isNotBlank()) JSONObject(raw) else JSONObject()
                json.optBoolean("success", true)
            }
        }
    }

    suspend fun saveEternalMemory(
        userId: String = "default",
        content: String,
        category: String = "general"
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        val baseUrl = getConfiguredBaseUrl()
            ?: return@withContext Result.failure(IllegalStateException("CELESTRA_SPEECH_ENGINE_URL is not configured"))
        val cleanContent = content.trim()
        if (cleanContent.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Memory content cannot be empty"))
        }

        runCatching {
            val payload = JSONObject().apply {
                put("user_id", userId.ifBlank { "default" }.take(100))
                put("content", cleanContent.take(3000))
                put("category", category.ifBlank { "general" }.take(80))
            }
            val req = Request.Builder()
                .url("$baseUrl/api/memory")
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()
            httpClient.newCall(req).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IllegalStateException("Memory save HTTP ${response.code}")
                }
                val json = if (raw.isNotBlank()) JSONObject(raw) else JSONObject()
                json.optBoolean("success", true)
            }
        }
    }

    suspend fun fetchEternalMemories(userId: String = "default"): Result<List<EternalMemoryItem>> =
        withContext(Dispatchers.IO) {
            val baseUrl = getConfiguredBaseUrl()
                ?: return@withContext Result.failure(IllegalStateException("CELESTRA_SPEECH_ENGINE_URL is not configured"))
            val safeUserId = URLEncoder.encode(userId.ifBlank { "default" }.take(100), "UTF-8")

            runCatching {
                val req = Request.Builder()
                    .url("$baseUrl/api/memory/$safeUserId")
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { response ->
                    val raw = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        throw IllegalStateException("Memory fetch HTTP ${response.code}")
                    }
                    val json = if (raw.isNotBlank()) JSONObject(raw) else JSONObject()
                    val array = json.optJSONArray("memories")
                    buildList {
                        if (array != null) {
                            for (i in 0 until array.length()) {
                                val item = array.optJSONObject(i) ?: continue
                                add(
                                    EternalMemoryItem(
                                        content = item.optString("content"),
                                        category = item.optString("category", "general"),
                                        importance = item.optDouble("importance", 0.5)
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

    suspend fun fetchEvolutionStatus(): Result<EternalEvolutionStatus> = withContext(Dispatchers.IO) {
        val baseUrl = getConfiguredBaseUrl()
            ?: return@withContext Result.failure(IllegalStateException("CELESTRA_SPEECH_ENGINE_URL is not configured"))

        runCatching {
            val req = Request.Builder()
                .url("$baseUrl/api/evolution/status")
                .get()
                .build()
            httpClient.newCall(req).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IllegalStateException("Evolution status HTTP ${response.code}")
                }
                val json = if (raw.isNotBlank()) JSONObject(raw) else JSONObject()
                val stats = json.optJSONObject("statistics") ?: JSONObject()
                EternalEvolutionStatus(
                    engine = json.optString("engine", "ETERNAL"),
                    version = json.optString("version", "14.0 ETERNAL"),
                    conversations = stats.optInt("conversations", 0),
                    memories = stats.optInt("memories", 0),
                    feedbackEntries = stats.optInt("feedback_entries", 0),
                    learnedLessons = stats.optInt("learned_lessons", 0),
                    experiments = stats.optInt("experiments", 0)
                )
            }
        }
    }

    suspend fun transcribeAudio(
        audioBytes: ByteArray,
        filename: String = "audio.wav"
    ): Result<String> = withContext(Dispatchers.IO) {
        val baseUrl = getConfiguredBaseUrl()
            ?: return@withContext Result.failure(IllegalStateException("CELESTRA_SPEECH_ENGINE_URL is not configured"))
        if (audioBytes.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Audio payload cannot be empty"))
        }

        runCatching {
            val safeFilename = filename.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "audio.wav" }
            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    "file",
                    safeFilename,
                    audioBytes.toRequestBody("application/octet-stream".toMediaType())
                )
                .build()
            val req = Request.Builder()
                .url("$baseUrl/api/voice/transcribe")
                .post(body)
                .build()
            httpClient.newCall(req).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IllegalStateException("Transcribe HTTP ${response.code}: ${extractErrorMessage(raw)}")
                }
                val json = JSONObject(raw)
                json.optString("text")
            }
        }
    }

    private fun parseJsonAudioResponse(
        rawBytes: ByteArray,
        fallbackLanguage: String,
        fallbackRhythm: String,
        fallbackEmotion: String,
        measuredTtsMs: Long
    ): SpeechEngineAudioResult {
        val text = rawBytes.toString(Charsets.UTF_8)
        val json = JSONObject(text)
        val b64 = json.optString("audio_base64").ifBlank { json.optString("audioBase64") }
        if (b64.isBlank()) {
            throw SpeechProviderTransientException("Custom speech engine JSON response omitted audio payload.")
        }
        val decoded = Base64.getDecoder().decode(b64.trim())
        if (decoded.isEmpty()) {
            throw SpeechProviderTransientException("Custom speech engine returned empty decoded audio.")
        }
        val mime = json.optString("mime_type").ifBlank { json.optString("mimeType", "audio/wav") }
        val durationSec = json.optDouble("face_duration", 0.0)
        val durationMs = if (durationSec > 0.0) {
            (durationSec * 1000.0).toLong()
        } else {
            estimateAudioDurationMs(decoded, json.optString("reply"))
        }
        val latencyObj = json.optJSONObject("latency")
        return SpeechEngineAudioResult(
            audioBytes = decoded,
            mimeType = mime,
            resolvedLanguage = json.optString("language", fallbackLanguage),
            resolvedRhythm = json.optString("rhythm", fallbackRhythm),
            emotion = json.optString("emotion", fallbackEmotion),
            replyText = json.optString("reply").takeIf { it.isNotBlank() },
            durationMs = durationMs,
            engineSource = json.optString("engine", "celestra-speech-engine"),
            sttLatencyMs = latencyObj?.optNullableLatencyMs("stt_ms"),
            llmLatencyMs = latencyObj?.optNullableLatencyMs("llm_ms"),
            ttsLatencyMs = latencyObj?.optNullableLatencyMs("tts_ms") ?: measuredTtsMs
        )
    }

    private fun parseOptionalLatencyHeader(headerVal: String?): Long? {
        val parsed = headerVal?.trim()?.toDoubleOrNull() ?: return null
        if (parsed <= 0.0) return null
        return parsed.toLong()
    }

    private fun JSONObject.optNullableLatencyMs(key: String): Long? {
        if (!has(key) || isNull(key)) return null
        val value = optDouble(key, Double.NaN)
        if (value.isNaN() || value <= 0.0) return null
        return value.toLong()
    }

    private fun extractErrorMessage(raw: String): String {
        if (raw.isBlank()) return ""
        return runCatching {
            val json = JSONObject(raw)
            json.optString("detail")
                .ifBlank { json.optString("error") }
                .ifBlank { json.optString("message") }
        }.getOrElse { "" }.ifBlank { raw.take(160) }
    }

    private fun parseRetryAfterMs(headerVal: String?): Long {
        val clean = headerVal?.trim() ?: return 15_000L
        val seconds = clean.toLongOrNull()
        if (seconds != null && seconds > 0L) {
            return (seconds * 1_000L).coerceIn(1_000L, 120_000L)
        }
        return 15_000L
    }

    private fun estimateAudioDurationMs(audioBytes: ByteArray, fallbackText: String): Long {
        if (audioBytes.size > 44 && audioBytes[0] == 'R'.code.toByte() && audioBytes[1] == 'I'.code.toByte()) {
            val pcmLength = (audioBytes.size - 44).coerceAtLeast(0)
            val ms = (pcmLength * 1000L) / (24_000L * 2L)
            if (ms > 0L) return ms
        }
        return (fallbackText.length * 55L).coerceAtLeast(600L)
    }

    companion object {
        private const val PLACEHOLDER_URL = "MY_CELESTRA_SPEECH_ENGINE_URL"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        private val NAIJA_LANGUAGE_CODES = setOf(
            "pcm", "yo", "ig", "ha", "urh", "iso", "bin", "ibb", "efi", "en-ng"
        )

        fun resolveConfiguredBaseUrl(): String {
            return try {
                val value = BuildConfig::class.java.getField("CELESTRA_SPEECH_ENGINE_URL").get(null) as? String
                value?.trim().orEmpty()
            } catch (_: Exception) {
                ""
            }
        }

        fun resolveRhythmProfile(
            language: LanguageCapabilityEntry,
            settings: VoiceSettingsState,
            delivery: Delivery
        ): SpeechRhythmProfile {
            val code = language.code.lowercase(Locale.US)
            val bcp = language.bcp47Tag.lowercase(Locale.US)
            if (code in NAIJA_LANGUAGE_CODES || bcp in NAIJA_LANGUAGE_CODES || code.startsWith("en-ng")) {
                return SpeechRhythmProfile.NAIJA_SLOW_STRETCH
            }
            if (delivery == Delivery.CALM || delivery == Delivery.SOFT || settings.speed < 0.88f) {
                return SpeechRhythmProfile.CALM_STEADY
            }
            if ((bcp.startsWith("en-us") || code == "en") &&
                (delivery == Delivery.CONVERSATIONAL || delivery == Delivery.ENERGETIC || settings.speed >= 1.0f)
            ) {
                return SpeechRhythmProfile.AMERICAN_FAST_MELT
            }
            return SpeechRhythmProfile.EXPRESSIVE_NATURAL
        }

        fun buildRequestFromUnified(
            text: String,
            language: LanguageCapabilityEntry,
            pronunciationPlan: NativePronunciationPlan,
            emotion: Emotion,
            delivery: Delivery,
            settings: VoiceSettingsState,
            laughter: Boolean,
            laughterStyle: String?
        ): SpeechEngineRequest {
            val normalized = settings.normalized()
            return SpeechEngineRequest(
                text = text,
                voiceIdentity = CELESTRA_VOICE.identity,
                languageCode = language.code,
                languageName = language.name,
                bcp47Tag = language.bcp47Tag,
                dialectLabel = pronunciationPlan.dialectLabel,
                rhythmProfile = resolveRhythmProfile(language, normalized, delivery),
                emotion = emotion,
                delivery = delivery,
                speed = normalized.speed,
                expressiveness = normalized.expressiveness,
                laughter = laughter,
                laughterStyle = laughterStyle,
                pronunciationHint = language.pronunciationGuidance
            )
        }

        private fun mapEmotionToServer(emotion: Emotion): String = when (emotion) {
            Emotion.PLAYFUL -> "joking"
            Emotion.EMPATHETIC -> "warm"
            Emotion.CURIOUS -> "curious"
            Emotion.CONFIDENT -> "confident"
            Emotion.SURPRISED -> "excited"
            else -> emotion.id
        }
    }
}
