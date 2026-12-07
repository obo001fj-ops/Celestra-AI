package com.example.data.api

import com.example.BuildConfig
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

internal data class NewsApiSourceDto(val name: String? = null)
internal data class NewsApiArticleDto(
    val source: NewsApiSourceDto? = null,
    val title: String? = null,
    val description: String? = null,
    val url: String? = null,
    val urlToImage: String? = null,
    val publishedAt: String? = null
)
internal data class NewsApiPayloadDto(
    val status: String? = null,
    val message: String? = null,
    val articles: List<NewsApiArticleDto>? = null
)

internal data class OpenWeatherMainDto(
    val temp: Double? = null,
    val feels_like: Double? = null,
    val humidity: Int? = null
)
internal data class OpenWeatherWindDto(val speed: Double? = null)
internal data class OpenWeatherCondDto(val main: String? = null, val description: String? = null)
internal data class OpenWeatherSysDto(val country: String? = null)
internal data class OpenWeatherPayloadDto(
    val cod: Any? = null,
    val message: String? = null,
    val name: String? = null,
    val sys: OpenWeatherSysDto? = null,
    val main: OpenWeatherMainDto? = null,
    val wind: OpenWeatherWindDto? = null,
    val weather: List<OpenWeatherCondDto>? = null
)

internal data class WeatherApiComLocDto(
    val name: String? = null,
    val country: String? = null,
    val localtime: String? = null
)
internal data class WeatherApiComCondDto(val text: String? = null)
internal data class WeatherApiComCurrDto(
    val temp_c: Double? = null,
    val feelslike_c: Double? = null,
    val humidity: Int? = null,
    val wind_kph: Double? = null,
    val last_updated: String? = null,
    val condition: WeatherApiComCondDto? = null
)
internal data class WeatherApiComErrDto(val message: String? = null)
internal data class WeatherApiComPayloadDto(
    val error: WeatherApiComErrDto? = null,
    val location: WeatherApiComLocDto? = null,
    val current: WeatherApiComCurrDto? = null
)

internal data class OpenMeteoGeoResultDto(
    val name: String? = null,
    val country: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null
)
internal data class OpenMeteoGeoResponseDto(val results: List<OpenMeteoGeoResultDto>? = null)
internal data class OpenMeteoCurrentWeatherDto(
    val temperature: Double? = null,
    val windspeed: Double? = null,
    val time: String? = null
)
internal data class OpenMeteoForecastResponseDto(val current_weather: OpenMeteoCurrentWeatherDto? = null)

