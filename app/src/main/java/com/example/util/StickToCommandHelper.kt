package com.example.util

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.util.Locale

enum class CommandLockType {
    FREE,
    YES_OR_NO_ONLY,
    ONE_WORD_ONLY,
    N_WORDS_ONLY,
    NO_EXPLAIN,
    ONE_SENTENCE_ONLY,
    PIDGIN_ONLY,
    ENGLISH_ONLY,
    SILENT
}

data class YesNoHistoryEntry(
    val question: String,
    val answer: String
)

data class CommandLockState(
    val type: CommandLockType = CommandLockType.FREE,
    val wordLimit: Int = 5,
    val detail: String = "",
    val lastQuestion: String = "",
    val lastAnswer: String = "",
    val history: List<YesNoHistoryEntry> = emptyList()
)

data class UpgradeBoostState(
    val count: Int = 0,
    val lastNote: String = ""
)

/**
 * CELESTRA V8 STICK-TO-COMMAND + V10 UPGRADE TRACKER
 *
 * Persistent output discipline engine:
 * - Commands like "say yes or no", "one word only", "answer in 5 words",
 *   "don't explain", "one sentence only", "pidgin only", "be silent"
 *   remain LOCKED across turns until the user explicitly releases them
 *   ("stop", "stop yes or no", "free talk", "talk normally", "cancel command").
 */
object StickToCommandHelper {

    const val PREFS_KEY_COMMAND = "celestra_v8_command_lock"
    const val PREFS_KEY_UPGRADES = "celestra_v10_upgrades"

    private val moshi: Moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()

    private val commandAdapter = moshi.adapter(CommandLockState::class.java)
    private val upgradeAdapter = moshi.adapter(UpgradeBoostState::class.java)

    private val N_WORDS_REGEX = Regex("""(?:answer in|say only|say|only|in)\s+(\d+)\s+words?|(\d+)\s+words?\s+only""")

    fun decodeCommandState(json: String?): CommandLockState {
        if (json.isNullOrBlank()) return CommandLockState()
        return try {
            commandAdapter.fromJson(json) ?: CommandLockState()
        } catch (_: Exception) {
            CommandLockState()
        }
    }

    fun encodeCommandState(state: CommandLockState): String {
        return commandAdapter.toJson(state)
    }

    fun decodeUpgradeState(json: String?): UpgradeBoostState {
        if (json.isNullOrBlank()) return UpgradeBoostState()
        return try {
            val parsed = upgradeAdapter.fromJson(json) ?: UpgradeBoostState()
            parsed.copy(count = parsed.count.coerceAtLeast(0))
        } catch (_: Exception) {
            UpgradeBoostState()
        }
    }

    fun encodeUpgradeState(state: UpgradeBoostState): String {
        return upgradeAdapter.toJson(state.copy(count = state.count.coerceAtLeast(0)))
    }

