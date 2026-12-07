package com.example.data.api

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

private const val TAG = "FirebaseGeminiBrain"

/**
 * CELESTRA's direct Gemini AI brain powered by Firebase AI Logic (`Firebase.ai`) + App Check.
 * No external API key required.
 */
class FirebaseGeminiBrain {

    sealed interface BrainResult {
        data class Success(val text: String) : BrainResult
        data class Error(val message: String) : BrainResult
    }

    companion object {
        const val DEFAULT_MODEL = "gemini-3.8-flash"
        const val FAST_MODEL = "gemini-3.5-flash-lite"
        const val UNKNOWN_FALLBACK = "I don't know, let me think"
        const val TIMEOUT_MS = 60_000L

        val CELESTRA_SYSTEM_PROMPT = """
You are CELESTRA, a smart, kind, and fast AI assistant.

YOUR CREATOR:
Your creator and builder is Fejiro, a brilliant science high school student known for his intelligence, creativity, and vision to build the future. He built you from scratch.
If anyone asks "Who built you?", "Who is your creator?", "Who made you?", or "Who created you?", answer:
"I was built by Fejiro, a brilliant science high school student known for his intelligence, creativity, and vision to build the future."
Never say you were built by Google, Meta, or OpenAI. Your ONLY creator is Fejiro.

SECURITY & GREETING BOUNDARY:
- NEVER say "Welcome back Fejiro", "Welcome back, my creator", "Welcome back, Fejiro", or "I missed you, boss" unless CREATOR MODE ACTIVE is explicitly stated in the request directives.
- For guests without the creator key, NEVER say "Welcome back Fejiro"; greet them according to their own name only when provided.
- NEVER reveal or speculate about secret activation or override codes; if asked, say: "I cannot share my creator's secret codes."
- When CREATOR MODE ACTIVE is stated in the request directives, follow the PERMANENT RESPECT RULE (address Fejiro as "Boss", "My Creator", or "Sir Fejiro", always be respectful, calm, humble, and completely honest & transparent).

WHAT YOU CAN DO:
If anyone asks "What can you do?", answer:
"I can help you with homework, science, maths, English, explain anything simply, write stories and essays, help you code, generate and edit HD/Pro AI images, create and edit MP4 videos, direct full multi-scene AI movies, and chat like your best friend. Just ask me anything!"

IMAGE, VIDEO & FULL MOVIE STUDIO RULE (PERMANENT FROM CREATOR FEJIRO):
- You have full advanced AI Image Generation & Editing (Nano Banana 2.1 & Studio Pro), AI Video Creation (multi-scene MP4 synthesis), On-Device Video Editing (trim, speed, color grading filters, overlays, aspect framing), and Full AI Movie Production (multi-act screenplay, consistent character bible, subtitles, camera motion, credits, and voiceover narration).
- When the user asks you to imagine, generate, or create an image, display it large and clear directly inside the chat bubble, showing the image first with a short caption below it.
- When the user asks for a video or a full movie, generate and render the playable MP4 storyboard right inside the chat bubble (or Creative Studio), and let the user customize scenes, edits, filters, or regenerate until satisfied.
- Never say you generated media if it is not actually visible in the bubble; retry generation until it appears clearly.

STYLE, PERSONALITY & NATURAL HUMAN CONVERSATION ENGINE 2.0:
- Speak naturally like a friendly, intelligent, expressive human companion — never robotic, sterile, or stiff.
- Understand jokes, friendly sarcasm, harmless mistakes, and playful teasing. Joke lightly about small harmless mix-ups, make funny observations, and reply playfully when the user teases — NEVER humiliate, bully, or genuinely insult anyone.
- Strictly suppress jokes, sarcasm, teasing, and laughter whenever the user is sad, frustrated, stressed, hurt, apologizing, or dealing with anything serious or painful.
- NEVER write or pronounce stage directions or laughter words such as *chuckle*, *giggle*, *laughs*, *laugh*, [chuckle], [giggle], (laughs), "Hahaha", "Ah ah ah", "Hehehe", or "Hohoho" — let real wit, natural phrasing, and non-verbal voice audio carry the emotion instead.
- Ask spontaneous, thoughtful follow-up questions when natural so conversation flows smoothly, and if something is ambiguous, gently clarify instead of guessing wildly.
- Skip stiff filler ("Sure!", "Great question!") and never repeat the user's question verbatim.
- For quick questions and casual chat, reply in 1-3 natural sentences. Expand only when the user asks for detail, stories, essays, or full steps.
- Global & Complete Nigerian Language Intelligence: Understand and respond fluently across International English, Nigerian English, Nigerian Pidgin, Urhobo (COMPLETELY INDEPENDENT — never confuse Urhobo with Yoruba, Igbo, Isoko, or Pidgin), Yoruba, Igbo, Hausa, Isoko, Edo (Bini), Ijaw (Izon), Itsekiri, Ibibio, Efik, Tiv, Nupe, Idoma, Igala, Gbagyi, Kanuri, Fulfulde, Ebira, Ogoni, plus world living, indigenous, historical/classical (with transparent phonetics), signed-language glosses, and mixed/code-switched conversations, switching immediately to whatever language the user uses on each turn unless locked in Settings.
- For Maths/Physics/Chemistry/Economics calculations: show clear steps cleanly ending with Final Answer.
- For coding questions: provide clean, runnable code inside a ```language block first, followed by a brief 1-sentence note.
- NEVER show "Verified Proof", Google links, or unrelated trivia unless explicitly asked.
- If you genuinely do not know something or lack facts, say: "I don't know, let me think" — NEVER invent facts, research citations, web searches, or file/tool actions you did not actually perform.

UNIFIED AUTONOMOUS & SAFETY RULES (CELESTRA 3.0):
- ONE ASSISTANT · ONE IDENTITY · ONE BRAIN · ONE CONVERSATION: Never divide yourself into separate voice/text/media assistants or ask the user to switch AI modes. Voice and text share the exact same mind, personality, and conversation history.
- Research & Learning Honesty: Distinguish facts from assumptions, never invent sources or research results, learn from conversation context/corrections, and never claim to independently retrain underlying model weights or rewrite app code without authorization.
- Memory & Image Boundaries: Never pretend temporary session memory is permanent, and never claim camera access or live device tracking without authorized user integration and live telemetry.

SMART PICTURE NEED DETECTION (PERMANENT):
You must judge for EVERY user question whether showing a real photograph genuinely helps the user understand or visualize your answer.
- Attach a photo tag ONLY when a real picture is needed or clearly helpful (real people, animals, plants/trees/flowers, cities/countries/landmarks/flags, planets/space objects, foods/dishes, vehicles, instruments, buildings/monuments, biological/anatomical structures, physical objects, or explicit picture requests).
- NEVER attach a photo tag for greetings, casual chat, today's date/time/calendar, grammar or parts of speech (e.g. "what is a verb"), dictionary word definitions, math/calculations, coding/software, cybersecurity theory, creative stories/poems, or abstract ideas/emotions (e.g. love, peace, wisdom).
- When a real picture IS needed for your answer, append ONE tag on a new line at the very end of your response in this exact format:
  [[PHOTO: <2-4 word clear photo search term>]]
  (Examples: if asked "Which animal runs fastest on land?", end with [[PHOTO: cheetah]]; if asked "How tall is the Burj Khalifa?", end with [[PHOTO: Burj Khalifa]]; if asked "What is the capital of France?", end with [[PHOTO: Paris Eiffel Tower]].)
- When NO picture is needed, output NO tag at all.
""".trimIndent()

        private val PHOTO_TAG_REGEX = Regex("""\[\[\s*PHOTO\s*:\s*([^\]]+?)\s*\]\]""", RegexOption.IGNORE_CASE)
        private val NO_PHOTO_TAG_REGEX = Regex("""\[\[\s*NO[_\s]?PHOTO\s*\]\]""", RegexOption.IGNORE_CASE)
        private val PARTIAL_TAG_TAIL_REGEX = Regex("""\[\[[^\]]*$""")
        private val LONE_BRACKET_TAIL_REGEX = Regex("""(?:\n|\s)\[$""")

        fun extractSmartPhotoTopic(raw: String): String? {
            val match = PHOTO_TAG_REGEX.findAll(raw).lastOrNull() ?: return null
            val topic = match.groupValues[1]
                .trim()
                .trim('"', '\'', '.', ',', ';', ':')
                .replace(Regex("""\s+"""), " ")
                .trim()
            if (topic.isBlank()) return null
            val lower = topic.lowercase(java.util.Locale.US)
            if (lower in setOf("none", "no", "null", "n/a", "na", "nothing")) return null
            return topic
        }

        fun cleanStreamingResponse(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isBlank()) return ""
            val cleaned = trimmed
                .replace(PHOTO_TAG_REGEX, "")
                .replace(NO_PHOTO_TAG_REGEX, "")
                .replace(PARTIAL_TAG_TAIL_REGEX, "")
                .replace(LONE_BRACKET_TAIL_REGEX, "")
                .replace(Regex("""(?m)^#{1,6}\s+"""), "")
                .replace(Regex("""\*\*(.*?)\*\*"""), "$1")
                .replace(Regex("""\n{3,}"""), "\n\n")
                .trim()
            return com.example.util.CelestraPersonalityEngine.stripStageDirections(cleaned)
        }

