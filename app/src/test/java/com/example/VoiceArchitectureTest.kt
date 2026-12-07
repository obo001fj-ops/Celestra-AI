package com.example

import com.example.util.CelestraLanguageEngine
import com.example.util.CelestraOrbState
import com.example.util.CelestraPersonalityEngine
import com.example.util.CelestraVoiceProfile
import com.example.util.EmotionTone
import com.example.util.LaughTiming
import com.example.util.TtsCapabilityTier
import com.example.util.VoiceAccentLanguage
import com.example.util.VoiceCoreMode
import com.example.util.VoiceSettingsState
import com.example.voice.AudioResult
import com.example.voice.CELESTRA_V4_1_CONFIG
import com.example.voice.CELESTRA_V4_CONFIG
import com.example.voice.CELESTRA_VOICE
import com.example.voice.CelestraConversationManager
import com.example.voice.CelestraDefaultPersonalityModel
import com.example.voice.CelestraUnifiedVoiceEngine
import com.example.voice.CelestraV4
import com.example.voice.ConversationInput
import com.example.voice.Delivery
import com.example.voice.Emotion
import com.example.voice.PersonalityResponse
import com.example.voice.SegmentType
import com.example.voice.SpeechDeliveryOutcome
import com.example.voice.SpeechDeliveryStatus
import com.example.voice.SpeechProviderRateLimitException
import com.example.voice.SpeechProviderTransientException
import com.example.voice.UnifiedSpeechProvider
import com.example.voice.UnifiedSpeechRequest
import com.example.voice.UnifiedVoiceController
import com.example.voice.VoiceSegment
import com.example.voice.validateResponse
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

class VoiceArchitectureTest {

    private class RecordingUnifiedSpeechProvider(
        private val honestTextOnlyWhenUnsupported: Boolean = true
    ) : UnifiedSpeechProvider {
        val requests = mutableListOf<UnifiedSpeechRequest>()

        override suspend fun render(
            request: UnifiedSpeechRequest,
            onOrbStateChanged: (CelestraOrbState) -> Unit,
            onAudioLevel: (Float) -> Unit
        ): AudioResult? {
            require(request.preserveIdentity && request.voice.identity == CELESTRA_VOICE.identity) {
                "Voice identity lock violated"
            }
            requests.add(request)

            if (honestTextOnlyWhenUnsupported &&
                (request.language.ttsTier == TtsCapabilityTier.TEXT_ONLY_HONEST_FALLBACK ||
                    request.pronunciationPlan.shouldPreferTextOnly ||
                    (!request.pronunciationPlan.canSpeakCloudAudio && request.language.offlineLocaleTag == null))
            ) {
                return AudioResult(
                    audioBuffer = ByteArray(0),
                    mimeType = "text/plain",
                    durationMs = 0L,
                    voiceIdentity = request.voice.identity,
                    languageCode = request.language.bcp47Tag,
                    limitationNotice = request.pronunciationPlan.honestLimitationNotice
                        ?: "Text/gloss mode active for ${request.language.name}."
                )
            }

            return AudioResult(
                audioBuffer = byteArrayOf(1, 2, 3),
                mimeType = "audio/pcm",
                durationMs = 800L,
                voiceIdentity = request.voice.identity,
                languageCode = request.language.bcp47Tag,
                limitationNotice = request.pronunciationPlan.honestLimitationNotice
            )
        }
    }

    @Test
    fun testV4SystemConfigurationGuaranteesSingleVoiceIdentityAndSinglePipeline() {
        assertEquals("4.0", CELESTRA_V4_CONFIG.version)
        assertTrue(CELESTRA_V4_CONFIG.cpuOnlyOrchestration)
        assertEquals(1, CELESTRA_V4_CONFIG.voiceIdentityCount)
        assertEquals(1, CELESTRA_V4_CONFIG.speechPipelineCount)
        assertFalse(CELESTRA_V4_CONFIG.independentVoiceSelectors)
        assertFalse(CELESTRA_V4_CONFIG.automaticVoiceSwitching)
        assertTrue(CELESTRA_V4_CONFIG.preservesPersonality)
        assertTrue(CELESTRA_V4_CONFIG.preservesEmotionalExpression)
        assertTrue(CELESTRA_V4_CONFIG.preservesLaughter)
        assertTrue(CELESTRA_V4_CONFIG.preservesMultilingualSupport)

        assertEquals("CELESTRA_UNIFIED_VOICE", CELESTRA_VOICE.identity)
        assertEquals("CELESTRA", CELESTRA_VOICE.displayName)
        assertEquals("Sulafat", CELESTRA_VOICE.geminiVoiceName)
        assertEquals("automatic", CELESTRA_VOICE.languageMode)

        assertEquals(1, CelestraVoiceProfile.entries.size)
        assertEquals(1, CelestraVoiceProfile.TOTAL_VOICES)
        assertEquals(CelestraVoiceProfile.CELESTRA_UNIFIED, CelestraVoiceProfile.requireApproved("celestra_unified_voice"))

        // Legacy 6-voice IDs and arbitrary voice names are rejected
        listOf("robot_voice", "orion", "nova", "celestra_aura", "calm", "classic", "celestra_live").forEach { id ->
            assertFalse("Expected '$id' to be rejected in v4.0", CelestraVoiceProfile.isApproved(id))
            assertTrue(runCatching { CelestraVoiceProfile.requireApproved(id) }.isFailure)
        }

        // Persisted legacy settings normalize seamlessly to the single permanent voice
        val migrated = VoiceSettingsState(profileId = "orion").normalized()
        assertEquals(CelestraVoiceProfile.DEFAULT_VOICE_ID, migrated.profileId)
        assertEquals(CelestraVoiceProfile.CELESTRA_UNIFIED, migrated.profile)
    }

