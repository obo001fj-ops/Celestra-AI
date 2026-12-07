package com.example.data.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class GeminiApiClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun generateContent(
        apiKey: String,
        prompt: String,
        base64ImageJpeg: String? = null,
        modelName: String = "gemini-3.8-flash"
    ): Result<String> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("SYSTEM ERROR: API Key Missing. Please insert a Google Gemini API key into the Global Intelligence Link panel.")
            )
        }

        try {
            // Build Gemini REST Payload
            val partsArray = JSONArray()
            partsArray.put(JSONObject().put("text", prompt))

            if (!base64ImageJpeg.isNullOrBlank()) {
                val inlineData = JSONObject().apply {
                    put("mimeType", "image/jpeg")
                    put("data", base64ImageJpeg)
                }
                partsArray.put(JSONObject().put("inlineData", inlineData))
            }

            val contentsArray = JSONArray().apply {
                put(JSONObject().put("parts", partsArray))
            }

            val requestBodyJson = JSONObject().apply {
                put("contents", contentsArray)
            }

            val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelName:generateContent?key=${apiKey.trim()}"
            val mediaType = "application/json; charset=utf-8".toMediaType()
            val requestBody = requestBodyJson.toString().toRequestBody(mediaType)

            val request = Request.Builder()
                .url(url)
                .post(requestBody)
                .build()

            val response = client.newCall(request).execute()
            val responseBody = response.body?.string() ?: ""

            if (!response.isSuccessful) {
                if (response.code == 404 && modelName != "gemini-3.5-flash-lite") {
                    // Automatically retry with gemini-3.5-flash-lite
                    return@withContext generateContent(
                        apiKey = apiKey,
                        prompt = prompt,
                        base64ImageJpeg = base64ImageJpeg,
                        modelName = "gemini-3.5-flash-lite"
                    )
                }
                val errorMsg = try {
                    val errorJson = JSONObject(responseBody).optJSONObject("error")
                    errorJson?.optString("message") ?: "HTTP ${response.code}: ${response.message}"
                } catch (_: Exception) {
                    "HTTP ${response.code}: ${response.message}"
                }
                return@withContext Result.failure(Exception("Gemini API Error ($errorMsg)"))
            }

            val jsonObject = JSONObject(responseBody)
            val candidates = jsonObject.optJSONArray("candidates")
            if (candidates != null && candidates.length() > 0) {
                val firstCandidate = candidates.getJSONObject(0)
                val contentObj = firstCandidate.optJSONObject("content")
                val responseParts = contentObj?.optJSONArray("parts")
                if (responseParts != null && responseParts.length() > 0) {
                    val sb = StringBuilder()
                    for (i in 0 until responseParts.length()) {
                        val part = responseParts.getJSONObject(i)
                        sb.append(part.optString("text", ""))
                    }
                    return@withContext Result.success(sb.toString().trim())
                }
            }

            Result.failure(Exception("Unexpected response format from Gemini API."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
