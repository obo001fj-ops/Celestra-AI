package com.example.camera

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * 1. Coordinates exclusive Android camera hardware ownership so Main Camera, Navigation Camera,
 * and Global Vision Camera NEVER conflict or get interrupted by Identity Camera Intelligence.
 */
object CameraResourceCoordinator {
    const val OWNER_MAIN_CAMERA = "MAIN_CAMERA"
    const val OWNER_NAV_CAMERA = "NAV_CAMERA"
    const val OWNER_GLOBAL_VISION_CAMERA = "GLOBAL_VISION_CAMERA"
    const val OWNER_IDENTITY_CAMERA = "IDENTITY_CAMERA"

    private val _activeOwner = MutableStateFlow<String?>(null)
    val activeOwner: StateFlow<String?> = _activeOwner.asStateFlow()

    @Synchronized
    fun tryAcquire(owner: String): Boolean {
        val current = _activeOwner.value
        if (current == null || current == owner) {
            _activeOwner.value = owner
            return true
        }
        // Main, Global Vision, and Navigation cameras always take precedence over background/identity camera
        if (owner != OWNER_IDENTITY_CAMERA && current == OWNER_IDENTITY_CAMERA) {
            _activeOwner.value = owner
            return true
        }
        return false
    }

    @Synchronized
    fun release(owner: String) {
        if (_activeOwner.value == owner) {
            _activeOwner.value = null
        }
    }

    @Synchronized
    fun currentConflictFor(owner: String): String? {
        val current = _activeOwner.value ?: return null
        return if (current == owner) null else current
    }

    @Synchronized
    fun resetAllForTests() {
        _activeOwner.value = null
    }
}

/**
 * 2. Single synchronized enabled StateFlow across Manual UI Switch, Voice Commands, and Text Commands.
 */
class CameraActivationController {
    private val _cameraIntelligenceEnabled = MutableStateFlow(false)
    val cameraIntelligenceEnabled: StateFlow<Boolean> = _cameraIntelligenceEnabled.asStateFlow()

    private val _lastTrigger = MutableStateFlow(CameraActivationTrigger.MANUAL_SWITCH)
    val lastTrigger: StateFlow<CameraActivationTrigger> = _lastTrigger.asStateFlow()

    fun setEnabled(enabled: Boolean, trigger: CameraActivationTrigger): Boolean {
        _lastTrigger.value = trigger
        _cameraIntelligenceEnabled.value = enabled
        return enabled
    }
}

/**
 * 3. Voice command parser & handler synchronized with CameraActivationController.
 */
class CameraVoiceCommandHandler(
    private val activationController: CameraActivationController
) {
    fun handleVoiceCommand(spokenText: String): Boolean? {
        return when (parseActivationCommand(spokenText)) {
            true -> {
                activationController.setEnabled(true, CameraActivationTrigger.VOICE_COMMAND)
                true
            }
            false -> {
                activationController.setEnabled(false, CameraActivationTrigger.VOICE_COMMAND)
                false
            }
            null -> null
        }
    }

    companion object {
        fun parseActivationCommand(rawInput: String): Boolean? {
            val low = rawInput.trim().lowercase(Locale.US)
                .replace(Regex("""^(?:(?:hey|hi|ok|okay)\s+)?celestra[,\s]+"""), "")
                .trimEnd('.', '!', '?')
                .replace(Regex("""\s+"""), " ")
                .trim()
            if (low.isBlank()) return null

            return when (low) {
                "activate identity intelligence",
                "enable identity intelligence",
                "turn identity intelligence on",
                "turn on identity intelligence",
                "activate camera intelligence",
                "enable camera intelligence",
                "turn camera intelligence on",
                "turn on camera intelligence",
                "start identity gate",
                "verify my identity" -> true

                "deactivate identity intelligence",
                "disable identity intelligence",
                "turn identity intelligence off",
                "turn off identity intelligence",
                "deactivate camera intelligence",
                "disable camera intelligence",
                "turn camera intelligence off",
                "turn off camera intelligence",
                "stop identity intelligence" -> false

                else -> null
            }
        }
    }
}

