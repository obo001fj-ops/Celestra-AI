package com.example.voice

import com.example.data.api.CelestraLiveVoiceClient
import com.example.util.CelestraLanguageEngine
import com.example.util.CelestraOrbState
import com.example.util.CelestraPersonalityEngine
import com.example.util.EmotionTone
import com.example.util.LanguageCapabilityEntry
import com.example.util.LanguageCapabilityRegistry
import com.example.util.LanguageDetectionResult
import com.example.util.LaughTiming
import com.example.util.LaughterStyle
import com.example.util.NativePronunciationPlan
import com.example.util.TtsCapabilityTier
import com.example.util.VoiceCoreMode
import com.example.util.VoiceManager
import com.example.util.VoiceSettingsState
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

// ============================================================
// 1. LANGUAGE DETECTION ENGINE (CPU-ONLY DELEGATION TO FULL REGISTRY)
// ============================================================

interface LanguageDetector {
    fun detect(text: String, settings: VoiceSettingsState = VoiceSettingsState()): LanguageDetectionResult
}

/**
 * Delegates to [CelestraLanguageEngine] covering Urhobo, Yoruba, Igbo, Hausa,
 * Nigerian Pidgin/English, European, Asian, Arabic, and global languages + code-switching.
 */
class CelestraUnifiedLanguageDetector : LanguageDetector {
    override fun detect(text: String, settings: VoiceSettingsState): LanguageDetectionResult {
        return CelestraLanguageEngine.detectLanguageAndDialect(text, settings)
    }
}

// ============================================================
// 2. PERSONALITY ENGINE INTERFACE & IMPLEMENTATION
// ============================================================

interface PersonalityModel {
    suspend fun generate(
        input: ConversationInput,
        instructions: String,
        language: String,
        settings: VoiceSettingsState = VoiceSettingsState()
    ): PersonalityResponse
}

class CelestraDefaultPersonalityModel : PersonalityModel {

    override suspend fun generate(
        input: ConversationInput,
        instructions: String,
        language: String,
        settings: VoiceSettingsState
    ): PersonalityResponse {
        val detection = CelestraLanguageEngine.detectLanguageAndDialect(input.message, settings)
        val explicitLaugh = CelestraPersonalityEngine.isExplicitLaughterRequest(input.message)
        val draft = if (explicitLaugh) {
            "Right here with you!"
        } else {
            input.message.trim().ifBlank { "I'm here with you." }
        }
        return buildResponseFromDraft(
            replyText = draft,
            userInput = input.message,
            detectedLanguage = detection,
            settings = settings,
            languageOverride = language
        )
    }

