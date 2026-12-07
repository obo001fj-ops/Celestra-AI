package com.example

import com.example.agent.UniversalDeviceAgent
import com.example.ecosystem.AmbientIntelligenceEngine
import com.example.ecosystem.AmbientMode
import com.example.ecosystem.ApplianceCategory
import com.example.ecosystem.DeviceExecutionOutcome
import com.example.ecosystem.RemoteControlAction
import com.example.ecosystem.UniversalRemoteEngine
import com.example.util.AutonomousEvolutionEngine
import com.example.util.CelestraAutoOrchestrator
import com.example.util.CelestraDreamCore
import com.example.util.DreamCoreStore
import com.example.util.DreamMemoryEntry
import com.example.util.EvolutionEngineStore
import com.example.util.IntelligenceVerificationSuite
import com.example.util.SuperReasoningHelper
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class CelestraEcosystemAmbientAgentTest {

    @Test
    fun universalRemoteOnlyExposesSupportedCategoryActionsAndSavesLearnedIr() {
        val fanActions = UniversalRemoteEngine.supportedActionsFor(ApplianceCategory.FAN)
        assertTrue(RemoteControlAction.FAN_SPEED_UP in fanActions)
        assertFalse(RemoteControlAction.CHANNEL_UP in fanActions)

        val profiles = UniversalRemoteEngine.defaultProfiles()
        val fan = profiles.first { it.category == ApplianceCategory.FAN }
        val pattern = UniversalRemoteEngine.buildNecIrPattern(0x22, 0x05)
        val updated = UniversalRemoteEngine.saveLearnedIrFrame(
            profiles = profiles,
            profileId = fan.profileId,
            action = RemoteControlAction.FAN_SPEED_UP,
            frequencyHz = 38000,
            patternMicros = pattern
        )
        val updatedFan = updated.first { it.profileId == fan.profileId }
        assertTrue(updatedFan.isCustomLearned)
        assertEquals(38000, updatedFan.irCodes[RemoteControlAction.FAN_SPEED_UP.name]?.frequencyHz)
    }

    @Test
    fun universalRemoteParsesMultiDeviceCommandsAndIsolatesFailures() = runBlocking {
        val ctx = RuntimeEnvironment.getApplication()
        val parsed = UniversalRemoteEngine.parseNaturalApplianceCommands(
            "Celestra, turn on the speaker and television simultaneously"
        )
        assertEquals(2, parsed.size)
        assertTrue(parsed.any { it.categoryOrName == "speaker" && it.action == RemoteControlAction.POWER_ON })
        assertTrue(parsed.any { it.categoryOrName == "tv" && it.action == RemoteControlAction.POWER_ON })

        val linkedProfiles = UniversalRemoteEngine.defaultProfiles().map {
            when (it.category) {
                ApplianceCategory.SPEAKER -> it.copy(linkedEcosystemDeviceId = "speaker_1")
                ApplianceCategory.TV -> it.copy(linkedEcosystemDeviceId = "tv_1")
                else -> it
            }
        }
        val outcomes = UniversalRemoteEngine.executeParallelCommands(
            commands = parsed,
            profiles = linkedProfiles,
            context = ctx,
            remoteNetworkDispatcher = { devId, _ ->
                if (devId == "speaker_1") {
                    DeviceExecutionOutcome("speaker_1", "HTTPS", true, "Powered on")
                } else {
                    DeviceExecutionOutcome("tv_1", "HTTPS", false, "TV offline")
                }
            }
        )
        assertEquals(2, outcomes.size)
        assertTrue(outcomes.any { it.targetLabel == "speaker_1" && it.success })
        assertTrue(outcomes.any { it.targetLabel == "tv_1" && !it.success })
    }

    @Test
    fun ambientIntelligenceParsesRoutinesAndReportsMissingSensorsHonestly() = runBlocking {
        val ctx = RuntimeEnvironment.getApplication()
        assertEquals(AmbientMode.HOME, AmbientIntelligenceEngine.parseAmbientRoutineCommand("Prepare my room"))
        assertEquals(AmbientMode.RELAXATION, AmbientIntelligenceEngine.parseAmbientRoutineCommand("Make the room comfortable"))
        assertEquals(AmbientMode.NIGHT, AmbientIntelligenceEngine.parseAmbientRoutineCommand("Good night, Celestra"))
        assertEquals(AmbientMode.ENTERTAINMENT, AmbientIntelligenceEngine.parseAmbientRoutineCommand("Prepare my entertainment environment"))

        val snap = AmbientIntelligenceEngine.sampleHardwareSensors(ctx, allowSensors = true)
        assertTrue(snap.honestyNote.isNotBlank())
        val pausedSnap = AmbientIntelligenceEngine.sampleHardwareSensors(ctx, allowSensors = false)
        assertTrue(pausedSnap.honestyNote.contains("paused", ignoreCase = true))
    }

    @Test
    fun evolutionEngineProtectsCoreModulesAndDreamCoreConsolidatesLore() {
        val store = EvolutionEngineStore()
        val (blockedClearChat, addedClearChat) = AutonomousEvolutionEngine.proposeUpgradeGuarded(
            store, "ClearChat", "Rewrite clearChat logic"
        )
        assertFalse(addedClearChat)
        assertEquals(0, blockedClearChat.upgrades.size)

        val (blockedVoice, addedVoice) = AutonomousEvolutionEngine.proposeUpgradeGuarded(
            store, "SingleSettingsVoice", "Replace VoiceManager with external engine"
        )
        assertFalse(addedVoice)
        assertEquals(0, blockedVoice.upgrades.size)

        val (allowedStore, addedSafe) = AutonomousEvolutionEngine.proposeUpgradeGuarded(
            store, "AmbientSuggestionScoring", "Improve lighting threshold weighting"
        )
        assertTrue(addedSafe)
        assertEquals(1, allowedStore.upgrades.size)

        val checks = AutonomousEvolutionEngine.runIsolatedVerificationSuite(allowedStore)
        assertTrue(checks.all { it.startsWith("[PASS]") })

        val now = 1_700_000_000_000L
        val oldMem = DreamMemoryEntry("m1", now - 200_000_000L, "Built Sapele map feature together", 0.9f, listOf("sapele", "navigation"))
        val newMem = DreamMemoryEntry("m2", now - 1_000L, "Tested Sapele night satellite route", 0.85f, listOf("sapele", "navigation"))
        val cycle = CelestraDreamCore.runIdleDreamCycle(DreamCoreStore(memories = listOf(oldMem, newMem)), nowMs = now)
        assertTrue(cycle.newRealizations.isNotEmpty())
        assertTrue(cycle.nextStore.lore.isNotEmpty())
    }

    @Test
    fun superReasoningVerificationChecksConsistencyAndAuditScoresCleanly() {
        val ctx = RuntimeEnvironment.getApplication()
        val (result, _) = SuperReasoningHelper.reason("plan my business", com.example.util.SuperReasoningState(), "Fejiro", true)
        val verif = SuperReasoningHelper.verifyAndComparePaths("plan my business", result, 42L)
        assertTrue(verif.consistencyPassed)
        assertEquals(42L, verif.latencyMs)

        val audit = IntelligenceVerificationSuite.runPermissionAndCredentialAudit(ctx)
        assertTrue(audit.scoreOutOf100 >= 75)
        val mm = IntelligenceVerificationSuite.verifyMultimodalCapabilities(ctx, isOnline = true, voiceReady = true, hasCameraFeature = true)
        assertTrue(mm.overallSummary.contains("4/4"))
    }

    @Test
    fun universalDeviceAgentEnforcesConfirmationGateForCommunication() = runBlocking {
        val ctx = RuntimeEnvironment.getApplication()
        val cmd = UniversalDeviceAgent.parseAgentCommand("Celestra, prepare a whatsapp message to Tega saying Running 10 mins late")
        assertNotNull(cmd)
        val report = UniversalDeviceAgent.executeCommand(ctx, cmd!!, celestraSpeechActive = false)
        assertTrue(report.handled)
        assertNotNull(report.pendingConfirmation)
        assertTrue(report.pendingConfirmation!!.recipientName.contains("Tega"))
        assertTrue(report.pendingConfirmation!!.messageBody.contains("Running 10 mins late"))

        // Auto-orchestrator recognizes NL commands cleanly
        assertNotNull(CelestraAutoOrchestrator.parse("Celestra, set timer for 5 minutes"))
        assertNotNull(CelestraAutoOrchestrator.parse("Prepare my room"))
        assertNotNull(CelestraAutoOrchestrator.parse("Switch on the speaker and television"))
    }
}
