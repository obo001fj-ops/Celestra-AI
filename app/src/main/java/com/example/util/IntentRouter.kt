package com.example.util

import com.example.domain.CyberScanMode

data class RouterContext(
    val ecosystemState: EcosystemState = EcosystemState(),
    val advancedReasoningActive: Boolean = false,
    val includeDeviceAppActions: Boolean = false,
    val isNavigating: Boolean = false,
    val savedNavPlaces: List<com.example.navigation.SavedNavPlace> = emptyList(),
    val navTripHistory: List<com.example.navigation.TripHistoryEntry> = emptyList()
)

sealed interface RoutedIntent {
    val targetModule: String

    data class DefenseScannerIntent(
        val target: String,
        val mode: CyberScanMode,
        val scanAllApps: Boolean,
        val isCodeScan: Boolean = false,
        val pastedCode: String = "",
        val utilityCommand: AutoSystemCommand.CyberUtility? = null
    ) : RoutedIntent {
        override val targetModule: String = MODULE_DEFENSE_SCANNER
    }

    data class DeviceManagerIntent(
        val ecosystemIntent: EcosystemChatIntent? = null,
        val systemCommand: AutoSystemCommand? = null
    ) : RoutedIntent {
        override val targetModule: String = MODULE_DEVICE_MANAGER
    }

    data class ReasoningEngineIntent(
        val enableMode: Boolean? = null,
        val query: String? = null
    ) : RoutedIntent {
        override val targetModule: String = MODULE_REASONING_ENGINE
    }

    data class SystemControlIntent(
        val command: AutoSystemCommand
    ) : RoutedIntent {
        override val targetModule: String = MODULE_SYSTEM_CONTROL
    }

    data class CoreOrchestratorIntent(
        val command: CoreCommand
    ) : RoutedIntent {
        override val targetModule: String = MODULE_CORE_ORCHESTRATOR
    }

    data class NavigationIntent(
        val parsed: com.example.navigation.ParsedDestinationIntent
    ) : RoutedIntent {
        override val targetModule: String = MODULE_LIVE_NAVIGATION
    }

    data class CompoundSystemIntent(
        val commands: List<AutoSystemCommand>,
        val followUpQuery: String? = null
    ) : RoutedIntent {
        override val targetModule: String = MODULE_COMPOUND_ORCHESTRATOR
    }

    data class CustomModuleIntent(
        override val targetModule: String,
        val rawInput: String
    ) : RoutedIntent

    companion object {
        const val MODULE_DEFENSE_SCANNER = "DefenseScanner"
        const val MODULE_DEVICE_MANAGER = "DeviceManager"
        const val MODULE_REASONING_ENGINE = "ReasoningEngine"
        const val MODULE_SYSTEM_CONTROL = "SystemControlModule"
        const val MODULE_CORE_ORCHESTRATOR = "CoreOrchestrator"
        const val MODULE_LIVE_NAVIGATION = "LiveNavigation"
        const val MODULE_COMPOUND_ORCHESTRATOR = "UnifiedCommandOrchestrator"
    }
}

interface CelestraModule {
    val moduleName: String
    fun canHandle(input: String, context: RouterContext = RouterContext()): Boolean =
        parseIntent(input, context) != null
    fun parseIntent(input: String, context: RouterContext = RouterContext()): RoutedIntent?
}

/**
 * Internal module for Cyber Defence web, offline APK, source code, password, hash, port, and full-sweep audits.
 */
class DefenseScannerModule : CelestraModule {
    override val moduleName: String = RoutedIntent.MODULE_DEFENSE_SCANNER

    override fun parseIntent(input: String, context: RouterContext): RoutedIntent.DefenseScannerIntent? {
        return when (val cmd = CelestraAutoOrchestrator.parse(input, context.ecosystemState)) {
            is AutoSystemCommand.RunDefenseScan -> RoutedIntent.DefenseScannerIntent(
                target = cmd.target,
                mode = cmd.mode,
                scanAllApps = cmd.scanAllApps,
                isCodeScan = cmd.isCodeScan,
                pastedCode = cmd.pastedCode
            )
            is AutoSystemCommand.CyberUtility -> RoutedIntent.DefenseScannerIntent(
                target = cmd.input,
                mode = CyberScanMode.AUTO,
                scanAllApps = cmd.kind == CyberUtilityKind.FULL_DEFENSE_SWEEP,
                utilityCommand = cmd
            )
            else -> null
        }
    }
}

