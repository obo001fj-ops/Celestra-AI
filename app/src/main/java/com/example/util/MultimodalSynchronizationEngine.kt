package com.example.util

import com.example.data.api.CelestraErrorRecoveryEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeout
import java.util.ArrayDeque
import java.util.Locale
import java.util.UUID

/**
 * CELESTRA AI — MULTIMODAL SYNCHRONIZATION ENGINE 1.0
 *
 * Additive orchestration layer that coordinates:
 * - Text generation & real-time reasoning
 * - Unified Human Voice speech input/output & live voice conversation (strictly preserving CelestraPersonalityEngine)
 * - Image understanding, generation & video/cinematic concepts
 * - Interactive 3D World & Software project creation (`WorldModel5Extension`)
 *
 * Never replaces or creates a competing personality or voice engine.
 */
enum class SyncModality(val id: String, val label: String) {
    TEXT("text", "Text"),
    VOICE_IO("voice_io", "Voice I/O"),
    LIVE_CONVERSATION("live_conversation", "Live Voice"),
    CAMERA_VISION("camera_vision", "Camera Vision"),
    IMAGE_UNDERSTANDING("image_understanding", "Image Understanding"),
    IMAGE_GENERATION("image_generation", "Image Generation"),
    VIDEO_GENERATION("video_generation", "Video Generation"),
    WORLD_3D("world_3d", "3D World"),
    SOFTWARE_PROJECT("software_project", "Software Project"),
    REASONING("reasoning", "Reasoning")
}

enum class SyncTaskPriority(val weight: Int, val label: String) {
    CRITICAL_VOICE_OR_SECURITY(0, "Critical"),
    HIGH_INTERACTIVE(1, "High"),
    NORMAL_MEDIA(2, "Normal"),
    BACKGROUND_ENRICHMENT(3, "Background")
}

enum class SyncTaskStatus(val label: String) {
    QUEUED("Queued"),
    RUNNING("Running"),
    COMPLETED("Done"),
    FAILED("Isolated Fallback"),
    TIMED_OUT("Timed Out"),
    CANCELLED("Cancelled"),
    SKIPPED_OFFLINE("Skipped (Offline)")
}

data class MultimodalSyncFlags(
    val syncEngineEnabled: Boolean = true,
    val parallelExecutionEnabled: Boolean = true,
    val worldSoftwareSyncEnabled: Boolean = true,
    val liveVoiceProjectCoordinationEnabled: Boolean = true,
    val maxConcurrentTasks: Int = 3
) {
    fun normalized(): MultimodalSyncFlags = copy(
        maxConcurrentTasks = maxConcurrentTasks.coerceIn(1, 4)
    )
}

data class SyncTaskSnapshot(
    val taskId: String,
    val label: String,
    val modality: SyncModality,
    val priority: SyncTaskPriority,
    val status: SyncTaskStatus,
    val durationMs: Long = 0L,
    val detail: String = ""
)

data class SyncTurnRecord(
    val modality: SyncModality,
    val summary: String,
    val timestampMs: Long = System.currentTimeMillis()
)

data class SyncArtifactSummary(
    val modality: SyncModality,
    val title: String,
    val reference: String = ""
)

