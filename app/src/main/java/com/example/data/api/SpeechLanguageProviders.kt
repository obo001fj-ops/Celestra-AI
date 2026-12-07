package com.example.data.api

import android.content.Context
import android.util.Log
import com.example.util.CelestraLanguageEngine
import com.example.util.CelestraPersonalityEngine
import com.example.util.LanguageCapabilityEntry
import com.example.util.LanguageCapabilityRegistry
import com.example.util.LanguageDetectionResult
import com.example.util.NativePronunciationPlan
import com.example.util.VoiceSettingsState
import kotlinx.coroutines.TimeoutCancellationException
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

private const val TAG = "SpeechLangProviders"

// ============================================================================
// UNIFIED LANGUAGE & SPEECH PROVIDER INTERFACES
// ============================================================================

interface SpeechToTextProvider {
    val providerId: String
    fun isAvailable(context: Context): Boolean
}

interface LanguageIdentificationProvider {
    val providerId: String
    fun identifyTurnLanguage(text: String, settings: VoiceSettingsState): LanguageDetectionResult
}

interface TranslationUnderstandingProvider {
    val providerId: String
    fun supportsTranslation(sourceCode: String, targetCode: String): Boolean
}

interface TextGenerationProvider {
    val providerId: String
    suspend fun generate(prompt: String, history: List<Pair<String, String>>, directives: String): Result<String>
}

interface NativePronunciationProcessor {
    val providerId: String
    fun createPlan(detection: LanguageDetectionResult, isOffline: Boolean): NativePronunciationPlan
}

interface TextToSpeechProvider {
    val providerId: String
    fun supportsLanguage(entry: LanguageCapabilityEntry, isOffline: Boolean): Boolean
}

interface AudioPlaybackController {
    val controllerId: String
    fun stopAllPlayback()
}

interface VadAndPreprocessor {
    val preprocessorId: String
    val supportsAcousticEchoCanceling: Boolean
    val supportsNoiseSuppression: Boolean
}

// ============================================================================
// CONCRETE ADAPTER IMPLEMENTATIONS
// ============================================================================

class CelestraLanguageIdProvider : LanguageIdentificationProvider {
    override val providerId: String = "celestra-lang-id-v2"

    override fun identifyTurnLanguage(
        text: String,
        settings: VoiceSettingsState
    ): LanguageDetectionResult {
        return CelestraLanguageEngine.detectLanguageAndDialect(text, settings)
    }
}

class CelestraPronunciationProcessor : NativePronunciationProcessor {
    override val providerId: String = "celestra-native-prosody-v2"

    override fun createPlan(
        detection: LanguageDetectionResult,
        isOffline: Boolean
    ): NativePronunciationPlan {
        return CelestraLanguageEngine.buildPronunciationPlan(detection, isOffline)
    }
}

class CelestraTranslationProvider : TranslationUnderstandingProvider {
    override val providerId: String = "celestra-gemini-multilingual-understanding"

    override fun supportsTranslation(sourceCode: String, targetCode: String): Boolean {
        val src = LanguageCapabilityRegistry.getOrResolveDynamic(sourceCode)
        val dst = LanguageCapabilityRegistry.getOrResolveDynamic(targetCode)
        return src.translationSupported && dst.translationSupported
    }
}

class GeminiFirebaseTextProvider(
    private val brain: FirebaseGeminiBrain
) : TextGenerationProvider {
    override val providerId: String = "firebase-ai-logic-gemini"

    override suspend fun generate(
        prompt: String,
        history: List<Pair<String, String>>,
        directives: String
    ): Result<String> {
        return when (val res = brain.generateReply(prompt = prompt, history = history, extraDirectives = directives)) {
            is FirebaseGeminiBrain.BrainResult.Success -> Result.success(res.text)
            is FirebaseGeminiBrain.BrainResult.Error -> Result.failure(IllegalStateException(res.message))
        }
    }
}

// ============================================================================
// CENTRALIZED ERROR CLASSIFICATION & AUTOMATIC RECOVERY ENGINE
// ============================================================================

