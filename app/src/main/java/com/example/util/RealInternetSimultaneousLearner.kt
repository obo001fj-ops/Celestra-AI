package com.example.util

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class InternetSourceDescriptor(
    val name: String,
    val scope: String,
    val location: String = "OUTSIDE - NOT IN CORE"
)

data class InternetDrawRecord(
    val topic: String,
    val sourcesUsed: List<String>,
    val fromLocation: String = "REAL INTERNET - OUTSIDE - NOT IN CORE",
    val mode: String = "FETCH + LEARN SIMULTANEOUSLY",
    val fetchedIso: String
)

data class SimultaneousLearnRecord(
    val topic: String,
    val distilledInsight: String,
    val sourceCount: Int,
    val learnedIso: String
)

data class RealInternetLearnState(
    val level: Int = 1,
    val fetchedDraws: List<InternetDrawRecord> = emptyList(),
    val learnedItems: List<SimultaneousLearnRecord> = emptyList()
)

data class SimultaneousLearnResult(
    val topic: String,
    val normalizedQuery: String,
    val fetchedBanner: String,
    val learnedInsight: String,
    val previousMemory: SimultaneousLearnRecord?,
    val sourcesUsed: List<String>,
    val fetchedCount: Int,
    val learnedCount: Int,
    val level: Int,
    val isLiveSuccess: Boolean,
    val internetLocationTag: String = "OUTSIDE - NOT IN CORE"
)

object RealInternetSimultaneousLearner {

    const val PREFS_KEY = "celestra_real_internet_sim_learn"

    val OUTSIDE_INTERNET_SOURCES: List<InternetSourceDescriptor> = listOf(
        InternetSourceDescriptor("Google / Web Search", "Real-Time Web Results"),
        InternetSourceDescriptor("News RSS (BBC, CNN, Al Jazeera, Channels TV)", "Breaking News Today"),
        InternetSourceDescriptor("Wikipedia", "Open Encyclopedia"),
        InternetSourceDescriptor("CoinGecko API", "Live Crypto Market Prices"),
        InternetSourceDescriptor("Open-Meteo", "Live Weather & Forecasts"),
        InternetSourceDescriptor("OpenAlex", "Peer-Reviewed Research Papers"),
        InternetSourceDescriptor("Hacker News / GitHub", "Tech & Developer Pulse"),
        InternetSourceDescriptor("YouTube / Social", "Public Video & Trend Feeds")
    )

    private val moshi: Moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()

    private val stateAdapter = moshi.adapter(RealInternetLearnState::class.java)

    private fun nowIso(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())

    fun decodeState(json: String?): RealInternetLearnState {
        if (json.isNullOrBlank()) return RealInternetLearnState()
        return try {
            val parsed = stateAdapter.fromJson(json) ?: return RealInternetLearnState()
            parsed.copy(
                level = parsed.level.coerceAtLeast(1),
                fetchedDraws = parsed.fetchedDraws.takeLast(150),
                learnedItems = parsed.learnedItems.takeLast(150)
            )
        } catch (_: Exception) {
            RealInternetLearnState()
        }
    }

    fun encodeState(state: RealInternetLearnState): String {
        return stateAdapter.toJson(
            state.copy(
                fetchedDraws = state.fetchedDraws.takeLast(150),
                learnedItems = state.learnedItems.takeLast(150)
            )
        )
    }