data class SharedMultimodalSessionContext(
    val sessionId: String = UUID.randomUUID().toString(),
    val activeVoiceId: String = CelestraVoiceProfile.DEFAULT_VOICE_ID,
    val activeLanguageSummary: String = "Auto (All Languages)",
    val currentModalitiesActive: Set<SyncModality> = emptySet(),
    val isWorkflowRunning: Boolean = false,
    val activeProjectTitle: String = "",
    val activePlanSteps: List<String> = emptyList(),
    val taskSnapshots: List<SyncTaskSnapshot> = emptyList(),
    val artifacts: List<SyncArtifactSummary> = emptyList(),
    val lastImageUri: String = "",
    val lastVideoUri: String = "",
    val activeWorldType: String = V3WorldType.CITY.id,
    val recentTurns: List<SyncTurnRecord> = emptyList(),
    val lastDiagnosticNotice: String? = null,
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class SyncDependencySnapshot(
    val networkOnline: Boolean,
    val personalityEngineReady: Boolean,
    val singleUnifiedVoiceIntact: Boolean,
    val languageRegistryReady: Boolean,
    val worldModelReady: Boolean,
    val softwareSandboxReady: Boolean,
    val cloudMediaAvailable: Boolean,
    val liveVoiceAvailable: Boolean,
    val overallSummary: String
) {
    val allCoreLocalModulesReady: Boolean
        get() = personalityEngineReady && singleUnifiedVoiceIntact &&
            languageRegistryReady && worldModelReady && softwareSandboxReady
}

data class SyncDiagnosticEntry(
    val timestampMs: Long,
    val module: String,
    val severity: String,
    val message: String
)

data class SyncTaskSpec<T>(
    val taskId: String,
    val label: String,
    val modality: SyncModality,
    val priority: SyncTaskPriority = SyncTaskPriority.NORMAL_MEDIA,
    val timeoutMs: Long = 15_000L,
    val requiresOnline: Boolean = false,
    val block: suspend () -> T
)

data class SyncTaskOutcome<T>(
    val snapshot: SyncTaskSnapshot,
    val value: T? = null,
    val safeError: String? = null
)

data class SyncBatchResult<T>(
    val outcomes: List<SyncTaskOutcome<T>>,
    val totalElapsedMs: Long,
    val concurrencyUsed: Int
) {
    val succeededCount: Int get() = outcomes.count { it.snapshot.status == SyncTaskStatus.COMPLETED }
    val failedCount: Int get() = outcomes.count {
        it.snapshot.status == SyncTaskStatus.FAILED || it.snapshot.status == SyncTaskStatus.TIMED_OUT
    }
    val hasPartialSuccess: Boolean get() = succeededCount > 0 && failedCount > 0

    fun valueFor(taskId: String): T? = outcomes.firstOrNull { it.snapshot.taskId == taskId }?.value
}

data class CoordinatedMultimodalPlan(
    val projectTitle: String,
    val creationDomain: WorldCreationDomain,
    val includeSoftware: Boolean,
    val includeWorld3D: Boolean,
    val includeVisualConcept: Boolean,
    val includeCinematicConcept: Boolean,
    val planSteps: List<String>,
    val personalityDirectives: String,
    val activeVoice: CelestraVoiceProfile,
    val detectedLanguage: LanguageDetectionResult
)

class SyncDiagnosticsLog(private val capacity: Int = 50) {
    private val entries = ArrayDeque<SyncDiagnosticEntry>(capacity)

    @Synchronized
    fun record(module: String, severity: String, rawMessage: String) {
        val redacted = CelestraErrorRecoveryEngine.sanitizeTechnicalText(rawMessage)
            .take(260)
            .ifBlank { "Event recorded" }
        if (entries.size >= capacity) {
            entries.removeFirst()
        }
        entries.addLast(
            SyncDiagnosticEntry(
                timestampMs = System.currentTimeMillis(),
                module = module.trim().take(48).ifBlank { "SyncEngine" },
                severity = severity.uppercase(Locale.US),
                message = redacted
            )
        )
    }

    @Synchronized
    fun snapshot(): List<SyncDiagnosticEntry> = entries.toList().asReversed()

    @Synchronized
    fun clear() {
        entries.clear()
    }
}

class MultimodalSynchronizationEngine(
    private val worldExtension: IWorldSoftwareExtension = WorldModel5Extension
) {
    val diagnosticsLog = SyncDiagnosticsLog(capacity = 50)

    fun verifyDependencies(
        isOffline: Boolean,
        voiceSettings: VoiceSettingsState
    ): SyncDependencySnapshot {
        val unifiedVoiceIntact = com.example.voice.CELESTRA_V4_CONFIG.voiceIdentityCount == 1 &&
            com.example.voice.CELESTRA_V4_CONFIG.speechPipelineCount == 1 &&
            CelestraVoiceProfile.isApproved(voiceSettings.normalized().profileId)
        val languageCount = LanguageCapabilityRegistry.getAll().size
        val languageReady = languageCount >= 20 && LanguageCapabilityRegistry.getByCode("urh") != null
        val sandboxOk = runCatching {
            CelestraV4DevHelper.evaluateSandboxCode("console.log('sync_ok');").passed
        }.getOrDefault(false)
        val worldOk = runCatching {
            CelestraV3QuantumHelper.generateWorldProps(V3WorldType.CITY, 1).size == 28
        }.getOrDefault(false)
        val personalityReady = runCatching {
            CelestraPersonalityEngine.getVoiceCoreSettings(voiceSettings).totalVoices == 1
        }.getOrDefault(false)

        val online = !isOffline
        val summary = buildString {
            append(if (online) "Online" else "Offline Mode")
            append(" • Voices: 1/1 (Unified)")
            append(" • Languages: $languageCount+")
            append(" • World/Sandbox: ${if (worldOk && sandboxOk) "Ready" else "Degraded"}")
        }
        return SyncDependencySnapshot(
            networkOnline = online,
            personalityEngineReady = personalityReady,
            singleUnifiedVoiceIntact = unifiedVoiceIntact,
            languageRegistryReady = languageReady,
            worldModelReady = worldOk,
            softwareSandboxReady = sandboxOk,
            cloudMediaAvailable = online,
            liveVoiceAvailable = online,
            overallSummary = summary
        )
    }

    fun computeResourceBudget(
        flags: MultimodalSyncFlags,
        isOffline: Boolean,
        availableProcessors: Int = Runtime.getRuntime().availableProcessors(),
        heapUsedMb: Long = (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / (1024L * 1024L),
        heapMaxMb: Long = Runtime.getRuntime().maxMemory().coerceAtLeast(1L) / (1024L * 1024L)
    ): Int {
        val norm = flags.normalized()
        if (!norm.parallelExecutionEnabled) return 1
        val heapRatio = if (heapMaxMb > 0L) heapUsedMb.toFloat() / heapMaxMb.toFloat() else 0f
        val cpuCap = when {
            availableProcessors <= 2 -> 2
            availableProcessors <= 4 -> 3
            else -> 4
        }
        val memoryCap = when {
            heapRatio >= 0.85f -> 1
            heapRatio >= 0.72f -> 2
            else -> 4
        }
        val modeCap = if (isOffline) 2 else norm.maxConcurrentTasks
        return minOf(norm.maxConcurrentTasks, cpuCap, memoryCap, modeCap).coerceIn(1, 4)
    }

    /**
     * Conservative detector for multi-domain coordinated project requests (combining 2+ capabilities
     * such as Software + 3D World, Visual + Software, Cinema + 3D World, etc.).
     * Single-intent commands ("write code for calculator", "build 3d cyber city", "generate image of ...")
     * return false so every existing single-intent path stays 100% unchanged.
     */
    fun isCoordinatedMultimodalRequest(
        rawInput: String,
        flags: MultimodalSyncFlags
    ): Boolean {
        if (!flags.syncEngineEnabled || !flags.worldSoftwareSyncEnabled) return false
        val low = rawInput.trim().lowercase(Locale.US)
        if (low.length < 18) return false

        val explicitTrigger = low.contains("multimodal project") ||
            low.contains("coordinated project") ||
            low.contains("full creative suite") ||
            low.contains("sync everything")
        if (explicitTrigger) return true

        val actionLead = low.contains("build ") || low.contains("create ") ||
            low.contains("design ") || low.contains("make ") ||
            low.contains("develop ") || low.contains("launch ") ||
            low.contains("produce ")
        if (!actionLead) return false

        val hasSoftwareCue = low.contains("software") || low.contains("app ") ||
            low.contains(" app") || low.contains("website") || low.contains("dashboard") ||
            low.contains("code") || low.contains("script")
        val hasWorld3dCue = low.contains("3d") || low.contains("environment") ||
            low.contains("interactive world") || low.contains("cyber city") ||
            low.contains("space world") || low.contains("magic forest") ||
            low.contains("ocean world")
        val hasVisualCue = low.contains("concept art") || low.contains("visual scene") ||
            low.contains("visuals") || low.contains("artwork") || low.contains("poster") ||
            low.contains("illustration") || low.contains("image")
        val hasCinemaCue = low.contains("cinematic concept") || low.contains("movie concept") ||
            low.contains("storyboard") || low.contains("trailer concept")

        val domainsMatched = listOf(hasSoftwareCue, hasWorld3dCue, hasVisualCue, hasCinemaCue).count { it }
        return domainsMatched >= 2
    }

    /**
     * Builds the coordinated plan using ONLY existing `CelestraPersonalityEngine` and
     * `CelestraLanguageEngine` — strictly preserving CELESTRA's single unified voice and regional idioms.
     */
    fun buildCoordinatedPlan(
        rawInput: String,
        userName: String,
        voiceSettings: VoiceSettingsState,
        recentHistory: List<Pair<String, String>> = emptyList()
    ): CoordinatedMultimodalPlan {
        val normSettings = voiceSettings.normalized()
        val approvedVoice = CelestraVoiceProfile.CELESTRA_UNIFIED
        val detectedLang = CelestraLanguageEngine.detectLanguageAndDialect(rawInput, normSettings)
        val directives = CelestraPersonalityEngine.buildUnifiedPersonalityDirectives(
            userInput = rawInput,
            userName = userName,
            settings = normSettings,
            recentHistory = recentHistory
        )

        val low = rawInput.lowercase(Locale.US)
        val domain = worldExtension.classifyCreationDomain(rawInput)
        val includeSoftware = low.contains("software") || low.contains("app") ||
            low.contains("code") || low.contains("website") || low.contains("dashboard") ||
            domain == WorldCreationDomain.SOFTWARE_PROJECT
        val includeWorld = low.contains("3d") || low.contains("world") ||
            low.contains("environment") || low.contains("city") || low.contains("space") ||
            low.contains("forest") || low.contains("ocean") ||
            domain == WorldCreationDomain.INTERACTIVE_ENVIRONMENT
        val includeVisual = low.contains("visual") || low.contains("concept art") ||
            low.contains("image") || low.contains("artwork") || low.contains("poster") ||
            low.contains("scene")
        val includeCinema = low.contains("cinematic") || low.contains("movie") ||
            low.contains("storyboard") || low.contains("film")

        val steps = buildList {
            add("1. Reasoning & ${detectedLang.resolvedForResponse.name} Brief (${approvedVoice.shortName})")
            if (includeWorld) add("2. Sync 3D Interactive Environment (World Model 5.0)")
            if (includeSoftware) add("3. Build & Verify Software Blueprint (V4 Sandbox)")
            if (includeVisual) add("4. Render Visual Concept Artwork")
            if (includeCinema) add("5. Audit Cinematic Storyboard Concept")
        }

        val cleanTitle = rawInput.trim()
            .replace(Regex("""^(?:create|build|design|make|develop)\s+(?:a|an|the)?\s*""", RegexOption.IGNORE_CASE), "")
            .take(54)
            .ifBlank { "CELESTRA Coordinated Project" }
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }

        return CoordinatedMultimodalPlan(
            projectTitle = cleanTitle,
            creationDomain = domain,
            includeSoftware = includeSoftware,
            includeWorld3D = includeWorld,
            includeVisualConcept = includeVisual,
            includeCinematicConcept = includeCinema,
            planSteps = steps,
            personalityDirectives = directives,
            activeVoice = approvedVoice,
            detectedLanguage = detectedLang
        )
    }

    /**
     * Executes independent tasks concurrently with priority ordering, resource-aware concurrency
     * semaphore, per-task timeouts, cancellation propagation, and module-isolated error recovery.
     */
    suspend fun <T> executeParallelBatch(
        tasks: List<SyncTaskSpec<T>>,
        flags: MultimodalSyncFlags = MultimodalSyncFlags(),
        isOffline: Boolean = false,
        onTaskUpdated: (SyncTaskSnapshot) -> Unit = {}
    ): SyncBatchResult<T> {
        val batchStart = System.currentTimeMillis()
        if (tasks.isEmpty()) {
            return SyncBatchResult(emptyList(), totalElapsedMs = 0L, concurrencyUsed = 1)
        }

        val sortedTasks = tasks.sortedBy { it.priority.weight }
        val concurrencyLimit = computeResourceBudget(flags = flags, isOffline = isOffline)
        val semaphore = Semaphore(concurrencyLimit)

        val outcomes: List<SyncTaskOutcome<T>> = coroutineScope {
            sortedTasks.map { spec ->
                async<SyncTaskOutcome<T>> {
                    if (spec.requiresOnline && isOffline) {
                        val skipped = SyncTaskSnapshot(
                            taskId = spec.taskId,
                            label = spec.label,
                            modality = spec.modality,
                            priority = spec.priority,
                            status = SyncTaskStatus.SKIPPED_OFFLINE,
                            detail = "Offline mode active"
                        )
                        diagnosticsLog.record(spec.modality.label, "INFO", "Skipped ${spec.label} while offline.")
                        onTaskUpdated(skipped)
                        return@async SyncTaskOutcome<T>(snapshot = skipped, value = null, safeError = "Offline")
                    }

                    semaphore.withPermit {
                        val taskStart = System.currentTimeMillis()
                        val runningSnap = SyncTaskSnapshot(
                            taskId = spec.taskId,
                            label = spec.label,
                            modality = spec.modality,
                            priority = spec.priority,
                            status = SyncTaskStatus.RUNNING
                        )
                        onTaskUpdated(runningSnap)

                        try {
                            val result = withTimeout(spec.timeoutMs.coerceAtLeast(250L)) {
                                spec.block()
                            }
                            val elapsed = (System.currentTimeMillis() - taskStart).coerceAtLeast(0L)
                            val doneSnap = runningSnap.copy(
                                status = SyncTaskStatus.COMPLETED,
                                durationMs = elapsed
                            )
                            onTaskUpdated(doneSnap)
                            SyncTaskOutcome<T>(snapshot = doneSnap, value = result)
                        } catch (ce: CancellationException) {
                            val elapsed = (System.currentTimeMillis() - taskStart).coerceAtLeast(0L)
                            val cancelledStatus = if (ce is kotlinx.coroutines.TimeoutCancellationException) {
                                SyncTaskStatus.TIMED_OUT
                            } else {
                                SyncTaskStatus.CANCELLED
                            }
                            if (cancelledStatus == SyncTaskStatus.CANCELLED) {
                                onTaskUpdated(runningSnap.copy(status = SyncTaskStatus.CANCELLED, durationMs = elapsed))
                                throw ce
                            }
                            diagnosticsLog.record(spec.modality.label, "WARN", "${spec.label} timed out after ${spec.timeoutMs}ms")
                            val timedOutSnap = runningSnap.copy(
                                status = SyncTaskStatus.TIMED_OUT,
                                durationMs = elapsed,
                                detail = "Timed out cleanly; remaining modules preserved."
                            )
                            onTaskUpdated(timedOutSnap)
                            SyncTaskOutcome<T>(snapshot = timedOutSnap, value = null, safeError = "Task timed out")
                        } catch (t: Throwable) {
                            val elapsed = (System.currentTimeMillis() - taskStart).coerceAtLeast(0L)
                            val report = CelestraErrorRecoveryEngine.classify(t, contextHint = spec.modality.id)
                            diagnosticsLog.record(spec.modality.label, "ERROR", t.message ?: report.userSafeMessage)
                            val failedSnap = runningSnap.copy(
                                status = SyncTaskStatus.FAILED,
                                durationMs = elapsed,
                                detail = report.userSafeMessage
                            )
                            onTaskUpdated(failedSnap)
                            SyncTaskOutcome<T>(
                                snapshot = failedSnap,
                                value = null,
                                safeError = report.userSafeMessage
                            )
                        }
                    }
                }
            }.awaitAll()
        }

        val totalElapsed = (System.currentTimeMillis() - batchStart).coerceAtLeast(0L)
        return SyncBatchResult(
            outcomes = outcomes,
            totalElapsedMs = totalElapsed,
            concurrencyUsed = concurrencyLimit
        )
    }

    fun recordSessionActivity(
        current: SharedMultimodalSessionContext,
        modality: SyncModality,
        summary: String,
        voiceSettings: VoiceSettingsState,
        languageSummary: String? = null,
        imageUri: String? = null,
        videoUri: String? = null,
        worldType: String? = null,
        artifact: SyncArtifactSummary? = null,
        diagnosticNotice: String? = null
    ): SharedMultimodalSessionContext {
        val approvedVoice = CelestraVoiceProfile.fromId(voiceSettings.profileId)
        val cleanSummary = CelestraErrorRecoveryEngine.sanitizeTechnicalText(summary).take(160)
        val nextTurns = if (cleanSummary.isNotBlank()) {
            (current.recentTurns + SyncTurnRecord(modality = modality, summary = cleanSummary)).takeLast(24)
        } else {
            current.recentTurns
        }
        val nextArtifacts = if (artifact != null) {
            (current.artifacts + artifact).takeLast(12)
        } else {
            current.artifacts
        }
        return current.copy(
            activeVoiceId = approvedVoice.id,
            activeLanguageSummary = languageSummary?.takeIf { it.isNotBlank() } ?: current.activeLanguageSummary,
            currentModalitiesActive = (current.currentModalitiesActive + modality),
            artifacts = nextArtifacts,
            lastImageUri = imageUri?.takeIf { it.isNotBlank() } ?: current.lastImageUri,
            lastVideoUri = videoUri?.takeIf { it.isNotBlank() } ?: current.lastVideoUri,
            activeWorldType = worldType?.takeIf { it.isNotBlank() } ?: current.activeWorldType,
            recentTurns = nextTurns,
            lastDiagnosticNotice = diagnosticNotice?.let { CelestraErrorRecoveryEngine.sanitizeTechnicalText(it) }
                ?: current.lastDiagnosticNotice,
            updatedAtMs = System.currentTimeMillis()
        )
    }
}
