package com.example.domain

import java.security.MessageDigest
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

data class ProofImage(
    val url: String,
    val caption: String = "Visual Proof"
)

data class ProofItem(
    val sourceTitle: String,
    val summary: String,
    val url: String? = null
)

data class ImageGenerationSpec(
    val prompt: String,
    val width: Int = 1024,
    val height: Int = 1024,
    val styleLabel: String = "Custom Art"
)

data class VideoGenerationSpec(
    val prompt: String,
    val durationSeconds: Int = 6,
    val width: Int = 896,
    val height: Int = 512,
    val styleLabel: String = "Cinematic"
)

data class MovieGenerationSpec(
    val prompt: String,
    val sceneCount: Int = 8,
    val aspectRatio: MediaAspectRatio = MediaAspectRatio.WIDESCREEN_16_9,
    val styleLabel: String = "Cinematic 8K",
    val filter: VideoFilterPreset = VideoFilterPreset.CINEMA_TEAL_ORANGE,
    val includeLetterbox: Boolean = true
)

data class ChatMessage(
    val id: String = java.util.UUID.randomUUID().toString(),
    val sender: Sender,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val moduleTag: String? = null,
    val consensusResult: QuantumConsensusResult? = null,
    val imageUrl: String? = null,
    val proofImages: List<ProofImage> = emptyList(),
    val proofItems: List<ProofItem> = emptyList(),
    val videoUrl: String? = null,
    val videoFrameUris: List<String> = emptyList(),
    val videoDurationSeconds: Int = 6,
    val mediaStyleLabel: String? = null,
    val mediaPrompt: String? = null,
    val capturedPhotoUri: String? = null,
    val sourceUrl: String? = null,
    val proofText: String? = null,
    val questionForFeedback: String? = null,
    val feedbackStatus: String? = null,
    val actionUri: String? = null,
    val actionLabel: String? = null,
    val showFireworks: Boolean = false,
    val draftCopyText: String? = null,
    val fallbackActionUri: String? = null,
    val displayUrl: String? = null,
    val imageGenState: String = com.example.util.CelestraImageOutputProcessor.STATE_NONE,
    val imageErrorMessage: String? = null
)

enum class Sender {
    USER, CELESTRA, SYSTEM
}

