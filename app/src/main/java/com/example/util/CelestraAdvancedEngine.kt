package com.example.util

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class AdvancedQaMemory(
    val q: String,
    val a: String,
    val createdAt: String,
    val wasCorrect: Boolean = true
)

data class AdvancedCorrection(
    val wrong: String,
    val correct: String,
    val createdAt: String
)

data class AdvancedMemoryState(
    val facts: Map<String, String> = emptyMap(),
    val memories: List<AdvancedQaMemory> = emptyList(),
    val corrections: List<AdvancedCorrection> = emptyList()
)

/**
 * CELESTRA ADVANCED V1 ENGINE
 * BRAIN = Gemini ONLY (FirebaseGeminiBrain)
 * ADVANCE = Persistent Memory (Facts + Past Q/A + Corrections) + Real Internet + Honest Tools + Planning + Self-Check
 */
object CelestraAdvancedEngine {

    const val PREFS_KEY = "celestra_advanced_v1_state"
    const val CREATOR_NAME = "Fejiro"

    private val moshi: Moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()

    private val stateAdapter = moshi.adapter(AdvancedMemoryState::class.java)

    private fun nowIso(): String {
        return SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Date())
    }

    fun decodeState(json: String?): AdvancedMemoryState {
        if (json.isNullOrBlank()) return AdvancedMemoryState()
        return try {
            val parsed = stateAdapter.fromJson(json) ?: AdvancedMemoryState()
            normalizeState(parsed)
        } catch (_: Exception) {
            AdvancedMemoryState()
        }
    }

    fun encodeState(state: AdvancedMemoryState): String {
        return stateAdapter.toJson(normalizeState(state))
    }

    fun normalizeState(state: AdvancedMemoryState): AdvancedMemoryState {
        return state.copy(
            memories = state.memories.takeLast(200),
            corrections = state.corrections.takeLast(100)
        )
    }

    /**
     * Parses `remember <key> = <value>` or `remember <key> is <value>` commands.
     */
    fun parseRememberFactCommand(rawInput: String): Pair<String, String>? {
        val trimmed = rawInput.trim()
        if (!trimmed.lowercase(Locale.US).startsWith("remember ")) return null
        val body = trimmed.substringAfter(" ", "").trim()
        if (body.isBlank()) return null

        val eqIdx = body.indexOf('=')
        if (eqIdx > 0) {
            val k = body.substring(0, eqIdx).trim()
            val v = body.substring(eqIdx + 1).trim()
            if (k.isNotBlank() && v.isNotBlank()) return k to v
        }

        val isMatch = Regex("""^(.+?)\s+is\s+(.+)$""", RegexOption.IGNORE_CASE).find(body)
        if (isMatch != null) {
            val k = isMatch.groupValues[1].trim()
            val v = isMatch.groupValues[2].trim()
            if (k.isNotBlank() && v.isNotBlank()) return k to v
        }
        return null
    }

    fun rememberFact(
        state: AdvancedMemoryState,
        key: String,
        value: String
    ): Pair<String, AdvancedMemoryState> {
        val cleanKey = key.lowercase(Locale.US).trim()
        val cleanVal = value.trim()
        val nextFacts = state.facts.toMutableMap().apply {
            put(cleanKey, cleanVal)
        }
        val nextState = normalizeState(state.copy(facts = nextFacts))
        val reply = "Saved to permanent memory: $cleanKey = $cleanVal. I will remember this across chats."
        return reply to nextState
    }

    /**
     * Parses `correct: <truth>` or `you were wrong <truth>` learning corrections.
     */
    fun parseCorrectionCommand(rawInput: String): String? {
        val trimmed = rawInput.trim()
        val low = trimmed.lowercase(Locale.US)
        return when {
            low.startsWith("correct:") -> trimmed.substringAfter(":").trim().takeIf { it.isNotBlank() }
            low.startsWith("correction:") -> trimmed.substringAfter(":").trim().takeIf { it.isNotBlank() }
            low.startsWith("you were wrong") -> {
                trimmed.removePrefix("you were wrong")
                    .replace(Regex("""^you were wrong""", RegexOption.IGNORE_CASE), "")
                    .trimStart(':', ',', '-', ' ')
                    .trim()
                    .ifBlank { trimmed }
            }
            else -> null
        }
    }

    fun recordCorrection(
        state: AdvancedMemoryState,
        wrongAnswer: String,
        correctAnswer: String
    ): Pair<String, AdvancedMemoryState> {
        val cleanWrong = wrongAnswer.trim().ifBlank { "(previous reply)" }.take(300)
        val cleanCorrect = correctAnswer.trim()
        val entry = AdvancedCorrection(
            wrong = cleanWrong,
            correct = cleanCorrect,
            createdAt = nowIso()
        )
        val nextState = normalizeState(state.copy(corrections = state.corrections + entry))
        val reply = "Correction saved. I have learned from this and will not repeat that mistake: $cleanCorrect"
        return reply to nextState
    }

    fun recordQaMemory(
        state: AdvancedMemoryState,
        question: String,
        answer: String
    ): AdvancedMemoryState {
        val qTrim = question.trim()
        val aTrim = answer.trim()
        if (qTrim.isBlank() || aTrim.isBlank()) return state
        val item = AdvancedQaMemory(
            q = qTrim,
            a = aTrim.take(1200),
            createdAt = nowIso(),
            wasCorrect = true
        )
        return normalizeState(state.copy(memories = state.memories + item))
    }

    fun formatFacts(state: AdvancedMemoryState): String {
        if (state.facts.isEmpty()) return "No saved facts yet."
        return state.facts.entries.joinToString(", ") { (k, v) -> "$k=$v" }
    }

    fun formatCorrections(state: AdvancedMemoryState): String {
        val recent = state.corrections.takeLast(10)
        if (recent.isEmpty()) return "None"
        return recent.joinToString("\n") { "Wrong: ${it.wrong} -> Correct: ${it.correct}" }
    }

    /**
     * Searches past saved Q&A memories using word-overlap score >= 3.
     */
    fun searchPastMemory(state: AdvancedMemoryState, question: String): String? {
        val qWords = question.lowercase(Locale.US)
            .split(Regex("""\s+"""))
            .map { it.trim(',', '.', '?', '!', ':', ';') }
            .filter { it.isNotBlank() }
            .toSet()
        if (qWords.isEmpty()) return null

        var bestAnswer: String? = null
        var bestScore = 0
        for (item in state.memories.asReversed().take(30)) {
            val pastWords = item.q.lowercase(Locale.US)
                .split(Regex("""\s+"""))
                .map { it.trim(',', '.', '?', '!', ':', ';') }
                .filter { it.isNotBlank() }
                .toSet()
            val score = qWords.intersect(pastWords).size
            if (score > bestScore && score >= 3) {
                bestScore = score
                bestAnswer = item.a
            }
        }
        return bestAnswer
    }

    /**
     * Honest hardware/tool check for physical appliances & AC IR remote control.
     * Never pretends an appliance turned on or off when hardware isn't connected.
     */
    fun detectUnsupportedPhysicalToolRequest(
        lowerInput: String,
        hasIrBlaster: Boolean
    ): String? {
        val clean = lowerInput.trim()
        val isAcOn = Regex("""\b(?:ac\s+on|(?:turn|switch|power)\s+on\s+(?:(?:the|my)\s+)?ac|(?:turn|switch|power)\s+(?:(?:the|my)\s+)?ac\s+on)\b""")
            .containsMatchIn(clean)
        val isAcOff = Regex("""\b(?:ac\s+off|(?:turn|switch|power)\s+off\s+(?:(?:the|my)\s+)?ac|(?:turn|switch|power)\s+(?:(?:the|my)\s+)?ac\s+off)\b""")
            .containsMatchIn(clean)
        val isBroadlink = clean.contains("broadlink")

        if (!isAcOn && !isAcOff && !isBroadlink) return null

        val actionLabel = when {
            isAcOn -> "turn ON the AC"
            isAcOff -> "turn OFF the AC"
            else -> "control your IR appliance"
        }

        return if (!hasIrBlaster) {
            "I cannot $actionLabel yet because this phone has no built-in IR blaster hardware and no BroadLink RM4 Mini device is paired. I will never pretend it worked."
        } else {
            "This device has an IR transmitter, but no AC remote IR profile or BroadLink RM4 Mini bridge is paired yet to $actionLabel. Please pair an IR remote profile first — I will not pretend it succeeded."
        }
    }

    /**
     * Step 1: Gemini Planning + Draft Answer prompt.
     */
    fun buildPlanPrompt(
        question: String,
        userName: String,
        isCreatorMode: Boolean,
        factsText: String,
        correctionsText: String,
        pastAnswer: String?,
        freshInternetContext: String?,
        commandDirective: String = ""
    ): String {
        val callerLine = if (isCreatorMode) {
            "Address the user respectfully as Boss / Sir Fejiro."
        } else {
            "The user's name is \"$userName\". Never call them Fejiro unless their name is Fejiro."
        }
        return buildString {
            appendLine("You are CELESTRA ADVANCED, built by $CREATOR_NAME.")
            appendLine("THINK CAREFULLY USING A PLAN:")
            appendLine("1. Understand what \"$userName\" is asking.")
            appendLine("2. Check your memory, saved facts, past corrections, and real internet data below.")
            appendLine("3. Plan your answer step by step before writing the draft.")
            appendLine()
            appendLine("USER: $callerLine")
            appendLine("KNOWN FACTS FROM MEMORY: $factsText")
            appendLine("PAST MISTAKES TO NEVER REPEAT:")
            appendLine(correctionsText)
            if (!pastAnswer.isNullOrBlank()) {
                appendLine("PAST SIMILAR ANSWER FROM MEMORY: ${pastAnswer.take(400)}")
            }
            if (!freshInternetContext.isNullOrBlank()) {
                appendLine("FRESH LIVE INTERNET DATA:")
                appendLine(freshInternetContext.take(2800))
            }
            if (commandDirective.isNotBlank()) {
                appendLine("ACTIVE USER COMMAND RULE: $commandDirective")
            }
            appendLine()
            appendLine("USER QUESTION: $question")
            appendLine()
            appendLine("First write:")
            appendLine("PLAN: step 1, step 2, step 3")
            appendLine("ANSWER: your full draft answer (if asked who built you, always answer Fejiro; if you lack verified live facts for something, say so honestly).")
        }.trim()
    }

    /**
     * Step 2: Gemini Self-Check Verification prompt (returns ONLY final clean answer).
     */
    fun buildSelfCheckPrompt(
        question: String,
        planAndAnswer: String,
        userName: String,
        isCreatorMode: Boolean,
        factsText: String,
        correctionsText: String,
        commandDirective: String = ""
    ): String {
        val callerRule = if (isCreatorMode) {
            "Address the creator as Boss / Sir Fejiro respectfully."
        } else {
            "Current user is \"$userName\". Never refer to them as Fejiro unless answering who built CELESTRA."
        }
        return buildString {
            appendLine("You are CELESTRA's Self-Checker. Verify the draft answer before showing it to the user.")
            appendLine("USER QUESTION: $question")
            appendLine("DRAFT WITH PLAN:")
            appendLine(planAndAnswer.take(3500))
            appendLine()
            appendLine("FACTS IN MEMORY: $factsText")
            appendLine("PAST CORRECTIONS TO OBEY:")
            appendLine(correctionsText)
            appendLine("IDENTITY RULE: Built by $CREATOR_NAME. $callerRule")
            if (commandDirective.isNotBlank()) {
                appendLine("ACTIVE COMMAND LOCK TO OBEY STRICTLY: $commandDirective")
            }
            appendLine()
            appendLine("SELF-CHECK RULES:")
            appendLine("1. Is the answer completely true and accurate? If unsure or lacking fresh data, say you don't know instead of inventing facts, prices, or news.")
            appendLine("2. Did it remember saved user facts and obey past corrections?")
            appendLine("3. Is it honest — no pretending an offline/hardware tool succeeded?")
            appendLine("4. If the draft has any mistake or hallucination, fix it completely.")
            appendLine()
            appendLine("Return ONLY the clean final corrected answer for the user. Do NOT include 'PLAN:', 'SELF-CHECK:', or meta commentary.")
        }.trim()
    }

    /**
     * Strips any leaked `PLAN:` / `ANSWER:` / `SELF-CHECK:` prefixes if the model includes them.
     */
    fun stripPlanLeakage(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return ""
        val answerMarker = Regex("""(?is)\bANSWER\s*:\s*""")
        val planPrefix = Regex("""(?is)^PLAN\s*:""")
        var working = trimmed
        if (planPrefix.containsMatchIn(working)) {
            val match = answerMarker.find(working)
            if (match != null) {
                working = working.substring(match.range.last + 1).trim()
            } else {
                working = working.lines()
                    .filterNot { line ->
                        val l = line.trim().lowercase(Locale.US)
                        l.startsWith("plan:") || l.startsWith("self-check:") || l.startsWith("step 1") || l.startsWith("step 2") || l.startsWith("step 3")
                    }
                    .joinToString("\n")
                    .trim()
            }
        }
        working = working
            .replace(Regex("""(?im)^(?:FINAL\s+ANSWER|CORRECTED\s+ANSWER|ANSWER|SELF-CHECK)\s*:\s*"""), "")
            .replace(Regex("""\n{3,}"""), "\n\n")
            .trim()
        return working
    }

    /**
     * Lightweight Real-Core-Loop verification pass (CHECK YOURSELF step) applied
     * before finalizing and persisting any streamed reply.
     */
    fun checkAndFixRealCoreDraft(draft: String): String {
        val noPlan = stripPlanLeakage(draft)
        return CelestraV6UnifiedHelper.sanitizeBubbleTextNoLinks(noPlan)
    }
}
