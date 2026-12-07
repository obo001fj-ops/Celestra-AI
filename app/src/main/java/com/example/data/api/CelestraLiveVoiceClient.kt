package com.example.data.api

import android.content.Context
import android.graphics.Bitmap
import com.example.util.CelestraOrbState
import com.example.util.EmotionTone
import com.example.util.LaughterStyle
import com.example.util.NativePronunciationPlan
import com.example.util.VoiceSettingsState
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.concurrent.atomic.AtomicBoolean

/**
 * CELESTRA Voice Client — External Cloud TTS & Gemini Live Voice Endpoints Permanently Disconnected.
 *
 * Per CELESTRA's permanent voice architecture mandate:
 * - Zero calls to `gemini-3.1-flash-tts-preview`, `gemini-3.1-flash-live-preview`, or any external TTS endpoint.
 * - Zero HTTP 429 speech-synthesis requests or retries.
 * - All spoken CELESTRA responses flow exclusively through CELESTRA's built-in Settings voice engine
 *   (`VoiceManager` + `CelestraPersonalityEngine` + `UnifiedVoiceController`).
 */
class CelestraLiveVoiceClient(@Suppress("UNUSED_PARAMETER") private val context: Context) {

    companion object {
        const val DISCONNECTED_NOTICE =
            "External cloud TTS and live voice endpoints are permanently disconnected. CELESTRA uses only its built-in Settings voice engine."
        const val INPUT_SAMPLE_RATE = 16_000
        const val OUTPUT_SAMPLE_RATE = 24_000
    }

    private val isReleasedFlag = AtomicBoolean(false)
    private val isSpeechPausedFlag = AtomicBoolean(false)
    private val isLiveSessionActiveFlag = AtomicBoolean(false)

    @Volatile
    private var currentVolume: Float = 0.90f

    @Volatile
    private var currentSpeed: Float = 0.98f

    @Suppress("unused")
    private val internalState = MutableStateFlow(false)

    fun isLiveActive(): Boolean = isLiveSessionActiveFlag.get()

    fun isSpeechPaused(): Boolean = isSpeechPausedFlag.get()

    fun isPlayingOrPaused(): Boolean = false

    fun hasActiveAudioResources(): Boolean = false

    fun pauseSpeechPlayback(onOrbStateChanged: ((CelestraOrbState) -> Unit)? = null) {
        isSpeechPausedFlag.set(true)
        onOrbStateChanged?.invoke(CelestraOrbState.IDLE)
    }

    fun resumeSpeechPlayback(@Suppress("UNUSED_PARAMETER") onOrbStateChanged: ((CelestraOrbState) -> Unit)? = null) {
        if (isReleasedFlag.get()) return
        isSpeechPausedFlag.set(false)
    }

    fun updateVolume(volume: Float) {
        currentVolume = volume.coerceIn(0.10f, 1.00f)
    }

    fun updateSpeed(speed: Float) {
        currentSpeed = speed.coerceIn(0.70f, 1.50f)
    }

    /**
     * External bidirectional cloud voice streaming is disconnected.
     * Live Voice Conversation in [com.example.ui.CelestraViewModel] runs on device STT (`SpeechRecognizer`),
     * CELESTRA chat intelligence, and CELESTRA's built-in Settings voice engine (`VoiceManager`).
     */
    fun startLiveConversation(
        @Suppress("UNUSED_PARAMETER") userName: String,
        @Suppress("UNUSED_PARAMETER") settings: VoiceSettingsState,
        @Suppress("UNUSED_PARAMETER") sharedDirectives: String,
        @Suppress("UNUSED_PARAMETER") recentHistorySummary: String,
        onOrbStateChanged: (CelestraOrbState) -> Unit,
        onAudioLevel: (Float) -> Unit,
        @Suppress("UNUSED_PARAMETER") onUserTranscript: (String) -> Unit,
        @Suppress("UNUSED_PARAMETER") onAssistantTranscript: (String) -> Unit,
        @Suppress("UNUSED_PARAMETER") onTurnCompleted: (userText: String, assistantText: String) -> Unit,
        onLaughterDetected: (LaughterStyle?) -> Unit,
        onError: (String) -> Unit
    ) {
        isLiveSessionActiveFlag.set(false)
        onAudioLevel(0f)
        onLaughterDetected(null)
        onOrbStateChanged(CelestraOrbState.IDLE)
        onError(DISCONNECTED_NOTICE)
    }

    fun sendVisualFrame(@Suppress("UNUSED_PARAMETER") bitmap: Bitmap) {
        // No-op: external Gemini Live video stream is disconnected.
    }

    fun interruptSpeechPlayback(onOrbStateChanged: ((CelestraOrbState) -> Unit)? = null) {
        isSpeechPausedFlag.set(false)
        onOrbStateChanged?.invoke(CelestraOrbState.IDLE)
    }

    fun stopLiveConversation(onOrbStateChanged: ((CelestraOrbState) -> Unit)? = null) {
        isLiveSessionActiveFlag.set(false)
        isSpeechPausedFlag.set(false)
        onOrbStateChanged?.invoke(CelestraOrbState.IDLE)
    }

    @Suppress("UNUSED_PARAMETER")
    suspend fun speakWithGeminiTts(
        text: String,
        settings: VoiceSettingsState,
        emotion: EmotionTone,
        laughterStyle: LaughterStyle?,
        pronunciationPlan: NativePronunciationPlan? = null,
        onOrbStateChanged: (CelestraOrbState) -> Unit,
        onAudioLevel: (Float) -> Unit,
        awaitCompletion: Boolean = false,
        interruptPrevious: Boolean = false,
        propagateProviderErrors: Boolean = false
    ): Boolean {
        onAudioLevel(0f)
        onOrbStateChanged(CelestraOrbState.IDLE)
        if (propagateProviderErrors) {
            throw com.example.voice.SpeechProviderTransientException(DISCONNECTED_NOTICE)
        }
        return false
    }

    @Suppress("UNUSED_PARAMETER")
    suspend fun playNaturalLaughterReaction(
        style: LaughterStyle,
        settings: VoiceSettingsState,
        onOrbStateChanged: (CelestraOrbState) -> Unit,
        onAudioLevel: (Float) -> Unit,
        awaitCompletion: Boolean = false,
        interruptPrevious: Boolean = false,
        propagateProviderErrors: Boolean = false
    ): Boolean {
        onAudioLevel(0f)
        onOrbStateChanged(CelestraOrbState.IDLE)
        if (propagateProviderErrors) {
            throw com.example.voice.SpeechProviderTransientException(DISCONNECTED_NOTICE)
        }
        return false
    }

    @Suppress("UNUSED_PARAMETER")
    suspend fun playDecodedAudioBytes(
        encodedOrPcmBytes: ByteArray,
        mimeType: String,
        volume: Float,
        speed: Float,
        isLaughter: Boolean,
        onOrbStateChanged: (CelestraOrbState) -> Unit,
        onAudioLevel: (Float) -> Unit,
        awaitCompletion: Boolean,
        interruptPrevious: Boolean = false
    ): Boolean {
        onAudioLevel(0f)
        onOrbStateChanged(CelestraOrbState.IDLE)
        return false
    }

    fun release() {
        isReleasedFlag.set(true)
        stopLiveConversation()
    }
}