/**
 * 4. Text command parser & handler synchronized with the exact same CameraActivationController.
 */
class CameraTextCommandHandler(
    private val activationController: CameraActivationController
) {
    fun handleTextCommand(inputText: String): Boolean? {
        return when (CameraVoiceCommandHandler.parseActivationCommand(inputText)) {
            true -> {
                activationController.setEnabled(true, CameraActivationTrigger.TEXT_COMMAND)
                true
            }
            false -> {
                activationController.setEnabled(false, CameraActivationTrigger.TEXT_COMMAND)
                false
            }
            null -> null
        }
    }
}

/**
 * 5. Module preferences & encrypted storage coordination.
 */
class CameraModuleSettings(private val context: Context) {
    private val prefs = context.getSharedPreferences("celestra_camera_intel_prefs", Context.MODE_PRIVATE)

    fun loadPreferredProvider(): IdentityProvider {
        val raw = prefs.getString("preferred_provider", IdentityProvider.SMILE_ID.name).orEmpty()
        return IdentityProvider.entries.firstOrNull { it.name == raw } ?: IdentityProvider.SMILE_ID
    }

    fun savePreferredProvider(provider: IdentityProvider) {
        prefs.edit().putString("preferred_provider", provider.name).apply()
    }

    fun loadIdentityRecord(): IdentityVerificationRecord = EncryptedIdentityStorage.loadRecord(context)

    fun saveIdentityRecord(record: IdentityVerificationRecord) = EncryptedIdentityStorage.saveRecord(context, record)

    fun deleteAllAndWithdrawConsent() {
        EncryptedIdentityStorage.deleteAll(context)
        prefs.edit().clear().apply()
    }
}

/**
 * 6. Lifecycle & conflict telemetry for the independent camera session.
 */
class CameraSessionMonitor {
    private val _sessionActive = MutableStateFlow(false)
    val sessionActive: StateFlow<Boolean> = _sessionActive.asStateFlow()

    private val _statusNote = MutableStateFlow("Idle — Independent Camera Intelligence standby.")
    val statusNote: StateFlow<String> = _statusNote.asStateFlow()

    fun startSessionIfAvailable(): Boolean {
        val conflict = CameraResourceCoordinator.currentConflictFor(CameraResourceCoordinator.OWNER_IDENTITY_CAMERA)
        if (conflict != null) {
            _sessionActive.value = false
            _statusNote.value = "Camera currently used by $conflict — Identity Camera paused without interrupting active view."
            return false
        }
        val acquired = CameraResourceCoordinator.tryAcquire(CameraResourceCoordinator.OWNER_IDENTITY_CAMERA)
        _sessionActive.value = acquired
        _statusNote.value = if (acquired) {
            "Independent Identity Camera session active."
        } else {
            "Camera busy — waiting cleanly."
        }
        return acquired
    }

    fun stopSession() {
        CameraResourceCoordinator.release(CameraResourceCoordinator.OWNER_IDENTITY_CAMERA)
        _sessionActive.value = false
        _statusNote.value = "Identity Camera stopped safely (other CELESTRA modules unaffected)."
    }
}

/**
 * 7. Core Independent Camera Intelligence Service coordinating activation, One-Question Gate,
 * frame liveness analysis, encrypted consent/record persistence, and external IdentityVerificationGateway.
 */
