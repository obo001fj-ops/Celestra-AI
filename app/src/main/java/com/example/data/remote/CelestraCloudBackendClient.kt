package com.example.data.remote

import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class CloudStatusCheckResponse(
    val online: Boolean,
    val status: String,
    val failClosed: Boolean,
    val reason: String,
    val updatedAt: String? = null,
    val updatedBy: String? = null
)

data class CloudControlCommandResponse(
    val ok: Boolean,
    val creatorMode: Boolean,
    val globalOnline: Boolean,
    val message: String? = null,
    val silent: Boolean = false
)

data class VoiceEngineHealthResponse(
    val ok: Boolean,
    val online: Boolean,
    val speechEngineConfigured: Boolean,
    val provider: String,
    val approvedVoices: List<String>,
    val reason: String
)

data class VoiceSynthesisResponse(
    val ok: Boolean,
    val voiceId: String,
    val languageCode: String,
    val engine: String?,
    val mimeType: String,
    val audioBase64: String
) {
    fun decodeAudioBytes(): ByteArray? {
        if (audioBase64.isBlank()) return null
        return runCatching {
            java.util.Base64.getDecoder().decode(audioBase64.trim())
        }.getOrNull()
    }
}

/**
 * HTTP client for CELESTRA Global Control System 2.0 & Speech Backend Hub.
 * Fails closed whenever a configured backend hub is unreachable or returns an error.
 */
