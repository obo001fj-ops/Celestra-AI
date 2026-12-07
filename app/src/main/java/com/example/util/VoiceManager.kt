package com.example.util

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class VoiceManager(private val context: Context) : TextToSpeech.OnInitListener {

    enum class UtteranceOutcome {
        SPOKEN,
        PAUSED,
        STOPPED,
        FAILED
    }

    enum class OfflineTtsAvailability {
        NATIVE_LOCALE_AVAILABLE,
        TEXT_ONLY_UNSUPPORTED
    }

    private var tts: TextToSpeech? = null
    @Volatile
    private var isTtsReady = false
    @Volatile
    private var ttsInitFailed = false
    @Volatile
    private var ttsInitCompleted = CompletableDeferred<Boolean>()
    @Volatile
    private var pauseRequestedFlag = false
    @Volatile
    private var lockedVoiceName: String? = null

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _voiceRmsLevel = MutableStateFlow(0f)
    val voiceRmsLevel: StateFlow<Float> = _voiceRmsLevel.asStateFlow()

    private val _speechRecognized = MutableStateFlow<String?>(null)
    val speechRecognized: StateFlow<String?> = _speechRecognized.asStateFlow()

    private val _voiceStatus = MutableStateFlow("Initializing CELESTRA Built-in Voice...")
    val voiceStatus: StateFlow<String> = _voiceStatus.asStateFlow()

    private var speechRecognizer: SpeechRecognizer? = null

    private val _speechRate = MutableStateFlow(CelestraVoiceProfile.CELESTRA_UNIFIED.defaultSpeed)
    val speechRate: StateFlow<Float> = _speechRate.asStateFlow()

    private val _voiceSettings = MutableStateFlow(VoiceSettingsState())
    val voiceSettings: StateFlow<VoiceSettingsState> = _voiceSettings.asStateFlow()

    private val _lastSpeechLimitation = MutableStateFlow<String?>(null)
    val lastSpeechLimitation: StateFlow<String?> = _lastSpeechLimitation.asStateFlow()

    @Volatile
    private var customPitchOverride: Float? = CelestraVoiceProfile.CELESTRA_UNIFIED.fallbackPitch

    @Volatile
    private var customVolume: Float = 0.90f

    @Volatile
    private var activeUtteranceGeneration: Long = 0L

    private val utteranceWaiters = ConcurrentHashMap<String, CompletableDeferred<UtteranceOutcome>>()

    init {
        initializeBuiltInTts()
    }

    private fun initializeBuiltInTts() {
        isTtsReady = false
        ttsInitFailed = false
        ttsInitCompleted = CompletableDeferred()
        tts = runCatching { TextToSpeech(context.applicationContext ?: context, this) }.getOrNull()
        if (tts == null) {
            ttsInitFailed = true
            ttsInitCompleted.complete(false)
            _lastSpeechLimitation.value = "Built-in Android Text-to-Speech service is unavailable on this device."
            _voiceStatus.value = _lastSpeechLimitation.value!!
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            isTtsReady = true
            ttsInitFailed = false
            attachUtteranceListener()
            applyProfileToEngine()
            ttsInitCompleted.complete(true)
        } else {
            isTtsReady = false
            ttsInitFailed = true
            _lastSpeechLimitation.value = "Built-in CELESTRA device voice engine failed to initialize (status $status)."
            _voiceStatus.value = _lastSpeechLimitation.value!!
            ttsInitCompleted.complete(false)
        }
    }

    private fun attachUtteranceListener() {
        runCatching {
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _isSpeaking.value = true
                    _voiceStatus.value = "Speaking with CELESTRA Built-in Voice..."
                }

                override fun onDone(utteranceId: String?) {
                    _isSpeaking.value = false
                    utteranceId?.let { id ->
                        utteranceWaiters.remove(id)?.complete(UtteranceOutcome.SPOKEN)
                    }
                    _voiceStatus.value = "CELESTRA Built-in Voice Ready"
                }

                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                    _isSpeaking.value = false
                    val outcome = if (pauseRequestedFlag) UtteranceOutcome.PAUSED else UtteranceOutcome.STOPPED
                    utteranceId?.let { id ->
                        utteranceWaiters.remove(id)?.complete(outcome)
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    _isSpeaking.value = false
                    val outcome = if (pauseRequestedFlag) UtteranceOutcome.PAUSED else UtteranceOutcome.FAILED
                    utteranceId?.let { id ->
                        utteranceWaiters.remove(id)?.complete(outcome)
                    }
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    _isSpeaking.value = false
                    val outcome = if (pauseRequestedFlag) UtteranceOutcome.PAUSED else UtteranceOutcome.FAILED
                    utteranceId?.let { id ->
                        utteranceWaiters.remove(id)?.complete(outcome)
                    }
                }
            })
        }
    }

    suspend fun awaitReady(timeoutMs: Long = 1_500L): Boolean {
        if (isTtsReady) return true
        if (ttsInitFailed) {
            // Allow an explicit re-initialization attempt when the user retries
            runCatching { tts?.shutdown() }
            initializeBuiltInTts()
        }
        return withTimeoutOrNull(timeoutMs) {
            ttsInitCompleted.await()
        } ?: isTtsReady
    }

    fun isSpeechEngineReady(): Boolean = isTtsReady && tts != null

    fun getOfflineSpeechCapability(languageEntry: LanguageCapabilityEntry?): OfflineTtsAvailability {
        if (languageEntry == null) return OfflineTtsAvailability.NATIVE_LOCALE_AVAILABLE
        if (languageEntry.ttsTier == TtsCapabilityTier.TEXT_ONLY_HONEST_FALLBACK) {
            return OfflineTtsAvailability.TEXT_ONLY_UNSUPPORTED
        }
        val tag = languageEntry.offlineLocaleTag ?: return OfflineTtsAvailability.TEXT_ONLY_UNSUPPORTED
        if (!isTtsReady || tts == null) return OfflineTtsAvailability.TEXT_ONLY_UNSUPPORTED
        val locale = Locale.forLanguageTag(tag)
        val avail = runCatching { tts?.isLanguageAvailable(locale) }.getOrNull() ?: TextToSpeech.LANG_NOT_SUPPORTED
        return if (avail >= TextToSpeech.LANG_AVAILABLE) {
            OfflineTtsAvailability.NATIVE_LOCALE_AVAILABLE
        } else {
            OfflineTtsAvailability.TEXT_ONLY_UNSUPPORTED
        }
    }

    private fun selectMatchingSystemVoice(
        profile: CelestraVoiceProfile,
        desiredLocale: Locale
    ): Voice? {
        val targetLang = desiredLocale.language.lowercase(Locale.US).ifBlank { "en" }
        val voices = try {
            // Strictly prefer local on-device voices so Android TTS never relies on cloud/network voices
            val localOnly = tts?.voices.orEmpty().filter { !it.isNetworkConnectionRequired }
            localOnly.filter { it.locale.language.equals(targetLang, ignoreCase = true) }
                .ifEmpty {
                    if (targetLang == "en") localOnly.filter { it.locale.language == "en" } else emptyList()
                }
        } catch (_: Exception) {
            emptyList()
        }
        if (voices.isEmpty()) return null

        val previouslyLocked = lockedVoiceName?.let { savedName ->
            voices.firstOrNull { it.name == savedName }
        }
        if (previouslyLocked != null) return previouslyLocked

        val idx = selectCompatibleSystemVoiceIndex(
            profile = profile,
            candidateNamesAndLangs = voices.map { it.name to it.locale.language },
            desiredLocale = desiredLocale
        ) ?: return null
        return voices.getOrNull(idx)?.also { chosen ->
            lockedVoiceName = chosen.name
        }
    }

    private fun selectCompatibleSystemVoiceIndex(
        profile: CelestraVoiceProfile,
        candidateNamesAndLangs: List<Pair<String, String>>,
        desiredLocale: Locale
    ): Int? {
        if (candidateNamesAndLangs.isEmpty()) return null
        val desiredLang = desiredLocale.language.lowercase(Locale.US)
        val isFemale = profile.isFemale
        val feminineTokens = listOf("female", "woman", "sfg", "tpf", "sfb", "lnh", "iob", "rjs", "esd")
        val masculineTokens = listOf("male", "man", "iom", "iol", "sfd", "tpb", "gba", "kpn")

        val langMatches = candidateNamesAndLangs.withIndex().filter { (_, pair) ->
            pair.second.equals(desiredLang, ignoreCase = true)
        }
        val pool = langMatches.ifEmpty { candidateNamesAndLangs.withIndex().toList() }

        val genderMatched = pool.firstOrNull { (_, pair) ->
            val low = pair.first.lowercase(Locale.US)
            if (isFemale) {
                feminineTokens.any { low.contains(it) } && masculineTokens.none { low.contains("-$it-") || low.endsWith("-$it") }
            } else {
                masculineTokens.any { low.contains(it) }
            }
        }
        if (genderMatched != null) return genderMatched.index

        val nonOpposite = pool.firstOrNull { (_, pair) ->
            val low = pair.first.lowercase(Locale.US)
            if (isFemale) {
                masculineTokens.none { token -> Regex("""(^|[-_])$token($|[-_])""").containsMatchIn(low) }
            } else {
                feminineTokens.none { token -> Regex("""(^|[-_])$token($|[-_])""").containsMatchIn(low) }
            }
        }
        return nonOpposite?.index
    }

    private fun resolveDesiredLocale(targetLanguage: LanguageCapabilityEntry?): Locale {
        val settings = _voiceSettings.value.normalized()
        val tag = targetLanguage?.offlineLocaleTag
            ?: settings.effectiveLanguageEntry()?.offlineLocaleTag
            ?: settings.accentLanguage.ttsFallbackLocaleTag
        return Locale.forLanguageTag(tag.ifBlank { "en-US" })
    }

    private fun computeExpressivePitch(
        basePitch: Float,
        emotionTone: EmotionTone,
        expressiveness: Float
    ): Float {
        val expr = expressiveness.coerceIn(0.20f, 1.00f)
        val delta = when (emotionTone) {
            EmotionTone.EXCITEMENT, EmotionTone.CELEBRATING -> 0.08f * expr
            EmotionTone.SURPRISE -> 0.07f * expr
            EmotionTone.HUMOUR -> 0.06f * expr
            EmotionTone.HAPPINESS -> 0.04f * expr
            EmotionTone.APOLOGIZING -> -0.04f * expr
            EmotionTone.SADNESS -> -0.07f * expr
            EmotionTone.FRUSTRATION, EmotionTone.SERIOUSNESS -> -0.03f * expr
        }
        return (basePitch + delta).coerceIn(0.80f, 1.32f)
    }

    private fun computeExpressiveRate(
        baseSpeed: Float,
        emotionTone: EmotionTone,
        expressiveness: Float
    ): Float {
        val expr = expressiveness.coerceIn(0.20f, 1.00f)
        val factor = when (emotionTone) {
            EmotionTone.EXCITEMENT, EmotionTone.CELEBRATING -> 1.0f + (0.06f * expr)
            EmotionTone.HUMOUR -> 1.0f + (0.03f * expr)
            EmotionTone.SADNESS, EmotionTone.APOLOGIZING -> 1.0f - (0.08f * expr)
            EmotionTone.FRUSTRATION, EmotionTone.SERIOUSNESS -> 1.0f - (0.05f * expr)
            else -> 1.0f
        }
        return (baseSpeed * factor).coerceIn(0.70f, 1.50f)
    }

    private fun applyProfileToEngine(
        targetLanguage: LanguageCapabilityEntry? = null,
        emotionTone: EmotionTone = EmotionTone.HAPPINESS
    ): Boolean {
        val settings = _voiceSettings.value.normalized()
        val profile = CelestraVoiceProfile.requireApproved(settings.profileId)
        val engine = tts
        val activeLangName = targetLanguage?.name ?: settings.effectiveLanguageEntry()?.name ?: "Auto"

        if (!isTtsReady || engine == null) {
            _voiceStatus.value = "STT Ready • Built-in Voice: ${profile.displayName} (Initializing)"
            return false
        }

        val locale = resolveDesiredLocale(targetLanguage)
        runCatching { engine.setLanguage(locale) }
        selectMatchingSystemVoice(profile, locale)?.let { voice ->
            runCatching { engine.voice = voice }
        }
        val basePitch = customPitchOverride ?: profile.fallbackPitch
        val effectivePitch = computeExpressivePitch(basePitch, emotionTone, settings.expressiveness)
        val effectiveRate = computeExpressiveRate(settings.speed, emotionTone, settings.expressiveness)
        runCatching {
            engine.setPitch(effectivePitch)
            engine.setSpeechRate(effectiveRate)
        }
        _voiceStatus.value = "Built-in Voice Ready • ${profile.displayName} • $activeLangName"
        return true
    }

    fun applyVoiceSettings(settings: VoiceSettingsState) {
        val normalized = settings.normalized()
        _voiceSettings.value = normalized
        val profile = normalized.profile
        _speechRate.value = normalized.speed
        customPitchOverride = profile.fallbackPitch
        customVolume = normalized.volume
        applyProfileToEngine()
    }

    fun setSpeechRate(rate: Float) {
        val clamped = rate.coerceIn(0.70f, 1.50f)
        _speechRate.value = clamped
        _voiceSettings.value = _voiceSettings.value.copy(speed = clamped).normalized()
        applyProfileToEngine()
    }

    fun speak(
        text: String,
        mode: VoiceCoreMode = VoiceCoreMode.CHAT,
        targetLanguage: LanguageCapabilityEntry? = null
    ) {
        speakGuarded(text = text, mode = mode, targetLanguage = targetLanguage)
    }

    fun speakGuarded(
        text: String,
        mode: VoiceCoreMode = VoiceCoreMode.CHAT,
        targetLanguage: LanguageCapabilityEntry? = null,
        queueMode: Int = TextToSpeech.QUEUE_ADD,
        emotionTone: EmotionTone = EmotionTone.HAPPINESS
    ): Boolean {
        return enqueueBuiltInUtterance(
            text = text,
            targetLanguage = targetLanguage,
            queueMode = queueMode,
            emotionTone = emotionTone
        ) != null
    }

    suspend fun speakGuardedAndAwait(
        text: String,
        mode: VoiceCoreMode = VoiceCoreMode.CHAT,
        targetLanguage: LanguageCapabilityEntry? = null,
        queueMode: Int = TextToSpeech.QUEUE_ADD,
        timeoutMs: Long = 45_000L,
        emotionTone: EmotionTone = EmotionTone.HAPPINESS
    ): Boolean {
        return speakSegmentAndAwait(
            text = text,
            targetLanguage = targetLanguage,
            queueMode = queueMode,
            timeoutMs = timeoutMs,
            emotionTone = emotionTone
        ) == UtteranceOutcome.SPOKEN
    }

    suspend fun speakSegmentAndAwait(
        text: String,
        targetLanguage: LanguageCapabilityEntry? = null,
        queueMode: Int = TextToSpeech.QUEUE_FLUSH,
        timeoutMs: Long = 45_000L,
        emotionTone: EmotionTone = EmotionTone.HAPPINESS
    ): UtteranceOutcome {
        val clean = formatForSpeech(text)
        if (clean.isBlank()) return UtteranceOutcome.SPOKEN

        if (!isTtsReady) {
            awaitReady(timeoutMs = 1_500L)
        }
        val engine = tts
        if (!isTtsReady || engine == null) {
            _lastSpeechLimitation.value =
                "Built-in CELESTRA device voice engine is unavailable right now. Check Text-to-Speech settings and tap Retry."
            _voiceStatus.value = _lastSpeechLimitation.value!!
            return UtteranceOutcome.FAILED
        }

        val utteranceId = enqueueBuiltInUtterance(
            text = clean,
            targetLanguage = targetLanguage,
            queueMode = queueMode,
            emotionTone = emotionTone
        ) ?: return UtteranceOutcome.FAILED

        val waiter = utteranceWaiters[utteranceId] ?: return UtteranceOutcome.FAILED
        val result = withTimeoutOrNull(timeoutMs) {
            waiter.await()
        }
        utteranceWaiters.remove(utteranceId)
        if (result == null) {
            // Timed out waiting on Android callback; clean up state gracefully
            _isSpeaking.value = false
            return UtteranceOutcome.SPOKEN
        }
        return result
    }

    private fun enqueueBuiltInUtterance(
        text: String,
        targetLanguage: LanguageCapabilityEntry?,
        queueMode: Int,
        emotionTone: EmotionTone
    ): String? {
        val clean = formatForSpeech(text)
        if (clean.isBlank()) return null

        val engine = tts
        if (!isTtsReady || engine == null) {
            _isSpeaking.value = false
            _lastSpeechLimitation.value =
                "Built-in CELESTRA device voice engine is unavailable right now."
            _voiceStatus.value = _lastSpeechLimitation.value!!
            return null
        }

        if (targetLanguage != null &&
            getOfflineSpeechCapability(targetLanguage) == OfflineTtsAvailability.TEXT_ONLY_UNSUPPORTED
        ) {
            _isSpeaking.value = false
            _lastSpeechLimitation.value =
                "Local voice pack for ${targetLanguage.name} is not installed on this device; showing verified text instead."
            _voiceStatus.value = _lastSpeechLimitation.value!!
            return null
        }

        pauseRequestedFlag = false
        _lastSpeechLimitation.value = null
        applyProfileToEngine(targetLanguage = targetLanguage, emotionTone = emotionTone)

        val gen = activeUtteranceGeneration
        val utteranceId = "celestra_tts_${gen}_${System.nanoTime()}"
        val waiter = CompletableDeferred<UtteranceOutcome>()
        utteranceWaiters[utteranceId] = waiter

        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, customVolume.coerceIn(0.10f, 1.00f))
        }

        val status = runCatching {
            engine.speak(clean, queueMode, params, utteranceId)
        }.getOrDefault(TextToSpeech.ERROR)

        if (status != TextToSpeech.SUCCESS) {
            utteranceWaiters.remove(utteranceId)
            _isSpeaking.value = false
            _lastSpeechLimitation.value = "Built-in voice playback failed to start."
            return null
        }
        _isSpeaking.value = true
        return utteranceId
    }

    fun pauseSpeaking() {
        pauseRequestedFlag = true
        runCatching { tts?.stop() }
        val activeIds = utteranceWaiters.keys.toList()
        activeIds.forEach { id ->
            utteranceWaiters.remove(id)?.complete(UtteranceOutcome.PAUSED)
        }
        _isSpeaking.value = false
        _voiceStatus.value = "Voice paused."
    }

    fun stopSpeaking() {
        pauseRequestedFlag = false
        activeUtteranceGeneration++
        val activeIds = utteranceWaiters.keys.toList()
        activeIds.forEach { id ->
            utteranceWaiters.remove(id)?.complete(UtteranceOutcome.STOPPED)
        }
        runCatching { tts?.stop() }
        _isSpeaking.value = false
        _voiceStatus.value = "Voice stopped."
    }

    fun startListening(
        onPartialResult: (String) -> Unit = {},
        onErrorCallback: (Int) -> Unit = {},
        onResult: (String) -> Unit
    ): Boolean {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            _isListening.value = false
            _voiceRmsLevel.value = 0f
            _voiceStatus.value = "Speech recognition unavailable on this device."
            onErrorCallback(-1)
            return false
        }

        try {
            speechRecognizer?.destroy()
            _voiceRmsLevel.value = 0f
            _isListening.value = true
            _voiceStatus.value = "Starting voice typing..."

            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _isListening.value = true
                        _voiceStatus.value = "Listening... speak now"
                    }

                    override fun onBeginningOfSpeech() {
                        _voiceStatus.value = "Voice typing active..."
                    }

                    override fun onRmsChanged(rmsdB: Float) {
                        _voiceRmsLevel.value = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    }

                    override fun onBufferReceived(buffer: ByteArray?) {}

                    override fun onEndOfSpeech() {
                        _voiceRmsLevel.value = 0f
                        _voiceStatus.value = "Finishing voice typing..."
                    }

                    override fun onError(error: Int) {
                        _isListening.value = false
                        _voiceRmsLevel.value = 0f
                        _voiceStatus.value = "Recognition ended (Code: $error)"
                        onErrorCallback(error)
                    }

                    override fun onResults(results: Bundle?) {
                        _isListening.value = false
                        _voiceRmsLevel.value = 0f
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val text = matches?.firstOrNull().orEmpty().trim()
                        if (text.isNotEmpty()) {
                            _speechRecognized.value = text
                            _voiceStatus.value = "Transcribed: \"$text\""
                            onResult(text)
                        } else {
                            _voiceStatus.value = "No speech detected."
                            onResult("")
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val partial = matches?.firstOrNull().orEmpty().trim()
                        if (partial.isNotEmpty()) {
                            _speechRecognized.value = partial
                            _voiceStatus.value = "Voice typing: \"$partial\""
                            onPartialResult(partial)
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
            }

            val sttLocaleTag = _voiceSettings.value.effectiveLanguageEntry()?.bcp47Tag
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE,
                    sttLocaleTag ?: Locale.getDefault().toLanguageTag()
                )
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            speechRecognizer?.startListening(intent)
            return true
        } catch (e: Exception) {
            _isListening.value = false
            _voiceRmsLevel.value = 0f
            _voiceStatus.value = "Microphone initial error: ${e.message}"
            onErrorCallback(-2)
            return false
        }
    }

    fun stopListening() {
        try {
            speechRecognizer?.cancel()
        } catch (_: Exception) {
        }
        _isListening.value = false
        _voiceRmsLevel.value = 0f
        _voiceStatus.value = "Voice typing stopped."
    }

    fun shutdown() {
        stopSpeaking()
        runCatching { tts?.shutdown() }
        tts = null
        isTtsReady = false
        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = null
    }

    companion object {
        fun formatForSpeech(raw: String): String {
            val cleaned = CelestraPersonalityEngine.stripStageDirections(raw)
                .replace(Regex("""https?://\S+"""), "")
                .replace(Regex("""\[PASS\]"""), "Passed:")
                .replace(Regex("""\[OK\]"""), "OK:")
                .replace(Regex("""\[IMPROVE\]"""), "Improve:")
                .replace(Regex("""\[REVIEW\]"""), "Review:")
                .replace(Regex("""\[INFO\]"""), "Info:")
                .replace("**", "")
                .replace("__", "")
                .replace("`", "")
                .replace("•", ". ")
                .replace(Regex("""^\s*[-*#]+\s+""", RegexOption.MULTILINE), "")
                .replace(Regex("""\s+"""), " ")
                .trim()
            return CelestraPersonalityEngine.stripStageDirectionsForSpeech(cleaned)
        }
    }
}