    fun buildResponseFromDraft(
        replyText: String,
        userInput: String = "",
        detectedLanguage: LanguageDetectionResult,
        settings: VoiceSettingsState = VoiceSettingsState(),
        languageOverride: String? = null
    ): PersonalityResponse {
        val normalized = settings.normalized()
        val plan = CelestraPersonalityEngine.planConversationTurn(
            replyText = replyText,
            userInput = userInput,
            settings = normalized
        )
        val emotion = mapToneToV4Emotion(plan.emotion)
        val delivery = mapToDelivery(plan.emotion, normalized)
        val cleanSpeech = plan.spokenText
            .ifBlank { CelestraPersonalityEngine.stripStageDirectionsForSpeech(replyText) }
            .ifBlank { CelestraPersonalityEngine.stripStageDirections(replyText) }
            .ifBlank { "Right here with you." }

        val allowLaughter = !plan.isSeriousOrPainfulContext &&
            normalized.laughterEnabled &&
            plan.laughterStyle != null &&
            plan.timing != LaughTiming.NONE &&
            emotion != Emotion.SAD &&
            emotion != Emotion.SERIOUS

        val segments = buildList {
            if (allowLaughter && plan.timing == LaughTiming.BEFORE) {
                add(
                    VoiceSegment(
                        type = SegmentType.LAUGHTER,
                        text = null,
                        durationMs = 1500L,
                        emotion = Emotion.PLAYFUL,
                        delivery = Delivery.EXPRESSIVE
                    )
                )
                add(
                    VoiceSegment(
                        type = SegmentType.PAUSE,
                        durationMs = 180L,
                        emotion = emotion,
                        delivery = delivery
                    )
                )
            }

            val speechChunks = splitSpeechSegments(cleanSpeech)
            speechChunks.forEachIndexed { idx, chunk ->
                if (idx > 0) {
                    add(
                        VoiceSegment(
                            type = SegmentType.PAUSE,
                            durationMs = 140L,
                            emotion = emotion,
                            delivery = delivery
                        )
                    )
                }
                add(
                    VoiceSegment(
                        type = SegmentType.SPEECH,
                        text = chunk,
                        emotion = emotion,
                        delivery = delivery
                    )
                )
            }

            if (allowLaughter && plan.timing == LaughTiming.AFTER) {
                add(
                    VoiceSegment(
                        type = SegmentType.PAUSE,
                        durationMs = 160L,
                        emotion = emotion,
                        delivery = delivery
                    )
                )
                add(
                    VoiceSegment(
                        type = SegmentType.LAUGHTER,
                        text = null,
                        durationMs = 1600L,
                        emotion = Emotion.PLAYFUL,
                        delivery = Delivery.EXPRESSIVE
                    )
                )
            }
        }

        val resolvedLangTag = languageOverride?.takeIf { it.isNotBlank() }
            ?: detectedLanguage.resolvedForResponse.bcp47Tag

        return PersonalityResponse(
            text = cleanSpeech,
            emotion = emotion,
            language = resolvedLangTag,
            segments = segments
        )
    }

    private fun splitSpeechSegments(text: String, maxChunkChars: Int = 200): List<String> {
        val clean = text.trim()
        if (clean.length <= maxChunkChars) return listOf(clean)
        val sentences = clean.split(Regex("""(?<=[.!?。！？])\s+"""))
            .map { it.trim() }
            .filter { it.isNotBlank() }
        if (sentences.size <= 1 && clean.length <= maxChunkChars) return listOf(clean)

        val chunks = mutableListOf<String>()
        val current = StringBuilder()

        fun flushCurrent() {
            val s = current.toString().trim()
            if (s.isNotBlank()) chunks.add(s)
            current.clear()
        }

        val units = if (sentences.size > 1) sentences else listOf(clean)
        for (unit in units) {
            if (unit.length > maxChunkChars) {
                flushCurrent()
                var remaining = unit
                while (remaining.length > maxChunkChars) {
                    val splitAt = remaining.lastIndexOf(' ', startIndex = maxChunkChars)
                        .takeIf { it > maxChunkChars / 3 }
                        ?: maxChunkChars
                    chunks.add(remaining.substring(0, splitAt).trim())
                    remaining = remaining.substring(splitAt).trim()
                }
                if (remaining.isNotBlank()) {
                    current.append(remaining)
                }
            } else if (current.isEmpty()) {
                current.append(unit)
            } else if (current.length + 1 + unit.length <= maxChunkChars) {
                current.append(' ').append(unit)
            } else {
                flushCurrent()
                current.append(unit)
            }
        }
        flushCurrent()
        return chunks.ifEmpty { listOf(clean) }
    }

