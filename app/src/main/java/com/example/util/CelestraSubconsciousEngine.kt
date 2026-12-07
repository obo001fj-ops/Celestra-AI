package com.example.util

import android.content.SharedPreferences
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID
import kotlin.math.min
import kotlin.math.pow

/**
 * ============================================================
 * CELESTRA SUBCONSCIOUS ENGINE 2.0
 * COMPLETE UNIFIED IMPLEMENTATION
 *
 * Includes:
 * 1. Silent observation
 * 2. Mood detection
 * 3. Pattern recognition
 * 4. Associative memory
 * 5. Background consolidation
 * 6. Memory decay
 * 7. Proactive intuition
 * 8. Persistent storage
 * 9. Automatic AI pre-response integration
 * 10. Automatic post-response observation
 * ============================================================
 */

data class InteractionTrace(
    val timestamp: Long,
    val userInput: String,
    val aiResponse: String,
    val detectedMood: String = "neutral",
    val topics: List<String> = emptyList()
)

data class LatentPattern(
    val id: String,
    val key: String,
    val weight: Double,
    val lastReinforced: Long,
    val contextNotes: List<String> = emptyList(),
    val occurrences: Int = 1
)

data class SubconsciousPulse(
    val dominantMood: String = "neutral",
    val activePatterns: List<LatentPattern> = emptyList(),
    val proactiveHints: List<String> = emptyList(),
    val recentTopics: List<String> = emptyList(),
    val confidence: Double = 0.0
)

data class SubconsciousState(
    val version: Int = 2,
    val traces: List<InteractionTrace> = emptyList(),
    val patterns: List<LatentPattern> = emptyList(),
    val lastConsolidated: Long = System.currentTimeMillis()
)

interface SubconsciousStorage {
    fun readStateJson(key: String): String?
    fun writeStateJson(key: String, value: String)
    fun removeState(key: String)
}