class CelestraV4LiveDataClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    sealed class LiveFetchResult {
        data class Success(val bannerSummary: String, val feedType: String) : LiveFetchResult()
        data class Error(val message: String) : LiveFetchResult()
    }

    suspend fun fetchLive(feedType: String, queryHint: String = ""): LiveFetchResult = withContext(Dispatchers.IO) {
        try {
            when (feedType.lowercase(Locale.US)) {
                "crypto" -> fetchCrypto()
                "tech" -> fetchTechNews()
                "news" -> fetchNewsApiHeadlines(queryHint)
                "science" -> fetchScience()
                "research" -> fetchResearchPapers(queryHint.ifBlank { "artificial intelligence medicine" })
                "weather" -> fetchWeather(queryHint)
                else -> LiveFetchResult.Error("Unknown live feed type: $feedType")
            }
        } catch (e: Exception) {
            LiveFetchResult.Error(
                "⚠️ Live fetch failed (${e.localizedMessage ?: "network error"}). Tap retry when internet is active."
            )
        }
    }

    /**
     * Deep Real-Time Web API bundler: detects single or combined live requests
     * (e.g. "Live crypto + live tech news + live science" or "Research paper on AI in medicine")
     * and fetches all requested APIs concurrently.
     */
    suspend fun fetchDeepRealTimeBundle(rawPrompt: String): LiveFetchResult = coroutineScope {
        val low = rawPrompt.lowercase(Locale.US)
        val wantsResearch = low.contains("research") || low.contains("paper") || low.contains("arxiv") || low.contains("study on") || low.contains("journal")
        val wantsWeather = low.contains("weather") || low.contains("temperature") || low.contains("forecast")
        val wantsCrypto = low.contains("crypto") || low.contains("bitcoin") || low.contains("btc") || low.contains("eth") || low.contains("price") || low.contains("market")
        val wantsNews = low.contains("news") || low.contains("headline") || low.contains("breaking") || low.contains("current events")
        val wantsTech = low.contains("tech") || low.contains("hacker") || (low.contains("news") && !isConfiguredSecretKey(BuildConfig.NEWS_API_KEY))
        val wantsScience = low.contains("science") || low.contains("physics") || low.contains("biology")

        if (wantsResearch && !wantsCrypto && !wantsTech && !wantsNews) {
            return@coroutineScope fetchLive("research", extractTopic(rawPrompt))
        }
        if (wantsWeather && !wantsCrypto && !wantsTech && !wantsScience && !wantsNews) {
            return@coroutineScope fetchLive("weather", extractWeatherCity(rawPrompt))
        }

        val tasks = mutableListOf<kotlinx.coroutines.Deferred<LiveFetchResult>>()
        if (wantsNews && isConfiguredSecretKey(BuildConfig.NEWS_API_KEY)) {
            tasks += async { fetchLive("news", rawPrompt) }
        }
        if (wantsCrypto) tasks += async { fetchLive("crypto") }
        if (wantsTech) tasks += async { fetchLive("tech") }
        if (wantsScience) tasks += async { fetchLive("science") }
        if (wantsResearch) tasks += async { fetchLive("research", extractTopic(rawPrompt)) }
        if (wantsWeather) tasks += async { fetchLive("weather", extractWeatherCity(rawPrompt)) }

        if (tasks.isEmpty()) {
            return@coroutineScope fetchLive("crypto")
        }
        if (tasks.size == 1) {
            return@coroutineScope tasks.first().await()
        }

        val results = tasks.map { it.await() }
        val successes = results.filterIsInstance<LiveFetchResult.Success>()
        if (successes.isEmpty()) {
            results.filterIsInstance<LiveFetchResult.Error>().firstOrNull()
                ?: LiveFetchResult.Error("⚠️ Live web APIs unavailable right now.")
        } else {
            val combinedBanner = successes.joinToString("\n\n") { it.bannerSummary }
            LiveFetchResult.Success(bannerSummary = combinedBanner, feedType = "bundle")
        }
    }

    private fun extractNewsSearchTopic(rawPrompt: String): String {
        return rawPrompt
            .replace(
                Regex("""(?i)\b(please|get|fetch|give|show|tell|me|real|update|updates|about|on|for|the|latest|recent|breaking|current|today|today's|news|headlines?|world)\b"""),
                " "
            )
            .replace(Regex("""[^A-Za-z0-9\s-]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    fun fetchNewsApiHeadlines(
        rawPrompt: String = "",
        apiKey: String = BuildConfig.NEWS_API_KEY
    ): LiveFetchResult {
        val cleanKey = apiKey.trim()
        if (!isConfiguredSecretKey(cleanKey)) {
            return LiveFetchResult.Error("⚠️ NEWS_API_KEY is not configured yet in the Secrets panel.")
        }
        val topic = extractNewsSearchTopic(rawPrompt)
        val primaryUrl = if (topic.length >= 2) {
            val encoded = URLEncoder.encode(topic, "UTF-8")
            "https://newsapi.org/v2/everything?q=$encoded&language=en&sortBy=publishedAt&pageSize=6"
        } else {
            "https://newsapi.org/v2/top-headlines?language=en&pageSize=6"
        }

        val primaryResult = executeNewsApiRequest(primaryUrl, cleanKey, topic)
        if (primaryResult is LiveFetchResult.Success) {
            return primaryResult
        }
        if (topic.length >= 2) {
            val fallbackHeadlines = executeNewsApiRequest(
                url = "https://newsapi.org/v2/top-headlines?language=en&pageSize=6",
                apiKey = cleanKey,
                topic = ""
            )
            if (fallbackHeadlines is LiveFetchResult.Success) {
                return fallbackHeadlines
            }
        }
        return primaryResult
    }

    private fun executeNewsApiRequest(
        url: String,
        apiKey: String,
        topic: String
    ): LiveFetchResult {
        val req = Request.Builder()
            .url(url)
            .header("X-Api-Key", apiKey)
            .header("User-Agent", "CelestraAI/11.0 (Android; Real-Time News Client)")
            .build()
        return client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val apiMsg = try {
                    newsApiAdapter.fromJson(body)?.message.orEmpty()
                } catch (_: Exception) {
                    ""
                }
                val suffix = if (apiMsg.isNotBlank()) " — $apiMsg" else ""
                LiveFetchResult.Error("⚠️ NewsAPI returned HTTP ${resp.code}$suffix.")
            } else {
                val label = if (topic.length >= 2) {
                    "📰 LIVE NEWS — \"$topic\" (NewsAPI):"
                } else {
                    "📰 LIVE TOP HEADLINES (NewsAPI):"
                }
                parseNewsApiJson(body, label)
            }
        }
    }

    private fun extractTopic(rawPrompt: String): String {
        return rawPrompt
            .replace(Regex("""(?i)\b(find|get|fetch|search|show|me|a|an|the|latest|recent|live|research|papers?|studies?|study|journal|articles?|on|about|for)\b"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .ifBlank { "AI in medicine" }
    }

    private fun fetchCrypto(): LiveFetchResult {
        val url = "https://api.coingecko.com/api/v3/simple/price?ids=bitcoin,ethereum,solana,dogecoin&vs_currencies=usd&include_24hr_change=true"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "CelestraAI/4.0 (Android; Co-Developer Live Feed)")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                return LiveFetchResult.Error("⚠️ CoinGecko API returned HTTP ${resp.code}.")
            }
            val body = resp.body?.string().orEmpty()
            val root = JSONObject(body)
            val btc = root.optJSONObject("bitcoin")
            val eth = root.optJSONObject("ethereum")
            val sol = root.optJSONObject("solana")
            val doge = root.optJSONObject("dogecoin")
            val timeStr = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())

            val btcPrice = btc?.optDouble("usd", 0.0) ?: 0.0
            val btcChg = btc?.optDouble("usd_24h_change", 0.0) ?: 0.0
            val ethPrice = eth?.optDouble("usd", 0.0) ?: 0.0
            val solPrice = sol?.optDouble("usd", 0.0) ?: 0.0
            val dogePrice = doge?.optDouble("usd", 0.0) ?: 0.0

            val summary = buildString {
                appendLine("💰 LIVE CRYPTO - $timeStr (CoinGecko):")
                append(
                    String.format(
                        Locale.US,
                        "BTC: $%,.2f (%+.2f%%) • ETH: $%,.2f • SOL: $%,.2f • DOGE: $%.4f",
                        btcPrice, btcChg, ethPrice, solPrice, dogePrice
                    )
                )
            }
            return LiveFetchResult.Success(summary, "crypto")
        }
    }

    private fun fetchTechNews(): LiveFetchResult {
        val url = "https://hn.algolia.com/api/v1/search?query=AI&tags=story&hitsPerPage=5"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "CelestraAI/4.0 (Android; Co-Developer Live Feed)")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                return LiveFetchResult.Error("⚠️ Hacker News API returned HTTP ${resp.code}.")
            }
            val body = resp.body?.string().orEmpty()
            val hits = JSONObject(body).optJSONArray("hits")
            val lines = mutableListOf<String>()
            if (hits != null) {
                for (i in 0 until minOf(5, hits.length())) {
                    val obj = hits.optJSONObject(i) ?: continue
                    val title = obj.optString("title", "").ifBlank { obj.optString("story_title", "") }
                    val pts = obj.optInt("points", 0)
                    if (title.isNotBlank()) {
                        lines.add("• $title ($pts pts)")
                    }
                }
            }
            if (lines.isEmpty()) {
                return LiveFetchResult.Error("⚠️ No live Hacker News AI headlines returned right now.")
            }
            val summary = "🌐 LIVE TECH NEWS - Hacker News:\n" + lines.joinToString("\n")
            return LiveFetchResult.Success(summary, "tech")
        }
    }

    private fun fetchScience(): LiveFetchResult {
        val url = "https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch=science%20discovery%202026&format=json&origin=*&srlimit=5"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "CelestraAI/4.0 (Android; Co-Developer Live Feed)")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                return LiveFetchResult.Error("⚠️ Wikipedia Science API returned HTTP ${resp.code}.")
            }
            val body = resp.body?.string().orEmpty()
            val searchArr = JSONObject(body)
                .optJSONObject("query")
                ?.optJSONArray("search")
            val lines = mutableListOf<String>()
            if (searchArr != null) {
                for (i in 0 until minOf(5, searchArr.length())) {
                    val obj = searchArr.optJSONObject(i) ?: continue
                    val title = obj.optString("title", "")
                    val snippet = obj.optString("snippet", "")
                        .replace(Regex("<[^>]*>"), "")
                        .replace("&quot;", "\"")
                        .replace("&amp;", "&")
                        .take(80)
                    if (title.isNotBlank()) {
                        lines.add("• $title — $snippet...")
                    }
                }
            }
            if (lines.isEmpty()) {
                return LiveFetchResult.Error("⚠️ No live Wikipedia science articles returned right now.")
            }
            val summary = "🔬 LIVE SCIENCE - Wikipedia:\n" + lines.joinToString("\n")
            return LiveFetchResult.Success(summary, "science")
        }
    }

    private fun fetchResearchPapers(topic: String): LiveFetchResult {
        val encoded = URLEncoder.encode(topic.trim().ifBlank { "artificial intelligence medicine" }, "UTF-8")
        // 1. Primary: OpenAlex peer-reviewed works API (JSON, cited_by_count)
        try {
            val openAlexUrl = "https://api.openalex.org/works?search=$encoded&per-page=4&sort=cited_by_count:desc"
            val req = Request.Builder()
                .url(openAlexUrl)
                .header("User-Agent", "CelestraAI/11.0 (Android; Research Client)")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    val results = JSONObject(body).optJSONArray("results")
                    val lines = mutableListOf<String>()
                    if (results != null) {
                        for (i in 0 until minOf(4, results.length())) {
                            val obj = results.optJSONObject(i) ?: continue
                            val title = obj.optString("title", "").trim()
                            val year = obj.optInt("publication_year", 0)
                            val cited = obj.optInt("cited_by_count", 0)
                            val authors = obj.optJSONArray("authorships")
                            val firstAuthor = authors?.optJSONObject(0)
                                ?.optJSONObject("author")
                                ?.optString("display_name", "")
                                .orEmpty()
                            if (title.isNotBlank()) {
                                val meta = listOfNotNull(
                                    firstAuthor.takeIf { it.isNotBlank() },
                                    year.takeIf { it > 0 }?.toString(),
                                    "${cited} citations".takeIf { cited > 0 }
                                ).joinToString(" • ")
                                lines.add("• $title${if (meta.isNotBlank()) " ($meta)" else ""}")
                            }
                        }
                    }
                    if (lines.isNotEmpty()) {
                        return LiveFetchResult.Success(
                            bannerSummary = "📚 LIVE RESEARCH PAPERS — OpenAlex (\"$topic\"):\n" + lines.joinToString("\n"),
                            feedType = "research"
                        )
                    }
                }
            }
        } catch (_: Exception) {
        }

        // 2. Fallback: arXiv Live Atom API
        val arxivUrl = "https://export.arxiv.org/api/query?search_query=all:$encoded&start=0&max_results=4"
        val arxivReq = Request.Builder()
            .url(arxivUrl)
            .header("User-Agent", "CelestraAI/11.0 (Android; arXiv Client)")
            .build()
        client.newCall(arxivReq).execute().use { resp ->
            if (!resp.isSuccessful) {
                return LiveFetchResult.Error("⚠️ Research paper APIs returned HTTP ${resp.code}.")
            }
            val xml = resp.body?.string().orEmpty()
            val entryMatches = Regex("""<entry>(.*?)</entry>""", RegexOption.DOT_MATCHES_ALL).findAll(xml)
            val lines = mutableListOf<String>()
            for (m in entryMatches.take(4)) {
                val block = m.groupValues[1]
                val title = Regex("""<title>(.*?)</title>""", RegexOption.DOT_MATCHES_ALL)
                    .find(block)?.groupValues?.getOrNull(1)?.replace(Regex("""\s+"""), " ")?.trim().orEmpty()
                val published = Regex("""<published>(\d{4})""")
                    .find(block)?.groupValues?.getOrNull(1).orEmpty()
                if (title.isNotBlank()) {
                    lines.add("• $title${if (published.isNotBlank()) " ($published)" else ""}")
                }
            }
            if (lines.isEmpty()) {
                return LiveFetchResult.Error("⚠️ No live research papers found for \"$topic\".")
            }
            return LiveFetchResult.Success(
                bannerSummary = "📚 LIVE RESEARCH PAPERS — arXiv (\"$topic\"):\n" + lines.joinToString("\n"),
                feedType = "research"
            )
        }
    }

    fun fetchWeather(
        cityQuery: String,
        apiKey: String = BuildConfig.WEATHER_API_KEY
    ): LiveFetchResult {
        val safeCity = cityQuery.trim().ifBlank { "Lagos" }
        val encoded = URLEncoder.encode(safeCity, "UTF-8")
        val cleanKey = apiKey.trim()

        if (isConfiguredSecretKey(cleanKey)) {
            // 1. Primary keyed provider: OpenWeatherMap
            try {
                val owmUrl = "https://api.openweathermap.org/data/2.5/weather?q=$encoded&appid=$cleanKey&units=metric"
                val owmReq = Request.Builder()
                    .url(owmUrl)
                    .header("User-Agent", "CelestraAI/11.0 (Android; Real-Time Weather Client)")
                    .build()
                client.newCall(owmReq).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (resp.isSuccessful && body.isNotBlank()) {
                        val parsed = parseOpenWeatherJson(body)
                        if (parsed is LiveFetchResult.Success) {
                            return parsed
                        }
                    }
                }
            } catch (_: Exception) {
            }

            // 2. Alternate keyed provider: WeatherAPI.com
            try {
                val wApiUrl = "https://api.weatherapi.com/v1/current.json?key=$cleanKey&q=$encoded&aqi=no"
                val wApiReq = Request.Builder()
                    .url(wApiUrl)
                    .header("User-Agent", "CelestraAI/11.0 (Android; Real-Time Weather Client)")
                    .build()
                client.newCall(wApiReq).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (resp.isSuccessful && body.isNotBlank()) {
                        val parsed = parseWeatherApiComJson(body)
                        if (parsed is LiveFetchResult.Success) {
                            return parsed
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }

        // 3. Automatic zero-key fallback: Open-Meteo
        val geoUrl = "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=1&language=en&format=json"
        val geoReq = Request.Builder().url(geoUrl).header("User-Agent", "CelestraAI/11.0").build()
        client.newCall(geoReq).execute().use { geoResp ->
            if (!geoResp.isSuccessful) {
                return LiveFetchResult.Error("⚠️ Live weather geocoding returned HTTP ${geoResp.code}.")
            }
            val geoRoot = openMeteoGeoAdapter.fromJson(geoResp.body?.string().orEmpty())
            val first = geoRoot?.results?.firstOrNull()
                ?: return LiveFetchResult.Error("⚠️ Could not find location \"$safeCity\" on live weather radar.")
            val lat = first.latitude
                ?: return LiveFetchResult.Error("⚠️ Location coordinates unavailable for \"$safeCity\".")
            val lon = first.longitude
                ?: return LiveFetchResult.Error("⚠️ Location coordinates unavailable for \"$safeCity\".")
            val name = first.name?.ifBlank { safeCity } ?: safeCity
            val country = first.country.orEmpty()

            val wUrl = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current_weather=true"
            val wReq = Request.Builder().url(wUrl).header("User-Agent", "CelestraAI/11.0").build()
            client.newCall(wReq).execute().use { wResp ->
                if (!wResp.isSuccessful) {
                    return LiveFetchResult.Error("⚠️ Live forecast API returned HTTP ${wResp.code}.")
                }
                val cw = openMeteoForecastAdapter.fromJson(wResp.body?.string().orEmpty())?.current_weather
                    ?: return LiveFetchResult.Error("⚠️ Current weather unavailable for $name.")
                val tempC = cw.temperature ?: 0.0
                val windKmh = cw.windspeed ?: 0.0
                val time = cw.time.orEmpty()
                val placeLabel = listOf(name, country).filter { it.isNotBlank() }.joinToString(", ")
                return LiveFetchResult.Success(
                    bannerSummary = "🌤️ LIVE WEATHER — $placeLabel (Open-Meteo):\nTemperature: ${tempC}°C • Wind: ${windKmh} km/h • Updated: $time",
                    feedType = "weather"
                )
            }
        }
    }

    companion object {
        private val newsMoshi: Moshi = Moshi.Builder()
            .add(KotlinJsonAdapterFactory())
            .build()

        internal val newsApiAdapter = newsMoshi.adapter(NewsApiPayloadDto::class.java)
        private val openWeatherAdapter = newsMoshi.adapter(OpenWeatherPayloadDto::class.java)
        private val weatherApiComAdapter = newsMoshi.adapter(WeatherApiComPayloadDto::class.java)
        private val openMeteoGeoAdapter = newsMoshi.adapter(OpenMeteoGeoResponseDto::class.java)
        private val openMeteoForecastAdapter = newsMoshi.adapter(OpenMeteoForecastResponseDto::class.java)

        data class LagosTimeInfo(
            val date: String,
            val time: String,
            val timezone: String = "Africa/Lagos"
        )

        fun getLagosTime(): LagosTimeInfo {
            val lagosZone = java.util.TimeZone.getTimeZone("Africa/Lagos")
            val now = java.util.Date()
            val dateFmt = SimpleDateFormat("d MMMM yyyy", Locale.UK).apply { timeZone = lagosZone }
            val timeFmt = SimpleDateFormat("hh:mm:ss a", Locale.UK).apply { timeZone = lagosZone }
            return LagosTimeInfo(
                date = dateFmt.format(now),
                time = timeFmt.format(now),
                timezone = "Africa/Lagos"
            )
        }

        fun isConfiguredSecretKey(key: String?): Boolean {
            val trimmed = key?.trim().orEmpty()
            return trimmed.isNotBlank() &&
                !trimmed.startsWith("MY_") &&
                !trimmed.equals("null", ignoreCase = true)
        }

        fun isWeatherQuery(rawPrompt: String): Boolean {
            val low = rawPrompt.lowercase(Locale.US).trim()
            if (low.isBlank() || low.contains("under the weather")) return false
            return Regex("""\b(weather|forecast|temperature|humidity|rainy|raining|climate)\b""").containsMatchIn(low)
        }

        fun extractWeatherCity(rawPrompt: String): String {
            val match = Regex("""(?i)\b(?:in|for|at)\s+([a-zA-Z][a-zA-Z\s'-]{1,30})""").find(rawPrompt)
            val rawCity = match?.groupValues?.getOrNull(1).orEmpty()
                .replace(Regex("""(?i)\b(today|now|currently|tonight|tomorrow|right now|please)\b.*$"""), "")
                .replace(Regex("""[?.!,;:]+$"""), "")
                .trim()
            return rawCity.ifBlank { "Lagos" }
        }

        fun parseOpenWeatherJson(json: String): LiveFetchResult {
            return try {
                val root = openWeatherAdapter.fromJson(json)
                    ?: return LiveFetchResult.Error("⚠️ Empty OpenWeatherMap response.")
                val main = root.main
                    ?: return LiveFetchResult.Error(
                        root.message?.takeIf { it.isNotBlank() }?.let { "⚠️ $it" }
                            ?: "⚠️ Weather temperature unavailable in OpenWeatherMap response."
                    )
                val temp = main.temp
                    ?: return LiveFetchResult.Error("⚠️ Temperature missing in OpenWeatherMap response.")
                val city = root.name?.trim().orEmpty().ifBlank { "Location" }
                val country = root.sys?.country?.trim().orEmpty()
                val placeLabel = listOf(city, country).filter { it.isNotBlank() }.joinToString(", ")
                val condition = root.weather?.firstOrNull()?.description
                    ?.trim()
                    ?.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
                    ?: root.weather?.firstOrNull()?.main?.trim().orEmpty()
                val feelsLike = main.feels_like
                val humidity = main.humidity
                val windKmh = root.wind?.speed?.let { String.format(Locale.US, "%.1f", it * 3.6) }

                val parts = buildList {
                    if (condition.isNotBlank()) add("Condition: $condition")
                    val feelsTag = feelsLike?.let { String.format(Locale.US, " (Feels like %.1f°C)", it) }.orEmpty()
                    add(String.format(Locale.US, "Temperature: %.1f°C%s", temp, feelsTag))
                    humidity?.let { add("Humidity: $it%") }
                    windKmh?.let { add("Wind: $it km/h") }
                }
                LiveFetchResult.Success(
                    bannerSummary = "🌤️ LIVE WEATHER — $placeLabel (OpenWeatherMap):\n${parts.joinToString(" • ")}",
                    feedType = "weather"
                )
            } catch (e: Exception) {
                LiveFetchResult.Error("⚠️ Unable to parse OpenWeatherMap feed (${e.localizedMessage ?: "error"}).")
            }
        }

        fun parseWeatherApiComJson(json: String): LiveFetchResult {
            return try {
                val root = weatherApiComAdapter.fromJson(json)
                    ?: return LiveFetchResult.Error("⚠️ Empty WeatherAPI response.")
                root.error?.message?.takeIf { it.isNotBlank() }?.let {
                    return LiveFetchResult.Error("⚠️ $it")
                }
                val current = root.current
                    ?: return LiveFetchResult.Error("⚠️ Current weather unavailable in WeatherAPI response.")
                val tempC = current.temp_c
                    ?: return LiveFetchResult.Error("⚠️ Temperature missing in WeatherAPI response.")
                val locName = root.location?.name?.trim().orEmpty().ifBlank { "Location" }
                val locCountry = root.location?.country?.trim().orEmpty()
                val placeLabel = listOf(locName, locCountry).filter { it.isNotBlank() }.joinToString(", ")
                val condition = current.condition?.text?.trim().orEmpty()
                val feelsLike = current.feelslike_c
                val humidity = current.humidity
                val windKph = current.wind_kph
                val updated = current.last_updated?.trim().orEmpty()

                val parts = buildList {
                    if (condition.isNotBlank()) add("Condition: $condition")
                    val feelsTag = feelsLike?.let { String.format(Locale.US, " (Feels like %.1f°C)", it) }.orEmpty()
                    add(String.format(Locale.US, "Temperature: %.1f°C%s", tempC, feelsTag))
                    humidity?.let { add("Humidity: $it%") }
                    windKph?.let { add(String.format(Locale.US, "Wind: %.1f km/h", it)) }
                    if (updated.isNotBlank()) add("Updated: $updated")
                }
                LiveFetchResult.Success(
                    bannerSummary = "🌤️ LIVE WEATHER — $placeLabel (WeatherAPI):\n${parts.joinToString(" • ")}",
                    feedType = "weather"
                )
            } catch (e: Exception) {
                LiveFetchResult.Error("⚠️ Unable to parse WeatherAPI feed (${e.localizedMessage ?: "error"}).")
            }
        }

        fun parseNewsApiJson(
            json: String,
            headerLabel: String = "📰 LIVE TOP HEADLINES (NewsAPI):"
        ): LiveFetchResult {
            return try {
                val root = newsApiAdapter.fromJson(json)
                    ?: return LiveFetchResult.Error("⚠️ Empty NewsAPI response.")
                if (root.status.equals("error", ignoreCase = true)) {
                    val msg = root.message?.takeIf { it.isNotBlank() } ?: "NewsAPI request rejected."
                    return LiveFetchResult.Error("⚠️ $msg")
                }
                val lines = root.articles.orEmpty().take(6).mapNotNull { item ->
                    val title = item.title?.trim().orEmpty()
                    if (title.isBlank() || title == "[Removed]") return@mapNotNull null
                    val sourceName = item.source?.name?.trim().orEmpty()
                    val publishedDate = item.publishedAt?.take(10).orEmpty()
                    val desc = item.description.orEmpty()
                        .replace(Regex("""\s+"""), " ")
                        .trim()
                        .take(120)
                    val meta = listOf(sourceName, publishedDate).filter { it.isNotBlank() }.joinToString(" • ")
                    val metaTag = if (meta.isNotBlank()) " ($meta)" else ""
                    val descTag = if (desc.isNotBlank()) " — $desc" else ""
                    "• $title$metaTag$descTag"
                }
                if (lines.isEmpty()) {
                    LiveFetchResult.Error("⚠️ No matching live news articles returned right now.")
                } else {
                    LiveFetchResult.Success(
                        bannerSummary = "$headerLabel\n" + lines.joinToString("\n"),
                        feedType = "news"
                    )
                }
            } catch (e: Exception) {
                LiveFetchResult.Error("⚠️ Unable to parse live news feed (${e.localizedMessage ?: "error"}).")
            }
        }
    }
}
