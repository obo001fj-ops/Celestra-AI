package com.example.util

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.net.URI
import java.security.MessageDigest
import java.util.Locale

data class EcosystemDevice(
    val deviceId: String,
    val deviceType: String,
    val endpoint: String,
    val tokenHash: String,
    val createdAtMs: Long = System.currentTimeMillis(),
    val lastSeenMs: Long? = null,
    val lastStatus: String = "registered"
)

data class EcosystemAuditEntry(
    val id: Long = System.currentTimeMillis(),
    val deviceId: String,
    val action: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val result: String
)

data class EcosystemState(
    val devices: List<EcosystemDevice> = emptyList(),
    val auditHistory: List<EcosystemAuditEntry> = emptyList(),
    val smartHomeUrl: String = "",
    val smartHomeConnected: Boolean = false,
    val smartHomeServiceLabel: String = "",
    val serverHubUrl: String = ""
)

sealed interface EcosystemChatIntent {
    data object ListDevices : EcosystemChatIntent
    data object ShowAuditHistory : EcosystemChatIntent
    data class ExecuteCommand(val deviceId: String, val command: String) : EcosystemChatIntent
    data class DisconnectDevice(val deviceId: String) : EcosystemChatIntent
}

data class EcosystemActionResult(
    val success: Boolean,
    val message: String,
    val nextState: EcosystemState,
    val statusLabel: String = if (success) "ok" else "error"
)

/**
 * CELESTRA AI — Universal Device Ecosystem Engine (Version 3.0)
 *
 * Implements authorized multi-device registration, SHA-256 token hashing,
 * strict HTTPS endpoint validation, permitted command routing, Smart Home URL
 * verification, platform companion specs, and persistent audit logging.
 *
 * No commands are ever simulated or sent to arbitrary unregistered devices.
 */
object DeviceEcosystemEngine {

    const val APP_NAME = "CELESTRA AI"
    const val VERSION = "3.0"
    const val PREFS_KEY = "celestra_ecosystem_v3_state"
    const val MIN_DEVICE_ID_LENGTH = 3
    const val MAX_DEVICE_ID_LENGTH = 100
    const val MIN_TOKEN_LENGTH = 32

    val PERMITTED_COMMANDS: Set<String> = setOf(
        "status",
        "lock",
        "turn_on",
        "turn_off",
        "volume_up",
        "volume_down",
        "play",
        "pause"
    )

    val SUPPORTED_PLATFORMS: List<String> = listOf(
        "android",
        "windows",
        "apple",
        "smart_tv",
        "smart_home"
    )

    private val moshi: Moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()

    private val stateAdapter = moshi.adapter(EcosystemState::class.java)

    fun decodeState(json: String?): EcosystemState {
        if (json.isNullOrBlank()) return EcosystemState()
        return try {
            val parsed = stateAdapter.fromJson(json) ?: EcosystemState()
            normalizeState(parsed)
        } catch (_: Exception) {
            EcosystemState()
        }
    }

    fun encodeState(state: EcosystemState): String {
        return stateAdapter.toJson(normalizeState(state))
    }

    fun normalizeState(state: EcosystemState): EcosystemState {
        return state.copy(
            devices = state.devices.distinctBy { it.deviceId.lowercase(Locale.US) }.take(100),
            auditHistory = state.auditHistory.take(100)
        )
    }

    fun platformSupported(platform: String): Boolean {
        return platform.trim().lowercase(Locale.US) in SUPPORTED_PLATFORMS
    }

    fun validateCommand(command: String): Boolean {
        return command.trim().lowercase(Locale.US) in PERMITTED_COMMANDS
    }

    fun platformIntegrationNote(platform: String): String {
        return when (platform.trim().lowercase(Locale.US)) {
            "android" -> "Requires Android companion permissions and system APIs."
            "windows" -> "Requires a separately installed Windows companion agent."
            "apple" -> "Requires supported Apple ecosystem frameworks."
            "smart_tv" -> "Requires manufacturer-supported Smart TV HTTPS APIs."
            "smart_home" -> "Connects to Home Assistant HTTPS /api/ with a valid bearer token."
            else -> "Requires an authorized HTTPS companion agent implementing the device API."
        }
    }

