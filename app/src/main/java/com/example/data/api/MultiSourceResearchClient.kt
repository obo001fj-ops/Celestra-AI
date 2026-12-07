package com.example.data.api

import com.example.domain.ResearchSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

data class MultiPlatformEvidence(
    val formattedContext: String,
    val sources: List<ResearchSource>,
    val platformsQueried: List<String>
)

class MultiSourceResearchClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val browserUserAgent =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

    suspend fun gatherAllPlatformEvidence(
        query: String,
        tavilyKey: String? = null,
        serperKey: String? = null,
        newsApiKey: String? = null
    ): MultiPlatformEvidence = coroutineScope {
        val trimmedQuery = query.trim()
        if (trimmedQuery.isBlank()) {
            return@coroutineScope MultiPlatformEvidence("", emptyList(), emptyList())
        }

        val tavilyDeferred = async { fetchTavily(trimmedQuery, tavilyKey) }
        val serperDeferred = async { fetchSerperGoogleAndSocial(trimmedQuery, serperKey) }
        val newsApiDeferred = async { fetchNewsApiSources(trimmedQuery, newsApiKey) }
        val googleNewsDeferred = async { fetchGoogleNewsRss(trimmedQuery) }
        val ddgInstantDeferred = async { fetchDuckDuckGoInstant(trimmedQuery) }
        val ddgWebDeferred = async { fetchDuckDuckGoHtml(trimmedQuery, "Google/Web") }
        val youtubeDeferred = async { fetchYouTubeResults(trimmedQuery) }
        val socialShortVideoDeferred = async {
            fetchDuckDuckGoHtml(
                "$trimmedQuery (site:tiktok.com OR site:instagram.com)",
                "TikTok/Instagram"
            )
        }
        val socialMicroblogDeferred = async {
            fetchDuckDuckGoHtml(
                "$trimmedQuery (site:x.com OR site:twitter.com OR site:facebook.com)",
                "Twitter/Facebook"
            )
        }

        val combined = buildList {
            addAll(newsApiDeferred.await())
            addAll(tavilyDeferred.await())
            addAll(serperDeferred.await())
            addAll(youtubeDeferred.await())
            addAll(socialShortVideoDeferred.await())
            addAll(socialMicroblogDeferred.await())
            addAll(googleNewsDeferred.await())
            addAll(ddgInstantDeferred.await())
            addAll(ddgWebDeferred.await())
        }.distinctBy { (it.url ?: it.title).lowercase(Locale.US) }

        val contextText = if (combined.isNotEmpty()) {
            combined.take(12).joinToString("\n") { src ->
                "• [${src.title}] ${src.snippet}"
            }
        } else {
            ""
        }

        val activePlatforms = listOf(
            "Google",
            "YouTube",
            "TikTok",
            "Twitter/X",
            "Facebook",
            "Instagram"
        )

        MultiPlatformEvidence(
            formattedContext = contextText,
            sources = combined.take(12),
            platformsQueried = activePlatforms
        )
    }

    private suspend fun fetchTavily(query: String, tavilyKey: String?): List<ResearchSource> =
        withContext(Dispatchers.IO) {
            if (tavilyKey.isNullOrBlank()) return@withContext emptyList()
            try {
                val payload = JSONObject().apply {
                    put("api_key", tavilyKey.trim())
                    put("query", query)
                    put("search_depth", "advanced")
                    put("max_results", 8)
                }
                val request = Request.Builder()
                    .url("https://api.tavily.com/search")
                    .addHeader("Content-Type", "application/json")
                    .post(payload.toString().toRequestBody(jsonMediaType))
                    .build()

                val response = client.newCall(request).execute()
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful || body.isBlank()) return@withContext emptyList()

                val results = JSONObject(body).optJSONArray("results") ?: return@withContext emptyList()
                buildList {
                    for (i in 0 until minOf(6, results.length())) {
                        val item = results.getJSONObject(i)
                        val rawTitle = item.optString("title", "Web Result")
                        val content = item.optString("content", "").trim()
                        val url = item.optString("url", "")
                        if (content.isNotBlank()) {
                            val platform = detectPlatformTag(url, "Web")
                            add(ResearchSource("$platform: $rawTitle", content.take(360), url))
                        }
                    }
                }
            } catch (_: Exception) {
                emptyList()
            }
        }

    private suspend fun fetchSerperGoogleAndSocial(query: String, serperKey: String?): List<ResearchSource> =
        withContext(Dispatchers.IO) {
            if (serperKey.isNullOrBlank()) return@withContext emptyList()
            try {
                val payload = JSONObject().apply {
                    put("q", query)
                    put("num", 8)
                }
                val request = Request.Builder()
                    .url("https://google.serper.dev/search")
                    .addHeader("X-API-KEY", serperKey.trim())
                    .addHeader("Content-Type", "application/json")
                    .post(payload.toString().toRequestBody(jsonMediaType))
                    .build()

                val response = client.newCall(request).execute()
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful || body.isBlank()) return@withContext emptyList()

                val root = JSONObject(body)
                val out = mutableListOf<ResearchSource>()

                root.optJSONObject("answerBox")?.let { ab ->
                    val snippet = ab.optString("answer").ifBlank { ab.optString("snippet") }
                    val title = ab.optString("title", "Google Answer")
                    val link = ab.optString("link", "")
                    if (snippet.isNotBlank()) {
                        out.add(ResearchSource("Google: $title", snippet, link))
                    }
                }

                val organic = root.optJSONArray("organic")
                if (organic != null) {
                    for (i in 0 until minOf(6, organic.length())) {
                        val item = organic.getJSONObject(i)
                        val title = item.optString("title", "")
                        val snippet = item.optString("snippet", "")
                        val link = item.optString("link", "")
                        if (snippet.isNotBlank()) {
                            val platform = detectPlatformTag(link, "Google")
                            out.add(ResearchSource("$platform: $title", snippet, link))
                        }
                    }
                }
                out
            } catch (_: Exception) {
                emptyList()
            }
        }

    private suspend fun fetchNewsApiSources(query: String, newsApiKey: String?): List<ResearchSource> =
        withContext(Dispatchers.IO) {
            val cleanKey = newsApiKey?.trim().orEmpty()
            if (!CelestraV4LiveDataClient.isConfiguredSecretKey(cleanKey)) return@withContext emptyList()
            val low = query.lowercase(Locale.US)
            val isNewsRelated = low.contains("news") || low.contains("headline") ||
                low.contains("breaking") || low.contains("update") ||
                low.contains("today") || low.contains("latest") ||
                low.contains("current") || low.contains("world")
            if (!isNewsRelated) return@withContext emptyList()

            try {
                val cleanedTopic = query
                    .replace(
                        Regex("""(?i)\b(please|get|fetch|give|show|tell|me|real|update|updates|about|on|for|the|latest|recent|breaking|current|today|today's|news|headlines?)\b"""),
                        " "
                    )
                    .replace(Regex("""[^A-Za-z0-9\s-]"""), " ")
                    .replace(Regex("""\s+"""), " ")
                    .trim()

                val url = if (cleanedTopic.length >= 2) {
                    val encoded = URLEncoder.encode(cleanedTopic, "UTF-8")
                    "https://newsapi.org/v2/everything?q=$encoded&language=en&sortBy=publishedAt&pageSize=6"
                } else {
                    "https://newsapi.org/v2/top-headlines?language=en&pageSize=6"
                }

                val request = Request.Builder()
                    .url(url)
                    .addHeader("X-Api-Key", cleanKey)
                    .addHeader("User-Agent", browserUserAgent)
                    .get()
                    .build()

                val response = client.newCall(request).execute()
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful || body.isBlank()) return@withContext emptyList()
                parseNewsApiResearchSources(body)
            } catch (_: Exception) {
                emptyList()
            }
        }

    fun parseNewsApiResearchSources(json: String): List<ResearchSource> {
        return try {
            val root = CelestraV4LiveDataClient.newsApiAdapter.fromJson(json) ?: return emptyList()
            if (root.status.equals("error", ignoreCase = true)) return emptyList()
            root.articles.orEmpty().take(6).mapNotNull { item ->
                val title = item.title?.trim().orEmpty()
                if (title.isBlank() || title == "[Removed]") return@mapNotNull null
                val sourceName = item.source?.name?.trim().orEmpty().ifBlank { "NewsAPI" }
                val desc = item.description?.trim().orEmpty().ifBlank { title }
                val link = item.url?.trim().orEmpty().ifBlank { null }
                val img = item.urlToImage?.trim().orEmpty().takeIf { it.startsWith("http") }
                ResearchSource(
                    title = "$sourceName: $title",
                    snippet = desc.take(300),
                    url = link,
                    imageUrl = img
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private suspend fun fetchGoogleNewsRss(query: String): List<ResearchSource> =
        withContext(Dispatchers.IO) {
            try {
                val encoded = URLEncoder.encode(query, "UTF-8")
                val url = "https://news.google.com/rss/search?q=$encoded&hl=en-US&gl=US&ceid=US:en"
                val request = Request.Builder()
                    .url(url)
                    .addHeader("User-Agent", browserUserAgent)
                    .get()
                    .build()
                val response = client.newCall(request).execute()
                val xml = response.body?.string().orEmpty()
                if (!response.isSuccessful || xml.isBlank()) return@withContext emptyList()
                parseGoogleNewsRss(xml)
            } catch (_: Exception) {
                emptyList()
            }
        }

    private suspend fun fetchDuckDuckGoInstant(query: String): List<ResearchSource> =
        withContext(Dispatchers.IO) {
            try {
                val encoded = URLEncoder.encode(query, "UTF-8")
                val url = "https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1"
                val request = Request.Builder().url(url).get().build()
                val response = client.newCall(request).execute()
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful || body.isBlank()) return@withContext emptyList()

                val root = JSONObject(body)
                val out = mutableListOf<ResearchSource>()
                val abstractText = root.optString("AbstractText", "").trim()
                val heading = root.optString("Heading", "").trim()
                val abstractUrl = root.optString("AbstractURL", "").trim()
                val rawImage = root.optString("Image", "").trim().let { img ->
                    when {
                        img.startsWith("http") -> img
                        img.startsWith("/") -> "https://duckduckgo.com$img"
                        else -> null
                    }
                }
                if (abstractText.isNotBlank()) {
                    out.add(
                        ResearchSource(
                            title = if (heading.isNotBlank()) "Web Reference: $heading" else "Web Reference",
                            snippet = abstractText,
                            url = abstractUrl.ifBlank { null },
                            imageUrl = rawImage
                        )
                    )
                }

                val related = root.optJSONArray("RelatedTopics")
                if (related != null) {
                    for (i in 0 until minOf(2, related.length())) {
                        val obj = related.optJSONObject(i) ?: continue
                        val text = obj.optString("Text", "").trim()
                        val firstUrl = obj.optString("FirstURL", "").trim()
                        if (text.isNotBlank()) {
                            out.add(ResearchSource("Web Context", text, firstUrl.ifBlank { null }))
                        }
                    }
                }
                out
            } catch (_: Exception) {
                emptyList()
            }
        }

    private suspend fun fetchYouTubeResults(query: String): List<ResearchSource> =
        withContext(Dispatchers.IO) {
            val ytDirect = try {
                val encoded = URLEncoder.encode(query, "UTF-8")
                val req = Request.Builder()
                    .url("https://www.youtube.com/results?search_query=$encoded")
                    .addHeader("User-Agent", browserUserAgent)
                    .addHeader("Accept-Language", "en-US,en;q=0.9")
                    .get()
                    .build()
                val resp = client.newCall(req).execute()
                val html = resp.body?.string().orEmpty()
                if (resp.isSuccessful && html.isNotBlank()) parseYouTubeHtml(html) else emptyList()
            } catch (_: Exception) {
                emptyList()
            }

            if (ytDirect.isNotEmpty()) return@withContext ytDirect
            fetchDuckDuckGoHtml("$query site:youtube.com", "YouTube")
        }

    private suspend fun fetchDuckDuckGoHtml(query: String, fallbackTag: String): List<ResearchSource> =
        withContext(Dispatchers.IO) {
            try {
                val encoded = URLEncoder.encode(query, "UTF-8")
                val req = Request.Builder()
                    .url("https://html.duckduckgo.com/html/?q=$encoded")
                    .addHeader("User-Agent", browserUserAgent)
                    .addHeader("Accept-Language", "en-US,en;q=0.9")
                    .get()
                    .build()
                val resp = client.newCall(req).execute()
                val html = resp.body?.string().orEmpty()
                if (!resp.isSuccessful || html.isBlank()) return@withContext emptyList()
                parseDuckDuckGoHtmlResults(html, fallbackTag)
            } catch (_: Exception) {
                emptyList()
            }
        }

    fun detectPlatformTag(url: String?, fallback: String = "Google Web"): String {
        val lower = url.orEmpty().lowercase(Locale.US)
        return when {
            lower.contains("owasp.org") -> "OWASP"
            lower.contains("cisa.gov") -> "CISA"
            lower.contains("nvd.nist.gov") -> "NVD"
            lower.contains("nist.gov") -> "NIST"
            lower.contains("cisecurity.org") -> "CIS Security"
            lower.contains("ic3.gov") || lower.contains("reportfraud.ftc.gov") -> "Fraud Reporting"
            lower.contains("youtube.com") || lower.contains("youtu.be") -> "YouTube"
            lower.contains("tiktok.com") -> "TikTok"
            lower.contains("twitter.com") || lower.contains("x.com/") -> "Twitter/X"
            lower.contains("facebook.com") || lower.contains("fb.watch") || lower.contains("fb.com") -> "Facebook"
            lower.contains("instagram.com") -> "Instagram"
            lower.contains("wikipedia.org") -> "Wikipedia"
            lower.contains("google.com") -> "Google"
            else -> fallback
        }
    }

    fun parseGoogleNewsRss(xml: String): List<ResearchSource> {
        val itemRegex = Regex("""<item>(.*?)</item>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val titleRegex = Regex("""<title>(.*?)</title>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val linkRegex = Regex("""<link>(.*?)</link>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))

        return itemRegex.findAll(xml).take(4).mapNotNull { match ->
            val block = match.groupValues[1]
            val rawTitle = titleRegex.find(block)?.groupValues?.get(1).orEmpty()
            val cleanTitle = cleanHtmlText(rawTitle.removePrefix("<![CDATA[").removeSuffix("]]>"))
            val link = cleanHtmlText(linkRegex.find(block)?.groupValues?.get(1).orEmpty())
            if (cleanTitle.isBlank()) null
            else ResearchSource("Google News", cleanTitle, link.ifBlank { null })
        }.toList()
    }

    fun parseYouTubeHtml(html: String): List<ResearchSource> {
        val marker = "var ytInitialData = "
        val start = html.indexOf(marker)
        if (start == -1) return emptyList()
        val jsonStart = start + marker.length
        val end = html.indexOf(";</script>", jsonStart)
        if (end == -1 || end <= jsonStart) return emptyList()

        return try {
            val jsonStr = html.substring(jsonStart, end)
            val root = JSONObject(jsonStr)
            val sections = root
                .optJSONObject("contents")
                ?.optJSONObject("twoColumnSearchResultsRenderer")
                ?.optJSONObject("primaryContents")
                ?.optJSONObject("sectionListRenderer")
                ?.optJSONArray("contents") ?: return emptyList()

            val results = mutableListOf<ResearchSource>()
            for (s in 0 until sections.length()) {
                val items = sections.optJSONObject(s)
                    ?.optJSONObject("itemSectionRenderer")
                    ?.optJSONArray("contents") ?: continue
                for (i in 0 until items.length()) {
                    val video = items.optJSONObject(i)?.optJSONObject("videoRenderer") ?: continue
                    val videoId = video.optString("videoId", "")
                    val title = video.optJSONObject("title")
                        ?.optJSONArray("runs")
                        ?.optJSONObject(0)
                        ?.optString("text", "")
                        .orEmpty()
                    val channel = video.optJSONObject("ownerText")
                        ?.optJSONArray("runs")
                        ?.optJSONObject(0)
                        ?.optString("text", "")
                        .orEmpty()
                    val snippetRuns = video.optJSONArray("detailedMetadataSnippets")
                        ?.optJSONObject(0)
                        ?.optJSONObject("snippetText")
                        ?.optJSONArray("runs")
                    val desc = buildString {
                        if (snippetRuns != null) {
                            for (r in 0 until snippetRuns.length()) {
                                append(snippetRuns.optJSONObject(r)?.optString("text", ""))
                            }
                        }
                    }.trim()

                    if (title.isNotBlank() && videoId.isNotBlank()) {
                        val summary = buildString {
                            append(title)
                            if (channel.isNotBlank()) append(" (Channel: $channel)")
                            if (desc.isNotBlank()) append(" — $desc")
                        }
                        results.add(
                            ResearchSource(
                                title = "YouTube: $title",
                                snippet = summary,
                                url = "https://www.youtube.com/watch?v=$videoId",
                                imageUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
                            )
                        )
                    }
                    if (results.size >= 3) return results
                }
            }
            results
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun parseDuckDuckGoHtmlResults(html: String, fallbackTag: String = "Web"): List<ResearchSource> {
        val anchorRegex = Regex(
            """<a[^>]*class="[^"]*result__a[^"]*"[^>]*href="([^"]+)"[^>]*>(.*?)</a>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        val snippetRegex = Regex(
            """<a[^>]*class="[^"]*result__snippet[^"]*"[^>]*>(.*?)</a>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )

        val anchors = anchorRegex.findAll(html).toList()
        val snippets = snippetRegex.findAll(html).toList()

        return anchors.take(4).mapIndexedNotNull { idx, match ->
            val rawHref = cleanHtmlText(match.groupValues[1])
            val resolvedUrl = unwrapDuckDuckGoRedirect(rawHref)
            val title = cleanHtmlText(match.groupValues[2])
            val snippet = cleanHtmlText(snippets.getOrNull(idx)?.groupValues?.get(1).orEmpty())
            if (title.isBlank() && snippet.isBlank()) null
            else {
                val platform = detectPlatformTag(resolvedUrl, fallbackTag)
                ResearchSource(
                    title = "$platform: $title".trimEnd(':', ' '),
                    snippet = snippet.ifBlank { title },
                    url = resolvedUrl.ifBlank { null }
                )
            }
        }
    }

    private fun unwrapDuckDuckGoRedirect(rawHref: String): String {
        val normalized = if (rawHref.startsWith("//")) "https:$rawHref" else rawHref
        val idx = normalized.indexOf("uddg=")
        if (idx == -1) return normalized
        val encoded = normalized.substring(idx + 5).substringBefore("&")
        return try {
            URLDecoder.decode(encoded, "UTF-8")
        } catch (_: Exception) {
            normalized
        }
    }

    private fun cleanHtmlText(input: String): String {
        return input
            .replace(Regex("<[^>]+>"), " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&#x27;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }
}
