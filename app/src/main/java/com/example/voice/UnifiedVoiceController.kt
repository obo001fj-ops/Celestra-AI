package com.example.voice

import com.example.util.CelestraOrbState
import com.example.util.CelestraVoiceProfile
import com.example.util.EmotionTone
import com.example.util.LanguageDetectionResult
import com.example.util.LaughterStyle
import com.example.util.VoiceSettingsState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * CELESTRA v4.1 — Authoritative Single-Voice Continuous Conversation Controller.
 *
 * Coordinates all eligible assistant text responses, ordered FIFO speech playback,
 * authentic laughter reactions, interruptions, cancellation tokens, duplicate prevention,
 * HTTP 429 cooldown recovery, and audio resource lifecycle under CELESTRA's ONE permanent
 * voice identity (`CELESTRA_UNIFIED_VOICE`).
 */
class UnifiedVoiceController(
    private val voiceEngine: CelestraUnifiedVoiceEngine,
    private val scope: CoroutineScope,
    private val isOfflineProvider: () -> Boolean = { false },
    private val settingsProvider: () -> VoiceSettingsState = { VoiceSettingsState() },
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val duplicateWindowMs: Long = 1_500L,
    private val onLimitationNoticeChanged: (String?) -> Unit = {},
    private val onLanguageDetectedCallback: (LanguageDetectionResult, VoiceSettingsState) -> Unit = { _, _ -> }
) {
    val config: CelestraV41Config = CELESTRA_V4_1_CONFIG
    val voiceIdentity: String = CELESTRA_VOICE.identity

    private data class QueuedSpeechItem(
        val responseId: String,
        val text: String,
        val userQuestion: String,
        val settings: VoiceSettingsState,
        val isLaughterEvent: Boolean,
        val laughterStyle: LaughterStyle?,
        val activeEmotion: Emotion,
        val generationToken: Long,
        val completion: CompletableDeferred<SpeechDeliveryOutcome>,
        val onCompleted: ((SpeechDeliveryOutcome) -> Unit)?
    )

    private data class RetryableSpeechRequest(
        val text: String,
        val userQuestion: String,
        val isLaughterEvent: Boolean,
        val laughterStyle: LaughterStyle?,
        val activeEmotion: Emotion
    )

    private val stateLock = Any()
    private val generationCounter = AtomicLong(0L)
    private val autoIdCounter = AtomicLong(0L)
    private val isReleased = AtomicBoolean(false)

    private val pendingQueue = ArrayDeque<QueuedSpeechItem>()
    private val recentResponseIds = LinkedHashSet<String>()
    private val recentContentTimestamps = LinkedHashMap<String, Long>()

    @Volatile
    private var activeItemId: String? = null

    @Volatile
    private var activeItemJob: Job? = null

    @Volatile
    private var lastRetryableRequest: RetryableSpeechRequest? = null

    private var cooldownUntilMs: Long = 0L
    private var spokenCount: Int = 0
    private var textOnlyCount: Int = 0
    private var failedCount: Int = 0
    private var cooldownDeferredCount: Int = 0
    private var droppedDuplicateCount: Int = 0
    private var interruptedCount: Int = 0
    private var lastOutcome: SpeechDeliveryOutcome? = null
    private var lastLimitationNoticeValue: String? = null
    private var lastErrorValue: String? = null
    private var canRetryFlag: Boolean = false
    private var lastRetryableTextValue: String? = null
    private var isPausedFlag: Boolean = false
    private var activeSegmentCountValue: Int = 0
    private var audioResourcesReleasedFlag: Boolean = true

    private val wakeSignal = Channel<Unit>(Channel.CONFLATED)

    private val _queueState = MutableStateFlow(VoiceQueueState())
    val queueState: StateFlow<VoiceQueueState> = _queueState.asStateFlow()

    private val _orbState = MutableStateFlow(CelestraOrbState.IDLE)
    val orbState: StateFlow<CelestraOrbState> = _orbState.asStateFlow()

    private val _orbAudioLevel = MutableStateFlow(0f)
    val orbAudioLevel: StateFlow<Float> = _orbAudioLevel.asStateFlow()

    private val _activeEmotionTone = MutableStateFlow(EmotionTone.HAPPINESS)
    val activeEmotionTone: StateFlow<EmotionTone> = _activeEmotionTone.asStateFlow()

    private val _activeLaughterStyle = MutableStateFlow<LaughterStyle?>(null)
    val activeLaughterStyle: StateFlow<LaughterStyle?> = _activeLaughterStyle.asStateFlow()

    private val _lastLanguageDetection = MutableStateFlow<LanguageDetectionResult?>(null)
    val lastLanguageDetection: StateFlow<LanguageDetectionResult?> = _lastLanguageDetection.asStateFlow()

    private val _lastLimitationNotice = MutableStateFlow<String?>(null)
    val lastLimitationNotice: StateFlow<String?> = _lastLimitationNotice.asStateFlow()

    private val workerJob: Job = scope.launch {
        runQueueWorker()
    }

    fun updateSettings(newSettings: VoiceSettingsState) {
        val normalized = newSettings.normalized()
        require(normalized.profile.id == CelestraVoiceProfile.DEFAULT_VOICE_ID) {
            "CELESTRA: Voice identity must remain locked to ${CELESTRA_VOICE.identity}."
        }
        voiceEngine.updateRuntimeAudioSettings(normalized)
    }

    fun enqueueAssistantResponse(
        text: String,
        responseId: String? = null,
        userQuestion: String = "",
        settings: VoiceSettingsState? = null,
        forceSpeak: Boolean = false,
        speechEnabled: Boolean = true,
        isLiveSessionActive: Boolean = false,
        replacePrevious: Boolean = false,
        onCompleted: ((SpeechDeliveryOutcome) -> Unit)? = null
    ): CompletableDeferred<SpeechDeliveryOutcome> {
        val cleanText = text.trim()
        val effectiveId = responseId?.trim()?.takeIf { it.isNotBlank() }
            ?: "resp_${autoIdCounter.incrementAndGet()}"

        if (isReleased.get()) {
            return immediateOutcome(
                SpeechDeliveryOutcome(
                    status = SpeechDeliveryStatus.CANCELLED,
                    responseId = effectiveId,
                    limitationNotice = "Voice controller has been released."
                ),
                onCompleted = onCompleted
            )
        }

        if ((!speechEnabled && !forceSpeak) || cleanText.isBlank()) {
            return immediateOutcome(
                SpeechDeliveryOutcome(
                    status = SpeechDeliveryStatus.DISABLED,
                    responseId = effectiveId
                ),
                onCompleted = onCompleted
            )
        }

        if (isLiveSessionActive) {
            return immediateOutcome(
                SpeechDeliveryOutcome(
                    status = SpeechDeliveryStatus.DISABLED,
                    responseId = effectiveId,
                    limitationNotice = "Live voice session handles audio directly."
                ),
                onCompleted = onCompleted
            )
        }

        val normalizedSettings = (settings ?: settingsProvider()).normalized()
        require(normalizedSettings.profile.id == CelestraVoiceProfile.DEFAULT_VOICE_ID) {
            "CELESTRA v4.1: Voice identity must remain locked to ${CELESTRA_VOICE.identity}."
        }

        if (replacePrevious) {
            interrupt("new_speech_request")
        }

        val completion = CompletableDeferred<SpeechDeliveryOutcome>()
        val now = clock()
        val explicitIdProvided = !responseId.isNullOrBlank()
        val contentKey = buildContentDedupeKey(cleanText, userQuestion)

        synchronized(stateLock) {
            val isDuplicateId = explicitIdProvided && (
                recentResponseIds.contains(effectiveId) ||
                    activeItemId == effectiveId ||
                    pendingQueue.any { it.responseId == effectiveId }
                )
            val prevContentTs = recentContentTimestamps[contentKey]
            val isDuplicateContentWindow = !explicitIdProvided &&
                !forceSpeak &&
                prevContentTs != null &&
                (now - prevContentTs) in 0L until duplicateWindowMs

            if (isDuplicateId || isDuplicateContentWindow) {
                droppedDuplicateCount++
                val dupOutcome = SpeechDeliveryOutcome(
                    status = SpeechDeliveryStatus.DUPLICATE_SKIPPED,
                    responseId = effectiveId,
                    limitationNotice = "Skipped duplicate speech playback."
                )
                lastOutcome = dupOutcome
                publishQueueStateLocked(now)
                completion.complete(dupOutcome)
                onCompleted?.invoke(dupOutcome)
                return completion
            }

            if (explicitIdProvided) {
                rememberResponseIdLocked(effectiveId)
            }
            recentContentTimestamps[contentKey] = now
            pruneContentTimestampsLocked(now)

            lastErrorValue = null
            canRetryFlag = false
            lastRetryableTextValue = cleanText
            lastRetryableRequest = RetryableSpeechRequest(
                text = cleanText,
                userQuestion = userQuestion,
                isLaughterEvent = false,
                laughterStyle = null,
                activeEmotion = Emotion.NEUTRAL
            )

            val item = QueuedSpeechItem(
                responseId = effectiveId,
                text = cleanText,
                userQuestion = userQuestion,
                settings = normalizedSettings,
                isLaughterEvent = false,
                laughterStyle = null,
                activeEmotion = Emotion.NEUTRAL,
                generationToken = generationCounter.get(),
                completion = completion,
                onCompleted = onCompleted
            )
            pendingQueue.addLast(item)
            audioResourcesReleasedFlag = false
            publishQueueStateLocked(now)
        }

        wakeSignal.trySend(Unit)
        return completion
    }

    fun enqueueLaughterReaction(
        style: LaughterStyle? = null,
        settings: VoiceSettingsState? = null,
        activeEmotion: Emotion = Emotion.PLAYFUL,
        responseId: String? = null,
        onCompleted: ((SpeechDeliveryOutcome) -> Unit)? = null
    ): CompletableDeferred<SpeechDeliveryOutcome> {
        val effectiveId = responseId?.trim()?.takeIf { it.isNotBlank() }
            ?: "laugh_${autoIdCounter.incrementAndGet()}"

        if (isReleased.get()) {
            return immediateOutcome(
                SpeechDeliveryOutcome(
                    status = SpeechDeliveryStatus.CANCELLED,
                    responseId = effectiveId
                ),
                onCompleted = onCompleted
            )
        }

        val normalizedSettings = (settings ?: settingsProvider()).normalized()
        if (!normalizedSettings.laughterEnabled ||
            activeEmotion == Emotion.SAD ||
            activeEmotion == Emotion.SERIOUS
        ) {
            val notice = "Laughter suppressed respectfully for active context/settings."
            _lastLimitationNotice.value = notice
            onLimitationNoticeChanged(notice)
            return immediateOutcome(
                SpeechDeliveryOutcome(
                    status = SpeechDeliveryStatus.DISABLED,
                    responseId = effectiveId,
                    limitationNotice = notice
                ),
                onCompleted = onCompleted
            )
        }

        val completion = CompletableDeferred<SpeechDeliveryOutcome>()
        val now = clock()
        val explicitIdProvided = !responseId.isNullOrBlank()

        synchronized(stateLock) {
            if (explicitIdProvided && (
                    recentResponseIds.contains(effectiveId) ||
                        activeItemId == effectiveId ||
                        pendingQueue.any { it.responseId == effectiveId }
                    )
            ) {
                droppedDuplicateCount++
                val dupOutcome = SpeechDeliveryOutcome(
                    status = SpeechDeliveryStatus.DUPLICATE_SKIPPED,
                    responseId = effectiveId
                )
                lastOutcome = dupOutcome
                publishQueueStateLocked(now)
                completion.complete(dupOutcome)
                onCompleted?.invoke(dupOutcome)
                return completion
            }

            if (explicitIdProvided) {
                rememberResponseIdLocked(effectiveId)
            }

            pendingQueue.addLast(
                QueuedSpeechItem(
                    responseId = effectiveId,
                    text = "",
                    userQuestion = "",
                    settings = normalizedSettings,
                    isLaughterEvent = true,
                    laughterStyle = style,
                    activeEmotion = activeEmotion,
                    generationToken = generationCounter.get(),
                    completion = completion,
                    onCompleted = onCompleted
                )
            )
            audioResourcesReleasedFlag = false
            publishQueueStateLocked(now)
        }

        wakeSignal.trySend(Unit)
        return completion
    }

    fun pause() {
        synchronized(stateLock) {
            if (activeItemId == null || isPausedFlag || isReleased.get()) return
            isPausedFlag = true
            publishQueueStateLocked(clock())
        }
        _orbAudioLevel.value = 0f
        voiceEngine.pauseSpeech { state ->
            _orbState.value = state
        }
    }

    fun resume() {
        synchronized(stateLock) {
            if (!isPausedFlag || isReleased.get()) return
            isPausedFlag = false
            publishQueueStateLocked(clock())
        }
        voiceEngine.resumeSpeech { state ->
            _orbState.value = state
        }
    }

    fun stop(reason: String = "user_stop") {
        interrupt(reason)
    }

    fun retryLastSpeech(onCompleted: ((SpeechDeliveryOutcome) -> Unit)? = null): CompletableDeferred<SpeechDeliveryOutcome>? {
        val lastReq = lastRetryableRequest ?: return null
        val currentSettings = settingsProvider().normalized()
        return if (lastReq.isLaughterEvent) {
            enqueueLaughterReaction(
                style = lastReq.laughterStyle,
                settings = currentSettings,
                activeEmotion = lastReq.activeEmotion,
                onCompleted = onCompleted
            )
        } else {
            enqueueAssistantResponse(
                text = lastReq.text,
                userQuestion = lastReq.userQuestion,
                settings = currentSettings,
                forceSpeak = true,
                speechEnabled = true,
                replacePrevious = true,
                onCompleted = onCompleted
            )
        }
    }

    fun dismissSpeechError() {
        synchronized(stateLock) {
            lastErrorValue = null
            canRetryFlag = false
            lastLimitationNoticeValue = null
            publishQueueStateLocked(clock())
        }
        _lastLimitationNotice.value = null
        onLimitationNoticeChanged(null)
    }

    fun interrupt(reason: String = "user_interrupt") {
        val drainedItems = mutableListOf<QueuedSpeechItem>()
        val now = clock()
        val jobToCancel: Job?

        synchronized(stateLock) {
            generationCounter.incrementAndGet()
            isPausedFlag = false
            activeSegmentCountValue = 0
            while (pendingQueue.isNotEmpty()) {
                drainedItems.add(pendingQueue.removeFirst())
            }
            if (activeItemId != null || drainedItems.isNotEmpty()) {
                interruptedCount += drainedItems.size + if (activeItemId != null) 1 else 0
            }
            activeItemId = null
            jobToCancel = activeItemJob
            activeItemJob = null
            audioResourcesReleasedFlag = true
            publishQueueStateLocked(now)
        }

        jobToCancel?.cancel(CancellationException(reason))
        drainedItems.forEach { item ->
            val outcome = SpeechDeliveryOutcome(
                status = SpeechDeliveryStatus.CANCELLED,
                responseId = item.responseId,
                limitationNotice = "Speech interrupted ($reason)."
            )
            item.completion.complete(outcome)
            item.onCompleted?.invoke(outcome)
        }

        _activeLaughterStyle.value = null
        _orbAudioLevel.value = 0f
        voiceEngine.stopAllSpeech { state ->
            _orbState.value = state
        }
    }

    fun release() {
        if (!isReleased.compareAndSet(false, true)) return
        interrupt("controller_released")
        workerJob.cancel()
        wakeSignal.close()
        voiceEngine.releaseResources { state ->
            _orbState.value = state
        }
        synchronized(stateLock) {
            audioResourcesReleasedFlag = true
            publishQueueStateLocked(clock())
        }
    }

    fun getCurrentGenerationToken(): Long = generationCounter.get()

    private suspend fun runQueueWorker() {
        while (scope.isActive && !isReleased.get()) {
            val nextItem = dequeueNextItemLocked()
            if (nextItem == null) {
                val received = wakeSignal.receiveCatching()
                if (received.isClosed) break
                continue
            }

            if (nextItem.generationToken != generationCounter.get() || isReleased.get()) {
                completeItem(
                    item = nextItem,
                    outcome = SpeechDeliveryOutcome(
                        status = SpeechDeliveryStatus.CANCELLED,
                        responseId = nextItem.responseId
                    ),
                    now = clock()
                )
                continue
            }

            val now = clock()
            val activeCooldownUntil = synchronized(stateLock) { cooldownUntilMs }
            if (now < activeCooldownUntil) {
                val remaining = activeCooldownUntil - now
                val secs = (remaining / 1000L).coerceAtLeast(1L)
                val notice = "Speech synthesis rate-limited (HTTP 429). Cooling down for ${secs}s — text replies continue."
                completeItem(
                    item = nextItem,
                    outcome = SpeechDeliveryOutcome(
                        status = SpeechDeliveryStatus.COOLDOWN_DEFERRED,
                        responseId = nextItem.responseId,
                        limitationNotice = notice,
                        retryAfterMs = remaining
                    ),
                    now = now,
                    incrementCooldownDeferred = true,
                    limitationNotice = notice
                )
                continue
            } else if (activeCooldownUntil > 0L) {
                synchronized(stateLock) {
                    cooldownUntilMs = 0L
                    publishQueueStateLocked(now)
                }
            }

            executeSingleItem(nextItem)
        }
    }

    private suspend fun executeSingleItem(item: QueuedSpeechItem) {
        synchronized(stateLock) {
            activeItemId = item.responseId
            audioResourcesReleasedFlag = false
            publishQueueStateLocked(clock())
        }

        val outcome = try {
            coroutineScope {
                var capturedOutcome: SpeechDeliveryOutcome? = null
                val itemJob = launch {
                    capturedOutcome = renderItemSuspending(item)
                }
                synchronized(stateLock) {
                    activeItemJob = itemJob
                }
                try {
                    itemJob.join()
                } finally {
                    synchronized(stateLock) {
                        if (activeItemJob === itemJob) {
                            activeItemJob = null
                        }
                    }
                }
                capturedOutcome ?: SpeechDeliveryOutcome(
                    status = SpeechDeliveryStatus.CANCELLED,
                    responseId = item.responseId
                )
            }
        } catch (e: CancellationException) {
            if (!scope.isActive || isReleased.get()) {
                completeItem(
                    item = item,
                    outcome = SpeechDeliveryOutcome(
                        status = SpeechDeliveryStatus.CANCELLED,
                        responseId = item.responseId
                    ),
                    now = clock()
                )
                throw e
            }
            SpeechDeliveryOutcome(
                status = SpeechDeliveryStatus.CANCELLED,
                responseId = item.responseId,
                limitationNotice = e.message
            )
        } catch (e: SpeechProviderRateLimitException) {
            val now = clock()
            val boundedCooldown = e.retryAfterMs.coerceIn(1_000L, 120_000L)
            synchronized(stateLock) {
                cooldownUntilMs = now + boundedCooldown
            }
            val secs = (boundedCooldown / 1000L).coerceAtLeast(1L)
            val notice = "Speech synthesis rate-limited (HTTP 429). Cooling down for ${secs}s — text replies continue."
            _orbAudioLevel.value = 0f
            _orbState.value = CelestraOrbState.IDLE
            SpeechDeliveryOutcome(
                status = SpeechDeliveryStatus.COOLDOWN_DEFERRED,
                responseId = item.responseId,
                limitationNotice = notice,
                retryAfterMs = boundedCooldown
            )
        } catch (e: Exception) {
            val notice = e.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "Speech synthesis temporarily unavailable; text response remains visible."
            _orbAudioLevel.value = 0f
            _orbState.value = CelestraOrbState.IDLE
            SpeechDeliveryOutcome(
                status = SpeechDeliveryStatus.PROVIDER_FAILED,
                responseId = item.responseId,
                limitationNotice = notice
            )
        }

        val finishedNow = clock()
        completeItem(
            item = item,
            outcome = outcome,
            now = finishedNow,
            incrementSpoken = outcome.status == SpeechDeliveryStatus.SPOKEN,
            incrementTextOnly = outcome.status == SpeechDeliveryStatus.TEXT_ONLY,
            incrementFailed = outcome.status == SpeechDeliveryStatus.PROVIDER_FAILED,
            incrementCooldownDeferred = outcome.status == SpeechDeliveryStatus.COOLDOWN_DEFERRED,
            limitationNotice = outcome.limitationNotice
        )
    }

    private suspend fun renderItemSuspending(item: QueuedSpeechItem): SpeechDeliveryOutcome {
        if (item.generationToken != generationCounter.get() || isReleased.get()) {
            return SpeechDeliveryOutcome(
                status = SpeechDeliveryStatus.CANCELLED,
                responseId = item.responseId
            )
        }

        val offline = isOfflineProvider()
        val result: AudioResult? = if (item.isLaughterEvent) {
            voiceEngine.playStandaloneLaughter(
                style = item.laughterStyle,
                settings = item.settings,
                activeEmotion = item.activeEmotion,
                isOffline = offline,
                awaitCompletion = true,
                onOrbStateChanged = { state -> _orbState.value = state },
                onAudioLevel = { lvl -> _orbAudioLevel.value = lvl }
            )
        } else {
            voiceEngine.speakTextSynchronously(
                text = item.text,
                settings = item.settings,
                userQuestion = item.userQuestion,
                isOffline = offline,
                expectedToken = null,
                awaitCompletion = true,
                onEmotionUpdated = { tone -> _activeEmotionTone.value = tone },
                onLaughterUpdated = { laugh -> _activeLaughterStyle.value = laugh },
                onLanguageUpdated = { detection ->
                    _lastLanguageDetection.value = detection
                    onLanguageDetectedCallback(detection, item.settings)
                },
                onOrbStateChanged = { state -> _orbState.value = state },
                onAudioLevel = { lvl -> _orbAudioLevel.value = lvl }
            )
        }

        _orbAudioLevel.value = 0f
        if (_orbState.value == CelestraOrbState.SPEAKING || _orbState.value == CelestraOrbState.LAUGHING) {
            _orbState.value = CelestraOrbState.IDLE
        }

        val engineNotice = result?.limitationNotice ?: voiceEngine.lastLimitationNotice.value
        return when {
            item.generationToken != generationCounter.get() -> SpeechDeliveryOutcome(
                status = SpeechDeliveryStatus.CANCELLED,
                responseId = item.responseId
            )
            result == null -> SpeechDeliveryOutcome(
                status = SpeechDeliveryStatus.PROVIDER_FAILED,
                responseId = item.responseId,
                limitationNotice = engineNotice ?: "Speech synthesis unavailable; text response remains visible."
            )
            result.audioBuffer.isEmpty() -> SpeechDeliveryOutcome(
                status = SpeechDeliveryStatus.TEXT_ONLY,
                responseId = item.responseId,
                audio = result,
                limitationNotice = engineNotice
            )
            else -> SpeechDeliveryOutcome(
                status = SpeechDeliveryStatus.SPOKEN,
                responseId = item.responseId,
                audio = result,
                limitationNotice = engineNotice
            )
        }
    }

    private fun dequeueNextItemLocked(): QueuedSpeechItem? {
        synchronized(stateLock) {
            return if (pendingQueue.isNotEmpty()) pendingQueue.removeFirst() else null
        }
    }

    private fun completeItem(
        item: QueuedSpeechItem,
        outcome: SpeechDeliveryOutcome,
        now: Long,
        incrementSpoken: Boolean = false,
        incrementTextOnly: Boolean = false,
        incrementFailed: Boolean = false,
        incrementCooldownDeferred: Boolean = false,
        limitationNotice: String? = outcome.limitationNotice
    ) {
        synchronized(stateLock) {
            if (activeItemId == item.responseId) {
                activeItemId = null
            }
            isPausedFlag = false
            activeSegmentCountValue = 0
            if (incrementSpoken) spokenCount++
            if (incrementTextOnly) textOnlyCount++
            if (incrementFailed) failedCount++
            if (incrementCooldownDeferred) cooldownDeferredCount++
            lastOutcome = outcome
            when (outcome.status) {
                SpeechDeliveryStatus.SPOKEN -> {
                    lastErrorValue = null
                    canRetryFlag = false
                }
                SpeechDeliveryStatus.PROVIDER_FAILED,
                SpeechDeliveryStatus.COOLDOWN_DEFERRED -> {
                    lastErrorValue = outcome.limitationNotice
                        ?: "Selected CELESTRA voice could not play right now. Tap Retry."
                    canRetryFlag = !item.text.isBlank() || item.isLaughterEvent
                }
                else -> Unit
            }
            if (limitationNotice != null || outcome.status == SpeechDeliveryStatus.SPOKEN) {
                lastLimitationNoticeValue = limitationNotice
            }
            audioResourcesReleasedFlag = pendingQueue.isEmpty() && activeItemId == null
            publishQueueStateLocked(now)
        }
        if (limitationNotice != null || outcome.status == SpeechDeliveryStatus.SPOKEN) {
            _lastLimitationNotice.value = limitationNotice
            onLimitationNoticeChanged(limitationNotice)
        }
        item.completion.complete(outcome)
        item.onCompleted?.invoke(outcome)
    }

    private fun publishQueueStateLocked(now: Long) {
        val cooldownRem = (cooldownUntilMs - now).coerceAtLeast(0L)
        _queueState.value = VoiceQueueState(
            voiceIdentity = voiceIdentity,
            pendingCount = pendingQueue.size,
            isSpeaking = activeItemId != null,
            isPaused = isPausedFlag,
            activeResponseId = activeItemId,
            spokenCount = spokenCount,
            textOnlyCount = textOnlyCount,
            failedCount = failedCount,
            cooldownDeferredCount = cooldownDeferredCount,
            droppedDuplicateCount = droppedDuplicateCount,
            interruptedCount = interruptedCount,
            inCooldown = cooldownRem > 0L,
            cooldownRemainingMs = cooldownRem,
            lastOutcome = lastOutcome,
            lastLimitationNotice = lastLimitationNoticeValue,
            lastError = lastErrorValue,
            canRetry = canRetryFlag,
            lastRetryableText = lastRetryableTextValue,
            activeSegmentCount = activeSegmentCountValue,
            audioResourcesReleased = audioResourcesReleasedFlag
        )
    }

    private fun rememberResponseIdLocked(responseId: String) {
        recentResponseIds.add(responseId)
        while (recentResponseIds.size > 256) {
            val oldest = recentResponseIds.firstOrNull() ?: break
            recentResponseIds.remove(oldest)
        }
    }

    private fun pruneContentTimestampsLocked(now: Long) {
        val iterator = recentContentTimestamps.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (now - entry.value > duplicateWindowMs * 4 || recentContentTimestamps.size > 64) {
                iterator.remove()
            } else {
                break
            }
        }
    }

    private fun buildContentDedupeKey(cleanText: String, userQuestion: String): String {
        val normText = cleanText.lowercase().replace(Regex("""\s+"""), " ").trim()
        val normQuestion = userQuestion.lowercase().replace(Regex("""\s+"""), " ").trim()
        return "$normText||$normQuestion"
    }

    private fun immediateOutcome(
        outcome: SpeechDeliveryOutcome,
        onCompleted: ((SpeechDeliveryOutcome) -> Unit)?
    ): CompletableDeferred<SpeechDeliveryOutcome> {
        val deferred = CompletableDeferred<SpeechDeliveryOutcome>()
        deferred.complete(outcome)
        onCompleted?.invoke(outcome)
        return deferred
    }
}