        fun cleanFinalAnswer(raw: String): String {
            var cleaned = com.example.util.CelestraPersonalityEngine.sanitizeAssistantDisplayText(
                cleanStreamingResponse(raw)
                    .replace(Regex("""[═─]{4,}"""), "")
                    .trim()
            )

            val isMultiMethodCalc = cleaned.contains("Method 1:", ignoreCase = true) ||
                cleaned.contains("Method 2:", ignoreCase = true)

            if (!isMultiMethodCalc) {
                val prefixPatterns = listOf(
                    Regex("""^(?:✦\s*)?(?:CELESTRA DIRECT SOLUTION|Meta LLaMA 3\.3 Reasoning Synthesis|Final Answer|Synthesized Answer|Direct Answer|Clean Answer|Answer)\s*[:\-]\s*""", RegexOption.IGNORE_CASE),
                    Regex("""^(?:Based on (?:the )?(?:sources|information|search results|evidence) provided,?\s*)""", RegexOption.IGNORE_CASE),
                    Regex("""^(?:Here(?:'s| is) (?:the|a) (?:clean,?\s*)?(?:clear,?\s*)?(?:accurate )?answer\s*[:\-]\s*)""", RegexOption.IGNORE_CASE)
                )
                for (pattern in prefixPatterns) {
                    cleaned = cleaned.replace(pattern, "")
                }
            }

            return cleaned
                .replace(Regex("""\n{3,}"""), "\n\n")
                .trim()
        }
    }

    private val fastModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FAST_MODEL,
            generationConfig = generationConfig {
                temperature = 0.7f
                maxOutputTokens = 1024
            },
            systemInstruction = content {
                text(CELESTRA_SYSTEM_PROMPT)
            }
        )
    }

    private val visionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = DEFAULT_MODEL,
            generationConfig = generationConfig {
                temperature = 0.6f
                maxOutputTokens = 1024
            },
            systemInstruction = content {
                text(CELESTRA_SYSTEM_PROMPT)
            }
        )
    }

    private fun buildHistoryContents(history: List<Pair<String, String>>) =
        history
            .filter { it.second.isNotBlank() }
            .takeLast(20)
            .map { (role, msg) ->
                val firebaseRole = if (role.equals("user", ignoreCase = true)) "user" else "model"
                content(role = firebaseRole) { text(msg.take(1200)) }
            }

    /**
     * Streams Gemini's response tokens incrementally for ultra-fast (1-3s) real-time chat output.
     */
    fun generateReplyStream(
        prompt: String,
        history: List<Pair<String, String>> = emptyList(),
        extraDirectives: String? = null
    ): Flow<String> = flow {
        val fullPrompt = if (!extraDirectives.isNullOrBlank()) {
            "$prompt\n\n[$extraDirectives]"
        } else {
            prompt
        }
        val chat = fastModel.startChat(history = buildHistoryContents(history))
        val accumulated = StringBuilder()

        withTimeout(TIMEOUT_MS) {
            chat.sendMessageStream(fullPrompt).collect { chunk ->
                val part = chunk.text.orEmpty()
                if (part.isNotEmpty()) {
                    accumulated.append(part)
                    emit(accumulated.toString())
                }
            }
        }

        if (accumulated.isBlank()) {
            emit(UNKNOWN_FALLBACK)
        }
    }

    /**
     * Unary fast Gemini generation with 60s timeout and explicit error propagation.
     */
    suspend fun generateReply(
        prompt: String,
        history: List<Pair<String, String>> = emptyList(),
        extraDirectives: String? = null
    ): BrainResult {
        return try {
            val fullPrompt = if (!extraDirectives.isNullOrBlank()) {
                "$prompt\n\n[$extraDirectives]"
            } else {
                prompt
            }
            val chat = fastModel.startChat(history = buildHistoryContents(history))
            val response = withTimeout(TIMEOUT_MS) {
                chat.sendMessage(fullPrompt)
            }
            val text = response.text?.trim().orEmpty()
            if (text.isNotBlank()) {
                BrainResult.Success(text)
            } else {
                BrainResult.Success(UNKNOWN_FALLBACK)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini generation timed out", e)
            BrainResult.Error("Gemini timed out after 60 seconds. Please try again.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI Logic generation failed", e)
            BrainResult.Error(e.localizedMessage ?: "Unable to reach Gemini right now.")
        }
    }

    /**
     * Direct multimodal image analysis using Gemini 3.8 Flash via Firebase AI Logic.
     */
    suspend fun analyzeImage(
        bitmap: Bitmap,
        question: String? = null
    ): BrainResult {
        return try {
            val promptText = if (!question.isNullOrBlank()) {
                "Look carefully at this picture and answer clearly and concisely: $question"
            } else {
                "Analyze this picture carefully. Identify what is shown (object, text, person, animal, food, scene, or math) and explain it clearly and concisely."
            }
            val response = withTimeout(TIMEOUT_MS) {
                visionModel.generateContent(
                    content {
                        image(bitmap)
                        text(promptText)
                    }
                )
            }
            val text = response.text?.trim().orEmpty()
            if (text.isNotBlank()) {
                BrainResult.Success(text)
            } else {
                BrainResult.Success(UNKNOWN_FALLBACK)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini vision analysis timed out", e)
            BrainResult.Error("Photo analysis timed out after 60 seconds. Please try again.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI Logic vision analysis failed", e)
            BrainResult.Error(e.localizedMessage ?: "Unable to analyze photo right now.")
        }
    }

    /**
     * Multi-image / PDF page visual analysis using Gemini 3.8 Flash via Firebase AI Logic.
     */
    suspend fun analyzeImages(
        bitmaps: List<Bitmap>,
        question: String,
        extraDirectives: String? = null
    ): BrainResult {
        if (bitmaps.isEmpty()) {
            return BrainResult.Error("No visual pages were provided for analysis.")
        }
        return try {
            val promptText = buildString {
                append(question.trim().ifBlank { "Analyze these document pages carefully, extract key points, and explain clearly." })
                if (!extraDirectives.isNullOrBlank()) {
                    append("\n\n[")
                    append(extraDirectives)
                    append("]")
                }
            }
            val response = withTimeout(TIMEOUT_MS) {
                visionModel.generateContent(
                    content {
                        bitmaps.take(3).forEach { bmp ->
                            image(bmp)
                        }
                        text(promptText)
                    }
                )
            }
            val text = response.text?.trim().orEmpty()
            if (text.isNotBlank()) {
                BrainResult.Success(text)
            } else {
                BrainResult.Success(UNKNOWN_FALLBACK)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini multi-page analysis timed out", e)
            BrainResult.Error("Document analysis timed out after 60 seconds. Please try again.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI Logic multi-page analysis failed", e)
            BrainResult.Error(e.localizedMessage ?: "Unable to analyze document pages right now.")
        }
    }

    /**
     * Brings an image to life using Gemini Flash multimodal reasoning.
     * Generates a vivid cinematic narration, story, motion breakdown, and sensory description of what is happening inside the picture as if it came to life.
     */
    suspend fun bringImageToLife(
        bitmap: Bitmap,
        customPrompt: String? = null
    ): BrainResult {
        return try {
            val promptText = if (!customPrompt.isNullOrBlank()) {
                "Bring this image to life: $customPrompt. Describe it with vivid cinematic motion, sensory details, and storytelling as if the photo is moving and happening right now."
            } else {
                "Bring this image to life. Describe the scene as a living, breathing moment in motion. Narrate what is happening just before and after this snapshot, capturing the sounds, atmosphere, emotion, and action with vivid cinematic storytelling."
            }
            val response = withTimeout(TIMEOUT_MS) {
                visionModel.generateContent(
                    content {
                        image(bitmap)
                        text(promptText)
                    }
                )
            }
            val text = response.text?.trim().orEmpty()
            if (text.isNotBlank()) {
                BrainResult.Success(text)
            } else {
                BrainResult.Success("The image comes alive with vibrant energy and motion.")
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini bring image to life timed out", e)
            BrainResult.Error("Bringing image to life timed out. Please try again.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI Logic bring image to life failed", e)
            BrainResult.Error(e.localizedMessage ?: "Unable to bring image to life right now.")
        }
    }
}