class SharedPreferencesSubconsciousStorage(
    private val prefs: SharedPreferences
) : SubconsciousStorage {
    override fun readStateJson(key: String): String? = prefs.getString(key, null)

    override fun writeStateJson(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    override fun removeState(key: String) {
        prefs.edit().remove(key).apply()
    }
}

class SubconsciousCore(
    private val autoConsolidateMs: Long = 15_000L,
    private val storage: SubconsciousStorage? = null,
    private val scope: CoroutineScope? = null,
    private val nowProvider: () -> Long = { System.currentTimeMillis() }
) {
    private val lock = Any()
    private val storageKey = STORAGE_KEY

    private val traces = mutableListOf<InteractionTrace>()
    private val patterns = LinkedHashMap<String, LatentPattern>()
    private val decayRate = 0.96

    private var cycleJob: Job? = null

    @Volatile
    private var processing = false

    @Volatile
    private var destroyed = false

    private val _pulseState = MutableStateFlow(SubconsciousPulse())
    val pulseState: StateFlow<SubconsciousPulse> = _pulseState.asStateFlow()

    init {
        hydrate()
        _pulseState.value = getPulse()
        if (scope != null) {
            startBackgroundLoop(scope)
        }
    }

    /* ============================================================
       1. SILENT OBSERVATION
    ============================================================ */

    fun observe(userInput: String, aiResponse: String) {
        if (destroyed || userInput.isBlank()) return

        synchronized(lock) {
            if (destroyed) return
            val now = nowProvider()
            val trace = InteractionTrace(
                timestamp = now,
                userInput = userInput.take(5000),
                aiResponse = aiResponse.take(5000),
                detectedMood = inferLatentMood(userInput),
                topics = extractKeywords(userInput)
            )

            traces.add(trace)
            while (traces.size > MAX_TRACES) {
                traces.removeAt(0)
            }

            for (topic in trace.topics) {
                reinforcePatternLocked(topic, userInput, now)
            }

            _pulseState.value = buildPulseLocked(now)
        }
    }

    /* ============================================================
       2. SUBCONSCIOUS INTUITION
    ============================================================ */

    fun getPulse(): SubconsciousPulse {
        synchronized(lock) {
            return buildPulseLocked(nowProvider())
        }
    }

    private fun buildPulseLocked(now: Long): SubconsciousPulse {
        val activePatterns = patterns.values
            .map { pattern -> getDecayedPattern(pattern, now) }
            .filter { pattern -> pattern.weight >= 0.35 }
            .sortedByDescending { it.weight }
            .take(8)

        val recentTraces = traces.takeLast(10)
        val moods = recentTraces.map { it.detectedMood.ifBlank { "neutral" } }
        val dominantMood = mostFrequent(moods)

        val recentTopics = recentTraces
            .flatMap { it.topics }
            .distinct()
            .take(10)

        val proactiveHints = buildList {
            if (dominantMood == "frustrated" || dominantMood == "urgent") {
                add("Give direct, practical answers without unnecessary explanations.")
            }
            if (dominantMood == "curious") {
                add("Provide useful explanations and relevant connections.")
            }
            if (dominantMood == "happy") {
                add("Maintain a warm, natural conversational tone.")
            }
            if (activePatterns.isNotEmpty()) {
                add("Relevant recurring interests: " + activePatterns.joinToString(", ") { it.key })
            }
            if (recentTopics.isNotEmpty()) {
                add("Recent conversation context: " + recentTopics.joinToString(", "))
            }
        }

        return SubconsciousPulse(
            dominantMood = dominantMood,
            activePatterns = activePatterns,
            proactiveHints = proactiveHints,
            recentTopics = recentTopics,
            confidence = min(1.0, recentTraces.size / 10.0)
        )
    }

    /* ============================================================
       3. PATTERN REINFORCEMENT
    ============================================================ */

    private fun reinforcePatternLocked(key: String, snippet: String, now: Long) {
        val normalizedKey = key.lowercase(Locale.US).trim()
        if (normalizedKey.isEmpty()) return

        val existing = patterns[normalizedKey]
        if (existing != null) {
            val nextNotes = if (existing.contextNotes.size < MAX_NOTES) {
                existing.contextNotes + snippet.take(120)
            } else {
                existing.contextNotes
            }
            patterns[normalizedKey] = existing.copy(
                weight = min(1.0, existing.weight + 0.12),
                lastReinforced = now,
                occurrences = existing.occurrences + 1,
                contextNotes = nextNotes
            )
        } else {
            if (patterns.size >= MAX_PATTERNS) {
                removeWeakestPatternLocked()
            }
            patterns[normalizedKey] = LatentPattern(
                id = createId(now),
                key = normalizedKey,
                weight = 0.25,
                lastReinforced = now,
                contextNotes = listOf(snippet.take(120)),
                occurrences = 1
            )
        }
    }

    /* ============================================================
       4. MEMORY DECAY
    ============================================================ */

    fun getDecayedPattern(pattern: LatentPattern, now: Long = nowProvider()): LatentPattern {
        val hoursElapsed = ((now - pattern.lastReinforced) / 3_600_000.0).coerceAtLeast(0.0)
        val decay = decayRate.pow(min(hoursElapsed, 720.0))
        return pattern.copy(
            weight = pattern.weight * decay,
            contextNotes = pattern.contextNotes.toList()
        )
    }

    /* ============================================================
       5. BACKGROUND CONSOLIDATION
    ============================================================ */

    fun consolidate() {
        if (destroyed || processing) return
        processing = true

        try {
            synchronized(lock) {
                if (destroyed) return
                val now = nowProvider()
                val keys = patterns.keys.toList()
                for (key in keys) {
                    val existing = patterns[key] ?: continue
                    val updated = getDecayedPattern(existing, now)
                    if (updated.weight < 0.1) {
                        patterns.remove(key)
                    } else {
                        patterns[key] = updated
                    }
                }
                _pulseState.value = buildPulseLocked(now)
            }
            persist()
        } catch (_: Exception) {
            // Fail gracefully without interrupting user chat
        } finally {
            processing = false
        }
    }

    /* ============================================================
       6. BACKGROUND DREAMING LOOP
    ============================================================ */

    fun startBackgroundLoop(targetScope: CoroutineScope) {
        cycleJob?.cancel()
        val intervalMs = autoConsolidateMs.coerceAtLeast(5_000L)
        cycleJob = targetScope.launch {
            while (isActive && !destroyed) {
                delay(intervalMs)
                if (!destroyed && !processing) {
                    consolidate()
                }
            }
        }
    }

    /* ============================================================
       7. MOOD DETECTION
    ============================================================ */

    fun inferLatentMood(text: String): String {
        val lower = text.lowercase(Locale.US)
        if (URGENT_REGEX.containsMatchIn(lower)) return "urgent"
        if (FRUSTRATED_REGEX.containsMatchIn(lower)) return "frustrated"
        if (HAPPY_REGEX.containsMatchIn(lower)) return "happy"
        if (CURIOUS_REGEX.containsMatchIn(lower)) return "curious"
        if (CONCERNED_REGEX.containsMatchIn(lower)) return "concerned"
        return "neutral"
    }

    /* ============================================================
       8. KEYWORD EXTRACTION
    ============================================================ */

    fun extractKeywords(text: String): List<String> {
        val cleaned = text
            .lowercase(Locale.US)
            .replace(NON_LETTER_DIGIT_SPACE_REGEX, " ")
        val words = cleaned
            .split(WHITESPACE_REGEX)
            .filter { word -> word.length >= 3 && !STOP_WORDS.contains(word) }

        if (words.isEmpty()) return emptyList()

        val frequency = LinkedHashMap<String, Int>()
        for (word in words) {
            frequency[word] = (frequency[word] ?: 0) + 1
        }

        return frequency.entries
            .sortedByDescending { it.value }
            .take(8)
            .map { it.key }
    }

    /* ============================================================
       9. FREQUENCY ANALYSIS
    ============================================================ */

    private fun mostFrequent(items: List<String>): String {
        if (items.isEmpty()) return "neutral"
        val counts = LinkedHashMap<String, Int>()
        for (item in items) {
            counts[item] = (counts[item] ?: 0) + 1
        }
        return counts.entries.maxByOrNull { it.value }?.key ?: "neutral"
    }

    /* ============================================================
       10. ASSOCIATIVE MEMORY SEARCH
    ============================================================ */

    fun searchMemory(query: String): List<InteractionTrace> {
        val keywords = extractKeywords(query)
        if (keywords.isEmpty()) return emptyList()

        synchronized(lock) {
            return traces
                .map { trace ->
                    val score = keywords.count { kw -> trace.topics.contains(kw) }
                    trace to score
                }
                .filter { it.second > 0 }
                .sortedByDescending { it.second }
                .take(5)
                .map { it.first.copy(topics = it.first.topics.toList()) }
        }
    }

    /* ============================================================
       11. MEMORY EXPORT
    ============================================================ */

    fun exportMemory(): SubconsciousState {
        synchronized(lock) {
            return SubconsciousState(
                version = 2,
                traces = traces.map { it.copy(topics = it.topics.toList()) },
                patterns = patterns.values.map { it.copy(contextNotes = it.contextNotes.toList()) },
                lastConsolidated = nowProvider()
            )
        }
    }

    /* ============================================================
       12. MEMORY IMPORT
    ============================================================ */

    fun importMemory(data: SubconsciousState?): Boolean {
        if (data == null || data.version != 2) return false
        return try {
            synchronized(lock) {
                traces.clear()
                data.traces
                    .takeLast(MAX_TRACES)
                    .forEach { trace ->
                        traces.add(trace.copy(topics = trace.topics.toList()))
                    }

                patterns.clear()
                data.patterns
                    .filter { it.key.isNotBlank() && it.weight in 0.0..1.0 }
                    .take(MAX_PATTERNS)
                    .forEach { pattern ->
                        patterns[pattern.key] = pattern.copy(
                            contextNotes = pattern.contextNotes.toList()
                        )
                    }

                _pulseState.value = buildPulseLocked(nowProvider())
            }
            persist()
            true
        } catch (_: Exception) {
            false
        }
    }

    /* ============================================================
       13. PERSISTENCE
    ============================================================ */

    private fun persist() {
        val store = storage ?: return
        runCatching {
            val json = stateAdapter.toJson(exportMemory())
            if (!json.isNullOrBlank()) {
                store.writeStateJson(storageKey, json)
            }
        }
    }

    private fun hydrate() {
        val store = storage ?: return
        runCatching {
            val raw = store.readStateJson(storageKey)?.takeIf { it.isNotBlank() } ?: return
            val parsed = stateAdapter.fromJson(raw) ?: return
            importMemory(parsed)
        }
    }

    /* ============================================================
       14. MEMORY MANAGEMENT
    ============================================================ */

    fun getRecentTraces(): List<InteractionTrace> {
        synchronized(lock) {
            return traces.takeLast(20).map { it.copy(topics = it.topics.toList()) }
        }
    }

    fun getPatternCount(): Int {
        synchronized(lock) {
            return patterns.size
        }
    }

    fun clearMemory() {
        synchronized(lock) {
            traces.clear()
            patterns.clear()
            _pulseState.value = SubconsciousPulse()
        }
        runCatching { storage?.removeState(storageKey) }
    }

    private fun removeWeakestPatternLocked() {
        val weakestKey = patterns.entries.minByOrNull { it.value.weight }?.key
        if (weakestKey != null) {
            patterns.remove(weakestKey)
        }
    }

    private fun createId(now: Long): String {
        val suffix = UUID.randomUUID().toString().replace("-", "").take(6)
        return "pat_${now}_$suffix"
    }

    /* ============================================================
       15. SHUTDOWN
    ============================================================ */

    fun destroy() {
        destroyed = true
        cycleJob?.cancel()
        cycleJob = null
        persist()
    }

    companion object {
        const val STORAGE_KEY = "celestra_subconscious_v2"
        const val MAX_TRACES = 100
        const val MAX_PATTERNS = 300
        const val MAX_NOTES = 5

        private val URGENT_REGEX = Regex("""\b(now|fast|quick|hurry|abeg|sharp|asap)\b""")
        private val FRUSTRATED_REGEX = Regex("""\b(error|broken|not working|fail|wrong|again|fix)\b""")
        private val HAPPY_REGEX = Regex("""(haha|lol|😂|nice|love|awesome|mad o|lmao)""", RegexOption.IGNORE_CASE)
        private val CURIOUS_REGEX = Regex("""\b(why|how|explain|understand|learn|curious)\b""")
        private val CONCERNED_REGEX = Regex("""\b(sad|tired|worried|difficult|confused)\b""")
        private val NON_LETTER_DIGIT_SPACE_REGEX = Regex("""[^\p{L}\p{N}\s]""")
        private val WHITESPACE_REGEX = Regex("""\s+""")

        private val STOP_WORDS = setOf(
            "the", "and", "for", "that", "this",
            "with", "you", "your", "are", "was",
            "have", "has", "had", "but", "not",
            "can", "will", "would", "could", "should",
            "what", "when", "where", "who", "why",
            "how", "then", "than", "from", "into",
            "about", "there", "their", "they", "them",
            "just", "some", "like", "want", "need",
            "please", "give", "make", "let", "its"
        )

        private val moshi: Moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()

        private val stateAdapter = moshi.adapter(SubconsciousState::class.java)
    }
}

/* ============================================================
   16. GLOBAL SUBCONSCIOUS REGISTRY & INTEGRATIONS
============================================================ */

object CelestraSubconsciousRegistry {
    @Volatile
    var instance: SubconsciousCore = SubconsciousCore(autoConsolidateMs = 15_000L)
}

/* ============================================================
   17. PRE-RESPONSE AI INTEGRATION
============================================================ */

fun getCelestraIntuition(core: SubconsciousCore = CelestraSubconsciousRegistry.instance): String {
    val pulse = core.getPulse()
    return listOf(
        "CELESTRA SUBCONSCIOUS CONTEXT:",
        "Dominant conversational tone: ${pulse.dominantMood}",
        "Context confidence: ${pulse.confidence}",
        "Relevant topics: ${pulse.recentTopics.joinToString(", ")}",
        *pulse.proactiveHints.toTypedArray(),
        "",
        "Use relevant context naturally.",
        "Never invent memories.",
        "Do not assume inferred moods are facts.",
        "Do not expose internal memory tracking.",
        "Current user instructions always take priority."
    ).joinToString("\n")
}

/* ============================================================
   18. POST-RESPONSE AI INTEGRATION
============================================================ */

fun observeCelestraInteraction(
    userInput: String,
    aiResponse: String,
    core: SubconsciousCore = CelestraSubconsciousRegistry.instance
) {
    core.observe(userInput = userInput, aiResponse = aiResponse)
}

/* ============================================================
   19. UNIFIED CHAT PIPELINE
============================================================ */

suspend fun runCelestraChat(
    systemPrompt: String,
    userMessage: String,
    core: SubconsciousCore = CelestraSubconsciousRegistry.instance,
    generateResponse: suspend (enhancedSystemPrompt: String, userMessage: String) -> String
): String {
    val subconsciousContext = getCelestraIntuition(core)
    val enhancedSystemPrompt = "${systemPrompt.trim()}\n\n$subconsciousContext".trim()

    val aiResponse = generateResponse(enhancedSystemPrompt, userMessage)
    observeCelestraInteraction(
        userInput = userMessage,
        aiResponse = aiResponse,
        core = core
    )
    return aiResponse
}