    companion object {
        fun mapToneToV4Emotion(tone: EmotionTone): Emotion = when (tone) {
            EmotionTone.HAPPINESS -> Emotion.HAPPY
            EmotionTone.EXCITEMENT,
            EmotionTone.CELEBRATING -> Emotion.EXCITED
            EmotionTone.SURPRISE -> Emotion.SURPRISED
            EmotionTone.HUMOUR -> Emotion.PLAYFUL
            EmotionTone.SADNESS -> Emotion.EMPATHETIC
            EmotionTone.FRUSTRATION -> Emotion.EMPATHETIC
            EmotionTone.SERIOUSNESS -> Emotion.SERIOUS
            EmotionTone.APOLOGIZING -> Emotion.EMPATHETIC
        }

        fun mapV4EmotionToTone(emotion: Emotion): EmotionTone = when (emotion) {
            Emotion.NEUTRAL,
            Emotion.HAPPY,
            Emotion.CURIOUS,
            Emotion.CONFIDENT -> EmotionTone.HAPPINESS
            Emotion.EXCITED -> EmotionTone.EXCITEMENT
            Emotion.SURPRISED -> EmotionTone.SURPRISE
            Emotion.PLAYFUL -> EmotionTone.HUMOUR
            Emotion.SAD,
            Emotion.EMPATHETIC -> EmotionTone.SADNESS
            Emotion.SERIOUS -> EmotionTone.SERIOUSNESS
        }

        fun mapToDelivery(tone: EmotionTone, settings: VoiceSettingsState): Delivery = when {
            tone == EmotionTone.EXCITEMENT || tone == EmotionTone.CELEBRATING -> Delivery.ENERGETIC
            tone == EmotionTone.SADNESS || tone == EmotionTone.APOLOGIZING -> Delivery.SOFT
            tone == EmotionTone.FRUSTRATION || settings.speed < 0.88f -> Delivery.CALM
            settings.expressiveness >= 0.78f -> Delivery.EXPRESSIVE
            else -> Delivery.CONVERSATIONAL
        }
    }
}

// ============================================================
// 3. SINGLE UNIFIED SPEECH PIPELINE INTERFACE
// ============================================================

data class UnifiedSpeechRequest(
    val voice: VoiceConfiguration = CELESTRA_VOICE,
    val language: LanguageCapabilityEntry,
    val pronunciationPlan: NativePronunciationPlan,
    val segments: List<VoiceSegment>,
    val settings: VoiceSettingsState = VoiceSettingsState(),
    val laughterStyle: LaughterStyle? = null,
    val awaitCompletion: Boolean = false,
    val preserveIdentity: Boolean = true
)

interface UnifiedSpeechProvider {
    suspend fun render(
        request: UnifiedSpeechRequest,
        onOrbStateChanged: (CelestraOrbState) -> Unit = {},
        onAudioLevel: (Float) -> Unit = {}
    ): AudioResult?

    fun pause() {}

    fun resume() {}
}

/**
 * The ONE exclusive speech synthesis pipeline for CELESTRA.
 * Routes ALL speech segments, conversational pauses, emotion/rate shaping, and Settings controls
 * exclusively through CELESTRA's built-in on-device Settings voice ([VoiceManager] +
 * [CelestraPersonalityEngine]).
 *
 * External cloud TTS providers (`gemini-3.1-flash-tts-preview`, `gemini-3.1-flash-live-preview`,
 * `/api/voice/speak`, `/api/voice/synthesize`) are permanently disconnected.
 */
