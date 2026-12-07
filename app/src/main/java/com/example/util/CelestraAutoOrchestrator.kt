package com.example.util

import com.example.data.api.WebSecurityAuditClient
import com.example.domain.CyberScanMode
import java.util.Locale

enum class AutoUiDestination {
    CAMERA,
    STUDIO,
    ECOSYSTEM,
    GLOBAL_VISION,
    NAVIGATION,
    EVOLUTION_ENGINE,
    CYBER_DEFENCE,
    SUPER_REASONING,
    IDENTITY_INTELLIGENCE,
    CAVI_OMNIVISION,
    SETTINGS,
    REQUEST_WAKE_PERMISSION,
    REQUEST_DEFAULT_ASSISTANT,
    SYSTEM_WIFI_SETTINGS,
    SYSTEM_BLUETOOTH_SETTINGS,
    SYSTEM_LOCATION_SETTINGS,
    SYSTEM_BATTERY_SETTINGS,
    SYSTEM_SOUND_SETTINGS,
    SYSTEM_DISPLAY_SETTINGS
}

enum class CyberUtilityKind {
    PASSWORD_AUDIT,
    HASH_SHA256,
    PORT_INSPECT,
    FULL_DEFENSE_SWEEP
}

sealed interface AutoSettingAction {
    data class SetTheme(val themeId: String) : AutoSettingAction
    data object ToggleTheme : AutoSettingAction
    data class SetSpeaker(val enabled: Boolean) : AutoSettingAction
    data class SetSpeechRate(val rate: Float, val label: String) : AutoSettingAction
    data class SetOfflineMode(val enabled: Boolean) : AutoSettingAction
    data class SetFireworks(val enabled: Boolean) : AutoSettingAction
    data class SetWakeWord(val enabled: Boolean) : AutoSettingAction
    data class SetConsensusMode(val enabled: Boolean) : AutoSettingAction
    data class SetStudioProMode(val enabled: Boolean) : AutoSettingAction
    data class SetDefaultApp(val enabled: Boolean) : AutoSettingAction
    data object ClearMemories : AutoSettingAction
    data object ClearChat : AutoSettingAction
}

sealed interface AutoSystemCommand {
    data class DiscoverAndConnectDevices(
        val autoConnect: Boolean,
        val explicitTarget: String? = null
    ) : AutoSystemCommand

    data class InlinePairDevice(
        val deviceId: String,
        val platform: String,
        val endpoint: String,
        val token: String
    ) : AutoSystemCommand

    data class PairSmartHomeInline(
        val baseUrl: String,
        val accessToken: String
    ) : AutoSystemCommand

    data class ConnectRegisteredDevice(val deviceId: String) : AutoSystemCommand

    data class EcosystemBulkCommand(val command: String) : AutoSystemCommand

    data class RunDefenseScan(
        val target: String,
        val mode: CyberScanMode,
        val scanAllApps: Boolean,
        val isCodeScan: Boolean = false,
        val pastedCode: String = ""
    ) : AutoSystemCommand

    data class CyberUtility(
        val kind: CyberUtilityKind,
        val input: String = ""
    ) : AutoSystemCommand

    data class HardwareControl(
        val control: String,
        val enable: Boolean
    ) : AutoSystemCommand

    data class SystemDiagnostics(val fullSweep: Boolean = false) : AutoSystemCommand

    data class SetAdvancedReasoningMode(
        val enabled: Boolean,
        val followUpQuery: String? = null
    ) : AutoSystemCommand

    data class DeviceAppAction(
        val rawInput: String,
        val plan: DeviceCommandPlan
    ) : AutoSystemCommand

    data class IdentityCameraControl(
        val enable: Boolean?,
        val openPanelOnly: Boolean = false
    ) : AutoSystemCommand

    data class AmbientRoutineCommand(
        val mode: com.example.ecosystem.AmbientMode
    ) : AutoSystemCommand

    data class UniversalRemoteNaturalCommand(
        val rawCommand: String,
        val targets: List<com.example.ecosystem.MultiDeviceTargetCommand>
    ) : AutoSystemCommand

    data class DeviceAgentExecution(
        val command: com.example.agent.DeviceAgentCommand
    ) : AutoSystemCommand

    data class ApplySettingAction(val action: AutoSettingAction) : AutoSystemCommand
    data class OpenToolScreen(val destination: AutoUiDestination) : AutoSystemCommand
    data object ShowMemoryVault : AutoSystemCommand
    data object ShowCapabilities : AutoSystemCommand
}