    /**
     * Computes SHA-256 hex digest of a raw device token so plaintext tokens are never stored.
     */
    fun hashToken(rawToken: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(rawToken.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    /**
     * Constant-time digest comparison matching server-side `secrets.compare_digest`.
     */
    fun constantTimeEquals(a: String?, b: String?): Boolean {
        if (a == null || b == null) return false
        return MessageDigest.isEqual(
            a.toByteArray(Charsets.UTF_8),
            b.toByteArray(Charsets.UTF_8)
        )
    }

    fun authenticateAdmin(providedKey: String?, expectedKey: String?): Result<Unit> {
        if (expectedKey.isNullOrBlank()) {
            return Result.failure(IllegalStateException("Administrator credentials not configured"))
        }
        if (providedKey.isNullOrBlank() || !constantTimeEquals(providedKey, expectedKey)) {
            return Result.failure(SecurityException("Authentication failed"))
        }
        return Result.success(Unit)
    }

    fun authenticateDevice(state: EcosystemState, deviceId: String, rawToken: String): Boolean {
        val device = state.devices.firstOrNull { it.deviceId == deviceId.trim() } ?: return false
        if (rawToken.isBlank()) return false
        return constantTimeEquals(device.tokenHash, hashToken(rawToken))
    }

    fun validateHttpsEndpoint(rawUrl: String): Result<String> {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) {
            return Result.failure(IllegalArgumentException("A valid HTTPS endpoint is required"))
        }
        return try {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
            val host = uri.host?.trim().orEmpty()
            if (scheme != "https" || host.isBlank()) {
                Result.failure(IllegalArgumentException("A valid HTTPS endpoint is required"))
            } else {
                Result.success(trimmed.trimEnd('/'))
            }
        } catch (_: Exception) {
            Result.failure(IllegalArgumentException("A valid HTTPS endpoint is required"))
        }
    }

    fun validateSmartHomeUrl(baseUrl: String): Result<String> {
        return validateHttpsEndpoint(baseUrl)
    }

    fun registerDevice(
        state: EcosystemState,
        rawDeviceId: String,
        rawDeviceType: String,
        rawEndpoint: String,
        rawToken: String
    ): EcosystemActionResult {
        val deviceId = rawDeviceId.trim()
        val deviceType = rawDeviceType.trim().lowercase(Locale.US)
        if (deviceId.length !in MIN_DEVICE_ID_LENGTH..MAX_DEVICE_ID_LENGTH) {
            return EcosystemActionResult(
                success = false,
                message = "Device ID must be between $MIN_DEVICE_ID_LENGTH and $MAX_DEVICE_ID_LENGTH characters.",
                nextState = state,
                statusLabel = "invalid_device_id"
            )
        }
        if (!platformSupported(deviceType)) {
            return EcosystemActionResult(
                success = false,
                message = "Unsupported platform '$rawDeviceType'. Supported: ${SUPPORTED_PLATFORMS.joinToString(", ")}.",
                nextState = state,
                statusLabel = "unsupported_platform"
            )
        }
        val endpointCheck = validateHttpsEndpoint(rawEndpoint)
        if (endpointCheck.isFailure) {
            return EcosystemActionResult(
                success = false,
                message = endpointCheck.exceptionOrNull()?.message ?: "A valid HTTPS endpoint is required.",
                nextState = state,
                statusLabel = "invalid_endpoint"
            )
        }
        if (rawToken.length < MIN_TOKEN_LENGTH) {
            return EcosystemActionResult(
                success = false,
                message = "Device token must be at least $MIN_TOKEN_LENGTH characters.",
                nextState = state,
                statusLabel = "weak_token"
            )
        }

        val cleanEndpoint = endpointCheck.getOrThrow()
        val now = System.currentTimeMillis()
        val newEntry = EcosystemDevice(
            deviceId = deviceId,
            deviceType = deviceType,
            endpoint = cleanEndpoint,
            tokenHash = hashToken(rawToken),
            createdAtMs = now,
            lastSeenMs = null,
            lastStatus = "registered"
        )
        val remaining = state.devices.filterNot { it.deviceId.equals(deviceId, ignoreCase = true) }
        val audit = EcosystemAuditEntry(
            id = now,
            deviceId = deviceId,
            action = "register",
            timestampMs = now,
            result = "Registered ($deviceType -> $cleanEndpoint)"
        )
        val next = normalizeState(
            state.copy(
                devices = listOf(newEntry) + remaining,
                auditHistory = listOf(audit) + state.auditHistory
            )
        )
        return EcosystemActionResult(
            success = true,
            message = "Registered device '$deviceId' ($deviceType). ${platformIntegrationNote(deviceType)}",
            nextState = next,
            statusLabel = "registered"
        )
    }

    fun disconnectDevice(state: EcosystemState, deviceId: String): EcosystemActionResult {
        val cleanId = deviceId.trim()
        val target = state.devices.firstOrNull { it.deviceId.equals(cleanId, ignoreCase = true) }
            ?: return EcosystemActionResult(
                success = false,
                message = "Device '$cleanId' not found.",
                nextState = state,
                statusLabel = "not_found"
            )
        val now = System.currentTimeMillis()
        val audit = EcosystemAuditEntry(
            id = now,
            deviceId = target.deviceId,
            action = "disconnect",
            timestampMs = now,
            result = "Disconnected from CELESTRA Ecosystem"
        )
        val next = normalizeState(
            state.copy(
                devices = state.devices.filterNot { it.deviceId.equals(cleanId, ignoreCase = true) },
                auditHistory = listOf(audit) + state.auditHistory
            )
        )
        return EcosystemActionResult(
            success = true,
            message = "Disconnected '${target.deviceId}'.",
            nextState = next,
            statusLabel = "disconnected"
        )
    }

    fun recordHeartbeat(
        state: EcosystemState,
        deviceId: String,
        rawToken: String,
        status: String = "online"
    ): EcosystemActionResult {
        if (!authenticateDevice(state, deviceId, rawToken)) {
            return EcosystemActionResult(
                success = false,
                message = "Device authentication failed for '$deviceId'.",
                nextState = state,
                statusLabel = "unauthorized"
            )
        }
        val now = System.currentTimeMillis()
        val updatedDevices = state.devices.map { d ->
            if (d.deviceId == deviceId.trim()) d.copy(lastSeenMs = now, lastStatus = status.trim().ifBlank { "online" }) else d
        }
        val next = normalizeState(state.copy(devices = updatedDevices))
        return EcosystemActionResult(
            success = true,
            message = "Heartbeat received from '$deviceId' ($status).",
            nextState = next,
            statusLabel = status
        )
    }

    fun prepareCommandAudit(
        state: EcosystemState,
        deviceId: String,
        rawCommand: String,
        executionOutcome: String
    ): EcosystemActionResult {
        val cleanCmd = rawCommand.trim().lowercase(Locale.US)
        if (!validateCommand(cleanCmd)) {
            return EcosystemActionResult(
                success = false,
                message = "Unsupported command '$rawCommand'. Allowed: ${PERMITTED_COMMANDS.joinToString(", ")}.",
                nextState = state,
                statusLabel = "unsupported_command"
            )
        }
        val target = state.devices.firstOrNull { it.deviceId.equals(deviceId.trim(), ignoreCase = true) }
            ?: return EcosystemActionResult(
                success = false,
                message = "Device '$deviceId' is not registered. Pair an authorized HTTPS companion device first.",
                nextState = state,
                statusLabel = "not_registered"
            )

        val now = System.currentTimeMillis()
        val updatedDevices = state.devices.map { d ->
            if (d.deviceId.equals(target.deviceId, ignoreCase = true)) {
                val seen = if (executionOutcome.startsWith("Companion responded") || executionOutcome.startsWith("Hub dispatched")) now else d.lastSeenMs
                d.copy(lastSeenMs = seen, lastStatus = executionOutcome.take(80))
            } else {
                d
            }
        }
        val audit = EcosystemAuditEntry(
            id = now,
            deviceId = target.deviceId,
            action = cleanCmd,
            timestampMs = now,
            result = executionOutcome
        )
        val next = normalizeState(
            state.copy(
                devices = updatedDevices,
                auditHistory = listOf(audit) + state.auditHistory
            )
        )
        return EcosystemActionResult(
            success = true,
            message = "Device '${target.deviceId}' • Command '$cleanCmd' -> $executionOutcome",
            nextState = next,
            statusLabel = executionOutcome
        )
    }

    fun generateSecureToken(length: Int = 36): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789-_"
        val random = java.security.SecureRandom()
        return buildString(length.coerceAtLeast(MIN_TOKEN_LENGTH)) {
            repeat(length.coerceAtLeast(MIN_TOKEN_LENGTH)) {
                append(alphabet[random.nextInt(alphabet.length)])
            }
        }
    }

