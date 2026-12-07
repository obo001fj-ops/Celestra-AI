package com.example.voice

import com.example.data.api.CelestraLiveVoiceClient
import com.example.util.CelestraLanguageEngine
import com.example.util.CelestraOrbState
import com.example.util.CelestraPersonalityEngine
import com.example.util.EmotionTone
import com.example.util.LanguageDetectionResult
import com.example.util.LaughterStyle
import com.example.util.VoiceManager
import com.example.util.VoiceSettingsState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

// ============================================================
// 1. UNIFIED VOICE ENGINE (ONE PIPELINE, ZERO VOICE SWITCHING)
// ============================================================

class CelestraUnifiedVoiceEngine(
    private val speechProvider: UnifiedSpeechProvider,
    private val liveVoiceClient: CelestraLiveVoiceClient? = null,
    private val voiceManager: VoiceManager? = null
) {
    private val generationCounter = AtomicLong(0L)

    private val _voiceGuardStatus = MutableStateFlow(
        "Unified Voice: ${CELESTRA_VOICE.displayName} (${CELESTRA_VOICE.identity})"
    )
    val voiceGuardStatus: StateFlow<String> = _voiceGuardStatus.asStateFlow()

    private val _lastLimitationNotice = MutableStateFlow<String?>(null)
    val lastLimitationNotice: StateFlow<String?> = _lastLimitationNotice.asStateFlow()

    @Volatile
    private var activePlaybackJob: Job? = null

    fun buildPreviewSample(): String {
        return "Hey! I'm CELESTRA — your warm, expressive companion. No matter what language we speak, my voice stays naturally me."
    }

    fun launchSpeak(
        scope: CoroutineScope,
        text: String,
        settings: VoiceSettingsState,
        userQuestion: String = "",
        isOffline: Boolean = false,
        awaitCompletion: Boolean = true,
        onEmotionUpdated: (EmotionTone) -> Unit = {},
        onLaughterUpdated: (LaughterStyle?) -> Unit = {},
        onLanguageUpdated: (LanguageDetectionResult) -> Unit = {},
        onOrbStateChanged: (CelestraOrbState) -> Unit = {},
        onAudioLevel: (Float) -> Unit = {}
    ): Job {
        val token = generationCounter.incrementAndGet()
        val job = scope.launch {
            speakTextSynchronously(
                text = text,
                settings = settings,
                userQuestion = userQuestion,
                isOffline = isOffline,
                expectedToken = token,
                awaitCompletion = awaitCompletion,
                onEmotionUpdated = onEmotionUpdated,
                onLaughterUpdated = onLaughterUpdated,
                onLanguageUpdated = onLanguageUpdated,
                onOrbStateChanged = onOrbStateChanged,
                onAudioLevel = onAudioLevel
            )
        }
        activePlaybackJob = job
        return job
    }

    suspend fun speakTextSynchronously(
        text: String,
        settings: VoiceSettingsState,
        userQuestion: String = "",
        isOffline: Boolean = false,
        expectedToken: Long? = null,
        awaitCompletion: Boolean = false,
        onEmotionUpdated: (EmotionTone) -> Unit = {},
        onLaughterUpdated: (LaughterStyle?) -> Unit = {},
        onLanguageUpdated: (LanguageDetectionResult) -> Unit = {},
        onOrbStateChanged: (CelestraOrbState) -> Unit = {},
        onAudioLevel: (Float) -> Unit = {}
    ): AudioResult? {
        val token = expectedToken ?: generationCounter.get()
        if (expectedToken != null && generationCounter.get() != token) return null

        val normalized = settings.normalized()
        val detection = CelestraLanguageEngine.detectLanguageAndDialect(
            rawInput = userQuestion.ifBlank { text },
            settings = normalized
        )
        val pronunciationPlan = CelestraLanguageEngine.buildPronunciationPlan(
            detection = detection,
            isOffline = isOffline
        )
        onLanguageUpdated(detection)

        val personalityModel = CelestraDefaultPersonalityModel()
        val response = personalityModel.buildResponseFromDraft(
            replyText = text,
            userInput = userQuestion,
            detectedLanguage = detection,
            settings = normalized
        )
        val tone = CelestraDefaultPersonalityModel.mapV4EmotionToTone(response.emotion)
        onEmotionUpdated(tone)

        val plan = CelestraPersonalityEngine.planConversationTurn(
            replyText = text,
            userInput = userQuestion,
            settings = normalized
        )
        val hasLaughter = response.segments.any { it.type == SegmentType.LAUGHTER }
        onLaughterUpdated(if (hasLaughter) plan.laughterStyle else null)

        _voiceGuardStatus.value = "Unified Voice: ${CELESTRA_VOICE.displayName} • ${detection.resolvedForResponse.name}"
        _lastLimitationNotice.value = pronunciationPlan.honestLimitationNotice

        return speak(
            response = response,
            settings = normalized,
            laughterStyle = plan.laughterStyle,
            isOffline = isOffline,
            awaitCompletion = awaitCompletion,
            onOrbStateChanged = onOrbStateChanged,
            onAudioLevel = onAudioLevel
        )
    }

    suspend fun speak(
        response: PersonalityResponse,
        settings: VoiceSettingsState = VoiceSettingsState(),
        laughterStyle: LaughterStyle? = null,
        isOffline: Boolean = false,
        awaitCompletion: Boolean = false,
        onOrbStateChanged: (CelestraOrbState) -> Unit = {},
        onAudioLevel: (Float) -> Unit = {}
    ): AudioResult? {
        validateResponse(response)

        val normalized = settings.normalized()
        val langEntry = resolveLanguageEntryFromTag(response.language)
        val detection = CelestraLanguageEngine.detectLanguageAndDialect(response.text, normalized)
            .copy(resolvedForResponse = langEntry)
        val pronunciationPlan = CelestraLanguageEngine.buildPronunciationPlan(
            detection = detection,
            isOffline = isOffline
        )

        val request = UnifiedSpeechRequest(
            voice = CELESTRA_VOICE,
            language = langEntry,
            pronunciationPlan = pronunciationPlan,
            segments = response.segments,
            settings = normalized,
            laughterStyle = laughterStyle,
            awaitCompletion = awaitCompletion,
            preserveIdentity = true
        )

        val result = speechProvider.render(
            request = request,
            onOrbStateChanged = onOrbStateChanged,
            onAudioLevel = onAudioLevel
        )
        if (result?.limitationNotice != null) {
            _lastLimitationNotice.value = result.limitationNotice
        }
        return result
    }

    suspend fun playStandaloneLaughter(
        style: LaughterStyle? = null,
        settings: VoiceSettingsState = VoiceSettingsState(),
        activeEmotion: Emotion = Emotion.PLAYFUL,
        isOffline: Boolean = false,
        awaitCompletion: Boolean = false,
        onOrbStateChanged: (CelestraOrbState) -> Unit = {},
        onAudioLevel: (Float) -> Unit = {}
    ): AudioResult? {
        val normalized = settings.normalized()
        if (!normalized.laughterEnabled ||
            activeEmotion == Emotion.SAD ||
            activeEmotion == Emotion.SERIOUS
        ) {
            _lastLimitationNotice.value = "Laughter suppressed respectfully for active context/settings."
            return null
        }

        val chosenStyle = style ?: LaughterStyle.SOFT_CHUCKLE
        val langEntry = normalized.effectiveLanguageEntry()
            ?: CelestraLanguageEngine.detectLanguageAndDialect("", normalized).resolvedForResponse
        val detection = CelestraLanguageEngine.detectLanguageAndDialect("", normalized)
        val pronunciationPlan = CelestraLanguageEngine.buildPronunciationPlan(detection, isOffline = isOffline)

        val request = UnifiedSpeechRequest(
            voice = CELESTRA_VOICE,
            language = langEntry,
            pronunciationPlan = pronunciationPlan,
            segments = listOf(
                VoiceSegment(
                    type = SegmentType.LAUGHTER,
                    text = null,
                    durationMs = 1500L,
                    emotion = Emotion.PLAYFUL,
                    delivery = Delivery.EXPRESSIVE
                )
            ),
            settings = normalized,
            laughterStyle = chosenStyle,
            awaitCompletion = awaitCompletion,
            preserveIdentity = true
        )

        val result = speechProvider.render(
            request = request,
            onOrbStateChanged = onOrbStateChanged,
            onAudioLevel = onAudioLevel
        )
        if (result?.limitationNotice != null) {
            _lastLimitationNotice.value = result.limitationNotice
        }
        return result
    }

    fun pauseSpeech(onOrbStateChanged: ((CelestraOrbState) -> Unit)? = null) {
        speechProvider.pause()
        onOrbStateChanged?.invoke(CelestraOrbState.IDLE)
    }

    fun resumeSpeech(onOrbStateChanged: ((CelestraOrbState) -> Unit)? = null) {
        speechProvider.resume()
        onOrbStateChanged?.invoke(CelestraOrbState.SPEAKING)
    }

    fun updateRuntimeAudioSettings(settings: VoiceSettingsState) {
        val normalized = settings.normalized()
        voiceManager?.applyVoiceSettings(normalized)
        _voiceGuardStatus.value = "Built-in Settings Voice: ${CELESTRA_VOICE.displayName} (${CELESTRA_VOICE.identity})"
    }

    fun stopAllSpeech(onOrbStateChanged: ((CelestraOrbState) -> Unit)? = null) {
        generationCounter.incrementAndGet()
        activePlaybackJob?.cancel()
        activePlaybackJob = null
        voiceManager?.stopSpeaking()
        onOrbStateChanged?.invoke(CelestraOrbState.IDLE)
    }

    fun releaseResources(onOrbStateChanged: ((CelestraOrbState) -> Unit)? = null) {
        stopAllSpeech(onOrbStateChanged)
        liveVoiceClient?.release()
        voiceManager?.shutdown()
    }
}