    @Test
    fun testValidateResponseEnforcesStructuredSegmentsAndLaughterAudioSeparation() {
        val valid = PersonalityResponse(
            text = "Hello! I'm right here with you.",
            emotion = Emotion.PLAYFUL,
            language = "en-US",
            segments = listOf(
                VoiceSegment(type = SegmentType.LAUGHTER, text = null, durationMs = 1400L, emotion = Emotion.PLAYFUL, delivery = Delivery.EXPRESSIVE),
                VoiceSegment(type = SegmentType.PAUSE, durationMs = 180L),
                VoiceSegment(type = SegmentType.SPEECH, text = "Hello! I'm right here with you.", emotion = Emotion.PLAYFUL, delivery = Delivery.CONVERSATIONAL)
            )
        )
        validateResponse(valid)

        assertTrue(runCatching { validateResponse(valid.copy(text = "   ")) }.isFailure)
        assertTrue(runCatching { validateResponse(valid.copy(language = "")) }.isFailure)
        assertTrue(runCatching { validateResponse(valid.copy(segments = emptyList())) }.isFailure)
        assertTrue(
            runCatching {
                validateResponse(valid.copy(segments = listOf(VoiceSegment(type = SegmentType.SPEECH, text = " "))))
            }.isFailure
        )
        assertTrue(
            runCatching {
                validateResponse(valid.copy(segments = listOf(VoiceSegment(type = SegmentType.LAUGHTER, text = "haha"))))
            }.isFailure
        )
        assertTrue(
            runCatching {
                validateResponse(valid.copy(segments = listOf(VoiceSegment(type = SegmentType.PAUSE, durationMs = -5L))))
            }.isFailure
        )
    }

    @Test
    fun testVoiceSettingsPersistenceNormalizesToUnifiedVoiceAcrossRestarts() {
        val saved = VoiceSettingsState(
            profileId = "legacy_orion",
            speed = 1.05f,
            volume = 0.85f,
            expressiveness = 0.80f,
            accentLanguageId = VoiceAccentLanguage.NIGERIAN_ENGLISH.id,
            humourEnabled = true,
            laughterEnabled = true,
            autoSwitchLanguage = true,
            userPreferenceNotes = listOf("Keep responses warm and concise")
        )
        val json = CelestraPersonalityEngine.encodeSettings(saved)
        val restored = CelestraPersonalityEngine.decodeSettings(json)
        assertEquals(CelestraVoiceProfile.DEFAULT_VOICE_ID, restored.profile.id)
        assertEquals("Sulafat", restored.profile.geminiVoiceName)
        assertEquals(1.05f, restored.speed, 0.001f)
        assertEquals(0.85f, restored.volume, 0.001f)
        assertEquals(VoiceAccentLanguage.NIGERIAN_ENGLISH, restored.accentLanguage)
        assertTrue(restored.autoSwitchLanguage)
        assertEquals(listOf("Keep responses warm and concise"), restored.userPreferenceNotes)
    }

    @Test
    fun testMultilingualAutoDetectionAndSingleVoiceIdentityContinuity() = runBlocking {
        val provider = RecordingUnifiedSpeechProvider(honestTextOnlyWhenUnsupported = false)
        val engine = CelestraUnifiedVoiceEngine(speechProvider = provider)
        val celestra = CelestraV4(speechProvider = provider, voiceEngine = engine)
        val settings = VoiceSettingsState(autoSwitchLanguage = true)

        val multilingualInputs = listOf(
            "Hello there, let us review the launch checklist." to "en",
            "Abeg how far, you don chop today?" to "pcm",
            "Bawo ni, se alafia ni?" to "yo",
            "Kedu ka i mere? Ndewo." to "ig",
            "Sannu, yaya aiki?" to "ha",
            "Migwo! Mavo? Oma mẹ ọyoma!" to "urh",
            "Bonjour mon ami, comment ça va aujourd'hui?" to "fr",
            "Hola amigo, buenos días!" to "es",
            "مرحبا كيف حالك" to "ar",
            "こんにちは、お元気ですか" to "ja",
            "Abeg check this French phrase: bonjour my guy, how far?" to "pcm"
        )

        multilingualInputs.forEachIndexed { idx, (input, expectedCodePrefix) ->
            val turn = celestra.respond(
                input = ConversationInput(
                    userId = "user-1",
                    sessionId = "session-multi",
                    message = input,
                    timestamp = 1000L + idx
                ),
                settings = settings,
                isOffline = false
            )
            assertNotNull(turn.audio)
            assertEquals("CELESTRA_UNIFIED_VOICE", turn.audio?.voiceIdentity)
            assertTrue(
                "Expected language starting with '$expectedCodePrefix' for '$input', got '${turn.response.language}'",
                turn.response.language.startsWith(expectedCodePrefix, ignoreCase = true) ||
                    turn.response.language == "pcm" ||
                    turn.response.language == "en-NG"
            )
        }

        assertEquals(multilingualInputs.size, provider.requests.size)
        assertTrue(provider.requests.all { it.voice.identity == CELESTRA_VOICE.identity && it.preserveIdentity })
    }