data class CompoundParseResult(
    val commands: List<AutoSystemCommand>,
    val followUpQuery: String? = null
)

/**
 * Unified zero-switching orchestrator ("All just be one"):
 * Lets users speak or type single or compound natural commands right inside the main bubble chat
 * so CELESTRA automatically controls devices, Cyber Defence, Advanced Reasoning,
 * hardware (flashlight/telemetry), settings, apps, and memory with zero manual switching.
 */
object CelestraAutoOrchestrator {

    private val POLITE_PREFIX_REGEX = Regex(
        """^(?:(?:hey|hi|hello|yo|ok|okay)\s+)?celestra[,\s]+|^(?:please\s+|kindly\s+|can you\s+|could you\s+|would you\s+|i want you to\s+|go ahead and\s+|just\s+|now\s+)+""",
        RegexOption.IGNORE_CASE
    )

    private val POLITE_SUFFIX_REGEX = Regex(
        """(?:\s+(?:for me|right now|now|please|immediately|asap|automatically))+$""",
        RegexOption.IGNORE_CASE
    )

    private val QUESTION_GUARD_REGEX = Regex(
        """^(?:what is|what are|what does|why is|why does|why should|how does|how do|who invented|who built|who made|explain what|tell me about|define)\b""",
        RegexOption.IGNORE_CASE
    )

    private val DEVICE_DISCOVERY_REGEX = Regex(
        """(?i)^(?:find|search(?:\s+for)?|scan(?:\s+for)?|discover|detect|look\s+for|check(?:\s+for)?)\s+(?:any\s+|all\s+|nearby\s+)?available\s+devices?(?:\s+and\s+connect(?:\s+to\s+(?:it|them))?)?$|^""" +
            """(?:find|discover|scan(?:\s+for)?|detect)\s+(?:nearby\s+|local\s+|connected\s+|ecosystem\s+)?devices?(?:\s+and\s+connect(?:\s+to\s+(?:it|them))?)?$|^""" +
            """(?:auto[\s-]?connect\s+(?:available\s+)?devices?|connect\s+(?:to\s+)?available\s+devices?)$"""
    )

    private val INLINE_PAIR_4_REGEX = Regex(
        """(?i)^(?:pair|register|connect)\s+(?:device\s+)?([a-zA-Z0-9._-]+)\s+(android|windows|apple|smart_tv|smart_home)\s+(https://\S+)\s+(\S+)$"""
    )

    private val INLINE_PAIR_3_REGEX = Regex(
        """(?i)^(?:pair|register|connect)\s+(?:device\s+)?([a-zA-Z0-9._-]+)\s+(https://\S+)\s+(\S+)$"""
    )

    private val SMART_HOME_INLINE_REGEX = Regex(
        """(?i)^(?:pair|connect|check|verify)\s+smart[\s_-]?home\s+(https://\S+)\s+(\S+)$"""
    )

    private val ADVANCED_REASONING_ENABLE_REGEX = Regex(
        """(?i)^(?:(?:act?ive|activate|enable|turn\s+on|switch(?:\s+to)?|use|enter|start|set)\s+)?(?:the\s+)?(?:advance|advanced|super|deep)\s+(?:reason|reasoning)(?:\s+(?:mode|mood))?(?:\s+(?:and|then|to)\s+(.+)|[:,-]\s*(.+))?$"""
    )

    private val ADVANCED_REASONING_DISABLE_REGEX = Regex(
        """(?i)^(?:(?:deactivate|disable|turn\s+off|stop|exit|leave)\s+(?:the\s+)?(?:advance|advanced|super|deep)\s+(?:reason|reasoning)(?:\s+(?:mode|mood))?|(?:normal|standard|default)\s+(?:mode|mood))$"""
    )

    private val CODE_SCAN_REGEX = Regex(
        """(?i)^(?:run\s+)?(?:defen[cs]e|cyber|security)?\s*scann?\s+(?:this\s+)?code\s*[:\n]\s*([\s\S]+)$"""
    )

    private val PASSWORD_AUDIT_REGEX = Regex(
        """(?i)^(?:audit|check|test|scan|verify)\s+(?:password(?:\s+strength)?|pass)\s*(?:for|of|:)?\s*(.+)$"""
    )

    private val HASH_REGEX = Regex(
        """(?i)^(?:calculate\s+|generate\s+|create\s+|compute\s+|get\s+)?(?:sha[\s-]?256\s+)?hash(?:\s+(?:of|for))?\s*(?::|\s)\s*(.+)$"""
    )