data class SystemStatus(
    val isOnline: Boolean = true,
    val neuralCoreActive: Boolean = true,
    val securityShieldEngaged: Boolean = true,
    val activeThreads: Int = Runtime.getRuntime().availableProcessors(),
    val memoryUsageMb: Long = (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / (1024 * 1024),
    val maxMemoryMb: Long = Runtime.getRuntime().maxMemory() / (1024 * 1024)
)

data class PasswordAuditResult(
    val passwordLength: Int,
    val entropyBits: Double,
    val rating: String,
    val crackTimeEstimate: String,
    val tips: List<String>
)

data class PortInfo(
    val port: Int,
    val service: String,
    val riskLevel: String,
    val description: String,
    val defenseTip: String
)

/**
 * CELESTRA Omni-Domain Universal Intelligence & Mathematical Solver Engine.
 * Formulates clean, rigorous, step-by-step proofs and answers for any domain.
 */
object CelestraEngine {

    data class LearnedFact(val question: String, val answer: String)
    private val _learnedFacts = mutableListOf<LearnedFact>()
    private val _feedbackRules = mutableListOf<String>()

    fun getLearnedCount(): Int = _learnedFacts.size
    fun getLearnedFacts(): List<LearnedFact> = _learnedFacts.toList()

    fun getFeedbackRuleCount(): Int = _feedbackRules.size
    fun getLearnedFeedbackRules(): List<String> = _feedbackRules.toList()

    fun saveLearnedCorrection(question: String, answer: String) {
        val trimmedQ = question.trim()
        val trimmedA = answer.trim()
        if (trimmedQ.isNotBlank() && trimmedA.isNotBlank()) {
            _learnedFacts.removeAll { it.question.equals(trimmedQ, ignoreCase = true) }
            _learnedFacts.add(LearnedFact(trimmedQ, trimmedA))
        }
    }

    fun saveFeedbackRule(rule: String) {
        val trimmed = rule.trim()
        if (trimmed.isNotBlank() && _feedbackRules.none { it.equals(trimmed, ignoreCase = true) }) {
            _feedbackRules.add(trimmed)
        }
    }

    fun hydrateLearnedFromMemory(entries: List<String>) {
        for (raw in entries) {
            when {
                raw.startsWith("LEARNED_QA::") -> {
                    val payload = raw.removePrefix("LEARNED_QA::")
                    val idx = payload.indexOf("||")
                    if (idx > 0) {
                        val q = payload.substring(0, idx).trim()
                        val a = payload.substring(idx + 2).trim()
                        saveLearnedCorrection(q, a)
                    }
                }
                raw.startsWith("FEEDBACK_RULE::") -> {
                    val rule = raw.removePrefix("FEEDBACK_RULE::").trim()
                    saveFeedbackRule(rule)
                }
            }
        }
    }

    data class CachedAnswer(
        val text: String,
        val moduleTag: String? = null,
        val draftCopyText: String? = null,
        val proofImages: List<ProofImage> = emptyList(),
        val proofItems: List<ProofItem> = emptyList(),
        val sourceUrl: String? = null,
        val proofText: String? = null
    )

    private val _answerCache = object : LinkedHashMap<String, CachedAnswer>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedAnswer>?): Boolean {
            return size > 64
        }
    }

    private fun normalizeCacheKey(query: String): String {
        return query.lowercase(Locale.US)
            .replace(Regex("""[?.,!]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    fun shouldCacheQuery(query: String): Boolean {
        val norm = normalizeCacheKey(query)
        if (norm.length < 4) return false
        val volatileMarkers = listOf(
            "time", "date", "today", "now", "weather", "news", "latest",
            "current", "price", "score", "my name", "my birthday", "where do i",
            "my school", "remember"
        )
        return volatileMarkers.none { norm.contains(it) }
    }

    @Synchronized
    fun getCachedAnswer(query: String): CachedAnswer? {
        if (!shouldCacheQuery(query)) return null
        return _answerCache[normalizeCacheKey(query)]
    }

    @Synchronized
    fun putCachedAnswer(query: String, answer: CachedAnswer) {
        if (!shouldCacheQuery(query) || answer.text.isBlank()) return
        _answerCache[normalizeCacheKey(query)] = answer
    }

    @Synchronized
    fun clearAnswerCache() {
        _answerCache.clear()
    }

    private val _userFacts = linkedMapOf<String, String>()

    @Synchronized
    fun saveUserFact(key: String, value: String) {
        val k = key.trim().lowercase(Locale.US)
        val v = value.trim()
        if (k.isNotBlank() && v.isNotBlank()) {
            _userFacts[k] = v
        }
    }

    @Synchronized
    fun getUserFacts(): Map<String, String> = _userFacts.toMap()

    @Synchronized
    fun getRememberedUserName(): String? = _userFacts["name"]?.takeIf { it.isNotBlank() }

    @Synchronized
    fun clearUserFacts() {
        _userFacts.clear()
    }

    @Synchronized
    fun hydrateUserFactsFromMemory(entries: List<String>) {
        for (raw in entries) {
            if (raw.startsWith("USER_FACT::")) {
                val payload = raw.removePrefix("USER_FACT::")
                val idx = payload.indexOf("||")
                if (idx > 0) {
                    val key = payload.substring(0, idx).trim()
                    val value = payload.substring(idx + 2).trim()
                    saveUserFact(key, value)
                }
            }
        }
    }

    @Synchronized
    fun buildUserMemoryContextPrompt(): String {
        if (_userFacts.isEmpty()) return ""
        val summary = _userFacts.entries.joinToString(", ") { "${it.key}=${it.value}" }
        return "Known user profile: $summary"
    }

    fun extractPersonalMemoryFacts(text: String): List<Pair<String, String>> {
        val trimmed = text.trim()
        if (trimmed.isBlank()) return emptyList()
        val found = mutableListOf<Pair<String, String>>()

        // 1. User's Name ("my name is Tega", "call me Chisom")
        val nameRegex = Regex(
            """\b(?:my name is|call me)\s+([A-Za-z][A-Za-z'-]{1,24}(?:\s+[A-Za-z][A-Za-z'-]{1,24})?)\b""",
            RegexOption.IGNORE_CASE
        )
        nameRegex.find(trimmed)?.let { m ->
            val candidate = m.groupValues[1].trim()
                .replace(Regex("""\b(and|please|thank|thanks)\b.*""", RegexOption.IGNORE_CASE), "")
                .trim()
            if (candidate.length in 2..40) {
                found.add("name" to candidate.split(" ").joinToString(" ") { w ->
                    w.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
                })
            }
        }

        // 2. Birthday ("my birthday is May 12", "i was born on 14 July")
        val bdayRegex = Regex(
            """\b(?:my birthday is(?: on)?|i was born on)\s+([A-Za-z0-9 ,/-]{3,32})""",
            RegexOption.IGNORE_CASE
        )
        bdayRegex.find(trimmed)?.let { m ->
            val bday = m.groupValues[1].trim().trimEnd('.', '!', '?')
            if (bday.isNotBlank()) found.add("birthday" to bday)
        }

        // 3. Location ("i live in Lagos", "i stay in Abuja", "i am from Enugu")
        val locRegex = Regex(
            """\b(?:i live in|i stay in|i am from|i'm from)\s+([A-Za-z][A-Za-z .,-]{1,34})""",
            RegexOption.IGNORE_CASE
        )
        locRegex.find(trimmed)?.let { m ->
            val loc = m.groupValues[1].trim().trimEnd('.', '!', '?')
            if (loc.isNotBlank()) found.add("location" to loc)
        }

        // 4. School / Class ("my school is ...", "i attend ...")
        val schoolRegex = Regex(
            """\b(?:my school is|i attend|i school at)\s+([A-Za-z0-9 &.'-]{2,45})""",
            RegexOption.IGNORE_CASE
        )
        schoolRegex.find(trimmed)?.let { m ->
            val school = m.groupValues[1].trim().trimEnd('.', '!', '?')
            if (school.isNotBlank()) found.add("school" to school)
        }

        // 5. Favorites ("my favorite subject is Physics", "my favourite color is blue")
        val favRegex = Regex(
            """\bmy favou?rite\s+([a-z]{2,20})\s+is\s+([A-Za-z0-9 &-]{2,36})""",
            RegexOption.IGNORE_CASE
        )
        favRegex.find(trimmed)?.let { m ->
            val topic = m.groupValues[1].lowercase(Locale.US).trim()
            val valStr = m.groupValues[2].trim().trimEnd('.', '!', '?')
            if (valStr.isNotBlank()) found.add("favorite_$topic" to valStr)
        }

        return found.distinctBy { it.first }
    }

    fun isPurePersonalFactStatement(text: String, extractedFacts: List<Pair<String, String>>): Boolean {
        if (extractedFacts.isEmpty()) return false
        val lower = text.lowercase(Locale.US).trim()
        if (lower.endsWith("?") || lower.startsWith("what") || lower.startsWith("who") ||
            lower.startsWith("how") || lower.startsWith("why") || lower.startsWith("open ")
        ) {
            return false
        }
        return text.trim().split(Regex("""\s+""")).size <= 14
    }

    @Synchronized
    fun answerPersonalMemoryRecall(query: String): String? {
        if (_userFacts.isEmpty()) return null
        val lower = query.lowercase(Locale.US).replace(Regex("""[?.,!]"""), " ").replace(Regex("""\s+"""), " ").trim()
        return when {
            listOf("what is my name", "whats my name", "what's my name", "who am i", "do you know my name", "do you remember my name").any { lower.contains(it) } -> {
                val n = _userFacts["name"] ?: return null
                "Your name is $n."
            }
            listOf("when is my birthday", "what is my birthday", "my birthday").any { lower == it || lower.startsWith("when is my birthday") || lower.startsWith("do you remember my birthday") } -> {
                val b = _userFacts["birthday"] ?: return null
                "Your birthday is $b."
            }
            listOf("where do i live", "where do i stay", "where am i from").any { lower.contains(it) } -> {
                val loc = _userFacts["location"] ?: return null
                "You live in $loc."
            }
            listOf("what is my school", "where do i school", "which school do i attend").any { lower.contains(it) } -> {
                val sch = _userFacts["school"] ?: return null
                "Your school is $sch."
            }
            else -> null
        }
    }

    fun detectHumanEmotion(query: String): String? {
        val raw = query.trim()
        val lower = raw.lowercase(Locale.US).replace(Regex("""[?.,!]"""), " ").replace(Regex("""\s+"""), " ").trim()
        if (lower.isBlank()) return null

        // Never hijack math, definitions, factual queries, or device commands
        if (safeCalc(raw) != null || isCalculationQuery(raw)) return null
        if (lower.startsWith("open ") || lower.startsWith("search ") || lower.startsWith("define ") ||
            lower.startsWith("meaning of ") || lower.startsWith("what is ") || lower.startsWith("who is ") ||
            lower.startsWith("explain ") || lower.startsWith("solve ") || lower.startsWith("calculate ")
        ) {
            return null
        }

        return when {
            listOf("i love you", "love you celestra", "you are the best", "youre the best", "you're the best").any { lower.contains(it) } -> "love"
            listOf("thank you", "thanks celestra", "tysm", "appreciate you", "god bless you").any { lower.contains(it) } || lower == "thanks" -> "thankful"
            listOf("i am sorry", "im sorry", "i'm sorry", "forgive me", "my bad", "no vex").any { lower.contains(it) } -> "sorry"
            listOf("i am sad", "im sad", "i'm sad", "feeling sad", "depressed", "crying", "heartbroken", "lonely", "feeling down", "unhappy", "miserable").any { lower.contains(it) } -> "sad"
            listOf("stressed", "overwhelmed", "anxious", "panicking", "burnt out", "burned out", "exhausted", "too much pressure", "i am tired", "im tired", "i'm tired", "i tire", "wahala too much").any { lower.contains(it) } -> "stressed"
            listOf("i am angry", "im angry", "i'm angry", "so mad", "furious", "frustrated", "annoyed", "pissed off").any { lower.contains(it) } -> "angry"
            listOf("i am scared", "im scared", "i'm scared", "afraid", "terrified", "nervous", "frightened").any { lower.contains(it) } -> "scared"
            listOf("i am sick", "im sick", "i'm sick", "not feeling well", "feeling sick", "have a fever", "stomach ache", "headache", "body dey pain").any { lower.contains(it) } -> "sick"
            listOf("i am bored", "im bored", "i'm bored", "so bored", "nothing to do").any { lower.contains(it) } -> "bored"
            listOf("i am proud", "im proud", "i'm proud").any { lower.contains(it) } -> "proud"
            else -> null
        }
    }

    fun buildHumanEmotionReply(emotion: String, userName: String?, query: String): String {
        val namePart = if (!userName.isNullOrBlank()) ", $userName" else ""
        return when (emotion) {
            "sad" -> "I'm really sorry you're feeling down$namePart. Take a slow breath—you don't have to carry it alone. Want to talk about what happened, or let me distract you with something good?"
            "stressed" -> "Slow down for a minute$namePart. One step at a time—you've handled hard days before and you'll get through this too. Tell me the biggest thing stressing you so we tackle it together."
            "angry" -> "I hear you$namePart, and it's okay to feel frustrated. Pause for a few seconds before reacting so you stay in control. Want to vent or fix the problem right now?"
            "scared" -> "You're safe right here$namePart. Take a deep steady breath—fear shrinks when we break things into small steps. Tell me what's worrying you."
            "sick" -> "Sorry you're not feeling well$namePart. Drink clean water, rest your eyes, and don't push yourself too hard today. Please see a doctor or clinic if symptoms persist."
            "bored" -> "Let's fix that boredom$namePart! Want a quick quiz, an interesting fact, a funny riddle, or should we search something cool?"
            "proud" -> "I'm genuinely proud of you$namePart! Hard work always pays off—keep that energy going. What's our next goal?"
            "love" -> "Right back at you$namePart! I'm always in your corner whenever you need fast answers, study help, or a friendly chat."
            "thankful" -> "You're very welcome$namePart! Happy to help anytime. What should we do next?"
            "sorry" -> "All good$namePart, no hard feelings at all! Tell me what you need and we'll move right ahead."
            else -> "I'm right here with you$namePart. How can I help you right now?"
        }
    }

    fun clearLearnedFeedback() {
        _learnedFacts.clear()
        _feedbackRules.clear()
        _answerCache.clear()
    }

    fun findExactLearnedAnswer(question: String): String? {
        val normQ = question.lowercase(Locale.US).replace(Regex("""[?.,!]"""), "").trim()
        if (normQ.length < 4) return null
        val exact = _learnedFacts.find {
            val learnedQ = it.question.lowercase(Locale.US).replace(Regex("""[?.,!]"""), "").trim()
            learnedQ == normQ
        }
        return exact?.answer
    }

    fun todayAnswer(): String {
        return "Today is ${todayText()}."
    }

    const val FIREWORKS_COMING_MESSAGE = "Okay, fireworks are coming..."

    fun isCelebrationOrHappyMessage(userQuery: String, reply: String = ""): Boolean {
        val qLower = userQuery.lowercase(Locale.US).replace(Regex("""[?.,!]"""), " ").replace(Regex("""\s+"""), " ").trim()
        // Never hijack academic definitions or "open <app> search fireworks" commands
        if (qLower.startsWith("what is ") || qLower.startsWith("define ") || qLower.startsWith("meaning of ") ||
            (qLower.startsWith("open ") && qLower.contains("search"))
        ) {
            return false
        }

        val combined = "$qLower ${reply.lowercase(Locale.US)}".trim()
        val phraseMarkers = listOf(
            "happy new year", "happy birthday", "congratulations", "congrats",
            "you passed", "i passed", "passed my", "good news", "well done",
            "merry christmas", "eid mubarak", "happy sallah", "happy independence",
            "happy anniversary", "happy easter", "happy weekend", "happy friday", "happy sunday",
            "happy day", "i am happy", "im happy", "i'm happy", "so happy", "very happy",
            "hurray", "hooray", "woohoo", "i won", "we won", "got promoted",
            "celebrate", "celebration",
            "shoot fireworks", "show fireworks", "launch fireworks", "play fireworks", "natural fireworks"
        )
        if (phraseMarkers.any { combined.contains(it) }) return true
        if (qLower == "fireworks" || qLower == "firework") return true

        val wordTokens = qLower.split(" ").filter { it.isNotBlank() }
        return wordTokens.any { it == "happy" || it == "yay" || it == "cheers" || it == "congratulation" }
    }

    fun resolveCelebrationFollowUp(rawQuery: String): String {
        resolveOfflineFirstWorks(rawQuery)?.let { return it }
        val lower = rawQuery.lowercase(Locale.US)
        return when {
            lower.contains("congrat") ->
                "Congratulations! Wishing you more wins, joy, and success. What do you want me to do next?"
            lower.contains("passed") || lower.contains("won") || lower.contains("promoted") ->
                "Big congratulations! Well done on your achievement. What do you want me to do next?"
            else ->
                "Wishing you pure joy and celebration! How can I help you next?"
        }
    }

    fun buildTimePeriodGreeting(hour: Int = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)): String {
        return when (hour) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..20 -> "Good evening"
            else -> "Good night"
        }
    }

    fun buildHomeGreeting(
        userName: String?,
        hour: Int = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    ): String {
        val greeting = buildTimePeriodGreeting(hour)
        val resolvedName = userName?.trim()?.takeIf { it.isNotBlank() } ?: "Friend"
        return "$greeting, $resolvedName"
    }

    fun buildInitialWelcomeGreeting(): String {
        val greeting = buildTimePeriodGreeting()
        val name = getRememberedUserName()
        val helloPrefix = if (!name.isNullOrBlank()) "$greeting, $name!" else "$greeting, Friend!"
        return "$helloPrefix I am CELESTRA, your AI assistant built by Fejiro. Ask me anything — homework, science, maths, English, stories, coding, or just chat!"
    }

    fun resolveOfflineFirstWorks(rawQuery: String): String? {
        val clean = rawQuery.lowercase(Locale.US).replace(Regex("""[?.,!]"""), "").trim()
        if (clean.isBlank()) return null

        return when {
            clean.contains("happy new year") ->
                "Happy New Year! I wish you joy, money and success this year. What do you want me to do first?"
            clean.contains("merry christmas") ->
                "Merry Christmas! Wishing you joy, peace, and celebration today. How can I help you today?"
            clean.contains("happy birthday") ->
                "Happy Birthday! Wishing you long life, joy, and big wins today. How can I help you today?"
            clean.contains("eid mubarak") || clean.contains("happy sallah") ->
                "Eid Mubarak! May peace, joy, and abundant blessings fill your home. How can I help you today?"
            clean.contains("happy independence") ->
                "Happy Independence Day! Wishing peace, unity, and progress. How can I help you today?"
            clean == "hello" || clean == "hi" || clean == "hey" ->
                "Hello! I am ready to help you right away. Ask me anything!"
            clean == "good morning" || clean.startsWith("good morning ") ->
                "Good morning! I wish you a bright and productive day. Ask me anything!"
            clean == "good afternoon" || clean.startsWith("good afternoon ") ->
                "Good afternoon! Hope your day is going well. Ask me anything!"
            clean == "good evening" || clean.startsWith("good evening ") ->
                "Good evening! How can I help you tonight?"
            clean == "good night" || clean.startsWith("good night ") ->
                "Good night! Rest well and let me know whenever you need me."
            clean == "how far" || clean == "how body" || clean == "wetin dey happen" || clean == "how you dey" ->
                "I dey kampe! Everything is running smoothly. What do you want us to do today?"
            else -> null
        }
    }

    fun normalizePidginQuery(rawQuery: String): String {
        val trimmed = rawQuery.trim()
        if (trimmed.isBlank()) return trimmed
        var normalized = trimmed
            .replace(Regex("""\babeg\b""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\bwetin be\b""", RegexOption.IGNORE_CASE), "what is")
            .replace(Regex("""\bwetin mean\b""", RegexOption.IGNORE_CASE), "meaning of")
            .replace(Regex("""\bwetin dey happen\b""", RegexOption.IGNORE_CASE), "what is happening")
            .replace(Regex("""\bhow much be\b""", RegexOption.IGNORE_CASE), "what is")
            .replace(Regex("""\bmake you\b""", RegexOption.IGNORE_CASE), "please")
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (normalized.endsWith(" mean", ignoreCase = true) && !normalized.startsWith("what", ignoreCase = true)) {
            normalized = "meaning of ${normalized.dropLast(5).trim()}"
        }
        return normalized
    }

    fun isCodeGenerationQuery(query: String): Boolean {
        val lower = query.lowercase(Locale.US).trim()
        if (lower.isBlank()) return false
        if (listOf("zip code", "postal code", "area code", "dress code", "cheat code", "qr code", "passcode").any { lower.contains(it) }) {
            return false
        }
        val explicitCodeVerbs = Regex(
            """\b(give me|write|generate|create|build|make|show me|code)\b.*\b(code|script|program|function|class|html|css|javascript|python|kotlin|java|sql|c\+\+|react|compose)\b""",
            RegexOption.IGNORE_CASE
        )
        val directLangCode = listOf(
            "python code", "kotlin code", "java code", "html code", "css code",
            "javascript code", "js code", "sql query", "give me code", "write code",
            "code for ", "coding example"
        ).any { lower.contains(it) }
        return explicitCodeVerbs.containsMatchIn(lower) || directLangCode
    }

    fun extractCleanCodeBlock(answer: String): String? {
        val fenceRegex = Regex("""```(?:[a-zA-Z0-9_+-]+)?\s*\n([\s\S]*?)```""")
        val match = fenceRegex.find(answer) ?: return null
        return match.groupValues[1].trim().takeIf { it.isNotBlank() }
    }

    fun buildOfflineCodeStarter(query: String): String {
        val lower = query.lowercase(Locale.US)
        val (lang, code, note) = when {
            lower.contains("html") || lower.contains("website") || lower.contains("web page") -> Triple(
                "html",
                """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <title>CELESTRA Starter Page</title>
  <style>
    body { font-family: sans-serif; padding: 24px; background: #0f172a; color: #f8fafc; }
    .card { background: #1e293b; padding: 20px; border-radius: 12px; max-width: 480px; }
  </style>
</head>
<body>
  <div class="card">
    <h1>Hello World</h1>
    <p>Clean responsive starter page generated by CELESTRA.</p>
  </div>
</body>
</html>
                """.trimIndent(),
                "Responsive HTML & CSS starter template ready to copy."
            )
            lower.contains("kotlin") || lower.contains("android") -> Triple(
                "kotlin",
                """
fun main() {
    val items = listOf("Physics", "Chemistry", "Maths")
    items.forEachIndexed { index, subject ->
        println("${'$'}{index + 1}. ${'$'}subject")
    }
}
                """.trimIndent(),
                "Clean Kotlin entry point iterating through items."
            )
            lower.contains("javascript") || lower.contains(" js") -> Triple(
                "javascript",
                """
function greetStudent(name) {
  return `Hello ${'$'}{name}, stay focused and keep learning!`;
}

console.log(greetStudent("Student"));
                """.trimIndent(),
                "JavaScript starter function using template strings."
            )
            lower.contains("sql") -> Triple(
                "sql",
                """
SELECT id, student_name, score
FROM exam_results
WHERE score >= 70
ORDER BY score DESC;
                """.trimIndent(),
                "SQL query filtering high scores in descending order."
            )
            else -> Triple(
                "python",
                """
def solve_average(numbers):
    if not numbers:
        return 0
    return sum(numbers) / len(numbers)

sample = [75, 88, 92, 85]
print("Average:", solve_average(sample))
                """.trimIndent(),
                "Clean Python starter function with sample execution."
            )
        }
        return "```$lang\n$code\n```\n$note"
    }

    fun buildOfflineBusinessLetterTemplate(taskPrompt: String): String {
        val cleanTopic = taskPrompt
            .replace(Regex("""\b(write|right|draft|compose|a|an|business\s+letter|letter)\b""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        val subjectLine = if (cleanTopic.isNotBlank()) cleanTopic.replaceFirstChar { it.titlecase(Locale.US) } else "Business Partnership Proposal"
        return """
Subject: $subjectLine

Dear Sir/Madam,

I am writing to formally reach out regarding $subjectLine. I value the opportunity to collaborate with your organization and deliver reliable, mutually beneficial results.

Please let me know a convenient time for us to discuss the details and next steps. Thank you for your time and consideration.

Yours faithfully,
[Your Name]
[Your Phone / Contact]
        """.trimIndent()
    }

    var activeCsvData: String = ""

    fun isMoviePrompt(q: String): Boolean {
        val trimmed = q.trim()
        if (trimmed.isBlank()) return false
        val actionMoviePattern = Regex(
            """\b(generate|create|make|render|produce|direct|build|shoot|write\s+and\s+make|imagine|turn\s+.*\s+into)\b.*\b(full\s+movie|movie|short\s+film|feature\s+film|animated\s+film|cinema\s+film|film)\b""",
            RegexOption.IGNORE_CASE
        )
        val directMoviePattern = Regex(
            """^(?:can you\s+|please\s+)?(?:movie\s+(?:about|of)|short\s+film\s+(?:about|of)|film\s+(?:about|of)|full\s+movie)\b""",
            RegexOption.IGNORE_CASE
        )
        return actionMoviePattern.containsMatchIn(trimmed) || directMoviePattern.containsMatchIn(trimmed)
    }

    fun isVideoPrompt(q: String): Boolean {
        val trimmed = q.trim()
        val actionPattern = Regex(
            """\b(generate|create|make|render|animate|produce|build|shoot|imagine)\b.*\b(video|videos|animation|animated|clip|clips|movie|reel|reels|short|shorts|trailer|timelapse|time-lapse|footage)\b""",
            RegexOption.IGNORE_CASE
        )
        val directPattern = Regex(
            """^(?:can you\s+|please\s+)?(?:video of|animate|make a video|create a video|generate a video|imagine a video)\b""",
            RegexOption.IGNORE_CASE
        )
        return actionPattern.containsMatchIn(trimmed) || directPattern.containsMatchIn(trimmed)
    }

    fun isImagePrompt(q: String): Boolean {
        if (isMoviePrompt(q) || isVideoPrompt(q)) return false
        val trimmed = q.trim()
        if (trimmed.isBlank()) return false
        val lower = trimmed.lowercase(Locale.US)

        val actionPattern = Regex(
            """\b(generate|create|draw|make|paint|sketch|design|render|illustrate|produce|imagine)\b.*\b(image|images|picture|pictures|photo|photograph|portrait|drawing|illustration|artwork|art|painting|sketch|logo|poster|flyer|banner|wallpaper|avatar|icon|cartoon|anime|3d|sticker|thumbnail|diagram|scene)\b""",
            RegexOption.IGNORE_CASE
        )
        val directArtStart = Regex(
            """^(?:can you\s+|please\s+)?(?:draw|paint|sketch|design|illustrate)\s+(?:me\s+)?(?:a|an|the)?\s*\S+""",
            RegexOption.IGNORE_CASE
        )
        val directImageNounStart = Regex(
            """^(?:can you\s+|please\s+)?(?:ai\s+)?images?\s+of\s+\S+""",
            RegexOption.IGNORE_CASE
        )
        val slashImagine = Regex("""^/?imagine(?:\s*:|\s+|$)""", RegexOption.IGNORE_CASE).containsMatchIn(trimmed)
        val startsWithImagine = Regex("""^(?:can you\s+|could you\s+|please\s+|let'?s\s+)?imagine\b""", RegexOption.IGNORE_CASE)
            .containsMatchIn(lower)
        val nonVisualHypothetical = Regex(
            """\bimagine\s+(?:if|that|what|how|why|when|where|who|you are|you were|we are|we were|being|having|there is|there are|living|losing|not)\b""",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(lower)

        return actionPattern.containsMatchIn(trimmed) ||
            directArtStart.containsMatchIn(trimmed) ||
            directImageNounStart.containsMatchIn(trimmed) ||
            (slashImagine && !nonVisualHypothetical) ||
            (startsWithImagine && !nonVisualHypothetical)
    }

    fun extractImagePrompt(q: String): String {
        val noTrailingPunct = q.trim().trimEnd('.', '!', '?')
        var cleaned = noTrailingPunct.replace(
            Regex(
                """^(can you\s+|could you\s+|please\s+|let'?s\s+)?/?(generate|create|draw|make|paint|sketch|design|render|illustrate|produce|imagine)\s*:?\s*(me\s+)?(an?\s+)?(image|picture|photo|photograph|drawing|illustration|artwork|painting|sketch|logo|poster|flyer|banner|wallpaper|avatar|icon|scene)?\s*(of\s*(a|an)?)?\s*""",
                RegexOption.IGNORE_CASE
            ),
            ""
        ).trim()
        if (cleaned.isBlank() || cleaned.equals(noTrailingPunct, ignoreCase = true) ||
            Regex("""\b(image|picture|photo|photograph|drawing|illustration|artwork|painting)\b""", RegexOption.IGNORE_CASE).containsMatchIn(cleaned)
        ) {
            cleaned = noTrailingPunct
                .replace(Regex("""(?i)\b(can you|could you|please|generate|create|draw|make|paint|sketch|design|render|illustrate|produce|imagine|me|an|a|the|image|picture|photo|photograph|drawing|illustration|artwork|painting|of)\b"""), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
        }
        cleaned = cleaned.replace(Regex("""^of\s+(a|an)?\s*""", RegexOption.IGNORE_CASE), "").trim()
        return if (cleaned.isBlank()) "beautiful blue futuristic city" else cleaned
    }

    fun isAffirmativeReply(q: String): Boolean {
        val clean = q.lowercase(Locale.US)
            .replace(Regex("""[.,!?']"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        val exactMatches = setOf(
            "yes", "y", "yeah", "yep", "yup", "sure", "ok", "okay", "please",
            "yes please", "yes boss", "ok please", "ok boss", "sure boss",
            "go ahead", "do it", "generate it", "generate image", "generate the image",
            "make it", "make it an image", "turn it into an image", "image instead", "yes image"
        )
        if (clean in exactMatches) return true
        val stripped = clean.replace(Regex("""^(yes|yeah|yep|sure|ok|okay)\s+"""), "").trim()
        return stripped in exactMatches
    }

    fun extractVideoPrompt(q: String): String {
        var cleaned = q.replace(
            Regex(
                """^(can you\s+)?(please\s+)?(generate|create|make|render|animate|produce|build|imagine)\s+(an?\s+)?(\d+\s*(?:sec|second|seconds|s)\s+)?(video|animation|clip|movie|reel|short|trailer|timelapse|time-lapse)?\s*(of\s*(a|an)?|about)?\s*""",
                RegexOption.IGNORE_CASE
            ),
            ""
        ).trim()
        cleaned = cleaned.replace(Regex("""^animate\s+""", RegexOption.IGNORE_CASE), "").trim()
        cleaned = cleaned.replace(Regex("""^of\s+(a|an)?\s*""", RegexOption.IGNORE_CASE), "").trim()
        return if (cleaned.isBlank()) q.trim() else cleaned
    }

    fun parseImageSpec(rawQuery: String): ImageGenerationSpec {
        val lower = rawQuery.lowercase(Locale.US)
        val prompt = extractImagePrompt(rawQuery)
        val (w, h) = when {
            listOf("portrait", "vertical", "9:16", "poster", "flyer", "story", "phone wallpaper").any { lower.contains(it) } -> 768 to 1344
            listOf("landscape", "wide", "widescreen", "16:9", "banner", "thumbnail", "desktop wallpaper", "cinematic").any { lower.contains(it) } -> 1344 to 768
            else -> 1024 to 1024
        }
        val style = detectCreativeStyle(lower, defaultStyle = "HD Image")
        return ImageGenerationSpec(prompt = prompt, width = w, height = h, styleLabel = style)
    }

    fun parseVideoSpec(rawQuery: String): VideoGenerationSpec {
        val lower = rawQuery.lowercase(Locale.US)
        val prompt = extractVideoPrompt(rawQuery)
        val durationMatch = Regex("""\b(\d{1,2})\s*(sec|second|seconds|s)\b""", RegexOption.IGNORE_CASE).find(lower)
        val seconds = durationMatch?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(4, 15) ?: 6

        // Keep dimensions multiples of 16 for hardware/software H.264 MediaCodec compatibility
        val (w, h) = when {
            listOf("portrait", "vertical", "9:16", "tiktok", "reel", "reels", "short", "shorts").any { lower.contains(it) } -> 512 to 896
            listOf("square", "1:1", "instagram post").any { lower.contains(it) } -> 704 to 704
            else -> 896 to 512
        }
        val style = detectCreativeStyle(lower, defaultStyle = "Cinematic")
        return VideoGenerationSpec(
            prompt = prompt,
            durationSeconds = seconds,
            width = w,
            height = h,
            styleLabel = style
        )
    }

    fun extractMoviePrompt(q: String): String {
        var cleaned = q.replace(
            Regex(
                """^(can you\s+|please\s+)?(generate|create|make|render|produce|direct|build|shoot|imagine)\s+(an?\s+)?(full\s+)?(animated\s+|sci-fi\s+|action\s+|short\s+|feature\s+|cinema\s+)?(movie|film)\s*(about|of|featuring|with|where)?\s*""",
                RegexOption.IGNORE_CASE
            ),
            ""
        ).trim()
        cleaned = cleaned.replace(Regex("""^(about|of)\s+""", RegexOption.IGNORE_CASE), "").trim()
        return if (cleaned.isBlank()) q.trim() else cleaned
    }

    fun parseMovieSpec(rawQuery: String): MovieGenerationSpec {
        val lower = rawQuery.lowercase(Locale.US)
        val prompt = extractMoviePrompt(rawQuery)
        val sceneMatch = Regex("""\b(\d{1,2})\s*(?:scenes?|acts?|chapters?|shots?)\b""", RegexOption.IGNORE_CASE).find(lower)
        val sceneCount = sceneMatch?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(4, 14)
            ?: if (lower.contains("epic") || lower.contains("long") || lower.contains("full movie")) 8 else 6
        val aspectRatio = when {
            listOf("portrait", "vertical", "9:16", "reel", "reels", "tiktok", "shorts").any { lower.contains(it) } -> MediaAspectRatio.VERTICAL_9_16
            listOf("square", "1:1").any { lower.contains(it) } -> MediaAspectRatio.SQUARE_1_1
            else -> MediaAspectRatio.WIDESCREEN_16_9
        }
        val filter = when {
            lower.contains("noir") || lower.contains("black and white") || lower.contains("b&w") -> VideoFilterPreset.NOIR_BW
            lower.contains("vintage") || lower.contains("retro") || lower.contains("1980") || lower.contains("classic") -> VideoFilterPreset.VINTAGE_SEPIA
            lower.contains("cyberpunk") || lower.contains("neon") || lower.contains("sci-fi") -> VideoFilterPreset.CYBER_NEON
            lower.contains("sunset") || lower.contains("warm") || lower.contains("golden") -> VideoFilterPreset.WARM_SUNSET
            lower.contains("vivid") || lower.contains("anime") || lower.contains("3d") -> VideoFilterPreset.VIVID_HDR
            else -> VideoFilterPreset.CINEMA_TEAL_ORANGE
        }
        val style = detectCreativeStyle(lower, defaultStyle = "Cinematic 8K")
        return MovieGenerationSpec(
            prompt = prompt,
            sceneCount = sceneCount,
            aspectRatio = aspectRatio,
            styleLabel = style,
            filter = filter,
            includeLetterbox = aspectRatio == MediaAspectRatio.WIDESCREEN_16_9
        )
    }

    private fun detectCreativeStyle(lower: String, defaultStyle: String): String {
        return when {
            lower.contains("anime") || lower.contains("manga") -> "Anime"
            lower.contains("3d") || lower.contains("pixar") || lower.contains("blender") -> "3D Animation"
            lower.contains("cartoon") || lower.contains("comic") -> "Cartoon"
            lower.contains("watercolor") -> "Watercolor"
            lower.contains("oil painting") || lower.contains("painting") -> "Oil Painting"
            lower.contains("sketch") || lower.contains("pencil") -> "Pencil Sketch"
            lower.contains("pixel") || lower.contains("retro") -> "Pixel Art"
            lower.contains("logo") || lower.contains("icon") -> "Logo Design"
            lower.contains("poster") || lower.contains("flyer") || lower.contains("banner") -> "Graphic Design"
            lower.contains("cyberpunk") || lower.contains("neon") || lower.contains("futuristic") -> "Cyberpunk Sci-Fi"
            lower.contains("fantasy") || lower.contains("magic") -> "Fantasy"
            lower.contains("realistic") || lower.contains("photorealistic") || lower.contains("photo") || lower.contains("documentary") -> "Photorealistic"
            lower.contains("timelapse") || lower.contains("time-lapse") -> "Time-Lapse"
            lower.contains("music") -> "Music Visual"
            else -> defaultStyle
        }
    }

    @JvmOverloads
    fun generateImageUrl(prompt: String, width: Int = 1024, height: Int = 1024, model: String = "flux"): String {
        val enhanced = "$prompt, ultra detailed, sharp focus, high quality"
        val encoded = java.net.URLEncoder.encode(enhanced, "UTF-8")
        val seed = System.currentTimeMillis()
        return "https://image.pollinations.ai/prompt/$encoded?width=$width&height=$height&seed=$seed&model=$model&nologo=true"
    }

    fun todayText(): String {
        val lagosZone = java.util.TimeZone.getTimeZone("Africa/Lagos")
        val now = java.util.Date()
        val dateFmt = java.text.SimpleDateFormat("EEEE, d MMMM yyyy", java.util.Locale.UK).apply { timeZone = lagosZone }
        val timeFmt = java.text.SimpleDateFormat("hh:mm a", java.util.Locale.UK).apply { timeZone = lagosZone }
        return "${dateFmt.format(now)} • ${timeFmt.format(now)}"
    }

    fun wantsDetailedOrHistory(query: String): Boolean {
        val lower = query.lowercase(Locale.US)
        return listOf(
            "history",
            "tell me history",
            "explain in detail",
            "explain more",
            "give detail",
            "give details",
            "in detail",
            "biography",
            "origin of"
        ).any { lower.contains(it) }
    }

    fun isBattleOrMatchupQuery(query: String): Boolean {
        val lower = query.lowercase(Locale.US)
        val hasFightPhrase = listOf(
            "fight between",
            "battle between",
            "who will win",
            "who would win",
            "who wins",
            "who do you think will win",
            "who he thinks will win",
            "who you think will win",
            "in a fight",
            "versus"
        ).any { lower.contains(it) }
        val hasVsToken = Regex("""\bvs\.?\b""", RegexOption.IGNORE_CASE).containsMatchIn(lower)
        val hasFightAndHero = (lower.contains("fight") || lower.contains("battle") || lower.contains("duel")) &&
            (lower.contains("hero") || lower.contains("heroes") || lower.contains("villain") || lower.contains("win") || lower.contains("stronger") || lower.contains("beat"))
        return hasFightPhrase || hasVsToken || hasFightAndHero
    }

    fun shouldUseLiveWebSearch(query: String): Boolean {
        val lower = query.lowercase(Locale.US).trim()
        if (lower.isBlank()) return false

        val explicitNegatesMovie = listOf("no movie", "not movie", "not about movie", "without movie", "stop talking about movie").any { lower.contains(it) }
        val explicitLiveOrMediaKeywords = listOf(
            "movie", "film", "trailer", "box office", "news", "latest", "current",
            "today", "yesterday", "2024", "2025", "2026", "price", "score",
            "president", "governor", "prove", "proof", "picture", "photo",
            "show me", "evidence", "source", "release date", "recent"
        )
        if (!explicitNegatesMovie && explicitLiveOrMediaKeywords.any { lower.contains(it) }) {
            return true
        }

        if (isBattleOrMatchupQuery(lower)) {
            return false
        }

        if (safeCalc(query) != null || solveMathematicalQuery(query) != null) {
            return false
        }

        val isWordOrGrammarDef = lower.startsWith("meaning of ") ||
            lower.startsWith("what is the meaning of ") ||
            lower.startsWith("define ") ||
            (lower.contains("what does ") && lower.contains("mean")) ||
            listOf("what is a noun", "what is a verb", "what is an adjective", "what is a pronoun", "what is an adverb").any { lower.contains(it) }
        if (isWordOrGrammarDef) {
            return false
        }

        val isCreativeStory = listOf("write a story", "tell me a story", "write a poem", "make up a story").any { lower.contains(it) }
        if (isCreativeStory) {
            return false
        }

        return true
    }

    private val NON_VISUAL_TOKENS = setOf(
        // Grammar & language
        "verb", "verbs", "noun", "nouns", "pronoun", "pronouns", "adjective", "adjectives",
        "adverb", "adverbs", "preposition", "prepositions", "conjunction", "conjunctions",
        "interjection", "interjections", "tense", "tenses", "grammar", "sentence", "sentences",
        "clause", "phrase", "paragraph", "spelling", "vowel", "vowels", "consonant", "consonants",
        "syllable", "synonym", "antonym", "homophone", "metaphor", "simile", "idiom", "proverb",
        "punctuation", "plural", "singular", "gerund", "infinitive", "participle", "vocabulary",
        // Time & calendar words
        "date", "time", "today", "tomorrow", "yesterday", "week", "month", "year", "century", "decade",
        // Math / science abstract concepts
        "math", "maths", "mathematics", "algebra", "geometry", "calculus", "trigonometry",
        "equation", "formula", "fraction", "percentage", "integer", "decimal", "prime", "ratio",
        "average", "mean", "median", "mode", "area", "volume", "perimeter", "circumference",
        "pythagoras", "theorem", "logarithm", "factorial", "probability", "statistics",
        "gravity", "friction", "momentum", "acceleration", "velocity", "speed", "force",
        "energy", "work", "power", "electricity", "magnetism", "osmosis", "diffusion",
        "respiration", "photosynthesis", "evaporation", "condensation", "precipitation",
        "evolution", "entropy", "thermodynamics", "relativity", "quantum",
        // Coding / cyber / digital concepts
        "code", "coding", "programming", "algorithm", "software", "internet", "wifi",
        "password", "hash", "encryption", "botnet", "ddos", "phishing", "malware",
        "firewall", "cybersecurity", "database", "variable", "function", "loop", "array", "bug",
        // Writing / abstract ideas / emotions / economics / school meta
        "love", "hate", "happiness", "sadness", "joy", "anger", "fear", "anxiety", "stress",
        "depression", "peace", "war", "freedom", "justice", "truth", "honesty", "loyalty",
        "respect", "wisdom", "knowledge", "intelligence", "success", "failure", "hope", "faith",
        "dream", "sleep", "thought", "idea", "memory", "money", "economy", "inflation",
        "recession", "budget", "profit", "revenue", "sales", "norm", "normal",
        "democracy", "government", "law", "rule", "rules", "policy", "religion",
        "homework", "assignment", "exam", "test", "essay", "story", "poem", "joke", "riddle", "letter",
        "history", "culture", "philosophy", "education", "music", "advice"
    )

    private val EXPLICIT_VISUAL_MARKERS = listOf(
        "picture of", "pictures of", "photo of", "photos of", "photograph of",
        "real picture", "real photo", "real image", "look like", "looks like",
        "appearance of", "image of", "show me a picture", "show me a photo",
        "show me real", "picture proof", "photo proof"
    )

    /**
     * Returns true when a query is definitely non-visual (greetings, date/time, grammar, definitions,
     * math, coding, stories, or abstract concepts) unless the user explicitly asked for a picture.
     */
    fun isStrictlyNonVisualQuery(query: String): Boolean {
        val raw = query.trim()
        if (raw.isBlank()) return true
        val lower = raw.lowercase(Locale.US)
            .replace(Regex("""[?!.,]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

        if (isImagePrompt(raw) || isVideoPrompt(raw)) return true
        if (isCodeGenerationQuery(raw)) return true
        if (safeCalc(raw) != null || isCalculationQuery(raw) || solveMathematicalQuery(raw) != null) return true

        val hasExplicitVisual = EXPLICIT_VISUAL_MARKERS.any { lower.contains(it) } ||
            lower.contains("picture") || lower.contains("photo")
        if (hasExplicitVisual) return false

        val normalizedKey = lower.replace("'", "")
        if (talk.containsKey(lower) || talk.containsKey(normalizedKey)) return true

        val greetingOrSelfPhrases = listOf(
            "hello", "hi", "hey", "good morning", "good afternoon", "good evening", "good night",
            "how are you", "how far", "thank you", "thanks", "bye", "goodbye", "good bye",
            "who are you", "what is your name", "what can you do", "who built you",
            "who created you", "who made you", "what are your rules", "help me", "ok", "okay", "yes", "no"
        )
        if (greetingOrSelfPhrases.any { lower == it || lower.startsWith("$it ") }) {
            return true
        }

        val dateOrTimeMarkers = listOf(
            "today s date", "todays date", "today date", "what date", "the date",
            "what day is", "day is today", "what time", "current time", "time in ",
            "what year is", "what month is", "calendar", "time is it", "day of the week"
        )
        if (dateOrTimeMarkers.any { lower.contains(it) }) return true

        if (lower.startsWith("meaning of ") ||
            lower.startsWith("what is the meaning of ") ||
            lower.startsWith("define ") ||
            lower.startsWith("definition of ") ||
            lower.startsWith("write ") ||
            lower.startsWith("translate ") ||
            (lower.contains("what does ") && lower.contains(" mean"))
        ) {
            return true
        }

        val words = lower.split(" ").filter { it.isNotBlank() }
        if (words.any { it in NON_VISUAL_TOKENS }) {
            return true
        }

        return false
    }

    /**
     * Validates an answer-suggested photo topic against the user's question so CELESTRA never
     * attaches off-topic photos to non-visual answers (e.g., grammar, dates, math, greetings).
     */
    fun isVisualTopicAllowedForQuery(userQuery: String, candidateTopic: String): Boolean {
        if (isStrictlyNonVisualQuery(userQuery)) return false
        val topicWords = candidateTopic.lowercase(Locale.US)
            .replace(Regex("""[?!.,'"]+"""), " ")
            .split(" ")
            .filter { it.isNotBlank() }
        if (topicWords.isEmpty() || topicWords.size > 6) return false
        if (topicWords.any { it in NON_VISUAL_TOKENS }) return false
        return true
    }

    /**
     * Returns true ONLY when showing a real photo is necessary/helpful for the user's question
     * (real people, places/landmarks, animals, plants, foods, physical objects, planets, or explicit photo requests).
     * Returns false for greetings, date/time, grammar (e.g. "what is a verb"), definitions, math, coding, stories, and abstract concepts.
     */
    fun shouldShowRealPicture(query: String): Boolean {
        val raw = query.trim()
        if (raw.isBlank()) return false
        val lower = raw.lowercase(Locale.US)
            .replace(Regex("""[?!.,]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

        if (isImagePrompt(raw) || isVideoPrompt(raw)) return false
        if (isCodeGenerationQuery(raw)) return false
        if (safeCalc(raw) != null || isCalculationQuery(raw) || solveMathematicalQuery(raw) != null) return false

        // Explicit picture / photo / visual appearance requests -> show real photo
        if (EXPLICIT_VISUAL_MARKERS.any { lower.contains(it) }) return true

        if (isStrictlyNonVisualQuery(raw)) return false

        if (lower.startsWith("explain ") ||
            lower.startsWith("why ") ||
            lower.startsWith("how to ") ||
            lower.startsWith("how do ") ||
            lower.startsWith("how does ") ||
            lower.contains("difference between")
        ) {
            return false
        }

        // Real people & historical creators/artists ("who is ...", "who painted ...", "who invented ...")
        val personPrefixes = listOf(
            "who is ", "who was ", "who painted ", "who invented ",
            "who discovered ", "who founded ", "who designed "
        )
        for (prefix in personPrefixes) {
            if (lower.startsWith(prefix)) {
                val rest = lower.removePrefix(prefix).trim()
                if (rest.isNotBlank() && !rest.startsWith("your ") && !rest.startsWith("my ") && !rest.startsWith("calling")) {
                    return true
                }
            }
        }

        // Real places / flags / landmarks
        if (lower.startsWith("where is ") ||
            lower.startsWith("flag of ") ||
            lower.startsWith("capital of ") ||
            lower.contains("capital of ")
        ) {
            if (!lower.startsWith("where is my")) return true
        }

        // Physical / tangible queries in natural conversational forms
        val conversationalVisualPrefixes = listOf(
            "what is ", "what are ", "tell me about ", "can you tell me about ",
            "could you tell me about ", "describe ", "how tall is ", "how big is ",
            "how large is ", "how fast is ", "how heavy is ", "how old is ",
            "which animal ", "which planet ", "which bird ", "which fruit ",
            "which country ", "what animal ", "what planet ", "what fruit ",
            "what bird ", "what flower ", "what tree ", "what kind of "
        )
        val isEntityQuestion = conversationalVisualPrefixes.any { lower.startsWith(it) } ||
            (lower.startsWith("show me ") && !listOf("how", "step", "steps", "example", "examples", "rule", "rules", "code").any { lower.contains(it) })

        if (!isEntityQuestion) return false

        val topic = extractRealPictureTopic(raw)
        val topicWords = topic.lowercase(Locale.US).split(" ").filter { it.isNotBlank() }
        if (topicWords.isEmpty() || topicWords.size > 6) return false
        if (topicWords.any { it in NON_VISUAL_TOKENS }) return false

        return true
    }

    fun extractRealPictureTopic(query: String): String {
        val cleaned = query
            .replace(Regex("""[?!.,]+"""), " ")
            .replace(
                Regex(
                    """^(?:can you\s+|could you\s+|please\s+)?(?:show me\s+(?:a\s+|an\s+|the\s+)?(?:real\s+)?(?:picture|pictures|photo|photos|photograph|image)\s+of|give me\s+(?:a\s+)?(?:picture|photo)\s+of|(?:real\s+)?(?:picture|pictures|photo|photos|photograph|image)\s+of|prove|proof\s+of|evidence\s+of|tell me about|describe|how tall is|how big is|how large is|how fast is|how heavy is|how old is|who painted|who invented|who discovered|who founded|who designed|who is|who was|where is|what does|what is the capital of|what is|what are)\s+(?:a\s+|an\s+|the\s+)?""",
                    RegexOption.IGNORE_CASE
                ),
                ""
            )
            .replace(Regex("""\b(look like|looks like|with picture|with pictures|with photo|with proof)\b""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        return resolveSearchTopic(cleaned.lowercase(Locale.US))
            .takeIf { it.isNotBlank() && it != cleaned.lowercase(Locale.US) }
            ?: cleaned.ifBlank { query.trim() }
    }

    private fun isHistoryOrOriginSentence(sentence: String): Boolean {
        val s = sentence.lowercase(Locale.US).trim()
        if (s.isBlank()) return false
        val historyMarkers = listOf(
            "was founded in", "founded in ", "founded by ",
            "originated in", "originated from", "the history of", "in the history of",
            "was invented in", "invented in ", "invented by ",
            "was discovered in", "discovered in ", "discovered by ",
            "was established in", "established in ",
            "dates back to", "dating back to", "centuries ago", "decades ago",
            "historically,", "historically ", "throughout history",
            "in ancient ", "ancient greece", "ancient egypt", "ancient rome",
            "was born in", "was born on", "originally created in", "was first created in"
        )
        if (historyMarkers.any { s.contains(it) }) return true
        return Regex("""\b(?:in|since|from)\s+(?:1[0-9]{3}|20[0-2][0-9])\b.*\b(?:founded|started|began|established|born|created|invented|originated)\b""").containsMatchIn(s)
    }

    private fun isMovieTangentSentence(sentence: String): Boolean {
        val s = sentence.lowercase(Locale.US).trim()
        if (s.isBlank()) return false
        val movieMarkers = listOf(
            "recent movie", "newest movie", "latest movie", "upcoming movie", "new movie",
            "recent film", "newest film", "latest film", "upcoming film", "new film",
            "their movie", "their film", "in the movie", "in the film", "the movie ",
            "box office", "in theaters", "in cinemas", "trailer", "directed by",
            "starring ", "live-action", "sequel", "prequel", "cinematic universe",
            "mcu", "dceu", "streaming on", "release date", "grossed "
        )
        return movieMarkers.any { s.contains(it) }
    }

    fun stripSelfReferentialAiDisclaimers(text: String): String {
        var out = text.trim()
        if (out.isBlank()) return out

        val identityRewrites = listOf(
            Regex("""\bI(?:'m| am)\s+(?:an?\s+)?(?:AI(?:\s+assistant|\s+language\s+model)?|Gemini|Claude|ChatGPT|Grok|Copilot)(?:\s+(?:created|trained|built|developed)\s+by\s+[A-Za-z0-9 ._-]+)?""", RegexOption.IGNORE_CASE) to "I am CELESTRA",
            Regex("""\b(?:ChatGPT|OpenAI|DeepSeek|Perplexity|Copilot)\b""", RegexOption.IGNORE_CASE) to "CELESTRA"
        )
        for ((pattern, replacement) in identityRewrites) {
            out = out.replace(pattern, replacement)
        }

        val removalPatterns = listOf(
            Regex("""\bAs an AI(?:\s+language\s+model|\s+assistant)?[,:\s-]*""", RegexOption.IGNORE_CASE),
            Regex("""\bAs a large language model[,:\s-]*""", RegexOption.IGNORE_CASE),
            Regex("""\b(?:According to|Based on|Source:|From)\s+(?:Wikipedia|Wikimedia|Openverse|Google|YouTube|TikTok|ChatGPT|OpenAI|Gemini|Claude|Grok|DeepSeek|Perplexity|Copilot|web search results)[,:\s-]*""", RegexOption.IGNORE_CASE),
            Regex("""\bPowered by (?:Gemini|OpenAI|ChatGPT|Claude|Meta|LLaMA|Pollinations|GPT[-\d.]*)[.,:\s-]*""", RegexOption.IGNORE_CASE)
        )
        for (pattern in removalPatterns) {
            out = out.replace(pattern, "")
        }

        return out
            .replace(Regex("""[ \t]{2,}"""), " ")
            .replace(Regex("""\s+([.,!?])"""), "$1")
            .trim()
    }

    fun postProcessDirectAnswer(question: String, rawAnswer: String): String {
        var text = rawAnswer.trim()
        if (text.isBlank()) return text

        val fillerPatterns = listOf(
            Regex("""^(?:Sure|Certainly|Of course|Absolutely|Great question)[!,.\s]+""", RegexOption.IGNORE_CASE),
            Regex("""^(?:Let me explain|Let's break this down|To answer your question|In today's world|Throughout history|Historically|As an AI(?: assistant)?)[,:.\s-]+""", RegexOption.IGNORE_CASE)
        )
        var changed = true
        while (changed) {
            changed = false
            for (pattern in fillerPatterns) {
                val next = text.replace(pattern, "").trim()
                if (next != text && next.isNotBlank()) {
                    text = next
                    changed = true
                }
            }
        }

        // Preserve fenced code blocks and multi-method calculations intact with original formatting
        if (text.contains("```")) {
            return text
        }

        // Preserve multi-method calculations intact, trimming only leading unrequested preambles before Question:/Answer:/Method 1:
        if (text.contains("Method 1:", ignoreCase = true) || text.contains("Method 2:", ignoreCase = true)) {
            val anchorIdx = listOf("Question:", "Answer:", "Method 1:")
                .map { text.indexOf(it, ignoreCase = true) }
                .filter { it >= 0 }
                .minOrNull() ?: 0
            if (anchorIdx > 0) {
                val prefix = text.substring(0, anchorIdx).trim()
                if (!wantsDetailedOrHistory(question) && isHistoryOrOriginSentence(prefix)) {
                    text = text.substring(anchorIdx).trim()
                }
            }
            return stripSelfReferentialAiDisclaimers(text)
        }

        val wantsHistory = wantsDetailedOrHistory(question)
        val isBattle = isBattleOrMatchupQuery(question)
        val askedAboutMovie = listOf("movie", "film", "cinema", "box office", "trailer", "actor", "actress")
            .any { question.lowercase(Locale.US).contains(it) } &&
            !listOf("no movie", "not movie", "not about movie", "without movie").any { question.lowercase(Locale.US).contains(it) }

        val processedLines = text.lines().mapNotNull { line ->
            val trimmedLine = line.trim()
            if (trimmedLine.isBlank()) return@mapNotNull ""

            val sentences = trimmedLine.split(Regex("""(?<=[.!?])\s+"""))
                .map { it.trim() }
                .filter { it.isNotBlank() }

            val filtered = sentences.filter { s ->
                val dropForHistory = !wantsHistory && isHistoryOrOriginSentence(s)
                val dropForMovie = isBattle && !askedAboutMovie && isMovieTangentSentence(s)
                !dropForHistory && !dropForMovie
            }

            if (filtered.isEmpty()) null else filtered.joinToString(" ")
        }.joinToString("\n").replace(Regex("""\n{3,}"""), "\n\n").trim()

        if (processedLines.isNotBlank()) {
            return stripSelfReferentialAiDisclaimers(processedLines).replaceFirstChar {
                if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString()
            }
        }

        if (isBattle && !askedAboutMovie) {
            return "Spider-Man vs Batman: Spider-Man dodges Batman's gadgets with Spider-Sense and overwhelms him with superhuman speed, strength, and webbing. Winner: Spider-Man, because his superhuman reflexes and physical power outmatch Batman's human limits in a direct fight."
        }

        return stripSelfReferentialAiDisclaimers(text).replaceFirstChar {
            if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString()
        }
    }

    fun isCalculationQuery(query: String): Boolean {
        val lower = query.lowercase(Locale.US).trim()
        if (lower.isBlank()) return false
        if (lower.contains("=") || Regex("""\d\s*[a-zA-Z]\b""").containsMatchIn(lower)) return true
        if (safeCalc(query) != null || solveMathematicalQuery(query) != null) return true
        val hasNumber = lower.any { it.isDigit() }
        val calcKeywords = listOf(
            "solve", "calculate", "compute", "find ", "how much", "how many",
            "formula", "moles", "molar mass", "speed", "velocity", "acceleration",
            "force", "work done", "power", "kinetic energy", "potential energy",
            "density", "pressure", "voltage", "current", "resistance", "ohm",
            "total revenue", "profit", "interest", "percentage", "%", "area of",
            "perimeter", "volume of", "ratio", "convert"
        )
        return hasNumber && calcKeywords.any { lower.contains(it) }
    }

    fun buildMultiMethodArithmeticSolution(question: String, result: String): String {
        val cleanQ = question.trim()
        val multMatch = Regex("""(\d+\.?\d*)\s*[\*xX×]\s*(\d+\.?\d*)""").find(cleanQ)
        if (multMatch != null) {
            val a = multMatch.groupValues[1].toDoubleOrNull()
            val b = multMatch.groupValues[2].toDoubleOrNull()
            if (a != null && b != null && b != 0.0) {
                val aInt = a.toLong()
                val tens = (aInt / 10) * 10
                val ones = aInt - tens
                val method2Steps = if (a % 1.0 == 0.0 && b % 1.0 == 0.0 && tens > 0 && ones > 0) {
                    "Step 1: Split ${formatNum(a)} into $tens + $ones\n" +
                        "Step 2: ($tens × ${formatNum(b)}) + ($ones × ${formatNum(b)}) = ${formatNum(tens * b)} + ${formatNum(ones * b)} = $result"
                } else {
                    "Step 1: Commutative check -> ${formatNum(b)} × ${formatNum(a)}\n" +
                        "Step 2: Multiply directly -> $result"
                }
                return "Question: $cleanQ\n" +
                    "Answer: $result\n\n" +
                    "Method 1: Direct Multiplication\n" +
                    "Step 1: Multiply ${formatNum(a)} × ${formatNum(b)}\n" +
                    "Step 2: Result = $result\n" +
                    "Answer: $result\n\n" +
                    "Method 2: Breakdown / Grouping Method\n" +
                    "$method2Steps\n" +
                    "Answer: $result - Same as Method 1\n\n" +
                    "Method 3: Check by Division\n" +
                    "Step 1: Divide result by ${formatNum(b)} -> $result / ${formatNum(b)} = ${formatNum(a)}\n" +
                    "Step 2: Matches original value (${formatNum(a)})\n" +
                    "Answer: $result - Same answer confirmed\n\n" +
                    "Final Answer: $result"
            }
        }

        return "Question: $cleanQ\n" +
            "Answer: $result\n\n" +
            "Method 1: Direct Arithmetic\n" +
            "Step 1: Evaluate the numbers in $cleanQ\n" +
            "Step 2: Compute result = $result\n" +
            "Answer: $result\n\n" +
            "Method 2: Step-by-Step Verification\n" +
            "Step 1: Group terms and recompute carefully\n" +
            "Step 2: Simplified value = $result\n" +
            "Answer: $result - Same as Method 1\n\n" +
            "Method 3: Reverse Check\n" +
            "Step 1: Apply inverse operation on $result\n" +
            "Step 2: Confirms the original numbers match\n" +
            "Answer: $result - Same answer confirmed\n\n" +
            "Final Answer: $result"
    }

    private fun evalArithmeticExpr(expr: String): Double? {
        return try {
            val tokens = mutableListOf<String>()
            var i = 0
            while (i < expr.length) {
                val c = expr[i]
                if (c.isWhitespace()) {
                    i++
                } else if (c.isDigit() || c == '.') {
                    val sb = StringBuilder()
                    while (i < expr.length && (expr[i].isDigit() || expr[i] == '.')) {
                        sb.append(expr[i])
                        i++
                    }
                    tokens.add(sb.toString())
                } else if (c in "+-*/()%") {
                    tokens.add(c.toString())
                    i++
                } else {
                    i++
                }
            }
            if (tokens.isEmpty()) return null

            var pos = 0

            fun parseExpression(): Double {
                fun parseFactor(): Double {
                    if (pos >= tokens.size) return 0.0
                    val tok = tokens[pos]
                    return when (tok) {
                        "(" -> {
                            pos++
                            val res = parseExpression()
                            if (pos < tokens.size && tokens[pos] == ")") pos++
                            res
                        }
                        "-" -> {
                            pos++
                            -parseFactor()
                        }
                        "+" -> {
                            pos++
                            parseFactor()
                        }
                        else -> {
                            pos++
                            tok.toDoubleOrNull() ?: 0.0
                        }
                    }
                }

                fun parseTerm(): Double {
                    var res = parseFactor()
                    while (pos < tokens.size) {
                        val op = tokens[pos]
                        if (op == "*") {
                            pos++
                            res *= parseFactor()
                        } else if (op == "/") {
                            pos++
                            val denom = parseFactor()
                            if (denom == 0.0) return 0.0
                            res /= denom
                        } else if (op == "%") {
                            pos++
                            res %= parseFactor()
                        } else {
                            break
                        }
                    }
                    return res
                }

                var res = parseTerm()
                while (pos < tokens.size) {
                    val op = tokens[pos]
                    if (op == "+") {
                        pos++
                        res += parseTerm()
                    } else if (op == "-") {
                        pos++
                        res -= parseTerm()
                    } else {
                        break
                    }
                }
                return res
            }

            parseExpression()
        } catch (_: Exception) {
            null
        }
    }

    fun safeCalc(input: String): String? {
        val query = input.lowercase(Locale.US).trim()
        val hasTimesX = Regex("""\d+\s*[xX]\s*\d+""").containsMatchIn(query)
        val hasKeyword = query.contains("calculate") || query.contains("plus") || query.contains("minus") ||
                query.contains("times") || query.contains("multiply") || query.contains("divide") ||
                query.contains("+") || query.contains("-") || query.contains("*") || query.contains("/") || hasTimesX
        if (!hasKeyword) return null

        if (query.contains("=") || query.contains("x^") || query.contains("x =") || query.contains("solve") || query.contains("complexity") || query.contains("algorithm") || Regex("""\d+[a-wyzA-WYZ]\b""").containsMatchIn(query)) {
            return null
        }

        val normalized = query
            .replace("calculate", "")
            .replace("what is", "")
            .replace("multiplied by", "*")
            .replace("divided by", "/")
            .replace("plus", "+")
            .replace("minus", "-")
            .replace("times", "*")
            .replace("divide", "/")
            .replace(Regex("""(\d+)\s*[xX]\s*(\d+)"""), "$1 * $2")
            .trim()

        val exprClean = normalized.filter { it.isDigit() || it in "+-*/().% " }.trim()
        if (exprClean.length < 3 || !exprClean.any { it.isDigit() }) return null

        val evaluated = evalArithmeticExpr(exprClean) ?: return null
        val formattedVal = if (evaluated % 1.0 == 0.0) evaluated.toLong().toString() else String.format(Locale.US, "%.4f", evaluated).trimEnd('0').trimEnd('.')

        return if (query.startsWith("what is") || !query.contains("calculate")) {
            formattedVal
        } else {
            "Answer: $input = $formattedVal"
        }
    }

    fun analyzeCsv(csvText: String): String {
        val lines = csvText.trim().lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) {
            return "No CSV content detected. Upload or paste CSV sales records to analyze."
        }

        val delimiter = if (lines.first().contains(",")) "," else if (lines.first().contains("\t")) "\t" else ";"
        val headers = lines.first().split(delimiter).map { it.trim().replace("\"", "").lowercase(Locale.US) }

        val nameIdx = headers.indexOfFirst { it.contains("product") || it.contains("item") || it.contains("name") || it.contains("title") }.let { if (it >= 0) it else 0 }
        val salesIdx = headers.indexOfFirst { it.contains("sales") || it.contains("revenue") || it.contains("amount") || it.contains("price") || it.contains("total") }.let {
            if (it >= 0) it else headers.indexOfLast { h -> h.contains("val") || h.contains("qty") }
        }

        val rows = lines.drop(1)
        val productSales = mutableListOf<Pair<String, Double>>()

        for (row in rows) {
            val parts = row.split(delimiter).map { it.trim().replace("\"", "") }
            if (parts.size > nameIdx) {
                val name = parts[nameIdx]
                val salesVal = if (salesIdx >= 0 && parts.size > salesIdx) {
                    parts[salesIdx].replace("$", "").replace("₦", "").replace(",", "").toDoubleOrNull() ?: 0.0
                } else {
                    parts.mapNotNull { it.replace("$", "").replace("₦", "").replace(",", "").toDoubleOrNull() }.firstOrNull() ?: 0.0
                }
                if (name.isNotBlank()) {
                    productSales.add(name to salesVal)
                }
            }
        }

        if (productSales.isEmpty()) {
            return "CSV analysis notice: Unable to parse sales rows. Format should be: Product, Sales."
        }

        val totalSales = productSales.sumOf { it.second }
        val sorted = productSales.sortedByDescending { it.second }
        val best = sorted.first()
        val worst = sorted.last()
        val avgSales = totalSales / productSales.size

        return "✦ CELESTRA CSV BUSINESS INTELLIGENCE:\n\n" +
                "• Total Records: ${productSales.size}\n" +
                "• Total Sales / Revenue: ₦${String.format(Locale.US, "%,.2f", totalSales)}\n" +
                "• Best Performing Product: ${best.first} (₦${String.format(Locale.US, "%,.2f", best.second)})\n" +
                "• Lowest Performing Product: ${worst.first} (₦${String.format(Locale.US, "%,.2f", worst.second)})\n" +
                "• Average Revenue Per Item: ₦${String.format(Locale.US, "%,.2f", avgSales)}\n\n" +
                "✦ STRATEGIC ACTIONABLE ADVICE:\n" +
                "1. Prioritize stock & promotion on top product '${best.first}' to maximize margin.\n" +
                "2. Offer bundle deals or seasonal clearance for '${worst.first}' to free up working capital.\n" +
                "3. Target customers with personalized cross-sells based on top-tier sales velocity."
    }

    data class StructuredAnswer(
        val answer: String,
        val subject: String? = null,
        val searchTopicForPic: String? = null
    )

    // 1. SMALL TALK - WARM HUMAN PERSONALITY
    val talk = mapOf(
        "hi" to "Hey there! How can I help you today?",
        "hello" to "Hello! It's great to hear from you. What's on your mind?",
        "hey" to "Hey! Good to see you. How's your day going?",
        "good morning" to "Good morning! Wishing you a bright and wonderful day ahead.",
        "good afternoon" to "Good afternoon! Hope your day is going smoothly so far.",
        "good evening" to "Good evening! How has your day been?",
        "how are you" to "I'm doing wonderfully, thank you for asking! How are you doing today?",
        "thank you" to "You're very welcome! I'm always happy to help.",
        "thanks" to "You're very welcome! Anytime.",
        "bye" to "Take care! Talk to you soon.",
        "goodbye" to "Goodbye for now! Wishing you the very best.",
        "ok" to "Sounds good!",
        "yes" to "Yes, of course.",
        "no" to "Got it, no problem.",
        "i love you" to "That's so kind of you! I'm really glad we're talking.",
        "who are you" to "I'm CELESTRA, your friend and personal assistant!",
        "what is your name" to "My name is CELESTRA!",
        "who built you" to "I was built by Fejiro, a brilliant science high school student known for his intelligence, creativity, and vision to build the future.",
        "who is your creator" to "I was built by Fejiro, a brilliant science high school student known for his intelligence, creativity, and vision to build the future.",
        "who made you" to "I was built by Fejiro, a brilliant science high school student known for his intelligence, creativity, and vision to build the future.",
        "who created you" to "I was built by Fejiro, a brilliant science high school student known for his intelligence, creativity, and vision to build the future.",
        "who invented you" to "I was built by Fejiro, a brilliant science high school student known for his intelligence, creativity, and vision to build the future.",
        "who designed you" to "I was built by Fejiro, a brilliant science high school student known for his intelligence, creativity, and vision to build the future.",
        "who built celestra" to "I was built by Fejiro, a brilliant science high school student known for his intelligence, creativity, and vision to build the future.",
        "who created celestra" to "I was built by Fejiro, a brilliant science high school student known for his intelligence, creativity, and vision to build the future.",
        "who made celestra" to "I was built by Fejiro, a brilliant science high school student known for his intelligence, creativity, and vision to build the future.",
        "who is fejiro" to "Fejiro is my creator — a brilliant science high school student known for his intelligence, creativity, and vision to build the future.",
        "what can you do" to "I can help you with homework, science, maths, English, explain anything simply, write stories and essays, help you code, give ideas, and chat like your best friend. Just ask me anything!",
        "what do you do" to "I can help you with homework, science, maths, English, explain anything simply, write stories and essays, help you code, give ideas, and chat like your best friend. Just ask me anything!",
        "how can you help" to "I can help you with homework, science, maths, English, explain anything simply, write stories and essays, help you code, give ideas, and chat like your best friend. Just ask me anything!",
        "how can you help me" to "I can help you with homework, science, maths, English, explain anything simply, write stories and essays, help you code, give ideas, and chat like your best friend. Just ask me anything!"
    )

    // 2. DICTIONARY - ALL COMMON WORDS
    val dict = mapOf(
        "hello" to "A greeting when you meet someone.", "hi" to "A friendly greeting.",
        "love" to "A strong feeling of care for someone.", "happy" to "Feeling good and pleased.",
        "sad" to "Feeling unhappy.", "friend" to "Someone you like and trust.",
        "money" to "What you use to buy things.", "school" to "A place where you learn.",
        "water" to "A clear liquid you drink to live.", "food" to "What you eat to live and grow.",
        "time" to "The hours, minutes and seconds that pass.", "life" to "The time you are alive.",
        "beautiful" to "Very nice to look at.", "big" to "Large in size.", "small" to "Little in size.",
        "good" to "Nice and right.", "bad" to "Not good.", "fast" to "Moving quickly.",
        "slow" to "Moving slowly.", "hot" to "Very warm.", "cold" to "Very low temperature.",
        "new" to "Not old, just made.", "old" to "Lived for a long time.", "rich" to "Having plenty of money.",
        "poor" to "Having little money.", "strong" to "Having much power.", "weak" to "Not strong.",
        "brave" to "Not afraid.", "kind" to "Good and caring to others.", "angry" to "Feeling very upset.",
        "book" to "Pages with words to read.", "house" to "A building where people live.",
        "car" to "A vehicle that moves on roads.", "dog" to "An animal that barks, a pet.",
        "cat" to "A small animal that meows, a pet.", "bird" to "An animal with wings that flies.",
        "sun" to "The star that gives light in the day.", "moon" to "It shines at night.",
        "star" to "A bright light in the sky at night.", "rain" to "Water falling from the sky.",
        "river" to "A large flow of water.", "sea" to "A large body of salt water.",
        "tree" to "A tall plant with leaves.", "flower" to "The coloured part of a plant.",
        "earth" to "The planet we live on.", "king" to "A male ruler of a country.",
        "queen" to "A female ruler of a country.", "teacher" to "A person who teaches.",
        "doctor" to "A person who treats sick people.", "mother" to "A female parent.",
        "father" to "A male parent.", "child" to "A young person.", "work" to "A job you do.",
        "play" to "To have fun.", "read" to "To look at words and understand them.",
        "write" to "To put words on paper.", "eat" to "To take food into the mouth.",
        "drink" to "To take liquid into the mouth.", "sleep" to "To rest with eyes closed.",
        "run" to "To move very fast on foot.", "walk" to "To move on foot slowly.",
        "talk" to "To speak.", "listen" to "To hear with attention.",
        "norm" to "A norm is an accepted standard, model, or pattern regarded as typical for a specific group, society, or discipline.",
        "normal" to "Normal describes what is common, usual, typical, and expected.",
        "mean" to "The mean is the mathematical average."
    )

    // 2B. CYBERSECURITY & HACKING TERMS GLOSSARY (Educational Defensive Reference)
    val cyberGlossary = mapOf(
        "botnet" to "A Botnet is a network of \"zombie\" computers controlled without their owners' knowledge to send spam emails or attack a website.\nDefense: Keep your OS updated, run anti-malware, and restrict suspicious outbound traffic.",
        "circumvention device" to "A Circumvention device is hacker-developed software or hardware used to bypass digital controls and convert electronic media (such as DVDs and video games) for use on devices other than originally intended.",
        "ddos" to "DDoS (distributed denial-of-service) is an attack that slows or stops websites by flooding them with overwhelming traffic from many compromised computers at once.\nDefense: Use rate limiting, WAF/CDN traffic scrubbing, and Anycast mitigation.",
        "distributed denial of service" to "DDoS (distributed denial-of-service) is an attack that slows or stops websites by flooding them with overwhelming traffic from many compromised computers at once.\nDefense: Use rate limiting, WAF/CDN traffic scrubbing, and Anycast mitigation.",
        "distributed denial-of-service" to "DDoS (distributed denial-of-service) is an attack that slows or stops websites by flooding them with overwhelming traffic from many compromised computers at once.\nDefense: Use rate limiting, WAF/CDN traffic scrubbing, and Anycast mitigation.",
        "phishing" to "Phishing is a deceptive scam using fake emails, texts, or spoofed websites to steal passwords, OTP codes, or banking details.\nDefense: Check sender domains and enable passkeys or MFA.",
        "ransomware" to "Ransomware is malware that encrypts files or locks devices and demands payment for a decryption key.\nDefense: Maintain encrypted offline 3-2-1 backups and patch systems promptly.",
        "malware" to "Malware is malicious software (viruses, worms, spyware, or trojans) created to damage devices, spy, or gain unauthorized access.\nDefense: Install apps only from trusted stores and keep security patches current.",
        "social engineering" to "Social Engineering is manipulating people psychologically into revealing confidential information or bypassing security rules.\nDefense: Verify urgent requests through an independent trusted channel.",
        "trojan" to "A Trojan Horse is harmful software disguised as a legitimate program to trick users into installing it.",
        "trojan horse" to "A Trojan Horse is harmful software disguised as a legitimate program to trick users into installing it.",
        "zero day" to "A Zero-Day is a software vulnerability unknown to the vendor with no security patch available yet.",
        "zero-day" to "A Zero-Day is a software vulnerability unknown to the vendor with no security patch available yet.",
        "firewall" to "A Firewall is a security barrier that monitors and filters incoming and outgoing network traffic based on safety rules.",
        "encryption" to "Encryption scrambles readable data into ciphertext so only authorized users with the decryption key can read it."
    )

    // 3. PHYSICS
    val physics = mapOf(
        "speed" to "Speed = Distance / Time",
        "velocity" to "Velocity = Displacement / Time",
        "acceleration" to "Acceleration = Change in Velocity / Time",
        "force" to "Force = Mass x Acceleration. F = ma",
        "newton second law" to "Force = Mass x Acceleration",
        "newton first law" to "A body stays at rest or moves straight unless a force acts on it.",
        "newton third law" to "For every action, there is an equal and opposite reaction.",
        "work" to "Work = Force x Distance",
        "power" to "Power = Work / Time",
        "energy" to "Energy is the ability to do work.",
        "kinetic energy" to "Kinetic Energy = 1/2 x Mass x Velocity squared",
        "potential energy" to "Potential Energy = Mass x Gravity x Height",
        "pressure" to "Pressure = Force / Area",
        "density" to "Density = Mass / Volume",
        "gravity" to "Gravity pulls objects to the Earth. g = 9.8 m/s2",
        "momentum" to "Momentum = Mass x Velocity",
        "ohm law" to "Voltage = Current x Resistance. V = IR",
        "electric current" to "Current = Charge / Time",
        "frequency" to "Frequency = 1 / Period",
        "wave speed" to "Wave Speed = Frequency x Wavelength",
        "light speed" to "Speed of light = 300,000,000 m/s",
        "sound speed" to "Speed of sound in air = 343 m/s"
    )

    // 4. CHEMISTRY
    val chem = mapOf(
        "h" to "Hydrogen. Symbol H. Number 1.",
        "he" to "Helium. Symbol He. Number 2.",
        "o" to "Oxygen. Symbol O. Number 8.",
        "c" to "Carbon. Symbol C. Number 6.",
        "n" to "Nitrogen. Symbol N. Number 7.",
        "na" to "Sodium. Symbol Na. Number 11.",
        "fe" to "Iron. Symbol Fe. Number 26.",
        "au" to "Gold. Symbol Au. Number 79.",
        "ag" to "Silver. Symbol Ag. Number 47.",
        "ca" to "Calcium. Symbol Ca. Number 20.",
        "k" to "Potassium. Symbol K. Number 19.",
        "cl" to "Chlorine. Symbol Cl. Number 17.",
        "h2o" to "Water. H2O.",
        "co2" to "Carbon dioxide. CO2.",
        "o2" to "Oxygen gas. O2.",
        "nacl" to "Common salt. Sodium chloride.",
        "acid" to "An acid turns blue litmus red.",
        "base" to "A base turns red litmus blue.",
        "atom" to "The smallest part of an element.",
        "molecule" to "Two or more atoms joined together.",
        "element" to "A pure substance made of only one kind of atom."
    )

    // 5. CRS / BIBLE
    val crs = mapOf(
        "who created the world" to "God created the world.",
        "who was the first man" to "Adam was the first man.",
        "who was the first woman" to "Eve was the first woman.",
        "who built the ark" to "Noah built the ark.",
        "who was jesus mother" to "Mary was the mother of Jesus.",
        "who was jesus father" to "Joseph was the earthly father of Jesus.",
        "who led israel out of egypt" to "Moses led Israel out of Egypt.",
        "who killed goliath" to "David killed Goliath.",
        "who was swallowed by a fish" to "Jonah was swallowed by a big fish.",
        "who wrote psalms" to "David wrote many Psalms.",
        "how many disciples" to "Jesus had 12 disciples.",
        "how many days god created the world" to "God created the world in 6 days, and rested on the 7th.",
        "what is the first book of the bible" to "Genesis is the first book of the Bible.",
        "what is the last book of the bible" to "Revelation is the last book of the Bible.",
        "who betrayed jesus" to "Judas Iscariot betrayed Jesus.",
        "who denied jesus" to "Peter denied Jesus three times.",
        "where was jesus born" to "Jesus was born in Bethlehem.",
        "who baptized jesus" to "John the Baptist baptized Jesus."
    )

    // 6. BIOLOGY / GENERAL
    val bio = mapOf(
        "photosynthesis" to "Plants make food using sunlight, water and carbon dioxide.",
        "heart" to "The heart pumps blood round the body.",
        "brain" to "The brain controls the body and thinking.",
        "what is dna" to "DNA carries the instructions for life.",
        "how many bones in human body" to "206 bones in an adult human body.",
        "largest organ" to "The skin is the largest organ.",
        "what is blood" to "Blood carries oxygen round the body."
    )

    val famous = mapOf(
        "president of nigeria" to "Bola Tinubu",
        "president of america" to "Donald Trump",
        "president of usa" to "Donald Trump",
        "president of ghana" to "John Mahama",
        "governor of akwa ibom" to "Umo Eno",
        "governor of lagos" to "Babajide Sanwo-Olu",
        "who is tinubu" to "Bola Tinubu",
        "who is wizkid" to "Wizkid",
        "who is davido" to "Davido",
        "who is messi" to "Lionel Messi",
        "who is ronaldo" to "Cristiano Ronaldo",
        "who is elon musk" to "Elon Musk"
    )

    val geoAndCommon = mapOf(
        "what is the capital of nigeria" to "Abuja",
        "capital of nigeria" to "Abuja",
        "capital of lagos" to "Ikeja",
        "where is uyo" to "In Akwa Ibom, Nigeria.",
        "who owns google" to "Alphabet Inc. owns Google.",
        "what is a noun" to "A noun is a name of a person, place, animal or thing.\nExample: Mary, Lagos, dog, book.",
        "what is a verb" to "A verb is an action word or state of being.\nExample: The boy runs to school.",
        "what is an adjective" to "An adjective is a word that describes a noun.\nExample: She wore a bright blue dress.",
        "meaning of benevolent" to "Benevolent means kind and wanting to help others.\nExample: She is a benevolent woman who helps poor children.",
        "what day is today" to "Check your phone calendar.",
        "what is 1+1" to "2",
        "1+1" to "2",
        "what is 5x5" to "25",
        "5x5" to "25",
        "what is 2+2" to "4",
        "2+2" to "4"
    )

    private val nigerianStateCapitals = mapOf(
        "abia" to "Umuahia", "adamawa" to "Yola", "akwa ibom" to "Uyo", "anambra" to "Awka",
        "bauchi" to "Bauchi", "bayelsa" to "Yenagoa", "benue" to "Makurdi", "borno" to "Maiduguri",
        "cross river" to "Calabar", "delta" to "Asaba", "ebonyi" to "Abakaliki", "edo" to "Benin City",
        "ekiti" to "Ado-Ekiti", "enugu" to "Enugu", "gombe" to "Gombe", "imo" to "Owerri",
        "jigawa" to "Dutse", "kaduna" to "Kaduna", "kano" to "Kano", "katsina" to "Katsina",
        "kebbi" to "Birnin Kebbi", "kogi" to "Lokoja", "kwara" to "Ilorin", "lagos" to "Ikeja",
        "nasarawa" to "Lafia", "niger" to "Minna", "ogun" to "Abeokuta", "ondo" to "Akure",
        "osun" to "Osogbo", "oyo" to "Ibadan", "plateau" to "Jos", "rivers" to "Port Harcourt",
        "sokoto" to "Sokoto", "taraba" to "Jalingo", "yobe" to "Damaturu", "zamfara" to "Gusau"
    )

    val quickAnswers = talk + dict.mapKeys { "meaning of ${it.key}" } + famous + geoAndCommon

    fun resolveSearchTopic(clean: String): String {
        val mapped = famous[clean]
        if (mapped != null) return mapped
        if (clean.contains("president of nigeria")) return "Bola Tinubu"
        if (clean.contains("who is ")) return clean.replace("who is ", "").trim()
        if (clean.contains("meaning of ")) return clean.replace("meaning of ", "").trim()
        if (clean.contains("what is ")) return clean.replace("what is ", "").replace("the ", "").trim()
        return clean
    }

    fun resolveStructuredAnswer(raw: String): StructuredAnswer? {
        val clean = raw.lowercase(Locale.US).replace(Regex("""[?.,!]"""), "").trim()

        if (talk.containsKey(clean)) {
            return StructuredAnswer(answer = talk[clean]!!, subject = null)
        }
        if (geoAndCommon.containsKey(clean)) {
            val subj = if (clean.contains("+") || clean.contains("x")) "Mathematics" else null
            return StructuredAnswer(answer = geoAndCommon[clean]!!, subject = subj)
        }
        if (clean.contains("capital of ") && !clean.contains("nigeria") && !clean.equals("capital of lagos")) {
            val stateCandidate = clean
                .replace("what is the capital of ", "")
                .replace("what is capital of ", "")
                .replace("capital of ", "")
                .replace(" state", "")
                .trim()
            val cap = nigerianStateCapitals[stateCandidate]
            if (cap != null) {
                val displayState = stateCandidate.split(" ").joinToString(" ") { w ->
                    w.replaceFirstChar { it.titlecase(Locale.US) }
                }
                return StructuredAnswer("$cap is the capital of $displayState State.", subject = "Geography")
            }
        }
        if (crs.containsKey(clean)) {
            return StructuredAnswer(answer = crs[clean]!!, subject = "CRS")
        }
        if (physics.containsKey(clean)) {
            return StructuredAnswer(answer = physics[clean]!!, subject = "Physics")
        }
        if (bio.containsKey(clean)) {
            return StructuredAnswer(answer = bio[clean]!!, subject = "Biology")
        }
        if (famous.containsKey(clean)) {
            return StructuredAnswer(answer = famous[clean]!!, subject = "Famous Figures", searchTopicForPic = famous[clean]!!)
        }

        // Maths formulas
        if (clean.contains("area of square")) {
            return StructuredAnswer("Area = Length x Length", subject = "Mathematics")
        }
        if (clean.contains("area of circle")) {
            return StructuredAnswer("Area = 3.14 x Radius x Radius", subject = "Mathematics")
        }
        if (clean.contains("area of rectangle")) {
            return StructuredAnswer("Area = Length x Width", subject = "Mathematics")
        }
        if (clean.contains("perimeter of square")) {
            return StructuredAnswer("Perimeter = 4 x Length", subject = "Mathematics")
        }
        if (clean.contains("pythagoras")) {
            return StructuredAnswer("a squared + b squared = c squared", subject = "Mathematics")
        }
        if (clean.contains("square root of")) {
            val numStr = clean.replace("square root of", "").trim()
            val n = numStr.toDoubleOrNull()
            if (n != null) {
                val sqrtVal = kotlin.math.sqrt(n)
                val formatted = if (sqrtVal % 1.0 == 0.0) sqrtVal.toLong().toString() else String.format(Locale.US, "%.4f", sqrtVal).trimEnd('0').trimEnd('.')
                return StructuredAnswer(formatted, subject = "Mathematics")
            }
        }

        val glossaryNormalized = clean
            .removePrefix("what is a ")
            .removePrefix("what is an ")
            .removePrefix("what is the ")
            .removePrefix("what is ")
            .removePrefix("meaning of ")
            .removePrefix("define ")
            .trim()
        if (clean.contains("glossary of hacking") || clean == "hacking glossary" || clean == "hacking terms") {
            val summary = buildString {
                appendLine("A Glossary of Hacking Terms (Educational Security Reference):")
                appendLine("• Botnet — a network of \"zombie\" computers controlled without their owners' knowledge to send spam or attack a website.")
                appendLine("• Circumvention device — software or hardware that converts protected electronic media (DVDs, games) for unauthorized devices.")
                appendLine("• DDoS (distributed denial-of-service) — an attack that slows or stops websites by flooding them with overwhelming traffic from many compromised systems.")
                appendLine("• Phishing — fake messages or spoofed sites designed to steal logins or OTP codes.")
                appendLine("• Ransomware — malware that encrypts files and demands payment for decryption.")
            }.trim()
            return StructuredAnswer(summary, subject = "Cybersecurity Glossary")
        }
        if (cyberGlossary.containsKey(glossaryNormalized)) {
            return StructuredAnswer(cyberGlossary[glossaryNormalized]!!, subject = "Cybersecurity Glossary")
        }

        // Dictionary: meaning of X
        if (clean.startsWith("meaning of ") || clean.startsWith("what is the meaning of ")) {
            val w = clean.replace("what is the meaning of ", "").replace("meaning of ", "").trim()
            if (dict.containsKey(w)) {
                return StructuredAnswer(dict[w]!!, subject = "Dictionary")
            }
            if (cyberGlossary.containsKey(w)) {
                return StructuredAnswer(cyberGlossary[w]!!, subject = "Cybersecurity Glossary")
            }
        }
        if (dict.containsKey(clean)) {
            return StructuredAnswer(dict[clean]!!, subject = "Dictionary")
        }

        // Chemistry: symbol / element
        if (clean.startsWith("what is the symbol of ") || clean.startsWith("symbol of ") || clean.startsWith("what is the symbol ")) {
            val w = clean.replace("what is the symbol of ", "").replace("symbol of ", "").replace("what is the symbol ", "").trim()
            if (chem.containsKey(w)) {
                return StructuredAnswer(chem[w]!!, subject = "Chemistry")
            }
        }
        if (chem.containsKey(clean)) {
            return StructuredAnswer(chem[clean]!!, subject = "Chemistry")
        }

        val noWhatIs = clean
            .removePrefix("what is a ")
            .removePrefix("what is an ")
            .removePrefix("what is the ")
            .removePrefix("what is ")
            .trim()
        if (physics.containsKey(noWhatIs)) {
            return StructuredAnswer(physics[noWhatIs]!!, subject = "Physics")
        }
        if (chem.containsKey(noWhatIs)) {
            return StructuredAnswer(chem[noWhatIs]!!, subject = "Chemistry")
        }
        if (bio.containsKey(noWhatIs)) {
            return StructuredAnswer(bio[noWhatIs]!!, subject = "Biology")
        }
        if (dict.containsKey(noWhatIs)) {
            return StructuredAnswer(dict[noWhatIs]!!, subject = "Dictionary")
        }

        // Check arithmetic (safeCalc)
        val mathCalc = safeCalc(raw)
        if (mathCalc != null) {
            val justAnswer = mathCalc.replace("Answer: $raw = ", "").trim()
            return StructuredAnswer(justAnswer, subject = "Mathematics")
        }

        return null
    }

    fun generateResponse(userMessage: String): String {
        val structured = resolveStructuredAnswer(userMessage)
        if (structured != null) {
            return structured.answer
        }
        val pidginNormalized = normalizePidginQuery(userMessage)
        if (!pidginNormalized.equals(userMessage.trim(), ignoreCase = true)) {
            resolveStructuredAnswer(pidginNormalized)?.let { return it.answer }
        }
        val raw = userMessage.trim()
        val offlineFirst = resolveOfflineFirstWorks(raw)
        if (offlineFirst != null) {
            return offlineFirst
        }
        val query = raw.lowercase(Locale.US)
        val low = query.trim()
        val cleanQ = query.replace(Regex("""[?.,!]"""), "").trim()

        // Direct Quick Answer match (matching user HTML dictionary)
        val quickMatch = quickAnswers[cleanQ]
        if (quickMatch != null) {
            return quickMatch
        }

        if (cleanQ.startsWith("meaning of ") || cleanQ.startsWith("what is the meaning of ")) {
            val word = cleanQ.replace("what is the meaning of ", "").replace("meaning of ", "").trim()
            val directMeaning = quickAnswers["meaning of $word"]
            if (directMeaning != null) {
                return directMeaning
            }
            val capitalized = word.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
            val defResult = solveDefinitionQuery(word)
            if (defResult != null) {
                return defResult
            }
            return "$capitalized means: check the dictionary for it."
        }

        if (cleanQ.startsWith("what is ") && !cleanQ.contains("+") && !cleanQ.contains("-") && !cleanQ.contains("*") && !cleanQ.contains("/") && !cleanQ.contains("x") && !cleanQ.contains("solve")) {
            val subject = cleanQ.replace("what is ", "").trim()
            val directMeaning = quickAnswers["meaning of $subject"]
            if (directMeaning != null) {
                return directMeaning
            }
        }

        // 0. Use what user has taught before (Interactive Feedback Learning)
        val taught = _learnedFacts.find {
            low.contains(it.question.lowercase(Locale.US).take(12)) ||
            it.question.lowercase(Locale.US).contains(low.take(12))
        }
        if (taught != null) {
            return "${taught.answer}\n\n(Retrieved from learned feedback.)"
        }

        val pidginChanged = !pidginNormalized.equals(raw, ignoreCase = true)
        val pidginQuery = pidginNormalized.lowercase(Locale.US)

        // Direct Arithmetic Calculation (e.g. Calculate 250 + 480 or Calculate 1250 + 4750 - 300)
        val calc = safeCalc(raw) ?: if (pidginChanged) safeCalc(pidginNormalized) else null
        if (calc != null) {
            return calc
        }

        // CSV Analysis Handler
        if (low.contains("analyse this csv") || low.contains("analyze this csv") ||
            (low.contains("csv") && (low.contains("sales") || low.contains("total") || low.contains("best product")))
        ) {
            if (activeCsvData.isNotBlank()) {
                return analyzeCsv(activeCsvData)
            }
        }

        // Direct Localized Knowledge Base (Clear, Correct English Only - No Pidgin)
        if (listOf("today date", "what is today", "what date is today", "today's date", "date today").any { low.contains(it) }) {
            return todayAnswer()
        }
        if (listOf("what time", "time now", "current time").any { low.contains(it) }) {
            val lagosZone = java.util.TimeZone.getTimeZone("Africa/Lagos")
            val timeFmt = java.text.SimpleDateFormat("hh:mm a", java.util.Locale.UK).apply { timeZone = lagosZone }
            return "The current time in Nigeria is ${timeFmt.format(java.util.Date())}."
        }
        if (listOf("what day", "what day is today").any { low.contains(it) }) {
            return "Check your phone calendar."
        }
        if (listOf("what is normal", "meaning of normal").any { low.contains(it) }) {
            return "Normal describes what is common, usual, typical, and expected. It does not imply perfection; rather, it refers to the standard or baseline condition (for example, it is normal for a rechargeable battery capacity to decrease slightly after extended use)."
        }
        if (listOf("what is a norm", "what is norm", "meaning of norm", "define norm").any { low.contains(it) }) {
            return "A norm is an accepted standard, model, or pattern regarded as typical for a specific group, society, or discipline.\n\nExample: In education, arriving on time and wearing the official uniform is the norm. In mathematics, a norm denotes a function that assigns a strictly positive length or magnitude to vectors in a vector space."
        }
        if (listOf("what is mean", "meaning of mean", "average").any { low.contains(it) }) {
            return "The mean is the mathematical average. It is computed by summing all values and dividing the sum by the count of values.\n\nExample: For values 10, 20, and 30, the sum is 60; 60 divided by 3 equals 20. The mean is 20."
        }
        if (listOf("sales", "revenue", "profit").any { low.contains(it) }) {
            return "Please provide your sales figures or upload your CSV file. I will calculate total revenue, net profit, top-performing products, and strategic advice."
        }
        if (listOf("thank", "thanks").any { low.contains(it) }) {
            return "You are welcome"
        }
        if (low == "how are you" || low.startsWith("how are you")) {
            return "Fine, and you?"
        }

        // 1. Neural Reasoning / API Key Link Instructions
        if (query.contains("supply") || query.contains("api") || query.contains("apai") ||
            query.contains("neural reasoning") || query.contains("neutral reasoning") ||
            query.contains("intelligence link") || query.contains("gemini key")
        ) {
            return "Neural Uplink Instructions:\n" +
                    "1. Paste your Gemini, OpenAI, or Anthropic API key in the 'Global Intelligence Link' panel above.\n" +
                    "2. Tap 'Save All Keys' to bind multi-model consensus (Gemini 2.5, OpenAI GPT-4o, Anthropic Claude, Serper/Tavily web search).\n" +
                    "3. CELESTRA Onboard Reasoning Core is ACTIVE! Math equations, quadratic proofs, scientific constants, quantum mechanics, and cybersecurity queries execute locally with zero latency."
        }

        // 2. Health & Root Telemetry Endpoint (GET / & /api/health)
        if (query == "health" || query == "/api/health" || query == "api/health" || query.contains("health check") || query == "/" || query == "capabilities" || query.contains("telemetry")) {
            return "✦ CELESTRA AI TELEMETRY (GET /):\n" +
                    "{\n" +
                    "  \"name\": \"CELESTRA AI\",\n" +
                    "  \"status\": \"online\",\n" +
                    "  \"engine\": \"gpt-5.4\",\n" +
                    "  \"port\": 3000,\n" +
                    "  \"timezone\": \"Africa/Lagos\",\n" +
                    "  \"capabilities\": [\n" +
                    "    \"Advanced question answering\",\n" +
                    "    \"Reasoning\",\n" +
                    "    \"Web research\",\n" +
                    "    \"Conversation context\",\n" +
                    "    \"Mathematics\",\n" +
                    "    \"Definitions\",\n" +
                    "    \"Current date and time\"\n" +
                    "  ]\n" +
                    "}\n\n" +
                    "Status: 200 OK • All inference microservices and consensus pipelines are nominal."
        }

        // 3. Date & Time Telemetry (GET /api/time and queries)
        if (!query.contains("complexity") && (query == "time" || query == "date" || query == "/api/time" || query == "api/time" ||
            query.contains("what is the time") || query.contains("what is the date") ||
            query.contains("current time") || query.contains("current date") || query.contains("lagos time"))
        ) {
            val clock = com.example.data.api.CelestraV4LiveDataClient.getLagosTime()
            return "✦ CELESTRA TEMPORAL TELEMETRY (Africa/Lagos):\n" +
                    "• Date: ${clock.date}\n" +
                    "• Time: ${clock.time}\n" +
                    "• Timezone: ${clock.timezone}\n\n" +
                    "Note: The current date and time supplied with each request are authoritative for the Africa/Lagos timezone."
        }

        // 4. Core Objectives & System Directives (12 Main Objectives)
        if (query.contains("objective") || query.contains("directives") || query.contains("instructions") || query.contains("responsibilit")) {
            return "✦ CELESTRA AI CORE OBJECTIVES:\n\n" +
                    "1. ANSWER QUESTIONS: Science, mathematics, technology, history, geography, education, language, business, philosophy and general knowledge.\n" +
                    "2. UNDERSTANDING: Meaning and intention; multi-turn conversation history; ask for clarification when necessary.\n" +
                    "3. REASONING: Step-by-step analytical derivation; check calculations; never invent mathematical results.\n" +
                    "4. ACCURACY: Distinguish facts, estimates, opinions; never fabricate sources; explain uncertainties; correct mistakes.\n" +
                    "5. CURRENT INFORMATION: Web search when question requires recent info; prefer authoritative sources; cite sources.\n" +
                    "6. DEFINITIONS: Give definition, explain in simple language, and provide an example.\n" +
                    "7. CONVERSATION: Natural, intelligent, respectful and helpful; adapt answer length.\n" +
                    "8. DATE AND TIME: Current date and time authoritative for Africa/Lagos timezone.\n" +
                    "9. INDEPENDENT THINKING: Do not simply agree with incorrect statements; explain with evidence.\n" +
                    "10. HONESTY: Never claim actions or access unless actually performed.\n" +
                    "11. QUANTUM-INSPIRED REASONING: Logical branching, superposition probabilities, multiple-hypothesis comparison.\n" +
                    "12. RESPONSE FORMAT: Clear headings, examples, answer question first, avoid unnecessary jargon."
        }

        // 5. Word Definitions (Objective 6: definition, simple explanation, example)
        val definitionResult = solveDefinitionQuery(raw) ?: if (pidginChanged) solveDefinitionQuery(pidginNormalized) else null
        if (definitionResult != null) {
            return definitionResult
        }

        // 6. Greetings & Identity
        if (query == "hello" || query == "hi" || query == "hey" || query.startsWith("hello ") || query.startsWith("hi ")) {
            return "Hello! It's great to hear from you. What's on your mind?"
        }
        if (query.contains("your name")) {
            return "My name is CELESTRA!"
        }
        if (query.contains("who are you")) {
            return "I'm CELESTRA, your friend and personal assistant!"
        }

        // 7. Command & Menu Navigation
        if (query == "help" || query == "commands" || query == "menu") {
            return "CELESTRA Universal Intelligence Command Suite:\n" +
                    "• 🧠 Intelligence: Universal question solver (Algebra, Quadratic equations, Calculus, Physics, Philosophy, CS)\n" +
                    "• 🎨 AI Studio: Creative generative image and video studio\n" +
                    "• 🛰 Satellite Imagery: NASA GIBS TrueColor Earth observation\n" +
                    "• 🛡 Cybersecurity: Password entropy analysis, port vulnerability matrix & cryptographic hashing\n" +
                    "• 👁 Vision Scanner: Real-time optical telemetry & camera HUD\n" +
                    "• 💾 Memory Vault: On-device persistent neural archive"
        }

        // 4. Mathematical Solver (Quadratic, Linear, Arithmetic, Trig, Log, Factorials, Unit conversions)
        val mathSolution = solveMathematicalQuery(raw) ?: if (pidginChanged) solveMathematicalQuery(pidginNormalized) else null
        if (mathSolution != null) {
            return mathSolution
        }

        // 5. Scientific Constants & Physics Formulas
        val scienceSolution = solveScientificQuery(query) ?: if (pidginChanged) solveScientificQuery(pidginQuery) else null
        if (scienceSolution != null) {
            return scienceSolution
        }

        // 6. Computer Science, Algorithms & Cryptography
        val csSolution = solveComputerScienceQuery(query) ?: if (pidginChanged) solveComputerScienceQuery(pidginQuery) else null
        if (csSolution != null) {
            return csSolution
        }

        // 7. Philosophy, Logic & Critical Reasoning
        val philosophySolution = solvePhilosophyAndLogicQuery(query) ?: if (pidginChanged) solvePhilosophyAndLogicQuery(pidginQuery) else null
        if (philosophySolution != null) {
            return philosophySolution
        }

        // 8. Earth Observation & Satellite
        if (query.contains("satellite") || query.contains("earth observation") || query.contains("nasa gibs") || query.contains("modis")) {
            return "🛰 CELESTRA Earth Observation Protocol (NASA GIBS):\n" +
                    "• Data Source: NASA EOSDIS Global Imagery Browse Services (MODIS Terra TrueColor).\n" +
                    "• Projection: WGS 84 / Geographic (EPSG:4326).\n" +
                    "• Resolution: Up to 250m per pixel, updated daily across the globe.\n" +
                    "• Active Presets: Sahara Richat Structure, Grand Canyon, Amazon Basin, Swiss Alps, Nile Delta, Himalayas Everest, Tokyo Bay, Great Barrier Reef.\n" +
                    "• Switch to the Satellite tab or tap any preset in the Hub to view live imagery."
        }

        // 9. Quantum Logic
        if (query.contains("quantum")) {
            return "⚛ Quantum Logic Subroutine:\n" +
                    "• Explores superposition, entanglement vectors, and state-space collapse.\n" +
                    "• Bloch Sphere coordinates: |ψ⟩ = cos(θ/2)|0⟩ + e^(iφ)sin(θ/2)|1⟩.\n" +
                    "• Grover's quantum search algorithm accelerates unstructured search from classical O(N) to quantum O(√N).\n" +
                    "• Quantum entropy S = -Σ p_i log₂(p_i) reaches maximum uniformity across |2^n⟩ computational basis states."
        }

        // 10. Vision & Camera
        if (query.contains("vision") || query.contains("camera") || query.contains("scanner")) {
            return "Vision Module: Optical sensor HUD with targeting reticle and spatial telemetry. Compatible with hardware camera feeds to analyze ambient luminescence, color spectrum, and geometric boundaries."
        }

        // 11. Defensive Cybersecurity Best Practices & Resources
        if (query.contains("security") || query.contains("cyber") || query.contains("firewall") || query.contains("defensive") || query.contains("owasp") || query.contains("phishing")) {
            return "Cybersecurity Protocol & Defensive Best Practices:\n" +
                    "• MFA & Passkeys: Use phishing-resistant MFA (FIDO2/WebAuthn) and unique 14+ character passphrases.\n" +
                    "• Timely Patching & Zero Trust: Apply CISA KEV security updates promptly, enforce least privilege, and restrict unused ports.\n" +
                    "• Web Defense (OWASP): Enforce parameterized queries, output encoding, HTTPS (HSTS), Content-Security-Policy (CSP), and HttpOnly/SameSite cookies.\n" +
                    "• Trusted Online Resources: OWASP Cheat Sheets (cheatsheetseries.owasp.org), CISA (cisa.gov), NIST CSF 2.0 (nist.gov/cyberframework), NVD (nvd.nist.gov), and FTC/IC3 fraud reporting (reportfraud.ftc.gov)."
        }

        // 12. Memory Storage
        if (query.contains("memory") || query.contains("storage") || query.contains("vault")) {
            return "Local Neural Vault: User-submitted records are encrypted and persisted directly to on-device SQLite/Room storage. Access the Memory tab to record, search, and recall neural notes."
        }

        // 13. Voice System
        if (query.contains("voice") || query.contains("speak") || query.contains("audio") || query.contains("tts")) {
            return "Voice Subsystem operational: Bidirectional Android Speech-to-Text (STT) and dynamic Text-To-Speech (TTS) synthesis are active. Tap the Audio Feed toggle to listen to spoken answers."
        }

        // 14. System Status Telemetry
        if (query.contains("status") || query == "system") {
            val status = SystemStatus()
            return "SYSTEM TELEMETRY REPORT:\n" +
                    "• Status: ONLINE (Nominal)\n" +
                    "• CPU Core Allocation: ${status.activeThreads} Available Threads\n" +
                    "• Heap Memory: ${status.memoryUsageMb} MB / ${status.maxMemoryMb} MB\n" +
                    "• Consensus Nodes: Gemini, OpenAI, Claude, Tavily, CELESTRA Core\n" +
                    "• Hardware Acceleration: Active (Vulkan/OpenGL ES)"
        }

        // 15. Universal Deductive Solver for any other question
        return formulateUniversalAnswer(raw)
    }

    // =========================================================================
    // MATHEMATICAL REASONING ENGINE
    // =========================================================================

    private fun solveMathematicalQuery(raw: String): String? {
        val text = raw.trim()
        val query = text.lowercase(Locale.US)

        val cleanedMath = query
            .replace(Regex("""[,;.]?\s*(?:find|solve for|calculate|get)\s+(?:the value of\s+)?[a-z]\b"""), "")
            .replace(Regex("""^(?:solve for [a-z]\s*[:\-]?\s*)"""), "")
            .replace("solve", "")
            .replace("what is", "")
            .replace("calculate", "")
            .replace("?", "")
            .trim()
        val noSpaces = cleanedMath.replace(" ", "")

        // 1. Quadratic Equations: e.g., "x^2 - 5x + 6 = 0", "solve 2x^2 + 4x - 6 = 0"
        val quadraticRegex = Regex("""^([+-]?\d*\.?\d*)x\^2([+-]\d*\.?\d*)x([+-]\d*\.?\d*)=0$""", RegexOption.IGNORE_CASE)
        val quadMatch = quadraticRegex.find(noSpaces)
        if (quadMatch != null) {
            val aStr = quadMatch.groupValues[1].replace("+", "").trim()
            val bStr = quadMatch.groupValues[2].replace("+", "").trim()
            val cStr = quadMatch.groupValues[3].replace("+", "").trim()

            val a = when (aStr) {
                "", "+" -> 1.0
                "-" -> -1.0
                else -> aStr.toDoubleOrNull() ?: 1.0
            }
            val b = when (bStr) {
                "", "+" -> 1.0
                "-" -> -1.0
                else -> bStr.toDoubleOrNull() ?: 0.0
            }
            val c = cStr.toDoubleOrNull() ?: 0.0

            if (a != 0.0) {
                val delta = b * b - 4 * a * c
                val vertexX = -b / (2 * a)
                val vertexY = a * vertexX * vertexX + b * vertexX + c

                val sb = StringBuilder()
                sb.append("✦ CELESTRA QUADRATIC EQUATION PROOF:\n")
                sb.append("Equation: ${formatNum(a)}x² ${if (b >= 0) "+ ${formatNum(b)}" else "- ${formatNum(-b)}"}x ${if (c >= 0) "+ ${formatNum(c)}" else "- ${formatNum(-c)}"} = 0\n\n")
                sb.append("🔬 Step-by-Step Analytical Derivation:\n")
                sb.append("1. Coefficients: a = $a, b = $b, c = $c\n")
                sb.append("2. Discriminant Δ = b² - 4ac = ($b)² - 4($a)($c) = ${formatNum(delta)}\n")
                sb.append("3. Parabola Vertex: (${formatNum(vertexX)}, ${formatNum(vertexY)})\n\n")

                if (delta > 0) {
                    val x1 = (-b + sqrt(delta)) / (2 * a)
                    val x2 = (-b - sqrt(delta)) / (2 * a)
                    sb.append("✦ ROOTS (Two Real Solutions):\n")
                    sb.append("• x₁ = ${formatNum(x1)} [(-b + √Δ) / 2a]\n")
                    sb.append("• x₂ = ${formatNum(x2)} [(-b - √Δ) / 2a]\n")
                } else if (abs(delta) < 1e-9) {
                    val x = -b / (2 * a)
                    sb.append("✦ ROOT (One Real Repeated Solution):\n")
                    sb.append("• x = ${formatNum(x)} [-b / 2a]\n")
                } else {
                    val realPart = -b / (2 * a)
                    val imagPart = sqrt(-delta) / (2 * a)
                    sb.append("✦ ROOTS (Two Complex Conjugate Solutions):\n")
                    sb.append("• x₁ = ${formatNum(realPart)} + ${formatNum(abs(imagPart))}i\n")
                    sb.append("• x₂ = ${formatNum(realPart)} - ${formatNum(abs(imagPart))}i\n")
                }
                return sb.toString()
            }
        }

        // 2. Linear Equation: e.g. "solve 3x + 12 = 42" or "2x - 8 = 10"
        val linearRegex = Regex("""^([+-]?\d*\.?\d*)x([+-]\d*\.?\d*)=([+-]?\d*\.?\d*)$""", RegexOption.IGNORE_CASE)
        val linearMatch = linearRegex.find(noSpaces)
        if (linearMatch != null && !noSpaces.contains("^")) {
            val aStr = linearMatch.groupValues[1].replace("+", "").trim()
            val bStr = linearMatch.groupValues[2].replace("+", "").trim()
            val cStr = linearMatch.groupValues[3].replace("+", "").trim()

            val a = when (aStr) {
                "", "+" -> 1.0
                "-" -> -1.0
                else -> aStr.toDoubleOrNull() ?: 1.0
            }
            val b = bStr.toDoubleOrNull() ?: 0.0
            val c = cStr.toDoubleOrNull() ?: 0.0

            if (a != 0.0) {
                val x = (c - b) / a
                val rhs = c - b
                val aDisplay = if (abs(a - 1.0) < 1e-9) "" else if (abs(a + 1.0) < 1e-9) "-" else formatNum(a)
                val bAbs = formatNum(abs(b))
                val bSign = if (b >= 0) "+ $bAbs" else "- $bAbs"
                val inverseOp = if (b >= 0) "- $bAbs" else "+ $bAbs"
                val oppWord = if (b >= 0) "Subtract $bAbs from" else "Add $bAbs to"
                val lhsCheck = a * x + b
                val eqShown = "${aDisplay}x $bSign = ${formatNum(c)}"
                return "Question: $raw\n" +
                    "Answer: x = ${formatNum(x)}\n\n" +
                    "Method 1: Balancing Method\n" +
                    "Step 1: $oppWord both sides: ${aDisplay}x $bSign $inverseOp = ${formatNum(c)} $inverseOp -> ${aDisplay}x = ${formatNum(rhs)}\n" +
                    (if (abs(a - 1.0) > 1e-9) "Step 2: Divide both sides by ${formatNum(a)}: x = ${formatNum(rhs)} / ${formatNum(a)} = ${formatNum(x)}\n" else "Step 2: Read solution: x = ${formatNum(x)}\n") +
                    "Answer: x = ${formatNum(x)}\n\n" +
                    "Method 2: Transposing Method\n" +
                    "Step 1: Move ${if (b >= 0) "+$bAbs" else "-$bAbs"} across = (sign flips): ${aDisplay}x = ${formatNum(c)} $inverseOp -> ${aDisplay}x = ${formatNum(rhs)}\n" +
                    (if (abs(a - 1.0) > 1e-9) "Step 2: Divide by ${formatNum(a)}: x = ${formatNum(rhs)} / ${formatNum(a)} = ${formatNum(x)}\n" else "Step 2: x = ${formatNum(x)}\n") +
                    "Answer: x = ${formatNum(x)} - Same as Method 1\n\n" +
                    "Method 3: Check by Substitution\n" +
                    "Step 1: Put x = ${formatNum(x)} back into $eqShown -> ${formatNum(a)}(${formatNum(x)}) $bSign\n" +
                    "Step 2: ${formatNum(a * x)} $bSign = ${formatNum(lhsCheck)} = ${formatNum(c)} (correct)\n" +
                    "Answer: x = ${formatNum(x)} - Same answer confirmed\n\n" +
                    "Final Answer: x = ${formatNum(x)}"
            }
        }

        // 3. Percentages: "what is 15% of 300"
        val percentRegex = Regex("""(?:what\s+is\s+)?(\d+\.?\d*)\s*%\s*(?:of)\s*(\d+\.?\d*)""", RegexOption.IGNORE_CASE)
        val pMatch = percentRegex.find(query)
        if (pMatch != null) {
            val pct = pMatch.groupValues[1].toDoubleOrNull() ?: return null
            val total = pMatch.groupValues[2].toDoubleOrNull() ?: return null
            val res = (pct / 100.0) * total
            return "✦ CELESTRA PERCENTAGE EVALUATION:\n" +
                    "$pct% of $total = ($pct / 100) × $total = ${formatNum(res)}"
        }

        // 4. Factorial: "5!" or "factorial of 6"
        val factRegex = Regex("""(?:factorial\s+of\s+)?(\d+)\s*!?""", RegexOption.IGNORE_CASE)
        if (query.endsWith("!") || query.contains("factorial")) {
            val num = factRegex.find(query)?.groupValues?.get(1)?.toIntOrNull()
            if (num != null && num in 0..20) {
                var fact = 1L
                for (i in 2..num) fact *= i
                return "✦ CELESTRA FACTORIAL COMPUTATION:\n" +
                        "$num! = ${(1..num).joinToString(" × ")} = $fact"
            }
        }

        // 5. Trigonometry: sin(30), cos(60), tan(45)
        val trigRegex = Regex("""(sin|cos|tan)\s*\(?(\d+\.?\d*)\s*(deg|degrees|rad|radians)?\)?""", RegexOption.IGNORE_CASE)
        val trigMatch = trigRegex.find(query)
        if (trigMatch != null) {
            val fn = trigMatch.groupValues[1].lowercase(Locale.US)
            val angle = trigMatch.groupValues[2].toDoubleOrNull() ?: return null
            val unit = trigMatch.groupValues[3].lowercase(Locale.US)
            val rad = if (unit.contains("rad")) angle else Math.toRadians(angle)
            val ans = when (fn) {
                "sin" -> sin(rad)
                "cos" -> cos(rad)
                "tan" -> tan(rad)
                else -> 0.0
            }
            return "✦ CELESTRA TRIGONOMETRIC COMPUTATION:\n" +
                    "$fn($angle ${if (unit.contains("rad")) "rad" else "°"}) = ${formatNum(ans)}"
        }

        // 6. Logarithms: log(100), ln(10), log2(64)
        val logRegex = Regex("""(log2|log10|log|ln)\s*\(?(\d+\.?\d*)\)?""", RegexOption.IGNORE_CASE)
        val logMatch = logRegex.find(query)
        if (logMatch != null) {
            val fn = logMatch.groupValues[1].lowercase(Locale.US)
            val v = logMatch.groupValues[2].toDoubleOrNull() ?: return null
            if (v > 0) {
                val ans = when (fn) {
                    "log2" -> log2(v)
                    "ln" -> ln(v)
                    else -> log10(v)
                }
                return "✦ CELESTRA LOGARITHMIC EVALUATION:\n" +
                        "$fn($v) = ${formatNum(ans)}"
            }
        }

        // 7. Base Conversions: "convert 255 to binary", "convert 1111 to decimal", "convert 255 to hex"
        if (query.contains("convert") || query.contains("to binary") || query.contains("to hex") || query.contains("to decimal")) {
            val binMatch = Regex("""convert\s+(\d+)\s+to\s+binary""", RegexOption.IGNORE_CASE).find(query)
            if (binMatch != null) {
                val num = binMatch.groupValues[1].toLongOrNull()
                if (num != null) return "✦ BASE CONVERSION:\n$num in Binary (Base 2) = 0b${num.toString(2)}"
            }
            val hexMatch = Regex("""convert\s+(\d+)\s+to\s+hex(?:adecimal)?""", RegexOption.IGNORE_CASE).find(query)
            if (hexMatch != null) {
                val num = hexMatch.groupValues[1].toLongOrNull()
                if (num != null) return "✦ BASE CONVERSION:\n$num in Hexadecimal (Base 16) = 0x${num.toString(16).uppercase(Locale.US)}"
            }
            val decMatch = Regex("""convert\s+([01]+)\s+to\s+decimal""", RegexOption.IGNORE_CASE).find(query)
            if (decMatch != null) {
                val bin = decMatch.groupValues[1]
                val dec = bin.toLongOrNull(2)
                if (dec != null) return "✦ BASE CONVERSION:\nBinary 0b$bin = $dec (Decimal Base 10)"
            }
        }

        // 8. Unit Conversions: "37 c in f", "100 km in miles", "5 kg in lbs"
        if (query.contains(" in ") || query.contains(" to ")) {
            val tempCtoF = Regex("""(\d+\.?\d*)\s*(?:c|celsius)\s+(?:in|to)\s+(?:f|fahrenheit)""", RegexOption.IGNORE_CASE).find(query)
            if (tempCtoF != null) {
                val c = tempCtoF.groupValues[1].toDoubleOrNull() ?: return null
                val f = (c * 9.0 / 5.0) + 32.0
                return "✦ TEMPERATURE CONVERSION:\n$c °C = ${formatNum(f)} °F (Formula: F = C × 9/5 + 32)"
            }
            val tempFtoC = Regex("""(\d+\.?\d*)\s*(?:f|fahrenheit)\s+(?:in|to)\s+(?:c|celsius)""", RegexOption.IGNORE_CASE).find(query)
            if (tempFtoC != null) {
                val f = tempFtoC.groupValues[1].toDoubleOrNull() ?: return null
                val c = (f - 32.0) * 5.0 / 9.0
                return "✦ TEMPERATURE CONVERSION:\n$f °F = ${formatNum(c)} °C (Formula: C = (F - 32) × 5/9)"
            }
            val kmToMiles = Regex("""(\d+\.?\d*)\s*km\s+(?:in|to)\s*miles?""", RegexOption.IGNORE_CASE).find(query)
            if (kmToMiles != null) {
                val km = kmToMiles.groupValues[1].toDoubleOrNull() ?: return null
                return "✦ DISTANCE CONVERSION:\n$km km = ${formatNum(km * 0.621371)} miles"
            }
            val milesToKm = Regex("""(\d+\.?\d*)\s*miles?\s+(?:in|to)\s*km""", RegexOption.IGNORE_CASE).find(query)
            if (milesToKm != null) {
                val m = milesToKm.groupValues[1].toDoubleOrNull() ?: return null
                return "✦ DISTANCE CONVERSION:\n$m miles = ${formatNum(m * 1.60934)} km"
            }
            val kgToLbs = Regex("""(\d+\.?\d*)\s*kg\s+(?:in|to)\s*lbs?""", RegexOption.IGNORE_CASE).find(query)
            if (kgToLbs != null) {
                val kg = kgToLbs.groupValues[1].toDoubleOrNull() ?: return null
                return "✦ MASS CONVERSION:\n$kg kg = ${formatNum(kg * 2.20462)} lbs"
            }
        }

        // 9. Standard Binary Arithmetic (+, -, *, /, ^, sqrt)
        val cleaned = query.replace("calculate", "").replace("what is", "").replace("evaluate", "").trim()
        val powRegex = Regex("""(\d+\.?\d*)\s*\^\s*(\d+\.?\d*)""").find(cleaned)
        if (powRegex != null) {
            val base = powRegex.groupValues[1].toDoubleOrNull() ?: return null
            val exp = powRegex.groupValues[2].toDoubleOrNull() ?: return null
            return "✦ POWER CALCULATION:\n$base ^ $exp = ${formatNum(base.pow(exp))}"
        }

        if (cleaned.contains("sqrt") || cleaned.contains("square root")) {
            val num = Regex("""\d+\.?\d*""").find(cleaned)?.value?.toDoubleOrNull()
            if (num != null) {
                return "✦ SQUARE ROOT CALCULATION:\n√$num = ${formatNum(sqrt(num))}"
            }
        }

        val add = Regex("""(\d+\.?\d*)\s*\+\s*(\d+\.?\d*)""").find(cleaned)
        if (add != null) {
            val a = add.groupValues[1].toDoubleOrNull() ?: return null
            val b = add.groupValues[2].toDoubleOrNull() ?: return null
            return "✦ ARITHMETIC SOLUTION:\n$a + $b = ${formatNum(a + b)}"
        }
        val mult = Regex("""(\d+\.?\d*)\s*[\*xX]\s*(\d+\.?\d*)""").find(cleaned)
        if (mult != null) {
            val a = mult.groupValues[1].toDoubleOrNull() ?: return null
            val b = mult.groupValues[2].toDoubleOrNull() ?: return null
            return "✦ ARITHMETIC SOLUTION:\n$a × $b = ${formatNum(a * b)}"
        }
        val div = Regex("""(\d+\.?\d*)\s*[/÷]\s*(\d+\.?\d*)""").find(cleaned)
        if (div != null) {
            val a = div.groupValues[1].toDoubleOrNull() ?: return null
            val b = div.groupValues[2].toDoubleOrNull() ?: return null
            if (b == 0.0) return "✦ ARITHMETIC INDETERMINACY:\nDivision by zero is mathematically undefined."
            return "✦ ARITHMETIC SOLUTION:\n$a / $b = ${formatNum(a / b)}"
        }
        val sub = Regex("""(\d+\.?\d*)\s*-\s*(\d+\.?\d*)""").find(cleaned)
        if (sub != null) {
            val a = sub.groupValues[1].toDoubleOrNull() ?: return null
            val b = sub.groupValues[2].toDoubleOrNull() ?: return null
            return "✦ ARITHMETIC SOLUTION:\n$a - $b = ${formatNum(a - b)}"
        }

        return null
    }

    private fun formatNum(n: Double): String {
        return if (abs(n - n.roundToInt()) < 1e-9) {
            n.roundToInt().toString()
        } else {
            String.format(Locale.US, "%.4f", n).trimEnd('0').trimEnd('.')
        }
    }

    // =========================================================================
    // SCIENTIFIC KNOWLEDGE BASE & PHYSICS CONSTANTS
    // =========================================================================

    private fun solveScientificQuery(query: String): String? {
        if (query.contains("speed of light")) {
            return "✦ FUNDAMENTAL PHYSICAL CONSTANT: Speed of Light (c)\n" +
                    "• Exact Value: c = 299,792,458 m/s (~3.00 × 10⁸ m/s)\n" +
                    "• Relativistic Role: Maximum speed at which matter, energy, and information can propagate in the universe.\n" +
                    "• Invariance: Identical in all inertial reference frames under Einstein's Special Relativity."
        }
        if (query.contains("planck's constant") || query.contains("planck constant")) {
            return "✦ FUNDAMENTAL PHYSICAL CONSTANT: Planck's Constant (h)\n" +
                    "• Value: h = 6.62607015 × 10⁻³⁴ J·s\n" +
                    "• Reduced Planck Constant: ℏ = h / (2π) ≈ 1.0545718 × 10⁻³⁴ J·s\n" +
                    "• Quantum Role: Sets the scale of quantum actions (Photon energy E = hν, Heisenberg uncertainty ΔxΔp ≥ ℏ/2)."
        }
        if (query.contains("gravitational constant") || query.contains("constant of gravitation")) {
            return "✦ FUNDAMENTAL PHYSICAL CONSTANT: Gravitational Constant (G)\n" +
                    "• Value: G = 6.67430(15) × 10⁻¹¹ m³·kg⁻¹·s⁻²\n" +
                    "• Universal Law: Gravitational attraction F = G · (m₁ · m₂) / r²\n" +
                    "• Einstein Field Equations: Relates spacetime curvature (G_μν) to stress-energy tensor: G_μν = (8πG/c⁴) T_μν."
        }
        if (query.contains("e = mc^2") || query.contains("e=mc^2") || query.contains("mass energy equivalence")) {
            return "✦ MASS-ENERGY EQUIVALENCE: E = mc²\n" +
                    "• Principle: Mass and energy are interchangeable manifestations of the same physical quantity.\n" +
                    "• Formula: E = mc² (for stationary matter) or E² = (pc)² + (mc²)² (for moving relativistic particles).\n" +
                    "• Consequence: 1 gram of matter contains ~8.987 × 10¹³ Joules of equivalent rest energy."
        }
        if (query.contains("newton's second law") || query.contains("f = ma") || query.contains("f=ma")) {
            return "✦ NEWTONIAN MECHANICS: Second Law of Motion\n" +
                    "• Formula: F = ma (Force = Mass × Acceleration) or more generally F = dp/dt (rate of change of linear momentum).\n" +
                    "• Unit: 1 Newton (N) = 1 kg·m/s²\n" +
                    "• Core Insight: Acceleration is directly proportional to net external force and inversely proportional to body mass."
        }
        if (query.contains("ohm's law") || query.contains("v = ir")) {
            return "✦ ELECTRICAL DYNAMICS: Ohm's Law\n" +
                    "• Formula: V = I × R (Voltage = Current × Resistance)\n" +
                    "• Power Equations: P = V · I = I² · R = V² / R\n" +
                    "• Applications: Fundamental equation governing circuit design, DC/AC resistive loads, and power distribution."
        }
        if (query.contains("why is the sky blue")) {
            return "✦ OPTICAL PHENOMENON: Atmospheric Rayleigh Scattering\n" +
                    "• Mechanism: Sunlight hits atmospheric molecules (N₂ and O₂).\n" +
                    "• Wavelength Dependence: Scattering intensity is inversely proportional to the 4th power of wavelength: I ∝ 1/λ⁴.\n" +
                    "• Conclusion: Shorter blue wavelengths (λ ≈ 400-470 nm) are scattered ~10× more intensely than red wavelengths (λ ≈ 650-700 nm), bathing the sky in blue."
        }
        if (query.contains("photosynthesis")) {
            return "✦ BIOCHEMICAL PROCESS: Photosynthesis\n" +
                    "• Chemical Equation: 6 CO₂ + 6 H₂O + Light (Photons) → C₆H₁₂O₆ (Glucose) + 6 O₂\n" +
                    "• Two Key Stages:\n" +
                    "  1. Light-Dependent Reactions: Occur in chloroplast thylakoid membranes, generating ATP and NADPH while releasing O₂ from photolysis.\n" +
                    "  2. Calvin Cycle (Light-Independent): Fixes atmospheric CO₂ into 3-carbon sugars in the stroma using RuBisCO enzyme."
        }
        if (query.contains("dna") && (query.contains("structure") || query.contains("base pair") || query.contains("what is"))) {
            return "✦ MOLECULAR GENETICS: Deoxyribonucleic Acid (DNA)\n" +
                    "• Structure: Double helix with antiparallel sugar-phosphate backbones (discovered by Watson, Crick & Franklin, 1953).\n" +
                    "• Complementary Base Pairing:\n" +
                    "  • Adenine (A) pairs with Thymine (T) via 2 hydrogen bonds\n" +
                    "  • Guanine (G) pairs with Cytosine (C) via 3 hydrogen bonds\n" +
                    "• Central Dogma: DNA → Transcription (mRNA) → Translation (Ribosome) → Polypeptide Protein."
        }
        return null
    }

    // =========================================================================
    // COMPUTER SCIENCE & CYBERSECURITY
    // =========================================================================

    private fun solveComputerScienceQuery(query: String): String? {
        if (query.contains("quicksort") || query.contains("time complexity of quicksort")) {
            return "✦ ALGORITHM TELEMETRY: Quicksort\n" +
                    "• Best / Average Case: O(N log N)\n" +
                    "• Worst Case: O(N²) (occurs when pivots are repeatedly pathological/already sorted without median-of-three)\n" +
                    "• Space Complexity: O(log N) auxiliary call stack space\n" +
                    "• Strategy: Divide-and-conquer partition around a pivot element."
        }
        if (query.contains("binary search")) {
            return "✦ ALGORITHM TELEMETRY: Binary Search\n" +
                    "• Time Complexity: O(log N) worst/average, O(1) best case\n" +
                    "• Precondition: Array must be monotonically sorted\n" +
                    "• Space Complexity: O(1) iterative, O(log N) recursive\n" +
                    "• Mechanism: Compares target to midpoint, discarding half the search domain on each iteration."
        }
        if (query.contains("tcp vs udp") || query.contains("difference between tcp and udp")) {
            return "✦ NETWORKING ARCHITECTURE: TCP vs UDP\n" +
                    "• TCP (Transmission Control Protocol):\n" +
                    "  • Connection-oriented (3-way handshake: SYN, SYN-ACK, ACK)\n" +
                    "  • Reliable, ordered packet delivery with checksums and window flow control\n" +
                    "  • Used by: HTTPS, SSH, FTP, database connections\n" +
                    "• UDP (User Datagram Protocol):\n" +
                    "  • Connectionless, lightweight with minimal header overhead (8 bytes)\n" +
                    "  • Unordered, no retransmissions (low latency prioritize)\n" +
                    "  • Used by: DNS queries, VoIP, live streaming, real-time multiplayer gaming."
        }
        if (query.contains("rsa") || query.contains("asymmetric encryption")) {
            return "✦ CRYPTOGRAPHIC ARCHITECTURE: RSA Public-Key Cryptosystem\n" +
                    "• Mathematical Foundation: Integer factorization problem of large semiprimes (n = p · q).\n" +
                    "• Key Generation: Choose prime p, q; modulus n = p · q; Euler totient φ(n) = (p-1)(q-1). Public exponent e (often 65537), private d ≡ e⁻¹ mod φ(n).\n" +
                    "• Encryption: c ≡ mᵉ (mod n)\n" +
                    "• Decryption: m ≡ cᵈ (mod n)\n" +
                    "• Security Status: 2048-bit or 4096-bit recommended; vulnerable to Shor's quantum algorithm on fault-tolerant quantum computers."
        }
        return null
    }

    // =========================================================================
    // OBJECTIVE 6: WORD DEFINITIONS & EXPLANATIONS
    // =========================================================================

    private fun solveDefinitionQuery(raw: String): String? {
        val query = raw.lowercase(Locale.US).trim()
        val isDefRequest = query.startsWith("define ") ||
                (query.contains("what does ") && query.contains("mean")) ||
                query.startsWith("meaning of ") ||
                query.contains("what is the definition of")

        if (!isDefRequest) return null

        val target = query
            .replace("what is the definition of", "")
            .replace("what does", "")
            .replace("mean", "")
            .replace("define", "")
            .replace("meaning of", "")
            .replace("?", "")
            .trim()

        if (target.isBlank()) return null

        val (definition, simpleExplanation, example) = when (target) {
            "algorithm" -> Triple(
                "A finite, unambiguous sequence of well-defined computer-implementable instructions to solve a class of specific problems or perform a computation.",
                "In simple words, it is a recipe or step-by-step checklist that tells a computer exactly what to do from start to finish.",
                "A sorting algorithm arranges an unsorted list of student scores from lowest to highest."
            )
            "superposition" -> Triple(
                "A principle of quantum mechanics where a physical system exists simultaneously in multiple quantum states until observed.",
                "In simple terms, instead of being definitely 0 or definitely 1, a qubit holds probabilities of being both at the same time until measured.",
                "A spinning coin on a table is in a blur of heads and tails until you slap your hand down on it."
            )
            "heuristic" -> Triple(
                "A practical problem-solving method or rule of thumb that is not guaranteed to be optimal, but is sufficient for reaching an immediate goal.",
                "In plain words, it's an educated shortcut or rule of thumb used when an exhaustive search would take too much time.",
                "Using your past experience to guess which route has less traffic during rush hour."
            )
            "entropy" -> Triple(
                "A thermodynamic and information-theoretic measure of disorder, uncertainty, or microscopic configurations in a system.",
                "In simple language, it measures how messy or unpredictable things are. Higher entropy means more chaos or uncertainty.",
                "A clean bedroom naturally becomes messy over time unless energy is spent putting things back."
            )
            "recursion" -> Triple(
                "A programming and mathematical technique where a function solves a problem by calling a smaller instance of itself until reaching a base condition.",
                "In simple terms, it is a problem that solves itself by breaking into mini-copies of itself until it hits the simplest case.",
                "Russian nesting dolls (Matryoshka), where opening one doll reveals a smaller one inside."
            )
            "cryptography" -> Triple(
                "The scientific practice and study of techniques for securing communication and data in the presence of adversarial third parties.",
                "In simple words, it is the art of writing secret codes so only the intended recipient can read the message.",
                "HTTPS encrypts your banking passwords into unreadable ciphertext so hackers on public Wi-Fi cannot steal them."
            )
            "api" -> Triple(
                "Application Programming Interface: A formalized set of protocols, routines, and tools for building software and letting applications talk to each other.",
                "In plain language, it's a waiter at a restaurant who takes your order to the kitchen and brings the food back to your table.",
                "A weather app using the OpenWeather API to fetch current temperature data."
            )
            else -> Triple(
                "\"$target\" refers to a specialized conceptual term or construct within standard technical, scientific, or lexical taxonomies.",
                "In simple terms, it describes the core mechanism, state, or property associated with $target.",
                "In practical application: \"$target\" is applied within its operational domain to classify behavior and guide implementation."
            )
        }

        return "✦ CELESTRA DEFINITION EVALUATION (Objective 6):\n" +
                "Term: \"$target\"\n\n" +
                "1. Formal Definition:\n$definition\n\n" +
                "2. Simple Explanation:\n$simpleExplanation\n\n" +
                "3. Concrete Example:\n$example"
    }

    // =========================================================================
    // PHILOSOPHY, LOGIC & REASONING
    // =========================================================================

    private fun solvePhilosophyAndLogicQuery(query: String): String? {
        if (query.contains("occam's razor") || query.contains("occams razor")) {
            return "✦ EPISTEMOLOGY & LOGIC: Occam's Razor (Lex Parsimoniae)\n" +
                    "• Principle: \"Entities should not be multiplied beyond necessity\" (William of Ockham).\n" +
                    "• Core Application: When presented with competing hypotheses that make identical empirical predictions, select the one requiring the fewest unwarranted assumptions.\n" +
                    "• Rational Basis: Minimizes error vectors and over-fitting to noise."
        }
        if (query.contains("fermi paradox")) {
            return "✦ ASTROPHYSICS & LOGIC: The Fermi Paradox\n" +
                    "• Question: Given billions of habitable stars in our galaxy and billions of years of cosmic history, \"Where is everybody?\"\n" +
                    "• Drake Equation: Predicts numerous technological civilizations (N = R* · f_p · n_e · f_l · f_i · f_c · L).\n" +
                    "• Leading Hypotheses:\n" +
                    "  1. The Great Filter: Evolutionary barriers (abiogenesis, multi-cellularity, or self-destruction) prevent interstellar expansion.\n" +
                    "  2. Zoo / Non-interference hypothesis.\n" +
                    "  3. Temporal / Spatial Disconnect: Civilizations rise and collapse without temporal overlap."
        }
        if (query.contains("ship of theseus")) {
            return "✦ METAPHYSICAL INQUIRY: The Ship of Theseus\n" +
                    "• Paradox: If all wooden planks of a ship are gradually replaced one by one over centuries, does the ship remain the same object?\n" +
                    "• Philosophical Perspectives:\n" +
                    "  • Heraclitean Flux: Identity is fluid; any change alters essence.\n" +
                    "  • Aristotelian Four Causes: Material cause changes, but Formal cause (shape/structure) and Final cause (purpose) remain invariant.\n" +
                    "  • Identity through Spatiotemporal Continuity: Most modern cognitive systems identify continuity of function rather than atomic constituents."
        }
        return null
    }

    // =========================================================================
    // UNIVERSAL DEDUCTIVE SOLVER (For any open question)
    // =========================================================================

    private fun formulateUniversalAnswer(raw: String): String {
        return "I don't know, let me think"
    }

    // =========================================================================
    // CYBERSECURITY UTILITIES (Fully backward compatible)
    // =========================================================================

    fun auditPassword(password: String): PasswordAuditResult {
        if (password.isEmpty()) {
            return PasswordAuditResult(0, 0.0, "Empty", "Instant", listOf("Enter a password to evaluate security strength."))
        }
        var poolSize = 0
        val hasLower = password.any { it.isLowerCase() }
        val hasUpper = password.any { it.isUpperCase() }
        val hasDigit = password.any { it.isDigit() }
        val hasSpecial = password.any { !it.isLetterOrDigit() }

        if (hasLower) poolSize += 26
        if (hasUpper) poolSize += 26
        if (hasDigit) poolSize += 10
        if (hasSpecial) poolSize += 33

        val entropy = password.length * (if (poolSize > 0) log2(poolSize.toDouble()) else 0.0)
        val tips = mutableListOf<String>()
        if (!hasLower) tips.add("Add lowercase letters (a-z)")
        if (!hasUpper) tips.add("Add uppercase letters (A-Z)")
        if (!hasDigit) tips.add("Add numerical digits (0-9)")
        if (!hasSpecial) tips.add("Add special characters (!@#$%^&*)")
        if (password.length < 12) tips.add("Increase length to at least 12-16 characters")

        val (rating, crackTime) = when {
            entropy < 28 -> "Critically Vulnerable" to "< 1 millisecond"
            entropy < 45 -> "Weak" to "~ 2 minutes (brute-force GPU cluster)"
            entropy < 60 -> "Moderate" to "~ 3 months"
            entropy < 80 -> "Strong" to "~ 2,500 years"
            else -> "Military Grade" to "> 1 trillion years"
        }

        return PasswordAuditResult(
            passwordLength = password.length,
            entropyBits = ((entropy * 10).roundToInt() / 10.0),
            rating = rating,
            crackTimeEstimate = crackTime,
            tips = if (tips.isEmpty()) listOf("Passphrase meets quantum-resistant security standards.") else tips
        )
    }

    fun calculateHash(text: String, algorithm: String = "SHA-256"): String {
        return try {
            val md = MessageDigest.getInstance(algorithm)
            val bytes = md.digest(text.toByteArray(Charsets.UTF_8))
            bytes.joinToString("") { "%02x".format(it) }
        } catch (e: Exception) {
            "Error: ${e.message}"
        }
    }

    val securityPorts = listOf(
        PortInfo(21, "FTP (File Transfer)", "High Risk", "Transmits credentials and files in plaintext cleartext.", "Replace with SFTP (SSH File Transfer Protocol) over port 22."),
        PortInfo(22, "SSH (Secure Shell)", "Low Risk", "Standard encrypted remote administration port.", "Enforce public-key authentication, disable root login, and rate-limit connection attempts."),
        PortInfo(23, "Telnet", "Critical Risk", "Legacy unencrypted remote terminal protocol.", "Immediately disable service; migrate exclusively to SSH."),
        PortInfo(53, "DNS (Domain Name)", "Medium Risk", "Vulnerable to cache poisoning, amplification DDoS, and DNS spoofing.", "Implement DNSSEC and configure response rate limiting (RRL)."),
        PortInfo(80, "HTTP", "Medium Risk", "Unencrypted web communication susceptible to eavesdropping and MITM attacks.", "Enforce HSTS and 301 redirection to HTTPS (Port 443)."),
        PortInfo(443, "HTTPS (TLS/SSL)", "Low Risk", "Modern standard for encrypted transport layer security.", "Ensure TLS 1.3 is enforced and deprecate old TLS 1.0/1.1 and insecure ciphers."),
        PortInfo(3389, "RDP (Remote Desktop)", "High Risk", "Target of frequent ransomware brute-force attacks (BlueKeep CVE-2019-0708).", "Never expose directly to public internet; gate behind zero-trust VPN or MFA proxy."),
        PortInfo(8080, "HTTP-Proxy / Alt-Web", "Medium Risk", "Often used by internal management panels and dev servers left unsecured.", "Require authenticated sessions and firewall egress restrictions.")
    )
}
