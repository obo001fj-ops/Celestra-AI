package com.example

import android.app.Application
import com.example.data.api.CelestraLiveVoiceClient
import com.example.util.CelestraLanguageEngine
import com.example.util.VoiceManager
import com.example.util.VoiceSettingsState
import com.example.voice.CELESTRA_VOICE
import com.example.voice.Delivery
import com.example.voice.Emotion
import com.example.voice.FirebaseUnifiedSpeechProvider
import com.example.voice.SegmentType
import com.example.voice.SpeechProviderTransientException
import com.example.voice.UnifiedSpeechRequest
import com.example.voice.VoiceSegment
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class SingleSettingsVoiceTest {

    @Test
    fun voiceManagerEnforcesBuiltInSettingsVoiceWhilePreservingSpeechFormatting() {
        val app: Application = RuntimeEnvironment.getApplication()
        val manager = VoiceManager(app)
        try {
            // In Robolectric without a bound system TTS service, VoiceManager reports unavailable cleanly
            assertFalse(manager.speakGuarded("Use built-in Settings voice only"))
            assertTrue(
                manager.lastSpeechLimitation.value.orEmpty()
                    .contains("Built-in CELESTRA device voice engine is unavailable", ignoreCase = true)
            )
            assertFalse(manager.isSpeaking.value)

            runBlocking {
                val awaited = manager.speakGuardedAndAwait("No remote fallback")
                assertFalse(awaited)
            }

            // Locked identity & speech cleanup remain intact
            assertEquals(CELESTRA_VOICE.geminiVoiceName, manager.voiceSettings.value.profile.geminiVoiceName)
            val formatted = VoiceManager.formatForSpeech("**Hello** _CELESTRA_! [laugh]")
            assertTrue(formatted.contains("Hello"))
            assertFalse(formatted.contains("[laugh]"))
        } finally {
            manager.shutdown()
        }
    }

    @Test
    fun firebaseUnifiedSpeechProviderUsesOnlyBuiltInSettingsVoiceAndSupportsTextFallback() = runBlocking {
        val app: Application = RuntimeEnvironment.getApplication()
        val liveClient = CelestraLiveVoiceClient(app)
        try {
            // Without an active VoiceManager, FirebaseUnifiedSpeechProvider fails explicitly without switching voice
            val providerWithoutManager = FirebaseUnifiedSpeechProvider(
                liveVoiceClient = liveClient,
                voiceManager = null,
                isOfflineProvider = { true }
            )
            val settings = VoiceSettingsState()
            val detection = CelestraLanguageEngine.detectLanguageAndDialect("Hello there!", settings)
            val plan = CelestraLanguageEngine.buildPronunciationPlan(detection, isOffline = true)

            val request = UnifiedSpeechRequest(
                voice = CELESTRA_VOICE,
                language = plan.language,
                pronunciationPlan = plan,
                segments = listOf(
                    VoiceSegment(
                        type = SegmentType.SPEECH,
                        text = "Hello there!",
                        emotion = Emotion.HAPPY,
                        delivery = Delivery.CONVERSATIONAL
                    )
                ),
                settings = settings
            )

            try {
                providerWithoutManager.render(
                    request = request,
                    onOrbStateChanged = {},
                    onAudioLevel = {}
                )
                fail("Expected SpeechProviderTransientException when built-in Settings voice engine is unavailable")
            } catch (expected: SpeechProviderTransientException) {
                assertTrue(expected.message.contains("built-in Settings voice engine", ignoreCase = true))
            }

            // Text-only historical language (`la`) still provides honest text-only response
            val latinSettings = settings.copy(manualLanguageOverrideCode = "la")
            val latinDetection = CelestraLanguageEngine.detectLanguageAndDialect("Carpe diem", latinSettings)
            val latinPlan = CelestraLanguageEngine.buildPronunciationPlan(latinDetection, isOffline = false)
            val latinResult = providerWithoutManager.render(
                request = UnifiedSpeechRequest(
                    voice = CELESTRA_VOICE,
                    language = latinPlan.language,
                    pronunciationPlan = latinPlan,
                    segments = listOf(VoiceSegment(type = SegmentType.SPEECH, text = "Carpe diem")),
                    settings = latinSettings
                ),
                onOrbStateChanged = {},
                onAudioLevel = {}
            )
            assertNotNull(latinResult)
            assertEquals("text/plain", latinResult?.mimeType)
            assertEquals(0, latinResult?.audioBuffer?.size)
        } finally {
            liveClient.release()
        }
    }
}