class FirebaseUnifiedSpeechProvider(
    @Suppress("UNUSED_PARAMETER") private val liveVoiceClient: CelestraLiveVoiceClient? = null,
    private val voiceManager: VoiceManager? = null,
    @Suppress("UNUSED_PARAMETER") private val isOfflineProvider: () -> Boolean = { false },
    private val onLatencyReported: (ttsMs: Long, engineSource: String, sttMs: Long?, llmMs: Long?) -> Unit = { _, _, _, _ -> }
) : UnifiedSpeechProvider {

    @Volatile
    private var isPausedFlag: Boolean = false

    override fun pause() {
        isPausedFlag = true
        voiceManager?.pauseSpeaking()
    }

    override fun resume() {
        isPausedFlag = false
    }

    private suspend fun awaitWhilePaused(onOrbStateChanged: (CelestraOrbState) -> Unit, onAudioLevel: (Float) -> Unit) {
        if (!isPausedFlag) return
        onAudioLevel(0f)
        onOrbStateChanged(CelestraOrbState.IDLE)
        while (isPausedFlag && kotlinx.coroutines.currentCoroutineContext().isActive) {
            delay(50L)
        }
    }

    override suspend fun render(
        request: UnifiedSpeechRequest,
        onOrbStateChanged: (CelestraOrbState) -> Unit,
        onAudioLevel: (Float) -> Unit
    ): AudioResult? {
        require(request.preserveIdentity && request.voice.identity == CELESTRA_VOICE.identity) {
            "CELESTRA: Voice identity must remain locked to ${CELESTRA_VOICE.identity}."
        }
        val normalizedSettings = request.settings.normalized()
        require(normalizedSettings.profile.geminiVoiceName == CELESTRA_VOICE.geminiVoiceName) {
            "CELESTRA: Only the active Settings voice (${CELESTRA_VOICE.displayName}) may synthesize speech."
        }

        if (request.language.ttsTier == TtsCapabilityTier.TEXT_ONLY_HONEST_FALLBACK ||
            request.pronunciationPlan.shouldPreferTextOnly
        ) {
            onOrbStateChanged(CelestraOrbState.IDLE)
            return AudioResult(
                audioBuffer = ByteArray(0),
                mimeType = "text/plain",
                durationMs = 0L,
                voiceIdentity = CELESTRA_VOICE.identity,
                languageCode = request.language.bcp47Tag,
                limitationNotice = request.pronunciationPlan.honestLimitationNotice
                    ?: "${request.language.name} is displayed cleanly as text/gloss without synthetic speech."
            )
        }

        val manager = voiceManager
        if (manager == null) {
            onAudioLevel(0f)
            onOrbStateChanged(CelestraOrbState.IDLE)
            throw SpeechProviderTransientException(
                message = "CELESTRA's built-in Settings voice engine is unavailable right now. Tap Retry."
            )
        }

        manager.applyVoiceSettings(normalizedSettings)
        if (!manager.awaitReady()) {
            onAudioLevel(0f)
            onOrbStateChanged(CelestraOrbState.IDLE)
            throw SpeechProviderTransientException(
                message = "CELESTRA's built-in device voice engine is unavailable on this device. Check Text-to-Speech settings and tap Retry."
            )
        }

        val hasSpeechSegments = request.segments.any {
            it.type == SegmentType.SPEECH && !it.text.isNullOrBlank()
        }

        if (hasSpeechSegments &&
            manager.getOfflineSpeechCapability(request.language) == VoiceManager.OfflineTtsAvailability.TEXT_ONLY_UNSUPPORTED
        ) {
            onAudioLevel(0f)
            onOrbStateChanged(CelestraOrbState.IDLE)
            return AudioResult(
                audioBuffer = ByteArray(0),
                mimeType = "text/plain",
                durationMs = 0L,
                voiceIdentity = CELESTRA_VOICE.identity,
                languageCode = request.language.bcp47Tag,
                limitationNotice = "Local on-device voice pack for ${request.language.name} is not installed on this device; showing verified text instead of mispronouncing it in English."
            )
        }

        isPausedFlag = false
        var totalDurationMs = 0L
        var anySpoken = false
        val lastAudioBytes = byteArrayOf(1)
        val lastMimeType = "audio/x-android-tts"
        var engineLimitationNote: String? = request.pronunciationPlan.honestLimitationNotice

        for (segment in request.segments) {
            awaitWhilePaused(onOrbStateChanged, onAudioLevel)
            if (!kotlinx.coroutines.currentCoroutineContext().isActive) break

            when (segment.type) {
                SegmentType.PAUSE -> {
                    val scale = (1.0f / normalizedSettings.speed.coerceIn(0.75f, 1.35f))
                    val ms = ((segment.durationMs ?: 180L) * scale).toLong().coerceIn(40L, 2200L)
                    delay(ms)
                    totalDurationMs += ms
                }

                SegmentType.LAUGHTER, SegmentType.SIGH -> {
                    if (!normalizedSettings.laughterEnabled ||
                        segment.emotion == Emotion.SAD ||
                        segment.emotion == Emotion.SERIOUS
                    ) {
                        continue
                    }
                    // Built-in on-device TTS cannot generate organic non-verbal breathy laughter audio,
                    // and CELESTRA never pronounces "haha" or "*chuckle*" literally.
                    // Drive visual LAUGHING orb warmth + natural conversational pause cleanly.
                    val reactionMs = if (hasSpeechSegments) 480L else 900L
                    onOrbStateChanged(CelestraOrbState.LAUGHING)
                    onAudioLevel(0.45f)
                    delay(reactionMs / 2)
                    onAudioLevel(0.68f)
                    delay(reactionMs / 2)
                    onAudioLevel(0f)
                    totalDurationMs += reactionMs

                    if (!hasSpeechSegments) {
                        engineLimitationNote =
                            "CELESTRA's built-in on-device voice animates playful laughter and pauses without synthetic 'haha' speech (external neural laughter cloud endpoint disconnected)."
                        onOrbStateChanged(CelestraOrbState.IDLE)
                        return AudioResult(
                            audioBuffer = ByteArray(0),
                            mimeType = "text/plain",
                            durationMs = totalDurationMs,
                            voiceIdentity = CELESTRA_VOICE.identity,
                            languageCode = request.language.bcp47Tag,
                            limitationNotice = engineLimitationNote
                        )
                    }
                }

                SegmentType.SPEECH -> {
                    val segmentText = segment.text?.trim().orEmpty()
                    if (segmentText.isBlank()) continue
                    val tone = CelestraDefaultPersonalityModel.mapV4EmotionToTone(segment.emotion)

                    var spokenThisChunk = false
                    while (!spokenThisChunk && kotlinx.coroutines.currentCoroutineContext().isActive) {
                        awaitWhilePaused(onOrbStateChanged, onAudioLevel)
                        val ttsStartNs = System.nanoTime()
                        onOrbStateChanged(CelestraOrbState.SPEAKING)
                        onAudioLevel(0.62f)
                        val outcome = manager.speakSegmentAndAwait(
                            text = segmentText,
                            targetLanguage = request.language,
                            queueMode = android.speech.tts.TextToSpeech.QUEUE_FLUSH,
                            emotionTone = tone
                        )
                        onAudioLevel(0f)

                        when (outcome) {
                            VoiceManager.UtteranceOutcome.SPOKEN -> {
                                spokenThisChunk = true
                                anySpoken = true
                                val elapsedMs = ((System.nanoTime() - ttsStartNs) / 1_000_000L).coerceAtLeast(1L)
                                totalDurationMs += maxOf(elapsedMs, (segmentText.length * 52L).coerceAtLeast(400L))
                                onLatencyReported(
                                    elapsedMs,
                                    "CELESTRA Built-in Voice (On-Device)",
                                    null,
                                    null
                                )
                            }
                            VoiceManager.UtteranceOutcome.PAUSED -> {
                                // Stay on this exact chunk while paused; resume loop will re-speak cleanly
                                awaitWhilePaused(onOrbStateChanged, onAudioLevel)
                            }
                            VoiceManager.UtteranceOutcome.STOPPED -> {
                                onOrbStateChanged(CelestraOrbState.IDLE)
                                return null
                            }
                            VoiceManager.UtteranceOutcome.FAILED -> {
                                onOrbStateChanged(CelestraOrbState.IDLE)
                                throw SpeechProviderTransientException(
                                    message = manager.lastSpeechLimitation.value
                                        ?: "CELESTRA's built-in voice could not play audio. Tap Retry."
                                )
                            }
                        }
                    }
                }
            }
        }

        onAudioLevel(0f)
        onOrbStateChanged(CelestraOrbState.IDLE)
        return if (anySpoken) {
            AudioResult(
                audioBuffer = lastAudioBytes,
                mimeType = lastMimeType,
                durationMs = totalDurationMs,
                voiceIdentity = CELESTRA_VOICE.identity,
                languageCode = request.language.bcp47Tag,
                limitationNotice = engineLimitationNote
            )
        } else {
            null
        }
    }
}

internal fun resolveLanguageEntryFromTag(tag: String): LanguageCapabilityEntry {
    return LanguageCapabilityRegistry.getByCode(tag)
        ?: LanguageCapabilityRegistry.getOrResolveDynamic(tag)
}