    private val PORT_INSPECT_REGEX = Regex(
        """(?i)^(?:check|scan|inspect|audit|explain|info\s+on)\s+ports?(?:\s+(\d{1,5}))?$|^port\s+(?:scanner|inspector|info)(?:\s+(\d{1,5}))?$"""
    )

    fun parse(rawInput: String, ecosystemState: EcosystemState = EcosystemState()): AutoSystemCommand? {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return null

        // Preserve raw multiline code scan before single-line normalization
        val strippedTop = stripPoliteWrappers(trimmed, stripSuffix = false)
        CODE_SCAN_REGEX.find(strippedTop)?.let { m ->
            val code = m.groupValues[1].trim()
            if (code.isNotBlank()) {
                return AutoSystemCommand.RunDefenseScan(
                    target = "Pasted Code",
                    mode = CyberScanMode.WEB,
                    scanAllApps = false,
                    isCodeScan = true,
                    pastedCode = code
                )
            }
        }

        // Preserve exact password/hash payload casing
        PASSWORD_AUDIT_REGEX.find(strippedTop)?.let { m ->
            val pw = m.groupValues[1].trim()
            if (pw.isNotBlank() && !QUESTION_GUARD_REGEX.containsMatchIn(strippedTop)) {
                return AutoSystemCommand.CyberUtility(CyberUtilityKind.PASSWORD_AUDIT, pw)
            }
        }
        HASH_REGEX.find(strippedTop)?.let { m ->
            val data = m.groupValues[1].trim()
            if (data.isNotBlank() && !QUESTION_GUARD_REGEX.containsMatchIn(strippedTop)) {
                return AutoSystemCommand.CyberUtility(CyberUtilityKind.HASH_SHA256, data)
            }
        }

        val cleaned = stripPoliteWrappers(trimmed, stripSuffix = true)
        if (cleaned.isBlank()) return null
        val low = cleaned.lowercase(Locale.US)
            .replace(Regex("""\s+"""), " ")
            .trimEnd('.', '!', '?')

        // Protect informational questions ("what is dark mode?", "why is cybersecurity important?")
        if (QUESTION_GUARD_REGEX.containsMatchIn(low)) {
            return null
        }

        // 1. Device Discovery & Auto-Connect ("find available device and connect", "discover devices")
        if (DEVICE_DISCOVERY_REGEX.matches(low)) {
            val wantsConnect = low.contains("connect")
            return AutoSystemCommand.DiscoverAndConnectDevices(autoConnect = wantsConnect)
        }

        // 2. Inline Pairing & Smart Home Connect ("pair office-pc windows https://... <token>")
        INLINE_PAIR_4_REGEX.find(strippedTop)?.let { m ->
            return AutoSystemCommand.InlinePairDevice(
                deviceId = m.groupValues[1],
                platform = m.groupValues[2].lowercase(Locale.US),
                endpoint = m.groupValues[3],
                token = m.groupValues[4]
            )
        }
        INLINE_PAIR_3_REGEX.find(strippedTop)?.let { m ->
            return AutoSystemCommand.InlinePairDevice(
                deviceId = m.groupValues[1],
                platform = "android",
                endpoint = m.groupValues[2],
                token = m.groupValues[3]
            )
        }
        SMART_HOME_INLINE_REGEX.find(strippedTop)?.let { m ->
            return AutoSystemCommand.PairSmartHomeInline(
                baseUrl = m.groupValues[1],
                accessToken = m.groupValues[2]
            )
        }

        // 3. Connect/Ping an already-registered ecosystem device OR bulk command across all devices
        for (device in ecosystemState.devices) {
            val devLow = device.deviceId.lowercase(Locale.US)
            if (low == "connect $devLow" || low == "connect to $devLow" ||
                low == "ping $devLow" || low == "reconnect $devLow"
            ) {
                return AutoSystemCommand.ConnectRegisteredDevice(device.deviceId)
            }
        }
        parseEcosystemBulkCommand(low)?.let { return it }

        // 4. Advanced / Super Reasoning Mode activation & deactivation
        if (ADVANCED_REASONING_DISABLE_REGEX.matches(low)) {
            return AutoSystemCommand.SetAdvancedReasoningMode(enabled = false)
        }
        ADVANCED_REASONING_ENABLE_REGEX.find(cleaned.trimEnd('.', '!', '?'))?.let { m ->
            val followUp = (m.groupValues[1].ifBlank { m.groupValues[2] }).trim().takeIf { it.isNotBlank() }
            return AutoSystemCommand.SetAdvancedReasoningMode(enabled = true, followUpQuery = followUp)
        }

        // 5. Cyber Defence Utilities & Scans (full sweep, port inspector, web/app scan)
        PORT_INSPECT_REGEX.find(low)?.let { m ->
            val portStr = (m.groupValues[1].ifBlank { m.groupValues[2] }).trim()
            return AutoSystemCommand.CyberUtility(CyberUtilityKind.PORT_INSPECT, portStr)
        }

        if (low in setOf(
                "run full cyber defense", "run full cyber defence", "full cyber defense",
                "full cyber defence", "full security sweep", "full defense scan",
                "full defence scan", "protect my phone", "run security sweep",
                "check phone security", "scan system security", "security diagnostic"
            )
        ) {
            return AutoSystemCommand.CyberUtility(CyberUtilityKind.FULL_DEFENSE_SWEEP)
        }

        val normalizedForCyber = normalizeCyberCommandTypos(cleaned)
        WebSecurityAuditClient.parseCyberDefenceChatRequest(normalizedForCyber)?.let { parsed ->
            return AutoSystemCommand.RunDefenseScan(
                target = parsed.target,
                mode = parsed.mode,
                scanAllApps = parsed.scanAllApps
            )
        }
        if (Regex(
                """(?i)^(?:run\s+)?(?:cyber\s*)?defen[cs]e\s+scann?(?:\s+on)?\s+(?:my\s+)?(?:phone|device|all\s+apps|apps)$"""
            ).matches(low)
        ) {
            return AutoSystemCommand.RunDefenseScan(
                target = "All Installed Apps",
                mode = CyberScanMode.APP,
                scanAllApps = true
            )
        }

        // 6. Hardware Controls (Flashlight / Torch), Diagnostics, Capabilities, Memory Vault
        parseHardwareControl(low)?.let { return it }
        parseDiagnosticsOrCapabilities(low)?.let { return it }

        // 7. Identity & Camera Intelligence 2.0 (Voice/Text activation synchronized with manual toggle)
        com.example.camera.CameraVoiceCommandHandler.parseActivationCommand(trimmed)?.let { enable ->
            return AutoSystemCommand.IdentityCameraControl(enable = enable, openPanelOnly = false)
        }
        if (low in setOf("open identity intelligence", "open identity gate", "open camera intelligence", "identity intelligence")) {
            return AutoSystemCommand.IdentityCameraControl(enable = null, openPanelOnly = true)
        }

        // 8. Ambient Intelligence Modes & Routines ("prepare my room", "good night celestra")
        com.example.ecosystem.AmbientIntelligenceEngine.parseAmbientRoutineCommand(trimmed)?.let { mode ->
            return AutoSystemCommand.AmbientRoutineCommand(mode)
        }

        // 9. Universal Remote Multi-Device Commands ("switch on the television", "turn on speaker and tv")
        if (com.example.util.CelestraAdvancedEngine.detectUnsupportedPhysicalToolRequest(low, false) != null) {
            return null
        }
        val remoteTargets = com.example.ecosystem.UniversalRemoteEngine.parseNaturalApplianceCommands(trimmed)
        if (remoteTargets.isNotEmpty()) {
            return AutoSystemCommand.UniversalRemoteNaturalCommand(trimmed, remoteTargets)
        }

        // 10. Universal Device Agent (media controls, alarms, timers, calendar, screen summary, contact drafts)
        com.example.agent.UniversalDeviceAgent.parseAgentCommand(trimmed)?.let { agentCmd ->
            return AutoSystemCommand.DeviceAgentExecution(agentCmd)
        }

        // 11. CAVI 3.0 Omnivision & Visual Intelligence
        if (low in setOf("open cavi", "open omnivision", "omnivision", "visual twin", "cavi 3.0", "open visual twin", "teach me visual")) {
            return AutoSystemCommand.OpenToolScreen(AutoUiDestination.CAVI_OMNIVISION)
        }

        // 12. Direct System Settings / Tools Commands (theme, audio, consensus, studio pro, assistant, Android system panels)
        parseSettingOrToolCommand(low)?.let { return it }

        // 13. Note: We intentionally do NOT steal "open <app>" if it might be handled by DeviceAppLauncher separately;
        // see parseWithDeviceApps() for compound & main bubble unified routing.
        return null
    }

