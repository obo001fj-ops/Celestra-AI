package com.example.voice

import java.util.Locale

/* ============================================================
   CELESTRA SOFTWARE CPU v4.0
   UNIFIED HUMAN VOICE ARCHITECTURE
   CPU-ONLY ORCHESTRATION | SINGLE VOICE IDENTITY

   REMOVED:
   - Six competing voice options
   - Independent voice controllers
   - Competing speech synthesis pipelines

   PRESERVED:
   - Human personality
   - Emotional expression
   - Laughter and reactions
   - Multilingual communication
   - Natural pronunciation and rhythm
   ============================================================ */

// ============================================================
// 1. CORE TYPES
// ============================================================

enum class Emotion(val id: String) {
    NEUTRAL("neutral"),
    HAPPY("happy"),
    EXCITED("excited"),
    SAD("sad"),
    CURIOUS("curious"),
    SURPRISED("surprised"),
    EMPATHETIC("empathetic"),
    CONFIDENT("confident"),
    PLAYFUL("playful"),
    SERIOUS("serious");

    companion object {
        fun fromId(raw: String?): Emotion {
            val clean = raw?.trim()?.lowercase(Locale.US) ?: return NEUTRAL
            return entries.firstOrNull { it.id == clean } ?: NEUTRAL
        }
    }
}

enum class Delivery(val id: String) {
    CONVERSATIONAL("conversational"),
    WHISPER("whisper"),
    SOFT("soft"),
    ENERGETIC("energetic"),
    CALM("calm"),
    EXPRESSIVE("expressive");

    companion object {
        fun fromId(raw: String?): Delivery {
            val clean = raw?.trim()?.lowercase(Locale.US) ?: return CONVERSATIONAL
            return entries.firstOrNull { it.id == clean } ?: CONVERSATIONAL
        }
    }
}

enum class SegmentType(val id: String) {
    SPEECH("speech"),
    LAUGHTER("laughter"),
    PAUSE("pause"),
    SIGH("sigh");

    companion object {
        fun fromId(raw: String?): SegmentType {
            val clean = raw?.trim()?.lowercase(Locale.US) ?: return SPEECH
            return entries.firstOrNull { it.id == clean } ?: SPEECH
        }
    }
}

data class VoiceSegment(
    val type: SegmentType,
    val text: String? = null,
    val durationMs: Long? = null,
    val emotion: Emotion = Emotion.NEUTRAL,
    val delivery: Delivery = Delivery.CONVERSATIONAL
)

data class ConversationInput(
    val userId: String,
    val sessionId: String,
    val message: String,
    val timestamp: Long = System.currentTimeMillis()
)

data class PersonalityResponse(
    val text: String,
    val emotion: Emotion,
    val language: String,
    val segments: List<VoiceSegment>
)

data class AudioResult(
    val audioBuffer: ByteArray,
    val mimeType: String,
    val durationMs: Long,
    val voiceIdentity: String = CELESTRA_VOICE.identity,
    val languageCode: String = "en-US",
    val limitationNotice: String? = null
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AudioResult) return false
        return audioBuffer.contentEquals(other.audioBuffer) &&
            mimeType == other.mimeType &&
            durationMs == other.durationMs &&
            voiceIdentity == other.voiceIdentity &&
            languageCode == other.languageCode &&
            limitationNotice == other.limitationNotice
    }

    override fun hashCode(): Int {
        var result = audioBuffer.contentHashCode()
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + durationMs.hashCode()
        result = 31 * result + voiceIdentity.hashCode()
        result = 31 * result + languageCode.hashCode()
        result = 31 * result + (limitationNotice?.hashCode() ?: 0)
        return result
    }
}

// ============================================================
// 2. SINGLE PERMANENT CELESTRA VOICE IDENTITY
// ============================================================

data class VoiceConfiguration(
    val identity: String = "CELESTRA_UNIFIED_VOICE",
    val displayName: String = "CELESTRA",
    val personality: String = "Natural, warm, expressive and conversational",
    val languageMode: String = "automatic",
    val geminiVoiceName: String = "Sulafat",
    val style: String = "Natural, warm, expressive and conversational"
)

val CELESTRA_VOICE = VoiceConfiguration()

// ============================================================
// 3. SYSTEM CONFIGURATION GUARANTEES
// ============================================================

data class CelestraV4Config(
    val version: String = "4.0",
    val architecture: String = "CELESTRA Unified Human Voice",
    val cpuOnlyOrchestration: Boolean = true,
    val voiceIdentityCount: Int = 1,
    val speechPipelineCount: Int = 1,
    val independentVoiceSelectors: Boolean = false,
    val automaticVoiceSwitching: Boolean = false,
    val preservesPersonality: Boolean = true,
    val preservesEmotionalExpression: Boolean = true,
    val preservesLaughter: Boolean = true,
    val preservesMultilingualSupport: Boolean = true
)

val CELESTRA_V4_CONFIG = CelestraV4Config()

