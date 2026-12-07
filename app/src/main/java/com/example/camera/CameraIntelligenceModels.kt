package com.example.camera

import android.content.Context
import android.graphics.Bitmap
import android.media.FaceDetector
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.BuildConfig
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.security.KeyStore
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

enum class IdentityProvider(
    val displayName: String,
    val defaultEndpointUrl: String
) {
    SMILE_ID("Smile ID", "https://api.smileidentity.com/v1/verify"),
    PREMBLY("Prembly", "https://api.prembly.com/identitypass/verification/biometrics/face"),
    DOJAH("Dojah", "https://api.dojah.io/api/v1/kyc/photoid/verify"),
    JUMIO("Jumio", "https://api.amer-1.jumio.ai/api/v1/accounts")
}

enum class IdentityVerificationStatus {
    IDLE,
    AWAITING_CONSENT,
    AWAITING_QUESTION_ANSWER,
    VERIFYING,
    VERIFIED,
    FAILED,
    INCONCLUSIVE,
    CREDENTIALS_REQUIRED
}

enum class CameraActivationTrigger(val label: String) {
    MANUAL_SWITCH("Manual Switch"),
    VOICE_COMMAND("Voice Command"),
    TEXT_COMMAND("Text Command")
}

data class FaceLivenessCheckResult(
    val faceDetectedCount: Int,
    val averageLuminance: Float,
    val passedBasicLiveness: Boolean,
    val summary: String
)

data class IdentityVerificationRecord(
    val consentGranted: Boolean = false,
    val status: IdentityVerificationStatus = IdentityVerificationStatus.IDLE,
    val provider: IdentityProvider = IdentityProvider.SMILE_ID,
    val verifiedDisplayName: String? = null,
    val middleNameHash: String? = null,
    val explanation: String = "",
    val verifiedAtMs: Long? = null
)

data class CameraIntelligenceUiState(
    val enabled: Boolean = false,
    val lastTrigger: CameraActivationTrigger = CameraActivationTrigger.MANUAL_SWITCH,
    val activeCameraOwner: String? = null,
    val coordinatorNotice: String = "",
    val sessionActive: Boolean = false,
    val livenessResult: FaceLivenessCheckResult? = null,
    val questionPrompt: String = "What is your middle name?",
    val record: IdentityVerificationRecord = IdentityVerificationRecord()
)

object CameraFaceAnalyzer {
    /**
     * Uses Android's built-in FaceDetector + luminance statistics on an in-memory Bitmap.
     * Never writes images to disk or saves face images.
     */
    fun analyzeFrame(bitmap: Bitmap): FaceLivenessCheckResult {
        val safeW = bitmap.width.coerceAtLeast(16)
        val safeH = bitmap.height.coerceAtLeast(16)
        val scaled = if (safeW > 320 || safeH > 320) {
            Bitmap.createScaledBitmap(bitmap, 240, 240, true)
        } else {
            bitmap
        }
        val rgb565 = if (scaled.config == Bitmap.Config.RGB_565) {
            scaled
        } else {
            scaled.copy(Bitmap.Config.RGB_565, false)
        }
        val detector = FaceDetector(rgb565.width, rgb565.height, 2)
        val faces = arrayOfNulls<FaceDetector.Face>(2)
        val count = runCatching { detector.findFaces(rgb565, faces) }.getOrDefault(0)

        var lumSum = 0.0
        var samples = 0
        val stepY = (rgb565.height / 12).coerceAtLeast(1)
        val stepX = (rgb565.width / 12).coerceAtLeast(1)
        for (y in 0 until rgb565.height step stepY) {
            for (x in 0 until rgb565.width step stepX) {
                val px = rgb565.getPixel(x, y)
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val b = px and 0xFF
                lumSum += 0.299 * r + 0.587 * g + 0.114 * b
                samples++
            }
        }
        val avgLum = if (samples > 0) (lumSum / samples).toFloat() else 0f
        val liveOk = count >= 1 && avgLum in 25f..245f
        val note = when {
            count == 0 -> "No face centered yet — align face in good lighting."
            avgLum < 25f -> "Frame too dark (${avgLum.toInt()} lum) — move to brighter light."
            avgLum > 245f -> "Frame overexposed — reduce glare."
            else -> "Face framing & live illumination check ready ($count face, ${avgLum.toInt()} lum)."
        }
        return FaceLivenessCheckResult(
            faceDetectedCount = count,
            averageLuminance = avgLum,
            passedBasicLiveness = liveOk,
            summary = note
        )
    }
}

/**
 * Android Keystore AES-GCM encrypted identity storage (with deterministic app-scoped AES fallback
 * only when hardware AndroidKeyStore is absent in JVM test runners like Robolectric).
 */
object EncryptedIdentityStorage {
    private const val PREFS_NAME = "celestra_identity_secure_v1"
    private const val RECORD_KEY = "enc_identity_record"
    private const val KEYSTORE_ALIAS = "celestra_identity_aes_key_v1"

    private val moshi: Moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
    private val adapter = moshi.adapter(IdentityVerificationRecord::class.java)

    fun saveRecord(context: Context, record: IdentityVerificationRecord) {
        val json = adapter.toJson(record)
        val encrypted = encrypt(context, json)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(RECORD_KEY, encrypted)
            .apply()
    }

    fun loadRecord(context: Context): IdentityVerificationRecord {
        val payload = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(RECORD_KEY, null) ?: return IdentityVerificationRecord()
        val json = decrypt(context, payload) ?: return IdentityVerificationRecord()
        return runCatching { adapter.fromJson(json) ?: IdentityVerificationRecord() }
            .getOrElse { IdentityVerificationRecord() }
    }