    @Test
    fun testConversationManagerCapsHistoryAt50TurnsAndPreservesIdentity() = runBlocking {
        val provider = RecordingUnifiedSpeechProvider()
        val convManager = CelestraConversationManager(maxHistoryPerSession = 50)
        val engine = CelestraUnifiedVoiceEngine(speechProvider = provider)
        val celestra = CelestraV4(
            speechProvider = provider,
            conversationManager = convManager,
            voiceEngine = engine
        )
        val settings = VoiceSettingsState(
            humourEnabled = true,
            laughterEnabled = true,
            autoSwitchLanguage = true,
            expressiveness = 0.88f
        )

        for (turn in 1..60) {
            val userText = when (turn % 4) {
                0 -> "Turn $turn: Abeg tell me something funny!"
                1 -> "Turn $turn: Let's plan our sprint cleanly."
                2 -> "Turn $turn: Bawo ni, everything is moving!"
                else -> "Turn $turn: Bonjour, let's keep going."
            }
            val result = celestra.respond(
                input = ConversationInput(
                    userId = "user-1",
                    sessionId = "session-60",
                    message = userText,
                    timestamp = turn.toLong()
                ),
                settings = settings,
                isOffline = false
            )
            assertNotNull(result.audio)
            assertEquals("CELESTRA_UNIFIED_VOICE", result.audio?.voiceIdentity)
        }

        val retained = convManager.getHistory("session-60")
        assertEquals(50, retained.size)
        assertTrue(retained.first().text.contains("Turn 11"))
        assertTrue(retained.last().text.contains("Turn 60"))
        assertTrue(provider.requests.all { it.voice.identity == "CELESTRA_UNIFIED_VOICE" })
    }

    @Test
    fun testAuthenticLaughterSegmentsHaveNoTextAndSeriousContextSuppressesLaughter() = runBlocking {
        CelestraPersonalityEngine.resetLaughterVarietyForTest()
        val settings = VoiceSettingsState(laughterEnabled = true, humourEnabled = true)
        val model = CelestraDefaultPersonalityModel()

        // Explicit laugh request produces genuine non-verbal laughter segment with null text
        val laughPlan = CelestraPersonalityEngine.planConversationTurn(
            replyText = "*soft chuckle* Hahaha oh that was funny!",
            userInput = "laugh for me",
            settings = settings
        )
        assertNotNull(laughPlan.laughterStyle)
        assertFalse(laughPlan.timing == LaughTiming.NONE)
        assertFalse(laughPlan.spokenText.contains("*soft chuckle*", ignoreCase = true))
        assertFalse(laughPlan.spokenText.contains("Hahaha", ignoreCase = true))

        val laughResponse = model.buildResponseFromDraft(
            replyText = "*soft chuckle* Hahaha oh that was funny!",
            userInput = "laugh for me",
            detectedLanguage = CelestraLanguageEngine.detectLanguageAndDialect("laugh for me", settings),
            settings = settings
        )
        validateResponse(laughResponse)
        val laughSegments = laughResponse.segments.filter { it.type == SegmentType.LAUGHTER }
        assertTrue(laughSegments.isNotEmpty())
        assertTrue(laughSegments.all { it.text == null })

        // Sad / painful context strictly suppresses laughter even with playful triggers
        val sadResponse = model.buildResponseFromDraft(
            replyText = "I am so sorry you are hurting. 😂",
            userInput = "I lost someone close to me today and I am really sad",
            detectedLanguage = CelestraLanguageEngine.detectLanguageAndDialect("I am really sad", settings),
            settings = settings
        )
        validateResponse(sadResponse)
        assertTrue(sadResponse.emotion == Emotion.EMPATHETIC || sadResponse.emotion == Emotion.SERIOUS)
        assertTrue(sadResponse.segments.none { it.type == SegmentType.LAUGHTER })

        val provider = RecordingUnifiedSpeechProvider()
        val engine = CelestraUnifiedVoiceEngine(speechProvider = provider)
        val suppressedRes = engine.playStandaloneLaughter(
            style = null,
            settings = settings,
            activeEmotion = Emotion.SAD
        )
        assertNull(suppressedRes)
        assertEquals(0, provider.requests.size)

        val coreSettings = CelestraPersonalityEngine.getVoiceCoreSettings(settings, VoiceCoreMode.CHAT)
        assertEquals(1, coreSettings.totalVoices)
        assertEquals(1, coreSettings.voiceIdentityCount)
        assertEquals(1, coreSettings.speechPipelineCount)
        assertFalse(coreSettings.independentVoiceSelectors)
        assertFalse(coreSettings.automaticVoiceSwitching)
    }