enum class CelestraErrorCategory(val label: String) {
    UNSUPPORTED_LANGUAGE("Language / Script Notice"),
    MISSING_OFFLINE_TTS("Offline Speech Unavailable"),
    CLOUD_MODEL_UNAVAILABLE("AI Model Temporarily Unavailable"),
    AUTH_CREDENTIALS("Authentication Required"),
    NETWORK_OFFLINE("Network Connectivity"),
    AUDIO_DEVICE("Microphone / Audio Hardware"),
    IMAGE_GENERATION("Image Generation Failed"),
    VIDEO_GENERATION("Video Generation Failed"),
    RATE_LIMIT_OR_QUOTA("Quota / Rate Limit"),
    UNKNOWN("Unexpected Service Error")
}

enum class CelestraRecoveryStrategy {
    USE_CLOUD_FALLBACK,
    USE_DEVICE_OFFLINE_FALLBACK,
    TEXT_ONLY_HONEST_FALLBACK,
    RETRYABLE_TRANSIENT,
    REQUIRE_NETWORK_OR_SIGNIN,
    SURFACE_CLEAR_ERROR
}

data class CelestraErrorReport(
    val category: CelestraErrorCategory,
    val strategy: CelestraRecoveryStrategy,
    val userSafeMessage: String,
    val canRetry: Boolean
)

object CelestraErrorRecoveryEngine {

    private val REDACT_KEY_REGEX = Regex(
        """(?i)(?:bearer\s+\S+|(?:api[_-]?key|token|secret|password|authorization)\s*[:=]\s*\S+)"""
    )

    fun sanitizeTechnicalText(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return raw
            .replace(REDACT_KEY_REGEX, "[redacted]")
            .replace(Regex("""AIza[0-9A-Za-z\-_]{20,}"""), "[redacted]")
            .replace(Regex("""sk-[0-9A-Za-z\-_]{16,}"""), "[redacted]")
            .trim()
            .take(240)
    }