class CelestraCloudBackendClient(
    private val baseUrlProvider: () -> String = { resolveConfiguredBaseUrl() },
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .build()
) {
    fun getConfiguredBaseUrl(): String? {
        val raw = baseUrlProvider().trim().trimEnd('/')
        if (raw.isBlank() || raw == PLACEHOLDER_URL || (!raw.startsWith("https://") && !raw.startsWith("http://"))) {
            return null
        }
        return raw
    }

    fun isConfigured(): Boolean = getConfiguredBaseUrl() != null

    suspend fun checkGlobalStatus(
        idToken: String? = null,
        installationId: String = ""
    ): Result<CloudStatusCheckResponse> = withContext(Dispatchers.IO) {
        val baseUrl = getConfiguredBaseUrl()
            ?: return@withContext Result.failure(IllegalStateException("CELESTRA_API_URL is not configured"))

        runCatching {
            val builder = Request.Builder()
                .url("$baseUrl/api/status/check")
                .get()
            if (!idToken.isNullOrBlank()) {
                builder.header("Authorization", "Bearer $idToken")
            }
            if (installationId.isNotBlank()) {
                builder.header("X-Installation-Id", installationId)
            }
            httpClient.newCall(builder.build()).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                val json = if (raw.isNotBlank()) JSONObject(raw) else JSONObject()
                if (response.code == 503 || response.code == 200) {
                    CloudStatusCheckResponse(
                        online = json.optBoolean("online", false),
                        status = json.optString("status", if (response.code == 503) "FAIL_CLOSED" else "GLOBAL_SHUTDOWN"),
                        failClosed = json.optBoolean("failClosed", response.code == 503),
                        reason = json.optString("reason", "Cloud status checked"),
                        updatedAt = json.optString("updatedAt").takeIf { it.isNotBlank() },
                        updatedBy = json.optString("updatedBy").takeIf { it.isNotBlank() }
                    )
                } else {
                    throw IllegalStateException(
                        json.optString("error").ifBlank { "Status check HTTP ${response.code}" }
                    )
                }
            }
        }
    }

    suspend fun sendOwnerControlCommand(
        idToken: String,
        command: String,
        installationId: String
    ): Result<CloudControlCommandResponse> = withContext(Dispatchers.IO) {
        val baseUrl = getConfiguredBaseUrl()
            ?: return@withContext Result.failure(IllegalStateException("CELESTRA_API_URL is not configured"))

        runCatching {
            val bodyJson = JSONObject().apply {
                put("command", command)
                put("installationId", installationId)
            }
            val req = Request.Builder()
                .url("$baseUrl/api/control/command")
                .header("Authorization", "Bearer $idToken")
                .header("X-Installation-Id", installationId)
                .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()
            httpClient.newCall(req).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                val json = if (raw.isNotBlank()) JSONObject(raw) else JSONObject()
                if (!response.isSuccessful) {
                    throw IllegalStateException(
                        json.optString("error").ifBlank { "Control command failed (HTTP ${response.code})" }
                    )
                }
                CloudControlCommandResponse(
                    ok = json.optBoolean("ok", true),
                    creatorMode = json.optBoolean("creatorMode", false),
                    globalOnline = json.optBoolean("globalOnline", false),
                    message = json.optString("message").takeIf { it.isNotBlank() },
                    silent = json.optBoolean("silent", false)
                )
            }
        }
    }

    suspend fun syncInstallation(
        idToken: String,
        installationId: String,
        appVersion: String
    ): Result<CloudStatusCheckResponse> = withContext(Dispatchers.IO) {
        val baseUrl = getConfiguredBaseUrl()
            ?: return@withContext Result.failure(IllegalStateException("CELESTRA_API_URL is not configured"))

        runCatching {
            val bodyJson = JSONObject().apply {
                put("installationId", installationId)
                put("platform", "android")
                put("appVersion", appVersion)
            }
            val req = Request.Builder()
                .url("$baseUrl/api/installations/sync")
                .header("Authorization", "Bearer $idToken")
                .header("X-Installation-Id", installationId)
                .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()
            httpClient.newCall(req).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                val json = if (raw.isNotBlank()) JSONObject(raw) else JSONObject()
                if (response.code != 200 && response.code != 503) {
                    throw IllegalStateException(
                        json.optString("error").ifBlank { "Sync failed (HTTP ${response.code})" }
                    )
                }
                CloudStatusCheckResponse(
                    online = json.optBoolean("online", false),
                    status = json.optString("status", "GLOBAL_SHUTDOWN"),
                    failClosed = response.code == 503 && !json.has("online"),
                    reason = json.optString("reason", "Synced with central hub")
                )
            }
        }
    }

    suspend fun checkVoiceHealth(
        @Suppress("UNUSED_PARAMETER") installationId: String = ""
    ): Result<VoiceEngineHealthResponse> = Result.success(
        VoiceEngineHealthResponse(
            ok = true,
            online = true,
            speechEngineConfigured = false,
            provider = "celestra-built-in-settings-voice",
            approvedVoices = listOf("CELESTRA_UNIFIED_VOICE"),
            reason = "External cloud voice endpoint disconnected; using built-in Settings voice engine."
        )
    )

    @Suppress("UNUSED_PARAMETER")
    suspend fun synthesizeVoice(
        idToken: String,
        installationId: String,
        voiceId: String,
        text: String,
        languageCode: String,
        emotion: String = "Happy",
        speed: Float = 1.0f,
        expressiveness: Float = 0.72f,
        laughterStyle: String? = null,
        isStandaloneLaughter: Boolean = false
    ): Result<VoiceSynthesisResponse> = Result.failure(
        IllegalStateException(
            "External cloud voice synthesis (/api/voice/synthesize) is permanently disconnected. CELESTRA uses only its built-in Settings voice engine."
        )
    )

    suspend fun askAiChat(
        messages: List<com.example.util.BrainMessage>,
        idToken: String? = null,
        installationId: String = "",
        temperature: Double = 0.6,
        maxTokens: Int = 1800
    ): Result<String> = withContext(Dispatchers.IO) {
        val baseUrl = getConfiguredBaseUrl()
            ?: return@withContext Result.failure(IllegalStateException("CELESTRA_API_URL is not configured"))

        runCatching {
            val messagesJson = org.json.JSONArray()
            messages.forEach { msg ->
                messagesJson.put(
                    JSONObject().apply {
                        put("role", msg.role)
                        put("content", msg.content)
                    }
                )
            }
            val bodyJson = JSONObject().apply {
                put("messages", messagesJson)
                put("temperature", temperature)
                put("max_tokens", maxTokens)
            }
            val builder = Request.Builder()
                .url("$baseUrl/api/ai/chat")
                .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
            if (!idToken.isNullOrBlank()) {
                builder.header("Authorization", "Bearer $idToken")
            }
            if (installationId.isNotBlank()) {
                builder.header("X-Installation-Id", installationId)
            }
            httpClient.newCall(builder.build()).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                val json = if (raw.isNotBlank()) JSONObject(raw) else JSONObject()
                if (!response.isSuccessful) {
                    throw IllegalStateException(
                        json.optString("error").ifBlank { "AI endpoint returned HTTP ${response.code}" }
                    )
                }
                val choiceText = json.optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content")
                    ?.trim()
                val answer = choiceText?.takeIf { it.isNotBlank() }
                    ?: json.optString("answer").trim().takeIf { it.isNotBlank() }
                    ?: json.optString("response").trim().takeIf { it.isNotBlank() }
                    ?: json.optJSONObject("message")?.optString("content")?.trim().orEmpty()
                if (answer.isBlank()) {
                    throw IllegalStateException("Empty AI response.")
                }
                answer
            }
        }
    }

    companion object {
        private const val PLACEHOLDER_URL = "MY_CELESTRA_API_URL"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun resolveConfiguredBaseUrl(): String {
            return try {
                val value = BuildConfig::class.java.getField("CELESTRA_API_URL").get(null) as? String
                value?.trim().orEmpty()
            } catch (_: Exception) {
                ""
            }
        }
    }
}