    fun formatDevicesSummary(state: EcosystemState): String {
        if (state.devices.isEmpty()) {
            return "CELESTRA Ecosystem v$VERSION: No companion devices registered yet.\n\nSupported platforms: ${SUPPORTED_PLATFORMS.joinToString(", ")}.\nOpen Settings -> Universal Device Ecosystem v3.0 to pair an authorized HTTPS device or Home Assistant instance."
        }
        return buildString {
            appendLine("CELESTRA Ecosystem v$VERSION (${state.devices.size} registered):")
            state.devices.forEach { d ->
                appendLine("• ${d.deviceId} [${d.deviceType}] — ${d.endpoint} (${d.lastStatus})")
            }
            if (state.smartHomeUrl.isNotBlank()) {
                val shState = if (state.smartHomeConnected) "Connected" else "Configured (not verified)"
                appendLine("• Smart Home (${state.smartHomeUrl}): $shState")
            }
        }.trim()
    }

    fun formatAuditSummary(state: EcosystemState): String {
        if (state.auditHistory.isEmpty()) {
            return "No ecosystem audit actions recorded yet."
        }
        return buildString {
            appendLine("CELESTRA Ecosystem Audit History (latest ${state.auditHistory.take(15).size}):")
            state.auditHistory.take(15).forEach { entry ->
                appendLine("• [${entry.deviceId}] ${entry.action} -> ${entry.result}")
            }
        }.trim()
    }