// ============================================================
// 2. CONVERSATION MEMORY & CONTINUITY (MAX 50 PER SESSION)
// ============================================================

class CelestraConversationManager(
    private val maxHistoryPerSession: Int = 50
) {
    private val history = mutableMapOf<String, MutableList<PersonalityResponse>>()

    @Synchronized
    fun addTurn(sessionId: String, response: PersonalityResponse) {
        val list = history.getOrPut(sessionId) { mutableListOf() }
        list.add(response)
        while (list.size > maxHistoryPerSession) {
            list.removeAt(0)
        }
    }

    @Synchronized
    fun getHistory(sessionId: String): List<PersonalityResponse> {
        return history[sessionId]?.toList() ?: emptyList()
    }

    @Synchronized
    fun clearSession(sessionId: String) {
        history.remove(sessionId)
    }
}

// ============================================================
// 3. MAIN CELESTRA v4.0 RUNTIME CONTROLLER
// ============================================================

data class CelestraTurnResult(
    val response: PersonalityResponse,
    val detectedLanguage: LanguageDetectionResult,
    val audio: AudioResult?
)

class CelestraV4(
    private val languageDetector: LanguageDetector = CelestraUnifiedLanguageDetector(),
    private val personalityModel: PersonalityModel = CelestraDefaultPersonalityModel(),
    private val speechProvider: UnifiedSpeechProvider,
    val conversationManager: CelestraConversationManager = CelestraConversationManager(),
    val voiceEngine: CelestraUnifiedVoiceEngine = CelestraUnifiedVoiceEngine(speechProvider)
) {
    val config: CelestraV4Config = CELESTRA_V4_CONFIG
    val permanentVoice: VoiceConfiguration = CELESTRA_VOICE

    suspend fun respond(
        input: ConversationInput,
        settings: VoiceSettingsState = VoiceSettingsState(),
        isOffline: Boolean = false,
        onOrbStateChanged: (CelestraOrbState) -> Unit = {},
        onAudioLevel: (Float) -> Unit = {}
    ): CelestraTurnResult {
        val detection = languageDetector.detect(input.message, settings)
        val detectedCode = detection.resolvedForResponse.bcp47Tag

        val response = personalityModel.generate(
            input = input,
            instructions = PERSONALITY_INSTRUCTIONS,
            language = detectedCode,
            settings = settings
        )

        validateResponse(response)
        conversationManager.addTurn(input.sessionId, response)

        val audio = voiceEngine.speak(
            response = response,
            settings = settings,
            isOffline = isOffline,
            awaitCompletion = false,
            onOrbStateChanged = onOrbStateChanged,
            onAudioLevel = onAudioLevel
        )

        return CelestraTurnResult(
            response = response,
            detectedLanguage = detection,
            audio = audio
        )
    }
}