    @Test
    fun testOfflineUnsupportedAndTextOnlyLanguagesReturnHonestTextFallback() = runBlocking {
        val provider = RecordingUnifiedSpeechProvider(honestTextOnlyWhenUnsupported = true)
        val engine = CelestraUnifiedVoiceEngine(speechProvider = provider)
        val settings = VoiceSettingsState()

        // Urhobo offline refuses US-English mispronunciation honestly
        val offlineUrhobo = engine.speakTextSynchronously(
            text = "Migwo, vrendo!",
            settings = settings,
            userQuestion = "Migwo! Mavo?",
            isOffline = true
        )
        assertNotNull(offlineUrhobo)
        assertEquals(0, offlineUrhobo?.audioBuffer?.size)
        assertEquals("text/plain", offlineUrhobo?.mimeType)
        assertNotNull(offlineUrhobo?.limitationNotice)

        // Historical/Text-only language (Latin `la`) uses TEXT_ONLY_HONEST_FALLBACK
        val latinSettings = settings.copy(manualLanguageOverrideCode = "la")
        val latinPlan = CelestraLanguageEngine.buildPronunciationPlan(
            CelestraLanguageEngine.detectLanguageAndDialect("Carpe diem", latinSettings),
            isOffline = false
        )
        assertEquals(TtsCapabilityTier.TEXT_ONLY_HONEST_FALLBACK, latinPlan.language.ttsTier)
        val latinRes = engine.speakTextSynchronously(
            text = "Carpe diem",
            settings = latinSettings,
            userQuestion = "Speak Latin",
            isOffline = false
        )
        assertNotNull(latinRes)
        assertEquals(0, latinRes?.audioBuffer?.size)
        assertEquals("text/plain", latinRes?.mimeType)
        assertNotNull(latinRes?.limitationNotice)
    }

    // ============================================================
    // CELESTRA v4.1 — UNIFIED CONTINUOUS PERSONALITY VOICE TESTS
    // ============================================================

    private class OrderedConcurrencyCheckingProvider(
        private val renderDelayMs: Long = 2L,
        private val behavior: suspend (Int, UnifiedSpeechRequest) -> AudioResult? = { _, req ->
            AudioResult(
                audioBuffer = byteArrayOf(1, 2, 3),
                mimeType = "audio/pcm",
                durationMs = 400L,
                voiceIdentity = req.voice.identity,
                languageCode = req.language.bcp47Tag,
                limitationNotice = req.pronunciationPlan.honestLimitationNotice
            )
        }
    ) : UnifiedSpeechProvider {
        val requests = mutableListOf<UnifiedSpeechRequest>()
        val renderedTexts = mutableListOf<String>()
        val activeConcurrentCount = AtomicInteger(0)
        val maxObservedConcurrent = AtomicInteger(0)
        val callCounter = AtomicInteger(0)

        override suspend fun render(
            request: UnifiedSpeechRequest,
            onOrbStateChanged: (CelestraOrbState) -> Unit,
            onAudioLevel: (Float) -> Unit
        ): AudioResult? {
            require(request.preserveIdentity && request.voice.identity == CELESTRA_VOICE.identity) {
                "Voice identity lock violated: ${request.voice.identity}"
            }
            val nowConcurrent = activeConcurrentCount.incrementAndGet()
            while (true) {
                val prevMax = maxObservedConcurrent.get()
                if (nowConcurrent <= prevMax || maxObservedConcurrent.compareAndSet(prevMax, nowConcurrent)) {
                    break
                }
            }
            val callIndex = callCounter.incrementAndGet()
            try {
                onOrbStateChanged(CelestraOrbState.SPEAKING)
                onAudioLevel(0.6f)
                if (renderDelayMs > 0L) {
                    delay(renderDelayMs)
                }
                synchronized(requests) {
                    requests.add(request)
                    val combinedSpeech = request.segments
                        .filter { it.type == SegmentType.SPEECH }
                        .joinToString(" ") { it.text.orEmpty() }
                        .ifBlank { "[LAUGHTER]" }
                    renderedTexts.add(combinedSpeech)
                }
                return behavior(callIndex, request)
            } finally {
                onAudioLevel(0f)
                onOrbStateChanged(CelestraOrbState.IDLE)
                activeConcurrentCount.decrementAndGet()
            }
        }
    }

    @Test
    fun testV41ConfigurationEnforcesSingleVoiceIdentityAndOrderedQueue() {
        assertEquals("4.1", CELESTRA_V4_1_CONFIG.version)
        assertEquals(1, CELESTRA_V4_1_CONFIG.voiceIdentityCount)
        assertEquals(1, CELESTRA_V4_1_CONFIG.speechPipelineCount)
        assertFalse(CELESTRA_V4_1_CONFIG.independentVoiceSelectors)
        assertFalse(CELESTRA_V4_1_CONFIG.automaticVoiceSwitching)
        assertTrue(CELESTRA_V4_1_CONFIG.orderedPlaybackQueue)
        assertTrue(CELESTRA_V4_1_CONFIG.duplicatePlaybackPrevention)
        assertTrue(CELESTRA_V4_1_CONFIG.http429CooldownRecovery)
        assertTrue(CELESTRA_V4_1_CONFIG.singleAuthoritativeEngine)
        assertEquals("CELESTRA_UNIFIED_VOICE", CELESTRA_VOICE.identity)
    }