    /**
     * Parses single OR multi-system compound commands in ONE user instruction,
     * e.g. "Turn on dark mode, enable speaker, find available devices and connect, and run defense scan on google.com".
     */
    fun parseCompoundWithRemainder(
        rawInput: String,
        ecosystemState: EcosystemState = EcosystemState(),
        includeDeviceAppActions: Boolean = false
    ): CompoundParseResult? {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return null
        val unwrapped = stripPoliteWrappers(trimmed, stripSuffix = false)
        if (unwrapped.isBlank()) return null

        // Do not split multiline code blocks or protected inline payloads
        if (unwrapped.contains("\n") || INLINE_PAIR_4_REGEX.containsMatchIn(unwrapped) || INLINE_PAIR_3_REGEX.containsMatchIn(unwrapped)) {
            val single = parseSingleUnified(trimmed, ecosystemState, includeDeviceAppActions)
            return single?.let { CompoundParseResult(listOf(it), null) }
        }

        val clauses = splitCompoundClauses(unwrapped)
        if (clauses.size > 1) {
            val parsedCmds = mutableListOf<AutoSystemCommand>()
            val trailingQuestions = mutableListOf<String>()
            var hitNonCommand = false

            for (clause in clauses) {
                val sub = if (!hitNonCommand) {
                    parseSingleUnified(clause, ecosystemState, includeDeviceAppActions)
                } else {
                    null
                }
                if (sub != null) {
                    parsedCmds.add(sub)
                } else {
                    hitNonCommand = true
                    trailingQuestions.add(clause)
                }
            }

            if (parsedCmds.size >= 2 || (parsedCmds.isNotEmpty() && trailingQuestions.isNotEmpty())) {
                val remainder = trailingQuestions.joinToString(" and ").trim().takeIf { it.isNotBlank() }
                return CompoundParseResult(commands = parsedCmds, followUpQuery = remainder)
            }
        }

        // Single atomic command fast-path (preserves multiline code, inline pair tokens, follow-up reasoning, etc.)
        val singleCandidate = parseSingleUnified(trimmed, ecosystemState, includeDeviceAppActions)
        if (singleCandidate != null) {
            val swallowedAnotherCommand = singleCandidate is AutoSystemCommand.SetAdvancedReasoningMode &&
                !singleCandidate.followUpQuery.isNullOrBlank() &&
                splitCompoundClauses(singleCandidate.followUpQuery).let { tailParts ->
                    tailParts.isNotEmpty() &&
                        parseSingleUnified(tailParts.first(), ecosystemState, includeDeviceAppActions) != null
                }
            if (!swallowedAnotherCommand) {
                return CompoundParseResult(listOf(singleCandidate), followUpQuery = null)
            }
        }

        return null
    }