/**
 * Internal module for Universal Device Ecosystem discovery, pairing, Smart Home verification,
 * hardware control (flashlight/torch), bulk device commands, and Android app launching.
 */
class DeviceManagerModule : CelestraModule {
    override val moduleName: String = RoutedIntent.MODULE_DEVICE_MANAGER

    override fun parseIntent(input: String, context: RouterContext): RoutedIntent.DeviceManagerIntent? {
        DeviceEcosystemEngine.parseChatEcosystemIntent(input, context.ecosystemState)?.let { ecoIntent ->
            return RoutedIntent.DeviceManagerIntent(ecosystemIntent = ecoIntent, systemCommand = null)
        }
        val autoCmd = CelestraAutoOrchestrator.parse(input, context.ecosystemState)
        when (autoCmd) {
            is AutoSystemCommand.DiscoverAndConnectDevices,
            is AutoSystemCommand.InlinePairDevice,
            is AutoSystemCommand.PairSmartHomeInline,
            is AutoSystemCommand.ConnectRegisteredDevice,
            is AutoSystemCommand.EcosystemBulkCommand,
            is AutoSystemCommand.AmbientRoutineCommand,
            is AutoSystemCommand.UniversalRemoteNaturalCommand,
            is AutoSystemCommand.HardwareControl -> return RoutedIntent.DeviceManagerIntent(
                ecosystemIntent = null,
                systemCommand = autoCmd
            )
            null -> {
                if (context.includeDeviceAppActions) {
                    val clean = input.trim()
                    DeviceAppLauncher.parseDeviceActionCommand(clean)?.let { plan ->
                        return RoutedIntent.DeviceManagerIntent(
                            ecosystemIntent = null,
                            systemCommand = AutoSystemCommand.DeviceAppAction(clean, plan)
                        )
                    }
                }
            }
            else -> Unit
        }
        return null
    }
}

/**
 * Internal module for 7T Super Reasoning & persistent Advanced Reasoning mode activation/execution.
 */
class ReasoningEngineModule : CelestraModule {
    override val moduleName: String = RoutedIntent.MODULE_REASONING_ENGINE

    override fun parseIntent(input: String, context: RouterContext): RoutedIntent.ReasoningEngineIntent? {
        val autoCmd = CelestraAutoOrchestrator.parse(input, context.ecosystemState)
        if (autoCmd is AutoSystemCommand.SetAdvancedReasoningMode) {
            return RoutedIntent.ReasoningEngineIntent(
                enableMode = autoCmd.enabled,
                query = autoCmd.followUpQuery
            )
        }
        return null
    }
}

/**
 * Internal module for direct settings toggles (theme, speaker, voice preset/rate, consensus,
 * studio pro, offline mode, wake word, tools, diagnostics, memory vault, capabilities).
 */
class SystemControlModule : CelestraModule {
    override val moduleName: String = RoutedIntent.MODULE_SYSTEM_CONTROL

    override fun parseIntent(input: String, context: RouterContext): RoutedIntent.SystemControlIntent? {
        val autoCmd = CelestraAutoOrchestrator.parse(input, context.ecosystemState)
        return when (autoCmd) {
            is AutoSystemCommand.ApplySettingAction,
            is AutoSystemCommand.OpenToolScreen,
            is AutoSystemCommand.IdentityCameraControl,
            is AutoSystemCommand.DeviceAgentExecution,
            is AutoSystemCommand.SystemDiagnostics,
            is AutoSystemCommand.ShowMemoryVault,
            is AutoSystemCommand.ShowCapabilities -> RoutedIntent.SystemControlIntent(autoCmd)
            else -> null
        }
    }
}

/**
 * Internal module for CELESTRA Core: EdgeNeuralCache, SystemDefenseDaemon, and MultiAgentOrchestrator commands.
 */
class CoreOrchestratorModule : CelestraModule {
    override val moduleName: String = RoutedIntent.MODULE_CORE_ORCHESTRATOR
    private val parserCore = CelestraCore()

    override fun parseIntent(input: String, context: RouterContext): RoutedIntent.CoreOrchestratorIntent? {
        val coreCmd = parserCore.parseCoreCommand(input) ?: return null
        return RoutedIntent.CoreOrchestratorIntent(coreCmd)
    }
}

/**
 * Internal module for CELESTRA LIVE GPS 2.0/3.0 natural language destinations,
 * multi-stop journeys, nearby search along route, alternative routes, and travel telemetry Q&A.
 */
class NavigationModule : CelestraModule {
    override val moduleName: String = RoutedIntent.MODULE_LIVE_NAVIGATION