data class CelestraV41Config(
    val version: String = "4.1",
    val architecture: String = "CELESTRA Unified Continuous Personality Voice",
    val voiceIdentityCount: Int = 1,
    val speechPipelineCount: Int = 1,
    val independentVoiceSelectors: Boolean = false,
    val automaticVoiceSwitching: Boolean = false,
    val orderedPlaybackQueue: Boolean = true,
    val duplicatePlaybackPrevention: Boolean = true,
    val http429CooldownRecovery: Boolean = true,
    val singleAuthoritativeEngine: Boolean = true
)

val CELESTRA_V4_1_CONFIG = CelestraV41Config()

enum class SpeechDeliveryStatus {
    SPOKEN,
    TEXT_ONLY,
    COOLDOWN_DEFERRED,
    PROVIDER_FAILED,
    DUPLICATE_SKIPPED,
    CANCELLED,
    DISABLED
}

data class SpeechDeliveryOutcome(
    val status: SpeechDeliveryStatus,
    val responseId: String,
    val audio: AudioResult? = null,
    val limitationNotice: String? = null,
    val retryAfterMs: Long = 0L,
    val voiceIdentity: String = CELESTRA_VOICE.identity
)

data class VoiceQueueState(
    val voiceIdentity: String = CELESTRA_VOICE.identity,
    val pendingCount: Int = 0,
    val isSpeaking: Boolean = false,
    val isPaused: Boolean = false,
    val activeResponseId: String? = null,
    val spokenCount: Int = 0,
    val textOnlyCount: Int = 0,
    val failedCount: Int = 0,
    val cooldownDeferredCount: Int = 0,
    val droppedDuplicateCount: Int = 0,
    val interruptedCount: Int = 0,
    val inCooldown: Boolean = false,
    val cooldownRemainingMs: Long = 0L,
    val lastOutcome: SpeechDeliveryOutcome? = null,
    val lastLimitationNotice: String? = null,
    val lastError: String? = null,
    val canRetry: Boolean = false,
    val lastRetryableText: String? = null,
    val activeSegmentCount: Int = 0,
    val audioResourcesReleased: Boolean = true
)

class SpeechProviderRateLimitException(
    val retryAfterMs: Long = 15_000L,
    override val message: String = "Speech provider rate-limited (HTTP 429).",
    cause: Throwable? = null
) : RuntimeException(message, cause)

class SpeechProviderTransientException(
    override val message: String = "Speech provider temporarily unavailable.",
    cause: Throwable? = null
) : RuntimeException(message, cause)

enum class LatencyHealthStatus(val label: String) {
    READY("Ready"),
    OPTIMAL("Optimal"),
    FAIR("Fair"),
    SLOW("Slow")
}

data class VoicePipelineLatencyState(
    val sttLatencyMs: Long? = null,
    val llmLatencyMs: Long? = null,
    val ttsLatencyMs: Long? = null,
    val engineSource: String = "CELESTRA Built-in Voice (On-Device)",
    val isSelfHostedConfigured: Boolean = false,
    val updatedAtMs: Long = 0L
) {
    val totalPipelineMs: Long?
        get() {
            val parts = listOfNotNull(sttLatencyMs, llmLatencyMs, ttsLatencyMs)
            return if (parts.isEmpty()) null else parts.sum()
        }

    val healthStatus: LatencyHealthStatus
        get() {
            val total = totalPipelineMs ?: return LatencyHealthStatus.READY
            return when {
                total <= 700L -> LatencyHealthStatus.OPTIMAL
                total <= 1500L -> LatencyHealthStatus.FAIR
                else -> LatencyHealthStatus.SLOW
            }
        }
}

// ============================================================
// 4. PERSONALITY & BEHAVIORAL CONTROL
// ============================================================

val PERSONALITY_INSTRUCTIONS: String = """
You are CELESTRA.
You have ONE unified human voice identity: ${CELESTRA_VOICE.identity}.

Rules:
1. Speak like a real human with natural warmth, rhythm and pauses.
2. Express emotions dynamically based on context.
3. Produce genuine laughter when appropriate or requested.
   - Never substitute jokes for an explicit laughter request.
   - Never read words like "haha" or "*chuckle*" literally.
4. Detect and adapt seamlessly to any user language.
5. Maintain accurate pronunciation, stress and natural flow in every language.
6. Keep your personality and voice identity completely consistent across all languages.
7. Never switch to an unrelated voice or synthetic persona.
""".trimIndent()

// ============================================================
// 5. STRUCTURED RESPONSE VALIDATOR
// ============================================================

fun validateResponse(response: PersonalityResponse) {
    if (response.text.isBlank()) {
        throw IllegalArgumentException("Response text cannot be empty.")
    }
    if (response.language.isBlank()) {
        throw IllegalArgumentException("Detected language is required.")
    }
    if (response.segments.isEmpty()) {
        throw IllegalArgumentException("At least one VoiceSegment is required.")
    }

    for (segment in response.segments) {
        if (segment.type == SegmentType.SPEECH && segment.text.isNullOrBlank()) {
            throw IllegalArgumentException("Speech segment text cannot be empty.")
        }
        if (segment.type == SegmentType.LAUGHTER && !segment.text.isNullOrBlank()) {
            throw IllegalArgumentException("Laughter is a separate audio event.")
        }
        val duration = segment.durationMs
        if (duration != null && duration < 0L) {
            throw IllegalArgumentException("Segment durationMs must be non-negative.")
        }
    }
}