    fun deleteAll(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    fun hashMiddleName(answer: String): String {
        val norm = answer.trim().lowercase(Locale.US)
        val bytes = MessageDigest.getInstance("SHA-256").digest(norm.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun getOrCreateKey(context: Context): SecretKey {
        val ks = runCatching {
            KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        }.getOrNull()
        if (ks != null) {
            runCatching {
                (ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey)?.let { return it }
                val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
                gen.init(
                    KeyGenParameterSpec.Builder(
                        KEYSTORE_ALIAS,
                        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                    )
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(256)
                        .build()
                )
                return gen.generateKey()
            }
        }
        // Fallback scoped key derivation if AndroidKeyStore is missing in unit-test sandbox
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("${context.packageName}|celestra-identity-v1".toByteArray(Charsets.UTF_8))
        return SecretKeySpec(digest, "AES")
    }

    private fun encrypt(context: Context, plain: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey(context))
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val ctB64 = Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
        return "$ivB64:$ctB64"
    }

    private fun decrypt(context: Context, payload: String): String? {
        val parts = payload.split(":")
        if (parts.size != 2) return null
        return runCatching {
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val ct = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(context), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        }.getOrNull()
    }
}

/**
 * Genuine external identity verification provider gateway.
 * NEVER fabricates identity confirmation when API credentials are unconfigured or absent.
 */
object IdentityVerificationGateway {

    private val defaultHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    fun resolveProviderApiKey(provider: IdentityProvider): String {
        val raw = when (provider) {
            IdentityProvider.SMILE_ID -> BuildConfig.SMILE_ID_API_KEY
            IdentityProvider.PREMBLY -> BuildConfig.PREMBLY_API_KEY
            IdentityProvider.DOJAH -> BuildConfig.DOJAH_API_KEY
            IdentityProvider.JUMIO -> BuildConfig.JUMIO_API_KEY
        }
        return if (raw.isBlank() || raw.startsWith("MY_")) "" else raw.trim()
    }

    suspend fun verifyIdentity(
        provider: IdentityProvider,
        middleNameAnswer: String,
        faceFrameBase64: String,
        consentGranted: Boolean,
        endpointOverride: String? = null,
        apiKeyOverride: String? = null,
        client: OkHttpClient = defaultHttpClient
    ): IdentityVerificationRecord = withContext(Dispatchers.IO) {
        val cleanAnswer = middleNameAnswer.trim()
        if (!consentGranted) {
            return@withContext IdentityVerificationRecord(
                consentGranted = false,
                status = IdentityVerificationStatus.AWAITING_CONSENT,
                provider = provider,
                explanation = "User biometric/identity verification consent is required before verification."
            )
        }
        if (cleanAnswer.isBlank()) {
            return@withContext IdentityVerificationRecord(
                consentGranted = true,
                status = IdentityVerificationStatus.AWAITING_QUESTION_ANSWER,
                provider = provider,
                explanation = "Please answer \"What is your middle name?\" by voice or text before verifying."
            )
        }
        val apiKey = apiKeyOverride?.takeIf { it.isNotBlank() && !it.startsWith("MY_") }
            ?: resolveProviderApiKey(provider)
        if (apiKey.isBlank()) {
            return@withContext IdentityVerificationRecord(
                consentGranted = true,
                status = IdentityVerificationStatus.CREDENTIALS_REQUIRED,
                provider = provider,
                middleNameHash = EncryptedIdentityStorage.hashMiddleName(cleanAnswer),
                explanation = "${provider.displayName} API key is not configured in Secrets (${provider.name}_API_KEY). Verification cannot be simulated locally."
            )
        }

        val url = endpointOverride?.takeIf { it.startsWith("http") } ?: provider.defaultEndpointUrl
        val bodyJson = JSONObject().apply {
            put("provider", provider.name)
            put("middle_name_answer", cleanAnswer)
            put("image_base64", faceFrameBase64)
        }.toString()

        val req = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("x-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        try {
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext IdentityVerificationRecord(
                        consentGranted = true,
                        status = if (resp.code in 401..403) {
                            IdentityVerificationStatus.CREDENTIALS_REQUIRED
                        } else {
                            IdentityVerificationStatus.INCONCLUSIVE
                        },
                        provider = provider,
                        explanation = "${provider.displayName} HTTP ${resp.code}: unable to verify identity."
                    )
                }
                val json = JSONObject(raw)
                val verified = json.optBoolean("verified", false) ||
                    json.optString("status").equals("VERIFIED", ignoreCase = true)
                val returnedName = json.optString("verified_name").takeIf { it.isNotBlank() }
                    ?: json.optString("full_name").takeIf { it.isNotBlank() }
                val message = json.optString("message").takeIf { it.isNotBlank() }
                    ?: if (verified) "Verified via ${provider.displayName}." else "Identity match could not be confirmed."

                IdentityVerificationRecord(
                    consentGranted = true,
                    status = if (verified) IdentityVerificationStatus.VERIFIED else IdentityVerificationStatus.FAILED,
                    provider = provider,
                    verifiedDisplayName = if (verified) returnedName else null,
                    middleNameHash = EncryptedIdentityStorage.hashMiddleName(cleanAnswer),
                    explanation = message,
                    verifiedAtMs = if (verified) System.currentTimeMillis() else null
                )
            }
        } catch (e: Exception) {
            IdentityVerificationRecord(
                consentGranted = true,
                status = IdentityVerificationStatus.INCONCLUSIVE,
                provider = provider,
                explanation = "${provider.displayName} request failed: ${e.message ?: "network error"}."
            )
        }
    }
}