    private fun parseSingleUnified(
        clause: String,
        ecosystemState: EcosystemState,
        includeDeviceAppActions: Boolean
    ): AutoSystemCommand? {
        parse(clause, ecosystemState)?.let { return it }
        if (includeDeviceAppActions) {
            val cleaned = stripPoliteWrappers(clause, stripSuffix = true)
            if (cleaned.isNotBlank() && !QUESTION_GUARD_REGEX.containsMatchIn(cleaned.lowercase(Locale.US))) {
                DeviceAppLauncher.parseDeviceActionCommand(cleaned)?.let { plan ->
                    return AutoSystemCommand.DeviceAppAction(cleaned, plan)
                }
            }
        }
        return null
    }

    internal fun splitCompoundClauses(rawInput: String): List<String> {
        var masked = stripPoliteWrappers(rawInput, stripSuffix = false).trim()

        // Protect atomic "... and ..." expressions from being torn in half
        val protectedPairs = listOf(
            Regex("""(?i)\b(find|search\s+for|scan\s+for|discover|detect|look\s+for)\s+((?:any\s+|all\s+|nearby\s+)?available\s+devices?|(?:nearby\s+|local\s+|connected\s+|ecosystem\s+)?devices?)\s+and\s+(connect(?:\s+to\s+(?:it|them))?)""") to "__DISC_AND_CONN__",
            Regex("""(?i)\b(open|launch|start)\s+([a-zA-Z0-9 ._-]{2,28}?)\s+and\s+(search(?:\s+for)?\s+[^,;]+)""") to "__OPEN_AND_SEARCH__"
        )

        val restoredTokens = mutableMapOf<String, String>()
        protectedPairs.forEachIndexed { idx, (regex, prefix) ->
            masked = regex.replace(masked) { match ->
                val token = "${prefix}_$idx"
                restoredTokens[token] = match.value
                token
            }
        }

        val rawParts = masked
            .split(Regex("""(?i)\s*(?:,|;|\band\s+then\b|\bthen\b|\band\s+also\b|\balso\b|\s+&\s+|\band\b)\s*"""))
            .map { it.trim() }
            .filter { it.isNotBlank() }

        return rawParts.map { part ->
            var restored = part
            restoredTokens.forEach { (tok, original) ->
                restored = restored.replace(tok, original)
            }
            restored.trim()
        }
    }