    override fun parseIntent(input: String, context: RouterContext): RoutedIntent.NavigationIntent? {
        val parsed = com.example.navigation.NavigationIntelligenceEngine.parseNaturalNavigationRequest(
            rawInput = input,
            isNavigating = context.isNavigating,
            savedPlaces = context.savedNavPlaces,
            tripHistory = context.navTripHistory
        ) ?: return null
        return RoutedIntent.NavigationIntent(parsed)
    }
}

/**
 * Dynamic IntentRouter that parses single or compound natural language commands across registered internal
 * CELESTRA modules (DeviceManager, DefenseScanner, ReasoningEngine, SystemControlModule, CoreOrchestrator)
 * and dispatches directly without manual mode switching.
 */
class IntentRouter(
    initialModules: List<CelestraModule> = defaultModules()
) {
    private val moduleRegistry = LinkedHashMap<String, CelestraModule>()

    init {
        initialModules.forEach { module ->
            moduleRegistry[module.moduleName] = module
        }
    }

    fun registerModule(module: CelestraModule) {
        moduleRegistry[module.moduleName] = module
    }

    fun unregisterModule(moduleName: String): Boolean {
        return moduleRegistry.remove(moduleName) != null
    }

    fun getModule(moduleName: String): CelestraModule? = moduleRegistry[moduleName]

    fun registeredModuleNames(): List<String> = moduleRegistry.keys.toList()

    fun route(rawInput: String, context: RouterContext = RouterContext()): RoutedIntent? {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return null

        // Compound multi-system instruction check (2+ commands or 1+ command with trailing AI query)
        val compound = CelestraAutoOrchestrator.parseCompoundWithRemainder(
            rawInput = trimmed,
            ecosystemState = context.ecosystemState,
            includeDeviceAppActions = context.includeDeviceAppActions
        )
        if (compound != null && (compound.commands.size >= 2 || compound.followUpQuery != null)) {
            return RoutedIntent.CompoundSystemIntent(
                commands = compound.commands,
                followUpQuery = compound.followUpQuery
            )
        }

        for (module in moduleRegistry.values) {
            val intent = module.parseIntent(trimmed, context)
            if (intent != null) {
                return intent
            }
        }
        return null
    }

    suspend fun <R> dispatch(
        rawInput: String,
        context: RouterContext = RouterContext(),
        onDefenseScanner: suspend (RoutedIntent.DefenseScannerIntent) -> R,
        onDeviceManager: suspend (RoutedIntent.DeviceManagerIntent) -> R,
        onReasoningEngine: suspend (RoutedIntent.ReasoningEngineIntent) -> R,
        onSystemControl: suspend (RoutedIntent.SystemControlIntent) -> R,
        onCoreOrchestrator: (suspend (RoutedIntent.CoreOrchestratorIntent) -> R)? = null,
        onNavigation: (suspend (RoutedIntent.NavigationIntent) -> R)? = null,
        onCompound: (suspend (RoutedIntent.CompoundSystemIntent) -> R)? = null,
        onCustomModule: (suspend (RoutedIntent.CustomModuleIntent) -> R)? = null
    ): R? {
        return when (val routed = route(rawInput, context)) {
            null -> null
            is RoutedIntent.DefenseScannerIntent -> onDefenseScanner(routed)
            is RoutedIntent.DeviceManagerIntent -> onDeviceManager(routed)
            is RoutedIntent.ReasoningEngineIntent -> onReasoningEngine(routed)
            is RoutedIntent.SystemControlIntent -> onSystemControl(routed)
            is RoutedIntent.CoreOrchestratorIntent -> onCoreOrchestrator?.invoke(routed)
            is RoutedIntent.NavigationIntent -> onNavigation?.invoke(routed)
            is RoutedIntent.CompoundSystemIntent -> onCompound?.invoke(routed)
            is RoutedIntent.CustomModuleIntent -> onCustomModule?.invoke(routed)
        }
    }

    companion object {
        fun defaultModules(): List<CelestraModule> = listOf(
            DeviceManagerModule(),
            DefenseScannerModule(),
            ReasoningEngineModule(),
            SystemControlModule(),
            CoreOrchestratorModule()
        )

        fun allModulesWithNavigation(): List<CelestraModule> = listOf(
            DeviceManagerModule(),
            DefenseScannerModule(),
            ReasoningEngineModule(),
            NavigationModule(),
            SystemControlModule(),
            CoreOrchestratorModule()
        )
    }
}