    /**
     * Parses explicit ecosystem chat requests without hijacking unrelated general or IR queries.
     */
    fun parseChatEcosystemIntent(rawInput: String, state: EcosystemState): EcosystemChatIntent? {
        val trimmed = rawInput.trim()
        val low = trimmed.lowercase(Locale.US)

        if (low in setOf(
                "ecosystem status",
                "ecosystem devices",
                "connected devices",
                "list paired devices",
                "show registered devices",
                "list devices"
            )
        ) {
            return EcosystemChatIntent.ListDevices
        }

        if (low in setOf("ecosystem audit", "device audit", "audit history", "show device audit")) {
            return EcosystemChatIntent.ShowAuditHistory
        }

        val disconnectMatch = Regex("""(?i)^disconnect\s+device\s+([a-zA-Z0-9._-]+)$""").find(trimmed)
        if (disconnectMatch != null) {
            return EcosystemChatIntent.DisconnectDevice(disconnectMatch.groupValues[1])
        }

        // Pattern: "send <cmd> to <deviceId>" or "ecosystem <cmd> <deviceId>"
        val sendMatch = Regex("""(?i)^(?:send|run|execute)\s+([a-z_]+)\s+(?:to|on)\s+([a-zA-Z0-9._-]+)$""").find(trimmed)
        if (sendMatch != null) {
            val cmd = sendMatch.groupValues[1].lowercase(Locale.US)
            val targetId = sendMatch.groupValues[2]
            if (validateCommand(cmd)) {
                return EcosystemChatIntent.ExecuteCommand(targetId, cmd)
            }
        }

        val ecoMatch = Regex("""(?i)^ecosystem\s+([a-z_]+)\s+([a-zA-Z0-9._-]+)$""").find(trimmed)
        if (ecoMatch != null) {
            val cmd = ecoMatch.groupValues[1].lowercase(Locale.US)
            val targetId = ecoMatch.groupValues[2]
            if (validateCommand(cmd)) {
                return EcosystemChatIntent.ExecuteCommand(targetId, cmd)
            }
        }

        // Only match "<cmd> <registered_device_id>" if the device is actually paired
        for (device in state.devices) {
            val devLow = device.deviceId.lowercase(Locale.US)
            for (cmd in PERMITTED_COMMANDS) {
                val cmdSpaced = cmd.replace('_', ' ')
                if (low == "$cmd $devLow" || low == "$cmdSpaced $devLow" || low == "$cmdSpaced on $devLow") {
                    return EcosystemChatIntent.ExecuteCommand(device.deviceId, cmd)
                }
            }
        }

        return null
    }
}