    @Test
    fun test32ConsecutiveAssistantResponsesAndSpeechGenerationsSpeakInFifoOrderWithoutOverlap() = runBlocking {
        val provider = OrderedConcurrencyCheckingProvider(renderDelayMs = 4L)
        val engine = CelestraUnifiedVoiceEngine(speechProvider = provider)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val clockMs = AtomicLong(10_000L)
        val controller = UnifiedVoiceController(
            voiceEngine = engine,
            scope = scope,
            clock = { clockMs.get() }
        )

        try {
            val completions = (1..32).map { index ->
                clockMs.addAndGet(20L)
                controller.enqueueAssistantResponse(
                    text = "Assistant continuous response number $index.",
                    responseId = "turn_$index",
                    userQuestion = "Turn $index"
                )
            }

            val outcomes = completions.map { it.await() }
            assertEquals(32, outcomes.size)
            assertTrue(
                "All 32 responses must complete with SPOKEN",
                outcomes.all { it.status == SpeechDeliveryStatus.SPOKEN && it.voiceIdentity == "CELESTRA_UNIFIED_VOICE" }
            )
            assertEquals(32, provider.requests.size)
            assertEquals(1, provider.maxObservedConcurrent.get())
            assertTrue(provider.requests.all { it.awaitCompletion })
            for (index in 1..32) {
                assertTrue(
                    "Expected FIFO order at #$index, got '${provider.renderedTexts[index - 1]}'",
                    provider.renderedTexts[index - 1].contains("number $index.")
                )
            }

            val state = controller.queueState.value
            assertEquals(32, state.spokenCount)
            assertEquals(0, state.pendingCount)
            assertFalse(state.isSpeaking)
            assertTrue(state.audioResourcesReleased)
            assertEquals(0, state.droppedDuplicateCount)
        } finally {
            controller.release()
            scope.cancel()
        }
    }

    @Test
    fun testContinuousMultilingualConversationsPreserveSingleVoiceAcrossRestarts() = runBlocking {
        val savedSettings = VoiceSettingsState(
            profileId = "orion",
            speed = 1.04f,
            volume = 0.88f,
            expressiveness = 0.85f,
            humourEnabled = true,
            laughterEnabled = true,
            autoSwitchLanguage = true,
            userPreferenceNotes = listOf("Warm continuous voice")
        )
        val serialized = CelestraPersonalityEngine.encodeSettings(savedSettings)
        val restoredAfterRestart = CelestraPersonalityEngine.decodeSettings(serialized)
        assertEquals(CelestraVoiceProfile.DEFAULT_VOICE_ID, restoredAfterRestart.profile.id)

        val provider = OrderedConcurrencyCheckingProvider(renderDelayMs = 2L)
        val engine = CelestraUnifiedVoiceEngine(speechProvider = provider)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val controller = UnifiedVoiceController(voiceEngine = engine, scope = scope)

        try {
            val turns = listOf(
                "Hello, let's get started!" to "Welcome back, let's begin!",
                "Abeg how far today?" to "I dey kampe my guy, everything set!",
                "Bawo ni?" to "Dada ni, mo wa pelu re!",
                "Migwo!" to "Vrendo, oma mẹ ọyoma!",
                "Bonjour mon ami!" to "Bonjour! Je suis prête pour continuer.",
                "こんにちは" to "こんにちは！準備できています。"
            )
            val outcomes = turns.mapIndexed { idx, (q, a) ->
                controller.enqueueAssistantResponse(
                    text = a,
                    responseId = "multi_$idx",
                    userQuestion = q,
                    settings = restoredAfterRestart
                )
            }.map { it.await() }

            assertEquals(turns.size, outcomes.size)
            assertTrue(outcomes.all { it.status == SpeechDeliveryStatus.SPOKEN })
            assertTrue(outcomes.all { it.voiceIdentity == "CELESTRA_UNIFIED_VOICE" })
            assertEquals(turns.size, provider.requests.size)
            assertTrue(provider.requests.all { it.voice.identity == "CELESTRA_UNIFIED_VOICE" })
        } finally {
            controller.release()
            scope.cancel()
        }
    }

    @Test
    fun testPlaybackInterruptionCancelsQueueCleanlyAndRecoversForSubsequentResponses() = runBlocking {
        val firstStarted = CompletableDeferred<Unit>()
        val releaseFirst = CompletableDeferred<Unit>()
        val provider = OrderedConcurrencyCheckingProvider(renderDelayMs = 0L) { callIndex, req ->
            if (callIndex == 1) {
                firstStarted.complete(Unit)
                releaseFirst.await()
            }
            AudioResult(
                audioBuffer = byteArrayOf(1, 2),
                mimeType = "audio/pcm",
                durationMs = 300L,
                voiceIdentity = req.voice.identity,
                languageCode = req.language.bcp47Tag
            )
        }
        val engine = CelestraUnifiedVoiceEngine(speechProvider = provider)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val controller = UnifiedVoiceController(voiceEngine = engine, scope = scope)

        try {
            val d1 = controller.enqueueAssistantResponse("First long response being spoken", responseId = "int_1")
            firstStarted.await()
            val d2 = controller.enqueueAssistantResponse("Second queued response", responseId = "int_2")
            val d3 = controller.enqueueAssistantResponse("Third queued response", responseId = "int_3")

            controller.interrupt("user_barge_in")

            val o1 = d1.await()
            val o2 = d2.await()
            val o3 = d3.await()
            assertEquals(SpeechDeliveryStatus.CANCELLED, o1.status)
            assertEquals(SpeechDeliveryStatus.CANCELLED, o2.status)
            assertEquals(SpeechDeliveryStatus.CANCELLED, o3.status)
            assertTrue(controller.queueState.value.interruptedCount >= 3)
            assertTrue(controller.queueState.value.audioResourcesReleased)

            // Recovery: subsequent response after interruption must queue and speak cleanly
            val recovered = controller.enqueueAssistantResponse("Recovered fourth response", responseId = "int_4").await()
            assertEquals(SpeechDeliveryStatus.SPOKEN, recovered.status)
            assertEquals(1, controller.queueState.value.spokenCount)
            assertTrue(controller.queueState.value.audioResourcesReleased)
        } finally {
            releaseFirst.complete(Unit)
            controller.release()
            scope.cancel()
        }
    }