    private fun stripPoliteWrappers(raw: String, stripSuffix: Boolean): String {
        var cur = raw.trim()
        repeat(3) {
            val next = cur.replace(POLITE_PREFIX_REGEX, "").trim()
            if (next == cur) return@repeat
            cur = next
        }
        if (stripSuffix) {
            cur = cur.replace(POLITE_SUFFIX_REGEX, "").trim()
        }
        return cur
    }

    private fun parseEcosystemBulkCommand(low: String): AutoSystemCommand? {
        return when {
            low in setOf("lock all devices", "lock all", "lock every device") ->
                AutoSystemCommand.EcosystemBulkCommand("lock")
            low in setOf("turn off all devices", "power off all devices", "shut down all devices") ->
                AutoSystemCommand.EcosystemBulkCommand("turn_off")
            low in setOf("turn on all devices", "wake all devices") ->
                AutoSystemCommand.EcosystemBulkCommand("turn_on")
            low in setOf("pause all devices", "pause media on all devices") ->
                AutoSystemCommand.EcosystemBulkCommand("pause")
            low in setOf("check all devices", "status of all devices", "all devices status", "ping all devices") ->
                AutoSystemCommand.EcosystemBulkCommand("status")
            else -> null
        }
    }

    private fun parseHardwareControl(low: String): AutoSystemCommand? {
        val torchOnPhrases = setOf(
            "flashlight on", "turn on flashlight", "turn flashlight on", "enable flashlight",
            "torch on", "turn on torch", "turn torch on", "enable torch",
            "turn on light", "turn on phone light", "flash on"
        )
        val torchOffPhrases = setOf(
            "flashlight off", "turn off flashlight", "turn flashlight off", "disable flashlight",
            "torch off", "turn off torch", "turn torch off", "disable torch",
            "turn off flash", "flash off"
        )
        return when (low) {
            in torchOnPhrases -> AutoSystemCommand.HardwareControl("flashlight", true)
            in torchOffPhrases -> AutoSystemCommand.HardwareControl("flashlight", false)
            else -> null
        }
    }

    private fun parseDiagnosticsOrCapabilities(low: String): AutoSystemCommand? {
        if (low in setOf(
                "system status", "device status", "phone status", "hardware status",
                "check battery", "battery status", "check ram", "ram status",
                "network status", "check network", "system diagnostics", "run diagnostics",
                "full diagnostic", "full diagnostics", "system check", "check all systems"
            )
        ) {
            return AutoSystemCommand.SystemDiagnostics(
                fullSweep = low.contains("full") || low.contains("all") || low.contains("diagnostic")
            )
        }

        if (low in setOf(
                "show my memories", "list memories", "list my memories", "open memory vault",
                "what do you remember", "what do you remember about me", "my saved memories"
            )
        ) {
            return AutoSystemCommand.ShowMemoryVault
        }

        if (low in setOf(
                "what can you control", "list all systems", "show all systems",
                "show system controls", "all system controls", "system capabilities",
                "control help", "commands list"
            )
        ) {
            return AutoSystemCommand.ShowCapabilities
        }

        return null
    }

    internal fun normalizeCyberCommandTypos(rawInput: String): String {
        return rawInput
            .replace(Regex("""\bscann+\b""", RegexOption.IGNORE_CASE), "scan")
            .replace(Regex("""\bdefen[cs]e\b""", RegexOption.IGNORE_CASE), "defense")
            .replace(Regex("""\bsecu?r?tiy\b|\bsecurty\b""", RegexOption.IGNORE_CASE), "security")
            .replace(Regex("""\bcybre\b""", RegexOption.IGNORE_CASE), "cyber")
            .trim()
    }