class CameraIntelligenceService(
    private val context: Context,
    val activationController: CameraActivationController = CameraActivationController(),
    val voiceCommandHandler: CameraVoiceCommandHandler = CameraVoiceCommandHandler(activationController),
    val textCommandHandler: CameraTextCommandHandler = CameraTextCommandHandler(activationController),
    val settings: CameraModuleSettings = CameraModuleSettings(context),
    val sessionMonitor: CameraSessionMonitor = CameraSessionMonitor()
) {
    private val _uiState = MutableStateFlow(
        CameraIntelligenceUiState(
            enabled = activationController.cameraIntelligenceEnabled.value,
            lastTrigger = activationController.lastTrigger.value,
            activeCameraOwner = CameraResourceCoordinator.activeOwner.value,
            record = settings.loadIdentityRecord().copy(
                provider = settings.loadPreferredProvider()
            )
        )
    )
    val uiState: StateFlow<CameraIntelligenceUiState> = _uiState.asStateFlow()

    fun setEnabled(enabled: Boolean, trigger: CameraActivationTrigger): String {
        activationController.setEnabled(enabled, trigger)
        return if (enabled) {
            val started = sessionMonitor.startSessionIfAvailable()
            syncState()
            if (started) {
                "Identity & Camera Intelligence activated via ${trigger.label}."
            } else {
                sessionMonitor.statusNote.value
            }
        } else {
            sessionMonitor.stopSession()
            syncState()
            "Identity & Camera Intelligence deactivated cleanly (Main Chat, Voice & other cameras unaffected)."
        }
    }

    fun hasCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    fun setConsentGranted(granted: Boolean) {
        val nextRecord = if (granted) {
            _uiState.value.record.copy(
                consentGranted = true,
                status = if (_uiState.value.record.status == IdentityVerificationStatus.AWAITING_CONSENT) {
                    IdentityVerificationStatus.IDLE
                } else {
                    _uiState.value.record.status
                },
                explanation = "Consent granted for one-time identity check (no biometric images saved)."
            )
        } else {
            settings.deleteAllAndWithdrawConsent()
            IdentityVerificationRecord(
                consentGranted = false,
                status = IdentityVerificationStatus.AWAITING_CONSENT,
                provider = _uiState.value.record.provider,
                explanation = "Consent withdrawn and all encrypted identity data deleted."
            )
        }
        if (granted) settings.saveIdentityRecord(nextRecord)
        _uiState.value = _uiState.value.copy(record = nextRecord)
    }

    fun selectProvider(provider: IdentityProvider) {
        settings.savePreferredProvider(provider)
        val updated = _uiState.value.record.copy(provider = provider)
        settings.saveIdentityRecord(updated)
        _uiState.value = _uiState.value.copy(record = updated)
    }

    fun analyzeCameraBitmap(bitmap: Bitmap): FaceLivenessCheckResult {
        val res = CameraFaceAnalyzer.analyzeFrame(bitmap)
        _uiState.value = _uiState.value.copy(livenessResult = res)
        return res
    }

    suspend fun submitOneQuestionVerification(
        middleNameAnswer: String,
        faceFrameBase64: String,
        endpointOverride: String? = null,
        apiKeyOverride: String? = null
    ): IdentityVerificationRecord {
        val curRec = _uiState.value.record
        _uiState.value = _uiState.value.copy(
            record = curRec.copy(status = IdentityVerificationStatus.VERIFYING)
        )
        val outcome = IdentityVerificationGateway.verifyIdentity(
            provider = curRec.provider,
            middleNameAnswer = middleNameAnswer,
            faceFrameBase64 = faceFrameBase64,
            consentGranted = curRec.consentGranted,
            endpointOverride = endpointOverride,
            apiKeyOverride = apiKeyOverride
        )
        if (curRec.consentGranted) {
            settings.saveIdentityRecord(outcome)
        }
        _uiState.value = _uiState.value.copy(record = outcome)
        return outcome
    }

    fun syncState() {
        _uiState.value = _uiState.value.copy(
            enabled = activationController.cameraIntelligenceEnabled.value,
            lastTrigger = activationController.lastTrigger.value,
            activeCameraOwner = CameraResourceCoordinator.activeOwner.value,
            coordinatorNotice = sessionMonitor.statusNote.value,
            sessionActive = sessionMonitor.sessionActive.value
        )
    }
}

/**
 * Facade entry exposing the 7 modular Camera Intelligence components cleanly.
 */
object CameraIntelligenceManager {
    fun createService(context: Context): CameraIntelligenceService =
        CameraIntelligenceService(context.applicationContext)
}