    fun classify(
        error: Throwable? = null,
        rawMessage: String? = null,
        isOffline: Boolean = false,
        targetLanguage: LanguageCapabilityEntry? = null,
        contextHint: String = "general"
    ): CelestraErrorReport {
        val msg = sanitizeTechnicalText(rawMessage ?: error?.localizedMessage ?: error?.message)
        val low = msg.lowercase()

        if (isOffline || error is UnknownHostException || low.contains("offline") || low.contains("unable to resolve host") || low.contains("no internet")) {
            val langNote = targetLanguage?.let {
                if (!it.offlineTextSupported) " Full ${it.name} translation/speech requires internet." else ""
            }.orEmpty()
            return CelestraErrorReport(
                category = CelestraErrorCategory.NETWORK_OFFLINE,
                strategy = if (contextHint == "image" || contextHint == "video") {
                    CelestraRecoveryStrategy.REQUIRE_NETWORK_OR_SIGNIN
                } else {
                    CelestraRecoveryStrategy.USE_DEVICE_OFFLINE_FALLBACK
                },
                userSafeMessage = when (contextHint) {
                    "image" -> "You appear to be offline. Connect to the internet and tap Retry to generate this AI image."
                    "video" -> "AI video rendering needs an active internet connection. Connect to Wi-Fi/data and tap Retry."
                    else -> "You're currently offline — local chat & math are ready.$langNote"
                },
                canRetry = true
            )
        }

        if (error is TimeoutCancellationException || error is SocketTimeoutException || low.contains("timed out") || low.contains("timeout")) {
            return CelestraErrorReport(
                category = CelestraErrorCategory.CLOUD_MODEL_UNAVAILABLE,
                strategy = CelestraRecoveryStrategy.RETRYABLE_TRANSIENT,
                userSafeMessage = "The request took too long to respond. Tap Retry to try again cleanly.",
                canRetry = true
            )
        }

        if (low.contains("401") || low.contains("403") || low.contains("unauthenticated") || low.contains("app check") || low.contains("permission_denied") || low.contains("sign in")) {
            return CelestraErrorReport(
                category = CelestraErrorCategory.AUTH_CREDENTIALS,
                strategy = CelestraRecoveryStrategy.REQUIRE_NETWORK_OR_SIGNIN,
                userSafeMessage = "Cloud verification or sign-in is required for this request. Please check your sign-in status and try again.",
                canRetry = true
            )
        }

        if (low.contains("429") || low.contains("quota") || low.contains("rate limit") || low.contains("resource_exhausted")) {
            return CelestraErrorReport(
                category = CelestraErrorCategory.RATE_LIMIT_OR_QUOTA,
                strategy = CelestraRecoveryStrategy.RETRYABLE_TRANSIENT,
                userSafeMessage = "AI service capacity is temporarily busy. Please wait a few seconds and tap Retry.",
                canRetry = true
            )
        }

        if (low.contains("audiorecord") || low.contains("microphone") || low.contains("record_audio") || low.contains("audiotrack")) {
            return CelestraErrorReport(
                category = CelestraErrorCategory.AUDIO_DEVICE,
                strategy = CelestraRecoveryStrategy.TEXT_ONLY_HONEST_FALLBACK,
                userSafeMessage = "Audio microphone or speaker initialization failed. Check microphone permission or keep chatting in text.",
                canRetry = true
            )
        }

        if (contextHint == "tts_offline" || low.contains("tts") || low.contains("voice not installed")) {
            val langName = targetLanguage?.name ?: "this language"
            return CelestraErrorReport(
                category = CelestraErrorCategory.MISSING_OFFLINE_TTS,
                strategy = CelestraRecoveryStrategy.TEXT_ONLY_HONEST_FALLBACK,
                userSafeMessage = "Offline device speech voice for $langName isn't installed; showing text reply honestly.",
                canRetry = false
            )
        }

        if (contextHint == "image") {
            return CelestraErrorReport(
                category = CelestraErrorCategory.IMAGE_GENERATION,
                strategy = CelestraRecoveryStrategy.SURFACE_CLEAR_ERROR,
                userSafeMessage = msg.ifBlank { "Image generation couldn't complete right now. Tap Retry to try again." },
                canRetry = true
            )
        }

        if (contextHint == "video") {
            return CelestraErrorReport(
                category = CelestraErrorCategory.VIDEO_GENERATION,
                strategy = CelestraRecoveryStrategy.SURFACE_CLEAR_ERROR,
                userSafeMessage = msg.ifBlank { "Video generation couldn't complete cleanly right now. Tap Retry to try again." },
                canRetry = true
            )
        }

        if (error is IOException || low.contains("502") || low.contains("503") || low.contains("unavailable")) {
            return CelestraErrorReport(
                category = CelestraErrorCategory.CLOUD_MODEL_UNAVAILABLE,
                strategy = CelestraRecoveryStrategy.RETRYABLE_TRANSIENT,
                userSafeMessage = "Cloud AI is temporarily unavailable. Please tap Retry in a moment.",
                canRetry = true
            )
        }

        runCatching { Log.w(TAG, "Classified general error safely: $msg") }
        return CelestraErrorReport(
            category = CelestraErrorCategory.UNKNOWN,
            strategy = CelestraRecoveryStrategy.SURFACE_CLEAR_ERROR,
            userSafeMessage = msg.ifBlank { "Something went wrong on that request. Please try again." },
            canRetry = true
        )
    }

    fun buildUnifiedVoiceCapabilitySummary(
        lang: LanguageCapabilityEntry,
        settings: VoiceSettingsState,
        isOffline: Boolean
    ): String {
        val voiceName = settings.profile.shortName
        return when {
            lang.category.name == "SIGNED_LANGUAGE" -> "$voiceName • ${lang.name} (Text/Gloss Mode)"
            isOffline && lang.offlineLocaleTag.isNullOrBlank() -> "$voiceName • ${lang.name} (Offline Text Mode)"
            isOffline -> "$voiceName • ${lang.name} (Offline Device TTS)"
            else -> "$voiceName • ${lang.name} (${lang.ttsTier.label})"
        }
    }
}
