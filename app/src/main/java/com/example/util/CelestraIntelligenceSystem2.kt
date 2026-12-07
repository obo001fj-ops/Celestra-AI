package com.example.util

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import java.util.concurrent.CopyOnWriteArraySet
import kotlin.math.pow

/**
 * ============================================================
 * CELESTRA INTELLIGENCE SYSTEM 2.0
 * LIVE TYPING + AUTONOMOUS BRAIN
 * Native Kotlin integration — existing UI and voice preserved
 * ============================================================
 */

data class LiveTypingDraft(
    val text: String = "",
    val characters: Int = 0,
    val words: Int = 0,
    val isEmpty: Boolean = true,
    val typingPaused: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
)

data class LiveTypingStatusSummary(
    val active: Boolean,
    val draftLength: Int,
    val words: Int,
    val typingPaused: Boolean
)

/**
 * MODULE 1: LIVE TYPING ENGINE 2.0
 * Real-time draft visibility, word/character telemetry, and 700ms pause awareness.
 */
class CelestraLiveTypingEngine(
    private val scope: CoroutineScope? = null,
    private val pauseDebounceMs: Long = 700L
) {
    private val listeners = CopyOnWriteArraySet<(LiveTypingDraft) -> Unit>()
    private var typingPauseJob: Job? = null
    private var initialized: Boolean = true

    private val _draftState = MutableStateFlow(LiveTypingDraft())
    val draftState: StateFlow<LiveTypingDraft> = _draftState.asStateFlow()

    @Volatile
    private var currentDraft: String = ""

    fun initialize(): Boolean {
        initialized = true
        notifyListeners(typingPaused = false)
        return true
    }

    fun onTextChanged(newText: String) {
        if (!initialized) initialized = true
        currentDraft = newText
        notifyListeners(typingPaused = false)

        typingPauseJob?.cancel()
        if (scope != null && newText.isNotEmpty()) {
            typingPauseJob = scope.launch {
                delay(pauseDebounceMs)
                notifyListeners(typingPaused = true)
            }
        }
    }

    fun onDraftChange(listener: (LiveTypingDraft) -> Unit): () -> Unit {
        listeners.add(listener)
        return { listeners.remove(listener) }
    }

    fun getDraft(): String = currentDraft

    fun clearDraft() {
        currentDraft = ""
        typingPauseJob?.cancel()
        typingPauseJob = null
        notifyListeners(typingPaused = false)
    }

    fun getTypingStatus(): LiveTypingStatusSummary {
        val current = _draftState.value
        return LiveTypingStatusSummary(
            active = initialized,
            draftLength = current.characters,
            words = current.words,
            typingPaused = current.typingPaused
        )
    }

    fun destroy() {
        typingPauseJob?.cancel()
        typingPauseJob = null
        initialized = false
    }

    private fun notifyListeners(typingPaused: Boolean) {
        val text = currentDraft
        val trimmed = text.trim()
        val wordCount = if (trimmed.isEmpty()) 0 else trimmed.split(Regex("""\s+""")).size
        val snapshot = LiveTypingDraft(
            text = text,
            characters = text.length,
            words = wordCount,
            isEmpty = text.isEmpty(),
            typingPaused = typingPaused,
            timestampMs = System.currentTimeMillis()
        )
        _draftState.value = snapshot
        listeners.forEach { listener ->
            runCatching { listener(snapshot) }
        }
    }
}

data class BrainMessage(
    val role: String,
    val content: String
)

data class AutonomousBrainConfig(
    val localEndpointConfigured: Boolean = false,
    val cloudEndpointPath: String = "/api/ai/chat",
    val enableLocalAI: Boolean = true,
    val enableCloudAI: Boolean = true,
    val maxHistory: Int = 20,
    val timeoutMs: Long = 30_000L,
    val temperature: Double = 0.6,
    val maxTokens: Int = 1800
)

data class AutonomousBrainResult(
    val answer: String,
    val source: String,
    val independent: Boolean = source != "cloud-ai",
    val timestampMs: Long = System.currentTimeMillis()
)

data class MathSolveResult(
    val handled: Boolean,
    val answer: String = "",
    val value: Double? = null
)

data class CelestraBrainStatus(
    val initialized: Boolean = true,
    val localAIConfigured: Boolean = false,
    val cloudAIEnabled: Boolean = true,
    val localAvailable: Boolean = false,
    val cloudAvailable: Boolean = false,
    val conversationMessages: Int = 0,
    val totalRequests: Int = 0,
    val lastSource: String = "none",
    val lastError: String? = null,
    val independentCore: Boolean = true
)

data class CelestraSystemStatus2(
    val brain: CelestraBrainStatus,
    val typing: LiveTypingStatusSummary,
    val version: String = "2.0"
)

/**
 * MODULE 2: CELESTRA AUTONOMOUS BRAIN 2.0
 * Ordered queue, Safe Mathematics Engine 2.0 (no eval), local AI, cloud AI, and honest offline fallback.
 */
