package com.example.data.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class WikipediaResult(
    val title: String,
    val extract: String,
    val shortSentence: String,
    val imageUrl: String? = null,
    val sourceUrl: String? = null
)

class WikipediaApiClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun searchWikipedia(query: String): Result<WikipediaResult> = withContext(Dispatchers.IO) {
        try {
            val cleanedQuery = query.trim()
            if (cleanedQuery.isBlank()) {
                return@withContext Result.failure(Exception("Empty query"))
            }

            val encodedQuery = URLEncoder.encode(cleanedQuery, "UTF-8")
            val searchUrl = "https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encodedQuery&format=json"

            val searchReq = Request.Builder()
                .url(searchUrl)
                .addHeader("User-Agent", "CelestraAI/2.0 (Android; obo001fj@gmail.com)")
                .build()

            val searchResp = client.newCall(searchReq).execute()
            val searchBody = searchResp.body?.string().orEmpty()
            if (!searchResp.isSuccessful || searchBody.isBlank()) {
                return@withContext Result.failure(Exception("Wikipedia search failed"))
            }

            val searchJson = JSONObject(searchBody)
            val searchResults = searchJson.optJSONObject("query")?.optJSONArray("search")
            if (searchResults == null || searchResults.length() == 0) {
                return@withContext Result.failure(Exception("No search results found"))
            }

            val matchedTitle = searchResults.getJSONObject(0).optString("title", "")
            if (matchedTitle.isBlank()) {
                return@withContext Result.failure(Exception("Empty title in search results"))
            }

            val encodedTitle = URLEncoder.encode(matchedTitle, "UTF-8").replace("+", "%20")
            val summaryUrl = "https://en.wikipedia.org/api/rest_v1/page/summary/$encodedTitle"

            val summaryReq = Request.Builder()
                .url(summaryUrl)
                .addHeader("User-Agent", "CelestraAI/2.0 (Android; obo001fj@gmail.com)")
                .build()

            val summaryResp = client.newCall(summaryReq).execute()
            val summaryBody = summaryResp.body?.string().orEmpty()
            if (!summaryResp.isSuccessful || summaryBody.isBlank()) {
                return@withContext Result.failure(Exception("Wikipedia summary failed"))
            }

            val summaryJson = JSONObject(summaryBody)
            val fullExtract = summaryJson.optString("extract", "")
            val title = summaryJson.optString("title", matchedTitle)

            val shortSentence = if (fullExtract.contains(". ")) {
                fullExtract.split(". ")[0].trim() + "."
            } else {
                fullExtract.trim()
            }

            val originalSource = summaryJson.optJSONObject("originalimage")?.optString("source")
            val thumbnailSource = summaryJson.optJSONObject("thumbnail")?.optString("source")
            var highResImage = (thumbnailSource?.replace(Regex("""/\d+px-"""), "/800px-") ?: originalSource)
                ?.takeIf { isSupportedRasterPhotoUrl(it) }
            if (highResImage.isNullOrBlank()) {
                highResImage = searchCommonsImage(title)
            }

            val pageUrl = summaryJson
                .optJSONObject("content_urls")
                ?.optJSONObject("desktop")
                ?.optString("page")
                ?.takeIf { it.isNotBlank() }
                ?: "https://en.wikipedia.org/wiki/${URLEncoder.encode(title.replace(" ", "_"), "UTF-8")}"

            Result.success(
                WikipediaResult(
                    title = title,
                    extract = fullExtract,
                    shortSentence = shortSentence,
                    imageUrl = highResImage,
                    sourceUrl = pageUrl
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun searchCommonsImage(query: String): String? =
        searchCommonsImages(query = query, limit = 1).firstOrNull()

    suspend fun searchCommonsImages(query: String, limit: Int = 3): List<String> = withContext(Dispatchers.IO) {
        try {
            val cleaned = query.trim()
            if (cleaned.isBlank()) return@withContext emptyList()
            val encoded = URLEncoder.encode(cleaned, "UTF-8")
            val safeLimit = limit.coerceIn(1, 6)
            val url = "https://commons.wikimedia.org/w/api.php?action=query&generator=search&gsrnamespace=6&gsrsearch=$encoded&gsrlimit=${safeLimit + 3}&prop=imageinfo&iiprop=url|mime&iiurlwidth=800&format=json"
            val req = Request.Builder()
                .url(url)
                .addHeader("User-Agent", "CelestraAI/2.0 (Android; obo001fj@gmail.com)")
                .build()
            val resp = client.newCall(req).execute()
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful || body.isBlank()) return@withContext emptyList()

            val pages = JSONObject(body).optJSONObject("query")?.optJSONObject("pages") ?: return@withContext emptyList()
            val urls = mutableListOf<String>()
            val keys = pages.keys()
            while (keys.hasNext() && urls.size < safeLimit) {
                val page = pages.optJSONObject(keys.next()) ?: continue
                val infoArr = page.optJSONArray("imageinfo") ?: continue
                if (infoArr.length() > 0) {
                    val info = infoArr.getJSONObject(0)
                    val mime = info.optString("mime", "")
                    if (mime.startsWith("image/jpeg") || mime.startsWith("image/png") || mime.startsWith("image/webp")) {
                        val thumb = info.optString("thumburl", "").takeIf { it.isNotBlank() }
                        val full = info.optString("url", "").takeIf { it.isNotBlank() }
                        val chosen = thumb ?: full
                        if (!chosen.isNullOrBlank() && isSupportedRasterPhotoUrl(chosen)) {
                            urls.add(chosen)
                        }
                    }
                }
            }
            urls.distinct()
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun searchOpenverseImages(query: String, limit: Int = 3): List<String> = withContext(Dispatchers.IO) {
        try {
            val cleaned = query.trim()
            if (cleaned.isBlank()) return@withContext emptyList()
            val encoded = URLEncoder.encode(cleaned, "UTF-8")
            val safeLimit = limit.coerceIn(1, 6)
            val url = "https://api.openverse.org/v1/images/?q=$encoded&page_size=${safeLimit + 2}"
            val req = Request.Builder()
                .url(url)
                .addHeader("User-Agent", "CelestraAI/2.0 (Android; obo001fj@gmail.com)")
                .build()
            val resp = client.newCall(req).execute()
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful || body.isBlank()) return@withContext emptyList()

            val results = JSONObject(body).optJSONArray("results") ?: return@withContext emptyList()
            val urls = mutableListOf<String>()
            for (i in 0 until results.length()) {
                if (urls.size >= safeLimit) break
                val item = results.optJSONObject(i) ?: continue
                val thumb = item.optString("thumbnail", "").takeIf { it.isNotBlank() }
                val full = item.optString("url", "").takeIf { it.isNotBlank() }
                val candidate = (thumb ?: full)?.takeIf { isSupportedRasterPhotoUrl(it) }
                if (candidate != null) {
                    urls.add(candidate)
                }
            }
            urls.distinct()
        } catch (_: Exception) {
            emptyList()
        }
    }

    companion object {
        fun isSupportedRasterPhotoUrl(url: String): Boolean {
            val trimmed = url.trim()
            if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) return false
            val lower = trimmed.lowercase()
            if (lower.endsWith(".svg") || lower.contains(".svg?") || lower.contains(".svg/")) return false
            if (lower.endsWith(".gif") || lower.contains(".gif?")) return false
            return true
        }
    }
}
