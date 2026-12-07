package com.example.data.api

import com.example.domain.GeneratedMediaItem
import com.example.domain.MediaQuality
import com.example.domain.MediaType
import com.example.domain.VideoGenerationProgress
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class StudioApiClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val moshi = Moshi.Builder().build()
    private val mapAdapter = moshi.adapter<Map<String, Any?>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )

    private fun Request.Builder.withStudioKey(apiKey: String): Request.Builder {
        if (apiKey.isNotBlank()) {
            addHeader("X-API-KEY", apiKey.trim())
        }
        return this
    }

    private fun qualityToStudioTier(quality: MediaQuality, useUltra: Boolean): String {
        if (useUltra) return "ultra"
        return when (quality) {
            MediaQuality.LOW -> "standard"
            MediaQuality.MEDIUM -> "hd"
            MediaQuality.HIGH -> "ultra"
        }
    }

    private fun resolveStudioFileUrl(cleanBaseUrl: String, pathOrUrl: String): String {
        val trimmed = pathOrUrl.trim()
        return when {
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            trimmed.startsWith("/") -> "$cleanBaseUrl$trimmed"
            trimmed.isNotBlank() -> "$cleanBaseUrl/$trimmed"
            else -> ""
        }
    }

    private fun parseJsonObject(body: String): Map<String, Any?>? {
        if (body.isBlank()) return null
        return runCatching { mapAdapter.fromJson(body) }.getOrNull()
    }

    fun parseStudioImageResponse(
        cleanBaseUrl: String,
        body: String,
        prompt: String,
        quality: MediaQuality
    ): GeneratedMediaItem? {
        val root = parseJsonObject(body) ?: return null
        val imageUrl = (root["image_url"] as? String).orEmpty()
            .ifBlank { (root["url"] as? String).orEmpty() }
            .let { if (it.isNotBlank()) resolveStudioFileUrl(cleanBaseUrl, it) else "" }
        if (imageUrl.isNotBlank()) {
            val engine = (root["engine"] as? String).orEmpty().ifBlank { "Nano Banana Ultra" }
            val ratio = (root["aspect_ratio"] as? String).orEmpty().ifBlank { "1:1" }
            return GeneratedMediaItem(
                type = MediaType.IMAGE,
                prompt = prompt,
                revisedPrompt = "$engine • $ratio",
                quality = quality,
                mediaUri = imageUrl
            )
        }
        val images = root["images"] as? List<*>
        val first = images?.firstOrNull() as? Map<*, *>
        if (first != null) {
            val imageUriOrBase64 = (first["image"] as? String).orEmpty()
                .ifBlank { (first["url"] as? String).orEmpty() }
            val revisedPrompt = (first["revisedPrompt"] as? String).orEmpty().ifBlank { prompt }
            return GeneratedMediaItem(
                type = MediaType.IMAGE,
                prompt = prompt,
                revisedPrompt = revisedPrompt,
                quality = quality,
                mediaUri = imageUriOrBase64.takeIf { it.startsWith("http") || it.startsWith("/") }
                    ?.let { resolveStudioFileUrl(cleanBaseUrl, it) },
                base64Data = imageUriOrBase64.takeUnless { it.startsWith("http") || it.startsWith("/") }
            )
        }
        return null
    }

    fun parseJobStatusResponse(cleanBaseUrl: String, jobId: String, body: String): VideoGenerationProgress? {
        val root = parseJsonObject(body) ?: return null
        val status = (root["status"] as? String).orEmpty().ifBlank { "unknown" }
        val progressNum = (root["progress"] as? Number)?.toInt()
        val progress = progressNum ?: when (status) {
            "completed" -> 100
            "failed" -> 0
            "processing" -> 50
            else -> 10
        }
        val rawUrl = (root["video_url"] as? String).orEmpty()
            .ifBlank { (root["movie_url"] as? String).orEmpty() }
            .ifBlank { (root["image_url"] as? String).orEmpty() }
            .ifBlank { (root["output_url"] as? String).orEmpty() }
        val resolvedUrl = if (rawUrl.isNotBlank()) resolveStudioFileUrl(cleanBaseUrl, rawUrl) else null
        return VideoGenerationProgress(
            videoId = jobId,
            status = status,
            progress = progress,
            downloadUrl = resolvedUrl
        )
    }

    /**
     * Generate Image via CELESTRA Creative Studio v3.0 (Nano Banana Ultra):
     * POST /generate/image
     */
    suspend fun generateImage(
        baseUrl: String,
        prompt: String,
        quality: MediaQuality,
        aspectRatio: String = "1:1",
        apiKey: String = "",
        useNanoBananaUltra: Boolean = true
    ): Result<GeneratedMediaItem> = withContext(Dispatchers.IO) {
        val cleanUrl = baseUrl.trim().trimEnd('/')
        if (!cleanUrl.startsWith("https://") && !cleanUrl.startsWith("http://")) {
            return@withContext Result.failure(IllegalArgumentException("Invalid Creative Studio server URL."))
        }
        val payload = mapOf(
            "prompt" to prompt,
            "quality" to qualityToStudioTier(quality, useNanoBananaUltra),
            "engine" to if (useNanoBananaUltra) "nano-banana-ultra" else "auto",
            "aspect_ratio" to aspectRatio,
            "count" to 1
        )

        try {
            val request = Request.Builder()
                .url("$cleanUrl/generate/image")
                .withStudioKey(apiKey)
                .post(mapAdapter.toJson(payload).toRequestBody(jsonMediaType))
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        Exception("Creative Studio image failed (HTTP ${response.code}): ${body.take(180)}")
                    )
                }
                val parsed = parseStudioImageResponse(cleanUrl, body, prompt, quality)
                    ?: return@withContext Result.failure(Exception("Creative Studio returned an unexpected image payload."))
                Result.success(parsed)
            }
        } catch (e: Exception) {
            Result.failure(Exception("Creative Studio server unreachable: ${e.message}", e))
        }
    }

    /**
     * Submit Video Generation via CELESTRA Creative Studio v3.0 (Nano Banana Ultra Video / Veo):
     * POST /generate/video
     */
    suspend fun submitVideo(
        baseUrl: String,
        prompt: String,
        seconds: Int = 8,
        aspectRatio: String = "16:9",
        imageUrl: String? = null,
        apiKey: String = "",
        useNanoBananaUltra: Boolean = true
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanUrl = baseUrl.trim().trimEnd('/')
        if (!cleanUrl.startsWith("https://") && !cleanUrl.startsWith("http://")) {
            return@withContext Result.failure(IllegalArgumentException("Invalid Creative Studio server URL."))
        }
        val payload = buildMap<String, Any?> {
            put("prompt", prompt)
            put("duration", seconds.coerceIn(2, 60))
            put("aspect_ratio", aspectRatio)
            put("engine", if (useNanoBananaUltra) "nano-banana-ultra" else "auto")
            put("async_mode", true)
            if (!imageUrl.isNullOrBlank()) {
                put("image_url", imageUrl)
            }
        }

        try {
            val request = Request.Builder()
                .url("$cleanUrl/generate/video")
                .withStudioKey(apiKey)
                .post(mapAdapter.toJson(payload).toRequestBody(jsonMediaType))
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        Exception("Creative Studio video failed (HTTP ${response.code}): ${body.take(180)}")
                    )
                }
                val root = parseJsonObject(body).orEmpty()
                val jobId = (root["job_id"] as? String).orEmpty()
                    .ifBlank { (root["videoId"] as? String).orEmpty() }
                if (jobId.isNotBlank()) {
                    Result.success(jobId)
                } else {
                    Result.failure(Exception("Creative Studio did not return a job ID."))
                }
            }
        } catch (e: Exception) {
            Result.failure(Exception("Creative Studio server unreachable: ${e.message}", e))
        }
    }

    /**
     * Check Job / Video Progress via CELESTRA Creative Studio v3.0:
     * GET /job/{jobId}
     */
    suspend fun checkVideoProgress(
        baseUrl: String,
        videoId: String,
        apiKey: String = ""
    ): Result<VideoGenerationProgress> = withContext(Dispatchers.IO) {
        val cleanUrl = baseUrl.trim().trimEnd('/')
        if (!cleanUrl.startsWith("https://") && !cleanUrl.startsWith("http://")) {
            return@withContext Result.failure(IllegalArgumentException("Invalid Creative Studio server URL."))
        }

        try {
            val encodedId = URLEncoder.encode(videoId, "UTF-8")
            val request = Request.Builder()
                .url("$cleanUrl/job/$encodedId")
                .withStudioKey(apiKey)
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        Exception("Failed to fetch studio job status (HTTP ${response.code}).")
                    )
                }
                val parsed = parseJobStatusResponse(cleanUrl, videoId, body)
                    ?: return@withContext Result.failure(Exception("Empty job status response."))
                Result.success(parsed)
            }
        } catch (e: Exception) {
            Result.failure(Exception("Unable to reach Creative Studio job endpoint: ${e.message}", e))
        }
    }
}