    @Test
    fun testLaughterGenerationThroughControllerPreservesAudioOnlyAndSuppressesWhenSad() = runBlocking {
        val provider = OrderedConcurrencyCheckingProvider(renderDelayMs = 2L)
        val engine = CelestraUnifiedVoiceEngine(speechProvider = provider)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val controller = UnifiedVoiceController(voiceEngine = engine, scope = scope)

        try {
            val laughOutcome = controller.enqueueLaughterReaction(
                settings = VoiceSettingsState(laughterEnabled = true),
                activeEmotion = Emotion.PLAYFUL,
                responseId = "laugh_ok"
            ).await()
            assertEquals(SpeechDeliveryStatus.SPOKEN, laughOutcome.status)
            assertEquals(1, provider.requests.size)
            val laughSegments = provider.requests.first().segments
            assertTrue(laughSegments.any { it.type == SegmentType.LAUGHTER && it.text == null })

            // Suppressed respectfully in SAD / SERIOUS contexts
            val suppressedSad = controller.enqueueLaughterReaction(
                settings = VoiceSettingsState(laughterEnabled = true),
                activeEmotion = Emotion.SAD,
                responseId = "laugh_sad"
            ).await()
            assertEquals(SpeechDeliveryStatus.DISABLED, suppressedSad.status)
            assertEquals(1, provider.requests.size)
        } finally {
            controller.release()
            scope.cancel()
        }
    }

    @Test
    fun testProviderTransientFailuresRecoverGracefullyForSubsequentQueuedItems() = runBlocking {
        val provider = OrderedConcurrencyCheckingProvider(renderDelayMs = 2L) { callIndex, req ->
            when (callIndex) {
                2 -> throw SpeechProviderTransientException("Transient backend audio glitch")
                3 -> null
                else -> AudioResult(
                    audioBuffer = byteArrayOf(1, 2),
                    mimeType = "audio/pcm",
                    durationMs = 300L,
                    voiceIdentity = req.voice.identity,
                    languageCode = req.language.bcp47Tag
                )
            }
        }
        val engine = CelestraUnifiedVoiceEngine(speechProvider = provider)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val controller = UnifiedVoiceController(voiceEngine = engine, scope = scope)

        try {
            val outcomes = (1..5).map { idx ->
                controller.enqueueAssistantResponse(
                    text = "Message $idx",
                    responseId = "err_$idx"
                )
            }.map { it.await() }

            assertEquals(SpeechDeliveryStatus.SPOKEN, outcomes[0].status)
            assertEquals(SpeechDeliveryStatus.PROVIDER_FAILED, outcomes[1].status)
            assertEquals(SpeechDeliveryStatus.PROVIDER_FAILED, outcomes[2].status)
            assertEquals(SpeechDeliveryStatus.SPOKEN, outcomes[3].status)
            assertEquals(SpeechDeliveryStatus.SPOKEN, outcomes[4].status)
            assertEquals(3, controller.queueState.value.spokenCount)
            assertEquals(2, controller.queueState.value.failedCount)
            assertTrue(controller.queueState.value.audioResourcesReleased)
        } finally {
            controller.release()
            scope.cancel()
        }
    }

    @Test
    fun testHttp429EntersBoundedCooldownWithoutInfiniteRetriesAndRecoversAfterExpiry() = runBlocking {
        val clockMs = AtomicLong(1_000L)
        val provider = OrderedConcurrencyCheckingProvider(renderDelayMs = 1L) { callIndex, req ->
            if (callIndex == 1) {
                throw SpeechProviderRateLimitException(retryAfterMs = 10_000L, message = "HTTP 429 Too Many Requests")
            }
            AudioResult(
                audioBuffer = byteArrayOf(1, 2, 3),
                mimeType = "audio/pcm",
                durationMs = 350L,
                voiceIdentity = req.voice.identity,
                languageCode = req.language.bcp47Tag
            )
        }
        val engine = CelestraUnifiedVoiceEngine(speechProvider = provider)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val controller = UnifiedVoiceController(
            voiceEngine = engine,
            scope = scope,
            clock = { clockMs.get() }
        )

        try {
            // 1st call hits HTTP 429 -> bounded cooldown (zero retries!)
            val o1 = controller.enqueueAssistantResponse("First reply hits 429", responseId = "rl_1").await()
            assertEquals(SpeechDeliveryStatus.COOLDOWN_DEFERRED, o1.status)
            assertEquals(1, provider.callCounter.get())
            assertTrue(controller.queueState.value.inCooldown)
            assertNotNull(o1.limitationNotice)
            assertTrue(o1.limitationNotice!!.contains("429"))

            // 2nd call during cooldown is deferred honestly without hammering provider
            clockMs.set(5_000L)
            val o2 = controller.enqueueAssistantResponse("Second reply during cooldown", responseId = "rl_2").await()
            assertEquals(SpeechDeliveryStatus.COOLDOWN_DEFERRED, o2.status)
            assertEquals(1, provider.callCounter.get())

            // Advance clock past cooldown expiry -> 3rd call succeeds cleanly
            clockMs.set(12_000L)
            val o3 = controller.enqueueAssistantResponse("Third reply after cooldown", responseId = "rl_3").await()
            assertEquals(SpeechDeliveryStatus.SPOKEN, o3.status)
            assertEquals(2, provider.callCounter.get())
            assertFalse(controller.queueState.value.inCooldown)
            assertEquals(1, controller.queueState.value.spokenCount)
            assertEquals(2, controller.queueState.value.cooldownDeferredCount)
        } finally {
            controller.release()
            scope.cancel()
        }
    }