    fun buildNormalizedQuery(rawPrompt: String): String {
        val trimmed = rawPrompt.trim()
        val low = trimmed.lowercase(Locale.US)
        if (low == "go real internet" || low == "real internet" || low == "learn simultaneously" || low == "internet outside") {
            return "latest world technology and Nigeria news today"
        }
        val cleaned = trimmed
            .replace(Regex("""(?i)\b(go real internet|outside internet|not in core|learn simultaneously|simultaneously)\b"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        return cleaned.ifBlank { "latest world news today" }
    }

    fun findLearnedMemory(state: RealInternetLearnState, rawQuery: String): SimultaneousLearnRecord? {
        val tokens = buildNormalizedQuery(rawQuery)
            .lowercase(Locale.US)
            .split(Regex("""\W+"""))
            .filter { it.length >= 3 }
            .toSet()
        if (tokens.isEmpty()) return null
        return state.learnedItems.lastOrNull { item ->
            val itemTokens = item.topic.lowercase(Locale.US)
                .split(Regex("""\W+"""))
                .filter { it.length >= 3 }
                .toSet()
            tokens.intersect(itemTokens).isNotEmpty()
        }
    }

    fun distillInsight(topic: String, fetchedText: String): String {
        val clean = fetchedText
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.startsWith("http", ignoreCase = true) }
            .take(4)
            .joinToString(" | ")
            .take(320)
            .trim()
        return if (clean.isNotBlank()) {
            "Learned from outside real internet on \"$topic\": $clean"
        } else {
            "Queried outside real internet for \"$topic\"."
        }
    }

    fun recordFetchAndLearnSimultaneously(
        state: RealInternetLearnState,
        rawTopic: String,
        normalizedQuery: String,
        fetchedText: String,
        sourcesUsed: List<String>,
        isLiveSuccess: Boolean
    ): Pair<SimultaneousLearnResult, RealInternetLearnState> {
        val previous = findLearnedMemory(state, rawTopic)
        if (!isLiveSuccess) {
            val result = SimultaneousLearnResult(
                topic = rawTopic.trim().ifBlank { normalizedQuery },
                normalizedQuery = normalizedQuery,
                fetchedBanner = fetchedText,
                learnedInsight = previous?.distilledInsight
                    ?: "No external web result fetched right now — simultaneous learning waits for live internet data.",
                previousMemory = previous,
                sourcesUsed = sourcesUsed,
                fetchedCount = state.fetchedDraws.size,
                learnedCount = state.learnedItems.size,
                level = state.level,
                isLiveSuccess = false
            )
            return result to state
        }

        val stamp = nowIso()
        val cleanSources = sourcesUsed.ifEmpty { listOf("External Web API") }.distinct()
        val draw = InternetDrawRecord(
            topic = normalizedQuery,
            sourcesUsed = cleanSources,
            fetchedIso = stamp
        )
        val insight = distillInsight(normalizedQuery, fetchedText)
        val learn = SimultaneousLearnRecord(
            topic = normalizedQuery,
            distilledInsight = insight,
            sourceCount = cleanSources.size,
            learnedIso = stamp
        )

        val nextDraws = (state.fetchedDraws + draw).takeLast(150)
        val nextLearned = (state.learnedItems + learn).takeLast(150)
        val nextLevel = maxOf(state.level, 1 + (nextLearned.size / 2))
        val nextState = state.copy(
            level = nextLevel,
            fetchedDraws = nextDraws,
            learnedItems = nextLearned
        )

        val result = SimultaneousLearnResult(
            topic = rawTopic.trim().ifBlank { normalizedQuery },
            normalizedQuery = normalizedQuery,
            fetchedBanner = fetchedText,
            learnedInsight = insight,
            previousMemory = previous,
            sourcesUsed = cleanSources,
            fetchedCount = nextDraws.size,
            learnedCount = nextLearned.size,
            level = nextLevel,
            isLiveSuccess = true
        )
        return result to nextState
    }

    fun isGoRealInternetOrSimultaneousLearnIntent(raw: String): Boolean {
        val low = raw.trim().lowercase(Locale.US)
        return low.contains("go real internet") ||
            low.contains("real internet") ||
            low.contains("outside internet") ||
            low.contains("not in core") ||
            low.contains("learn simultaneously") ||
            low.contains("price of") ||
            low.contains("news today") ||
            low.contains("latest news") ||
            low.contains("garri")
    }
}