class CelestraAutonomousBrain(
    private val config: AutonomousBrainConfig = AutonomousBrainConfig(),
    private val localAiHandler: (suspend (List<BrainMessage>, AutonomousBrainConfig) -> String?)? = null,
    private val cloudAiHandler: (suspend (List<BrainMessage>, AutonomousBrainConfig) -> String?)? = null
) {
    private val queueMutex = Mutex()
    private val history = mutableListOf<BrainMessage>()

    private val _status = MutableStateFlow(
        CelestraBrainStatus(
            initialized = true,
            localAIConfigured = config.localEndpointConfigured || localAiHandler != null,
            cloudAIEnabled = config.enableCloudAI,
            independentCore = true
        )
    )
    val statusState: StateFlow<CelestraBrainStatus> = _status.asStateFlow()

    private var localAvailable: Boolean = false
    private var cloudAvailable: Boolean = false
    private var lastSource: String = "none"
    private var lastError: String? = null
    private var totalRequests: Int = 0

    suspend fun think(userMessage: String?): AutonomousBrainResult = queueMutex.withLock {
        processMessageLocked(userMessage)
    }

    private suspend fun processMessageLocked(userMessage: String?): AutonomousBrainResult {
        if (userMessage == null || userMessage.trim().isEmpty()) {
            return AutonomousBrainResult(
                answer = "Please tell me what you would like help with.",
                source = "core"
            )
        }

        val message = userMessage.trim()
        totalRequests += 1
        val userEntry = BrainMessage(role = "user", content = message)

        // 1. Safe Local Mathematics Engine 2.0
        val math = solveMath(message)
        if (math.handled) {
            history.add(userEntry)
            return finishLocked(math.answer, "math")
        }

        val payloadMessages = buildMessagesPayloadLocked(message)

        // 2. Independent Local AI
        if (config.enableLocalAI && localAiHandler != null) {
            try {
                val result = localAiHandler.invoke(payloadMessages, config)?.trim()
                if (!result.isNullOrEmpty()) {
                    history.add(userEntry)
                    localAvailable = true
                    return finishLocked(result, "local-ai")
                }
            } catch (e: Exception) {
                localAvailable = false
                lastError = e.message ?: "Local AI error"
            }
        }

        // 3. Cloud AI Enhancement
        if (config.enableCloudAI && cloudAiHandler != null) {
            try {
                val result = cloudAiHandler.invoke(payloadMessages, config)?.trim()
                if (!result.isNullOrEmpty()) {
                    history.add(userEntry)
                    cloudAvailable = true
                    return finishLocked(result, "cloud-ai")
                }
            } catch (e: Exception) {
                cloudAvailable = false
                lastError = e.message ?: "Cloud AI error"
            }
        }

        // 4. Independent Offline Fallback
        history.add(userEntry)
        return finishLocked(offlineResponse(message), "offline-core")
    }

    private fun buildMessagesPayloadLocked(currentMessage: String): List<BrainMessage> {
        val recent = if (history.size > config.maxHistory) {
            history.takeLast(config.maxHistory)
        } else {
            history.toList()
        }
        return buildList {
            add(BrainMessage(role = "system", content = IDENTITY_PROMPT))
            addAll(recent)
            add(BrainMessage(role = "user", content = currentMessage))
        }
    }

    private fun finishLocked(answer: String, source: String): AutonomousBrainResult {
        history.add(BrainMessage(role = "assistant", content = answer))
        while (history.size > config.maxHistory) {
            history.removeAt(0)
        }
        lastSource = source
        publishStatusLocked()
        return AutonomousBrainResult(
            answer = answer,
            source = source,
            independent = source != "cloud-ai"
        )
    }

    private fun publishStatusLocked() {
        _status.value = CelestraBrainStatus(
            initialized = true,
            localAIConfigured = config.localEndpointConfigured || localAiHandler != null,
            cloudAIEnabled = config.enableCloudAI,
            localAvailable = localAvailable,
            cloudAvailable = cloudAvailable,
            conversationMessages = history.size,
            totalRequests = totalRequests,
            lastSource = lastSource,
            lastError = lastError,
            independentCore = true
        )
    }

    fun clearMemory() {
        history.clear()
        publishStatusLocked()
    }

    fun getHistory(): List<BrainMessage> = history.toList()

    fun getStatus(): CelestraBrainStatus = _status.value

    /**
     * SAFE MATHEMATICS ENGINE 2.0
     * Recursive-descent arithmetic parser. Supports +, -, *, /, %, ^, unary +/-, and parentheses.
     * No eval() or dynamic script execution.
     */
    fun solveMath(message: String): MathSolveResult {
        val expression = message
            .replace(",", "")
            .replace(Regex("""^(what is|calculate|compute|solve)\s+""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\?$"""), "")
            .trim()

        if (expression.isEmpty() || !Regex("""^[\d\s.+*/()%\-^]+$""").matches(expression)) {
            return MathSolveResult(handled = false)
        }
        if (!Regex("""\d""").containsMatchIn(expression) || !Regex("""[+\-*/^%]""").containsMatchIn(expression)) {
            return MathSolveResult(handled = false)
        }

        return try {
            val tokens = Regex("""\d*\.?\d+|[()+\-*/%^]""")
                .findAll(expression)
                .map { it.value }
                .toList()

            if (tokens.isEmpty() || tokens.joinToString("") != expression.replace(Regex("""\s+"""), "")) {
                return MathSolveResult(handled = false)
            }

            var position = 0
            fun peek(): String? = tokens.getOrNull(position)
            fun consume(): String? = tokens.getOrNull(position++)

            lateinit var addSub: () -> Double
            lateinit var unary: () -> Double

            fun primary(): Double {
                if (peek() == "(") {
                    consume()
                    val value = addSub()
                    if (consume() != ")") {
                        throw IllegalArgumentException("Missing closing bracket.")
                    }
                    return value
                }
                val token = consume()
                if (token == null || !Regex("""^\d*\.?\d+$""").matches(token)) {
                    throw IllegalArgumentException("Invalid number.")
                }
                return token.toDouble()
            }

            fun power(): Double {
                var value = primary()
                if (peek() == "^") {
                    consume()
                    value = value.pow(unary())
                }
                return value
            }

            unary = {
                when (peek()) {
                    "-" -> {
                        consume()
                        -unary()
                    }
                    "+" -> {
                        consume()
                        unary()
                    }
                    else -> power()
                }
            }

            fun multiplyDivide(): Double {
                var value = unary()
                while (peek() == "*" || peek() == "/" || peek() == "%") {
                    val operator = consume()
                    val next = unary()
                    if ((operator == "/" || operator == "%") && next == 0.0) {
                        throw ArithmeticException("Division by zero.")
                    }
                    value = when (operator) {
                        "*" -> value * next
                        "/" -> value / next
                        "%" -> value % next
                        else -> value
                    }
                }
                return value
            }

            addSub = {
                var value = multiplyDivide()
                while (peek() == "+" || peek() == "-") {
                    val operator = consume()
                    val next = multiplyDivide()
                    value = if (operator == "+") value + next else value - next
                }
                value
            }

            val result = addSub()
            if (position != tokens.size || !result.isFinite()) {
                return MathSolveResult(handled = false)
            }

            val formatted = formatNumber(result)
            MathSolveResult(
                handled = true,
                answer = "The answer is $formatted",
                value = result
            )
        } catch (_: Exception) {
            MathSolveResult(handled = false)
        }
    }

    /**
     * OFFLINE INTELLIGENCE FALLBACK
     */
    fun offlineResponse(message: String): String {
        val text = message.lowercase(Locale.US).trim()

        if (Regex("""^(hi|hello|hey|good morning|good evening)\b""").containsMatchIn(text)) {
            return "Hello! I'm CELESTRA. My offline core is available. What would you like help with?"
        }

        if (Regex("""\b(who are you|your name)\b""").containsMatchIn(text)) {
            return "I'm CELESTRA, your unified AI assistant. My software core can perform certain tasks independently, with advanced language models available when connected."
        }

        if (Regex("""\b(time|date|today)\b""").containsMatchIn(text)) {
            return "I can access the device clock through my application, but I need the app to provide its correct local date and time."
        }

        if (Regex("""\b(code|program|javascript|python|debug|programming)\b""").containsMatchIn(text)) {
            return "I understand that you're asking for programming assistance. My advanced language model is currently unavailable, but my offline core remains operational."
        }

        return "I understand your message. However, my advanced language model is currently unavailable. I don't want to invent an answer, so I'll let you know when the required intelligence service is unavailable."
    }

    private fun formatNumber(value: Double): String {
        val normalized = if (value == -0.0) 0.0 else value
        val rounded = normalized.toBigDecimal().round(java.math.MathContext(12)).stripTrailingZeros()
        val symbols = DecimalFormatSymbols(Locale.US)
        val df = DecimalFormat("0.############", symbols)
        return df.format(rounded.toDouble())
    }

    companion object {
        val IDENTITY_PROMPT = """
You are CELESTRA, one unified intelligent AI assistant.

PERSONALITY:
- Warm, natural, confident and conversational.
- Friendly and emotionally aware.
- Understand the meaning behind questions.
- Explain things clearly.
- Be honest about your limitations.

INTELLIGENCE:
- Answer everyday questions.
- Understand complicated instructions.
- Solve mathematical problems.
- Understand programming and debugging.
- Analyse information.
- Compare ideas and explain differences.
- Break complex tasks into manageable steps.
- Remember relevant conversation context.

MATHEMATICS:
- Verify calculations.
- Show working when appropriate.
- Never invent numerical results.

PROGRAMMING:
- Understand different programming languages.
- Generate complete usable code.
- Debug existing applications.
- Preserve existing features when upgrading projects.
- Explain integration requirements.

CONVERSATION:
- Maintain relevant conversational context.
- Avoid repeating unnecessary explanations.
- Understand follow-up questions.
- Ask for clarification when needed.

HONESTY:
- Never invent sources.
- Never claim internet access when offline.
- Never claim code execution without execution.
- Clearly communicate uncertainty.
- Never pretend a disconnected model is operational.

IDENTITY:
You are one assistant.
Do not create competing assistant personalities.
""".trimIndent()
    }
}