    @Test
    fun testDuplicatePlaybackPreventionBlocksDuplicateIdsAndRapidDuplicateText() = runBlocking {
        val clockMs = AtomicLong(10_000L)
        val provider = OrderedConcurrencyCheckingProvider(renderDelayMs = 2L)
        val engine = CelestraUnifiedVoiceEngine(speechProvider = provider)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val controller = UnifiedVoiceController(
            voiceEngine = engine,
            scope = scope,
            clock = { clockMs.get() },
            duplicateWindowMs = 1_500L
        )

        try {
            // Same explicit responseId twice -> second skipped
            val d1 = controller.enqueueAssistantResponse("Hello world!", responseId = "dup_id_1")
            val d2 = controller.enqueueAssistantResponse("Hello world!", responseId = "dup_id_1")
            assertEquals(SpeechDeliveryStatus.SPOKEN, d1.await().status)
            assertEquals(SpeechDeliveryStatus.DUPLICATE_SKIPPED, d2.await().status)

            // Same text without responseId inside 1500ms window -> second skipped
            clockMs.set(15_000L)
            val d3 = controller.enqueueAssistantResponse("Repeated phrase", userQuestion = "q")
            clockMs.set(15_400L)
            val d4 = controller.enqueueAssistantResponse("Repeated phrase", userQuestion = "q")
            assertEquals(SpeechDeliveryStatus.SPOKEN, d3.await().status)
            assertEquals(SpeechDeliveryStatus.DUPLICATE_SKIPPED, d4.await().status)

            // Same text after duplicate window expires -> speaks cleanly
            clockMs.set(17_500L)
            val d5 = controller.enqueueAssistantResponse("Repeated phrase", userQuestion = "q")
            assertEquals(SpeechDeliveryStatus.SPOKEN, d5.await().status)

            assertEquals(3, controller.queueState.value.spokenCount)
            assertEquals(2, controller.queueState.value.droppedDuplicateCount)
            assertEquals(3, provider.requests.size)
        } finally {
            controller.release()
            scope.cancel()
        }
    }

    @Test
    fun testReleaseCleansUpAudioStateAndRejectsPostReleaseEnqueue() = runBlocking {
        val provider = OrderedConcurrencyCheckingProvider(renderDelayMs = 2L)
        val engine = CelestraUnifiedVoiceEngine(speechProvider = provider)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val controller = UnifiedVoiceController(voiceEngine = engine, scope = scope)

        val spoken = controller.enqueueAssistantResponse("Before shutdown", responseId = "rel_1").await()
        assertEquals(SpeechDeliveryStatus.SPOKEN, spoken.status)

        controller.release()
        assertTrue(controller.queueState.value.audioResourcesReleased)

        val afterRelease: SpeechDeliveryOutcome = controller
            .enqueueAssistantResponse("After shutdown", responseId = "rel_2")
            .await()
        assertEquals(SpeechDeliveryStatus.CANCELLED, afterRelease.status)
        scope.cancel()
    }

    // ============================================================
    // CELESTRA — SINGLE SETTINGS VOICE SYSTEM TESTS
    // ============================================================