    fun isStopCommand(
        lowerText: String,
        activeLockType: CommandLockType = CommandLockType.FREE
    ): Boolean {
        val clean = lowerText
            .trim()
            .replace(Regex("""[.!?,]"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (clean.isBlank()) return false

        val exactStops = setOf(
            "stop",
            "free",
            "unlock",
            "reset command",
            "clear command",
            "game over",
            "end game",
            "stop game",
            "exit game",
            "quit game",
            "stop playing",
            "back to normal"
        )
        if (clean in exactStops) return true

        val stopPhrases = listOf(
            "stop yes or no",
            "stop saying yes or no",
            "stop command",
            "cancel command",
            "end command",
            "unlock command",
            "free talk",
            "talk normally",
            "speak normally",
            "back to normal",
            "explain now",
            "you can explain",
            "explain your answer",
            "explain that",
            "explain it",
            "explain why",
            "give reason",
            "give a reason",
            "tell me why",
            "why did you say yes",
            "why did you say no",
            "game over",
            "end game",
            "end the game",
            "stop game",
            "stop the game",
            "exit game",
            "exit the game",
            "quit game",
            "quit the game",
            "stop playing",
            "stop one word",
            "stop pidgin",
            "stop silence",
            "stop being silent"
        )
        if (stopPhrases.any { clean.contains(it) }) return true

        // While actively locked in Yes/No or No-Explain mode, explain/why/reason/stop immediately exits the game
        if (activeLockType == CommandLockType.YES_OR_NO_ONLY || activeLockType == CommandLockType.NO_EXPLAIN) {
            val activeGameExitMarkers = listOf(
                "explain",
                "why did you",
                "reason",
                "stop"
            )
            if (activeGameExitMarkers.any { clean.contains(it) }) return true
        }

        return false
    }

    fun isExplanationExitRequest(lowerText: String): Boolean {
        val clean = lowerText.trim().lowercase(Locale.US)
        return listOf("explain", "why did you", "reason", "tell me why").any { clean.contains(it) }
    }

    fun appendYesNoHistory(
        state: CommandLockState,
        question: String,
        answer: String
    ): CommandLockState {
        val cleanQ = question.trim()
        val cleanA = answer.trim()
        val nextHistory = if (cleanQ.isNotBlank() && cleanA.isNotBlank()) {
            (state.history + YesNoHistoryEntry(question = cleanQ, answer = cleanA)).takeLast(30)
        } else {
            state.history
        }
        return state.copy(
            lastQuestion = cleanQ.ifBlank { state.lastQuestion },
            lastAnswer = cleanA.ifBlank { state.lastAnswer },
            history = nextHistory
        )
    }

    fun buildGameExitContext(
        lastQuestion: String,
        lastAnswer: String,
        userName: String,
        isCreatorMode: Boolean,
        history: List<YesNoHistoryEntry> = emptyList()
    ): String {
        val address = if (isCreatorMode) "Boss" else userName.ifBlank { "Friend" }
        val entries = when {
            history.isNotEmpty() -> history
            lastQuestion.isNotBlank() && lastAnswer.isNotBlank() ->
                listOf(YesNoHistoryEntry(lastQuestion, lastAnswer))
            else -> emptyList()
        }
        if (entries.isEmpty()) {
            return "Okay, game over, $address! Back to normal free talk — ask me anything."
        }
        val numbered = entries.mapIndexed { idx, item ->
            "${idx + 1}. Q: \"${item.question}\" - My answer: ${item.answer}"
        }.joinToString("\n")
        val last = entries.last()
        return buildString {
            appendLine("Okay, game over, $address. Back to normal.")
            appendLine()
            appendLine("Here are my answers:")
            appendLine(numbered)
            appendLine()
            append("You asked \"${last.question}\" and I said \"${last.answer}\". Now I'm free to talk — ask me anything and I will explain fully.")
        }.trim()
    }

    fun buildGameStartConfirmation(): String {
        return "Okay, game on. I will ONLY answer Yes or No. Ask me anything. Say \"game over\" or \"explain\" when you want me to explain."
    }

    fun buildExplainLastAnswerPrompt(
        lastQuestion: String,
        lastAnswer: String,
        userRequest: String,
        userName: String,
        isCreatorMode: Boolean
    ): String {
        val address = if (isCreatorMode) "Boss (Fejiro)" else userName.ifBlank { "Friend" }
        return """
            The Yes/No game just ended ("$userRequest"). Normal free talk is now restored!
            Address the user warmly as $address.
            Previously in the Yes/No game:
            - User asked: "$lastQuestion"
            - Your strict Yes/No answer was: "$lastAnswer"
            Now clearly and concisely explain in 1-3 helpful sentences why the answer was "$lastAnswer" (or clarify nuance if the question wasn't strictly binary). Do NOT restrict yourself to Yes/No anymore.
        """.trimIndent()
    }

    fun detectNewCommand(lowerText: String): CommandLockState? {
        val clean = lowerText.trim().replace(Regex("""\s+"""), " ")
        if (clean.isBlank() || isStopCommand(clean)) return null

        val isMetaQuestionAboutYesNo = clean.contains("yes or no question") || clean.contains("yes/no question")
        val isYesNoTrigger = !isMetaQuestionAboutYesNo && (
            clean == "yes or no" ||
                clean == "lets play" ||
                clean == "let's play" ||
                (clean.contains("no matter what") && (clean.contains("yes") || clean.contains("no") || clean.contains("answer") || clean.contains("say") || clean.length <= 35)) ||
                listOf(
                    "say yes or no",
                    "answer yes or no",
                    "only yes or no",
                    "only yes",
                    "yes only",
                    "answer yes",
                    "yes or no only",
                    "you are to say yes or no",
                    "answer in yes or no",
                    "just yes or no",
                    "respond with yes or no",
                    "reply yes or no",
                    "no matter what yes or no",
                    "yes/no",
                    "play yes or no",
                    "yes or no game",
                    "yes or no mode",
                    "start yes or no",
                    "lets play yes",
                    "let's play yes",
                    "let's do yes or no",
                    "lets do yes or no",
                    "yes or no"
                ).any { clean.contains(it) }
            )

        if (isYesNoTrigger) {
            return CommandLockState(
                type = CommandLockType.YES_OR_NO_ONLY,
                detail = "YES OR NO ONLY"
            )
        }

        if (listOf(
                "say only one word",
                "say one word",
                "answer in one word",
                "one word only",
                "just one word",
                "1 word only"
            ).any { clean.contains(it) }
        ) {
            return CommandLockState(
                type = CommandLockType.ONE_WORD_ONLY,
                wordLimit = 1,
                detail = "ONE WORD ONLY"
            )
        }

        val nMatch = N_WORDS_REGEX.find(clean)
        if (nMatch != null) {
            val rawNum = nMatch.groupValues.drop(1).firstOrNull { it.isNotBlank() }?.toIntOrNull()
            if (rawNum != null && rawNum in 1..50) {
                return if (rawNum == 1) {
                    CommandLockState(type = CommandLockType.ONE_WORD_ONLY, wordLimit = 1, detail = "ONE WORD ONLY")
                } else {
                    CommandLockState(
                        type = CommandLockType.N_WORDS_ONLY,
                        wordLimit = rawNum,
                        detail = "$rawNum WORDS ONLY"
                    )
                }
            }
        }

        if (listOf(
                "don't explain",
                "dont explain",
                "do not explain",
                "no explain",
                "without explanation",
                "no explanation"
            ).any { clean.contains(it) }
        ) {
            return CommandLockState(
                type = CommandLockType.NO_EXPLAIN,
                detail = "NO EXPLANATION"
            )
        }

        if (listOf(
                "answer in one sentence",
                "one sentence only",
                "just one sentence",
                "single sentence only",
                "1 sentence only"
            ).any { clean.contains(it) }
        ) {
            return CommandLockState(
                type = CommandLockType.ONE_SENTENCE_ONLY,
                detail = "ONE SENTENCE ONLY"
            )
        }

        if (listOf(
                "speak pidgin only",
                "pidgin only",
                "talk pidgin only",
                "only pidgin"
            ).any { clean.contains(it) }
        ) {
            return CommandLockState(
                type = CommandLockType.PIDGIN_ONLY,
                detail = "PIDGIN ONLY"
            )
        }

        if (listOf(
                "speak english only",
                "english only",
                "only english"
            ).any { clean.contains(it) }
        ) {
            return CommandLockState(
                type = CommandLockType.ENGLISH_ONLY,
                detail = "ENGLISH ONLY"
            )
        }

        if (listOf(
                "be silent",
                "say nothing",
                "stay silent",
                "keep quiet",
                "shut up"
            ).any { clean.contains(it) }
        ) {
            return CommandLockState(
                type = CommandLockType.SILENT,
                detail = "SILENT MODE"
            )
        }

        return null
    }

    fun isExplicitUpgradeStatement(lowerText: String): Boolean {
        val clean = lowerText.trim()
        if (clean.isBlank() || clean.endsWith("?")) return false
        if (clean.startsWith("are you") || clean.startsWith("is celestra") || clean.startsWith("how ")) {
            return false
        }
        return listOf(
            "you are now the most powerful",
            "you are the most powerful",
            "you are now the most intelligent",
            "you are the most intelligent",
            "you are now the most advanced",
            "you are the most advanced",
            "you have become the most powerful",
            "you are 7 trillion",
            "you are now 20 trillion",
            "upgrade yourself",
            "upgrade your power"
        ).any { clean.contains(it) }
    }

    fun buildCommandDirective(command: CommandLockState): String {
        return when (command.type) {
            CommandLockType.FREE -> ""
            CommandLockType.YES_OR_NO_ONLY ->
                "CRITICAL COMMAND LOCK (YES OR NO ONLY): Answer ONLY with the exact single word 'Yes' or 'No'. Zero extra words, zero explanation, zero greeting, zero punctuation."
            CommandLockType.ONE_WORD_ONLY ->
                "CRITICAL COMMAND LOCK (ONE WORD ONLY): Answer with strictly 1 single word only. No spaces, no sentences, no explanation."
            CommandLockType.N_WORDS_ONLY ->
                "CRITICAL COMMAND LOCK (${command.wordLimit} WORDS MAX): Answer in ${command.wordLimit} words or fewer. No extra explanation."
            CommandLockType.NO_EXPLAIN ->
                "CRITICAL COMMAND LOCK (NO EXPLANATION): Give only the direct answer in one concise line. Do NOT add reasons, background, or 'because'."
            CommandLockType.ONE_SENTENCE_ONLY ->
                "CRITICAL COMMAND LOCK (ONE SENTENCE ONLY): Answer in strictly one short sentence. No second sentence."
            CommandLockType.PIDGIN_ONLY ->
                "CRITICAL COMMAND LOCK (PIDGIN ONLY): Respond 100% in natural Nigerian Pidgin English only."
            CommandLockType.ENGLISH_ONLY ->
                "CRITICAL COMMAND LOCK (ENGLISH ONLY): Respond strictly in clean standard English only."
            CommandLockType.SILENT ->
                "CRITICAL COMMAND LOCK (SILENT): Respond with '...' only."
        }
    }

    fun decideYesNoHeuristic(
        query: String,
        userName: String,
        isCreatorMode: Boolean
    ): String {
        val low = query.trim().lowercase(Locale.US)

        // Known false statements or wrong creator attributions -> No
        val falseMarkers = listOf(
            "did google", "did meta", "did openai", "did microsoft", "did apple",
            "did elon", "did facebook", "did chatgpt", "were you built by google",
            "were you built by meta", "were you built by openai", "are you human",
            "are you a human", "are you fake", "are you a clone", "is fire cold",
            "is ice hot", "is 2+2=5", "is 2 + 2 = 5", "is earth flat",
            "did someone else build you", "never", "impossible", "hate"
        )
        if (falseMarkers.any { low.contains(it) }) return "No"

        // Known true facts & creator attribution -> Yes
        val trueMarkers = listOf(
            "did fejiro", "built by fejiro", "fejiro build", "fejiro create",
            "created by fejiro", "made by fejiro", "are you celestra",
            "are you real celestra", "are you listening", "do you obey",
            "you are to say yes or no", "say yes or no", "answer yes or no",
            "only yes or no", "yes or no only", "answer in yes or no",
            "can you", "will you", "do you remember", "is water wet",
            "is 2+2=4", "is 2 + 2 = 4", "is earth round",
            "god", "alien", "love", "real"
        )
        if (trueMarkers.any { low.contains(it) }) return "Yes"

        if (isCreatorMode && low.contains("boss")) return "Yes"
        if (userName.isNotBlank() && !userName.equals("Friend", ignoreCase = true) && low.contains(userName.lowercase(Locale.US))) {
            return "Yes"
        }

        if (low.contains("not ") || low.contains("isn't") || low.contains("aren't") || low.contains("don't")) {
            return "No"
        }
        return "Yes"
    }

    fun enforceCommandOutput(
        rawOutput: String,
        originalQuery: String,
        command: CommandLockState,
        userName: String,
        isCreatorMode: Boolean
    ): String {
        val cleaned = rawOutput.trim()
        return when (command.type) {
            CommandLockType.FREE -> cleaned

            CommandLockType.SILENT -> "..."

            CommandLockType.YES_OR_NO_ONLY -> {
                val firstToken = cleaned
                    .lowercase(Locale.US)
                    .replace(Regex("""[^a-z\s]"""), " ")
                    .trim()
                    .split(Regex("""\s+"""))
                    .firstOrNull()
                    .orEmpty()
                when (firstToken) {
                    "yes", "yeah", "yep", "yup", "true" -> "Yes"
                    "no", "nope", "nah", "false" -> "No"
                    else -> decideYesNoHeuristic(originalQuery, userName, isCreatorMode)
                }
            }

            CommandLockType.ONE_WORD_ONLY -> {
                val lowQ = originalQuery.trim().lowercase(Locale.US)
                if (lowQ.contains("who built you") || lowQ.contains("who created you") || lowQ.contains("who made you")) {
                    return "Fejiro"
                }
                val firstWord = cleaned
                    .replace(Regex("""^[^A-Za-z0-9]+"""), "")
                    .split(Regex("""\s+"""))
                    .firstOrNull()
                    ?.replace(Regex("""[.,!?:;"'`()\[\]{}]+$"""), "")
                    .orEmpty()
                firstWord.ifBlank { decideYesNoHeuristic(originalQuery, userName, isCreatorMode) }
            }

            CommandLockType.N_WORDS_ONLY -> {
                val limit = command.wordLimit.coerceIn(1, 50)
                val tokens = cleaned
                    .replace("\n", " ")
                    .split(Regex("""\s+"""))
                    .filter { it.isNotBlank() }
                if (tokens.isEmpty()) return decideYesNoHeuristic(originalQuery, userName, isCreatorMode)
                tokens.take(limit).joinToString(" ")
            }

            CommandLockType.ONE_SENTENCE_ONLY -> {
                val singleLine = cleaned.replace("\n", " ").replace(Regex("""\s+"""), " ").trim()
                val endIdx = singleLine.indexOfAny(charArrayOf('.', '!', '?'))
                if (endIdx >= 0) {
                    singleLine.substring(0, endIdx + 1).trim()
                } else {
                    singleLine
                }
            }

            CommandLockType.NO_EXPLAIN -> {
                val firstParagraph = cleaned.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty().trim()
                val cutMarkers = listOf(" because ", " since ", " here's why", " here is why", " that means", " for example")
                var cutIdx = firstParagraph.length
                val lowLine = firstParagraph.lowercase(Locale.US)
                for (marker in cutMarkers) {
                    val idx = lowLine.indexOf(marker)
                    if (idx in 1 until cutIdx) {
                        cutIdx = idx
                    }
                }
                val base = firstParagraph.substring(0, cutIdx).trim()
                val sentenceEnd = base.indexOfAny(charArrayOf('.', '!', '?'))
                if (sentenceEnd >= 0) base.substring(0, sentenceEnd + 1).trim() else base
            }

            CommandLockType.PIDGIN_ONLY -> {
                if (cleaned.isBlank()) "I dey hear you well, no wahala." else cleaned
            }

            CommandLockType.ENGLISH_ONLY -> {
                cleaned.ifBlank { "Understood." }
            }
        }
    }
}