    private fun parseSettingOrToolCommand(low: String): AutoSystemCommand? {
        return when {
            low in setOf(
                "dark mode", "dark theme", "dark mood",
                "switch to dark mode", "switch to dark theme",
                "enable dark mode", "turn on dark mode", "activate dark mode", "use dark mode"
            ) -> AutoSystemCommand.ApplySettingAction(AutoSettingAction.SetTheme("dark"))

            low in setOf(
                "light mode", "light theme", "light mood",
                "switch to light mode", "switch to light theme",
                "enable light mode", "turn on light mode", "activate light mode", "use light mode"
            ) -> AutoSystemCommand.ApplySettingAction(AutoSettingAction.SetTheme("light"))

            low in setOf(
                "iphone 17 mode", "iphone 17 theme", "switch to iphone 17 mode",
                "enable iphone 17 mode", "use iphone 17 mode", "activate iphone 17 mode",
                "iphone mode", "iphone theme", "switch to iphone mode"
            ) -> AutoSystemCommand.ApplySettingAction(AutoSettingAction.SetTheme("iphone_17"))

            low in setOf("toggle theme", "switch theme", "change theme") ->
                AutoSystemCommand.ApplySettingAction(AutoSettingAction.ToggleTheme)

            low in setOf(
                "speaker on", "turn on speaker", "enable speaker", "unmute",
                "unmute voice", "unmute celestra", "voice output on", "enable voice output"
            ) -> AutoSystemCommand.ApplySettingAction(AutoSettingAction.SetSpeaker(true))

            low in setOf(
                "speaker off", "turn off speaker", "disable speaker", "mute",
                "mute voice", "mute celestra", "voice output off", "disable voice output"
            ) -> AutoSystemCommand.ApplySettingAction(AutoSettingAction.SetSpeaker(false))

            low in setOf("speak faster", "faster voice", "fast voice", "talk faster", "increase speech rate") ->
                AutoSystemCommand.ApplySettingAction(AutoSettingAction.SetSpeechRate(1.25f, "Fast (1.25x)"))

            low in setOf("speak slower", "slower voice", "slow voice", "talk slower", "decrease speech rate") ->
                AutoSystemCommand.ApplySettingAction(AutoSettingAction.SetSpeechRate(0.75f, "Calm Slow (0.75x)"))

            low in setOf("normal voice speed", "normal speech rate", "reset voice speed") ->
                AutoSystemCommand.ApplySettingAction(AutoSettingAction.SetSpeechRate(0.95f, "Normal (0.95x)"))

            low in setOf(
                "enable consensus", "enable consensus mode", "turn on consensus", "turn on consensus mode",
                "consensus mode on", "multi ai mode", "enable multi ai", "activate consensus"
            ) -> AutoSystemCommand.ApplySettingAction(AutoSettingAction.SetConsensusMode(true))

            low in setOf(
                "disable consensus", "disable consensus mode", "turn off consensus",
                "turn off consensus mode", "consensus mode off"
            ) -> AutoSystemCommand.ApplySettingAction(AutoSettingAction.SetConsensusMode(false))

            low in setOf(
                "enable studio pro", "use studio pro", "studio pro on", "turn on studio pro",
                "use pro model", "use nano banana ultra", "enable nano banana ultra"
            ) -> AutoSystemCommand.ApplySettingAction(AutoSettingAction.SetStudioProMode(true))

            low in setOf(
                "disable studio pro", "studio pro off", "turn off studio pro", "use standard studio model"
            ) -> AutoSystemCommand.ApplySettingAction(AutoSettingAction.SetStudioProMode(false))

            low in setOf(
                "set celestra as default assistant", "set as default assistant",
                "make celestra default assistant", "default assistant setup"
            ) -> AutoSystemCommand.OpenToolScreen(AutoUiDestination.REQUEST_DEFAULT_ASSISTANT)

            low in setOf("offline mode", "offline mood", "offline mode on", "turn on offline mode", "enable offline mode", "go offline") ->
                AutoSystemCommand.ApplySettingAction(AutoSettingAction.SetOfflineMode(true))

            low in setOf("online mode", "offline mode off", "turn off offline mode", "disable offline mode", "go online") ->
                AutoSystemCommand.ApplySettingAction(AutoSettingAction.SetOfflineMode(false))

            low in setOf("fireworks on", "turn on fireworks", "enable fireworks") ->
                AutoSystemCommand.ApplySettingAction(AutoSettingAction.SetFireworks(true))

            low in setOf("fireworks off", "turn off fireworks", "disable fireworks") ->
                AutoSystemCommand.ApplySettingAction(AutoSettingAction.SetFireworks(false))

            low in setOf("enable wake word", "turn on wake word", "turn on hey celestra", "enable hey celestra", "activate wake word") ->
                AutoSystemCommand.ApplySettingAction(AutoSettingAction.SetWakeWord(true))

            low in setOf("disable wake word", "turn off wake word", "turn off hey celestra", "disable hey celestra") ->
                AutoSystemCommand.ApplySettingAction(AutoSettingAction.SetWakeWord(false))

            low in setOf("clear chat", "clear conversation", "reset chat", "start new chat") ->
                AutoSystemCommand.ApplySettingAction(AutoSettingAction.ClearChat)

            low in setOf("clear memories", "clear my memories", "wipe memories") ->
                AutoSystemCommand.ApplySettingAction(AutoSettingAction.ClearMemories)

            low in setOf("open camera", "turn on camera", "start camera", "launch camera", "open vision") ->
                AutoSystemCommand.OpenToolScreen(AutoUiDestination.CAMERA)

            low in setOf("open studio", "open media studio", "open creative studio", "launch studio") ->
                AutoSystemCommand.OpenToolScreen(AutoUiDestination.STUDIO)

            low in setOf("open ecosystem", "open device ecosystem", "open device manager", "manage devices") ->
                AutoSystemCommand.OpenToolScreen(AutoUiDestination.ECOSYSTEM)

            low in setOf(
                "open global vision", "global vision", "start global vision", "launch global vision",
                "open gps map", "open global map", "open device map", "track my location",
                "start live tracking"
            ) -> AutoSystemCommand.OpenToolScreen(AutoUiDestination.GLOBAL_VISION)

            low in setOf(
                "open navigation", "open live navigation", "start live navigation",
                "open gps navigation", "open live gps", "gps navigation",
                "open route map", "open street view", "open camera navigation"
            ) -> AutoSystemCommand.OpenToolScreen(AutoUiDestination.NAVIGATION)

            low in setOf(
                "open evolution engine", "evolution engine", "autonomous engine",
                "open autonomous engine", "autonomous intelligence", "start evolution",
                "run evolution cycle", "list proposals", "open upgrade proposals"
            ) -> AutoSystemCommand.OpenToolScreen(AutoUiDestination.EVOLUTION_ENGINE)

            low in setOf("open cyber defense", "open cyber defence", "open security scanner") ->
                AutoSystemCommand.OpenToolScreen(AutoUiDestination.CYBER_DEFENCE)

            low in setOf("open super reasoning", "open reasoning studio") ->
                AutoSystemCommand.OpenToolScreen(AutoUiDestination.SUPER_REASONING)

            low in setOf("open settings", "show settings", "open celestra settings") ->
                AutoSystemCommand.OpenToolScreen(AutoUiDestination.SETTINGS)

            low in setOf("open wifi settings", "wifi settings", "open wi-fi settings") ->
                AutoSystemCommand.OpenToolScreen(AutoUiDestination.SYSTEM_WIFI_SETTINGS)

            low in setOf("open bluetooth settings", "bluetooth settings") ->
                AutoSystemCommand.OpenToolScreen(AutoUiDestination.SYSTEM_BLUETOOTH_SETTINGS)

            low in setOf("open location settings", "location settings", "gps settings") ->
                AutoSystemCommand.OpenToolScreen(AutoUiDestination.SYSTEM_LOCATION_SETTINGS)

            low in setOf("open battery settings", "battery settings") ->
                AutoSystemCommand.OpenToolScreen(AutoUiDestination.SYSTEM_BATTERY_SETTINGS)

            low in setOf("open sound settings", "sound settings", "volume settings") ->
                AutoSystemCommand.OpenToolScreen(AutoUiDestination.SYSTEM_SOUND_SETTINGS)

            low in setOf("open display settings", "display settings", "screen settings") ->
                AutoSystemCommand.OpenToolScreen(AutoUiDestination.SYSTEM_DISPLAY_SETTINGS)

            else -> {
                val rateMatch = Regex("""^(?:set\s+)?(?:speech|voice)\s+(?:rate|speed)\s+(?:to\s+)?(\d+(?:\.\d+)?)$""").find(low)
                if (rateMatch != null) {
                    val rateVal = rateMatch.groupValues[1].toFloatOrNull()?.coerceIn(0.5f, 2.0f)
                    if (rateVal != null) {
                        return AutoSystemCommand.ApplySettingAction(
                            AutoSettingAction.SetSpeechRate(rateVal, "${rateVal}x")
                        )
                    }
                }
                null
            }
        }
    }
}