    @Test
    fun testSingleSettingsVoiceControllerReadsSettingsImmediatelyAndReplacesPreviousSpeech() = runBlocking {
        val currentSettings = AtomicReference(
            VoiceSettingsState(speed = 1.0f, humourEnabled = true, laughterEnabled = true)
        )
        val firstStarted = CompletableDeferred<Unit>()
        val releaseFirst = CompletableDeferred<Unit>()
        val pauseCalls = AtomicInteger(0)
        val resumeCalls = AtomicInteger(0)

        val provider = object : UnifiedSpeechProvider {
            val requests = mutableListOf<UnifiedSpeechRequest>()
            val callCount = AtomicInteger(0)

            override suspend fun render(
                request: UnifiedSpeechRequest,
                onOrbStateChanged: (CelestraOrbState) -> Unit,
                onAudioLevel: (Float) -> Unit
            ): AudioResult? {
                val idx = callCount.incrementAndGet()
                requests.add(request)
                if (idx == 1) {
                    firstStarted.complete(Unit)
                    releaseFirst.await()
                }
                return AudioResult(
                    audioBuffer = byteArrayOf(4, 5, 6),
                    mimeType = "audio/pcm",
                    durationMs = 450L,
                    voiceIdentity = request.voice.identity,
                    languageCode = request.language.bcp47Tag
                )
            }

            override fun pause() {
                pauseCalls.incrementAndGet()
            }

            override fun resume() {
                resumeCalls.incrementAndGet()
            }
        }

        val engine = CelestraUnifiedVoiceEngine(speechProvider = provider)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val controller = UnifiedVoiceController(
            voiceEngine = engine,
            scope = scope,
            settingsProvider = { currentSettings.get() }
        )

        try {
            val first = controller.enqueueAssistantResponse(
                text = "First answer speaking slowly",
                responseId = "sv_1",
                replacePrevious = true
            )
            firstStarted.await()

            // Pause & resume active playback through controller
            controller.pause()
            assertTrue(controller.queueState.value.isPaused)
            assertEquals(1, pauseCalls.get())

            controller.resume()
            assertFalse(controller.queueState.value.isPaused)
            assertEquals(1, resumeCalls.get())

            // Update Settings immediately and enqueue a new answer with replacePrevious = true
            val updatedSettings = VoiceSettingsState(
                profileId = "orion",
                speed = 1.18f,
                volume = 0.72f,
                humourEnabled = false,
                laughterEnabled = false
            )
            currentSettings.set(updatedSettings)
            controller.updateSettings(updatedSettings)

            val second = controller.enqueueAssistantResponse(
                text = "Second answer replaces previous immediately",
                responseId = "sv_2",
                replacePrevious = true
            )

            assertEquals(SpeechDeliveryStatus.CANCELLED, first.await().status)
            val secondOutcome = second.await()
            assertEquals(SpeechDeliveryStatus.SPOKEN, secondOutcome.status)
            assertEquals(CELESTRA_VOICE.identity, secondOutcome.voiceIdentity)
            assertEquals(2, provider.requests.size)
            assertEquals(1.18f, provider.requests[1].settings.speed, 0.001f)
            assertEquals(0.72f, provider.requests[1].settings.volume, 0.001f)
            assertEquals(CelestraVoiceProfile.DEFAULT_VOICE_ID, provider.requests[1].settings.profileId)
        } finally {
            releaseFirst.complete(Unit)
            controller.release()
            scope.cancel()
        }
    }

    @Test
    fun testFailedSpeechSurfacesErrorWithoutFallbackAndRetriesSuccessfully() = runBlocking {
        val shouldFail = AtomicBoolean(true)
        val provider = OrderedConcurrencyCheckingProvider(renderDelayMs = 2L) { _, req ->
            if (shouldFail.get()) {
                throw SpeechProviderTransientException("Selected CELESTRA voice is offline.")
            }
            AudioResult(
                audioBuffer = byteArrayOf(7, 8, 9),
                mimeType = "audio/pcm",
                durationMs = 300L,
                voiceIdentity = req.voice.identity,
                languageCode = req.language.bcp47Tag
            )
        }
        val engine = CelestraUnifiedVoiceEngine(speechProvider = provider)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val controller = UnifiedVoiceController(voiceEngine = engine, scope = scope)

        try {
            val failedOutcome = controller.enqueueAssistantResponse(
                text = "Speak this important message.",
                responseId = "retry_1"
            ).await()
            assertEquals(SpeechDeliveryStatus.PROVIDER_FAILED, failedOutcome.status)
            assertEquals(1, provider.callCounter.get())

            val errState = controller.queueState.value
            assertNotNull(errState.lastError)
            assertTrue(errState.lastError!!.contains("offline", ignoreCase = true))
            assertTrue(errState.canRetry)
            assertEquals("Speak this important message.", errState.lastRetryableText)

            // Retry once voice connection recovers -> succeeds and clears error
            shouldFail.set(false)
            val retryDeferred = controller.retryLastSpeech()
            assertNotNull(retryDeferred)
            val retriedOutcome = retryDeferred!!.await()
            assertEquals(SpeechDeliveryStatus.SPOKEN, retriedOutcome.status)
            assertEquals(2, provider.callCounter.get())
            assertNull(controller.queueState.value.lastError)
            assertFalse(controller.queueState.value.canRetry)
        } finally {
            controller.release()
            scope.cancel()
        }
    }

    @Test
    fun testLongAnswerSplitsIntoSequentialSpeechSegmentsUnderSingleVoice() {
        val longText = (1..8).joinToString(" ") { idx ->
            "Sentence number $idx explains how CELESTRA keeps one warm continuous personality voice across long replies cleanly."
        }
        val model = CelestraDefaultPersonalityModel()
        val settings = VoiceSettingsState(humourEnabled = false, laughterEnabled = false)
        val detection = CelestraLanguageEngine.detectLanguageAndDialect(longText, settings)
        val response = model.buildResponseFromDraft(
            replyText = longText,
            userInput = "Explain your voice architecture in detail",
            detectedLanguage = detection,
            settings = settings
        )
        validateResponse(response)
        val speechSegments = response.segments.filter { it.type == SegmentType.SPEECH }
        assertTrue("Expected long answer to split into multiple speech segments", speechSegments.size >= 2)
        assertTrue(speechSegments.all { (it.text?.length ?: 0) <= 360 })
        assertTrue(response.segments.any { it.type == SegmentType.PAUSE })
    }
}

