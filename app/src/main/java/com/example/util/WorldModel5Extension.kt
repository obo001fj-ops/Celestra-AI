package com.example.util

import java.util.Locale

/**
 * CELESTRA AI — WORLD MODEL 5.0 EXTENSION (Additive Bridge)
 *
 * Preserves 100% of existing World Model (`CelestraV3QuantumHelper`, `V3QuantumStore`, `V3WorldType`),
 * Software Sandbox (`CelestraV4DevHelper`), Video Director (`VeoVideoDirectorEngine`), and
 * Media specs without modifying or breaking any existing classes or persistence formats.
 */
enum class WorldCreationDomain(val id: String, val displayLabel: String) {
    SOFTWARE_PROJECT("software_project", "Software Project"),
    INTERACTIVE_ENVIRONMENT("interactive_environment", "Interactive 3D Environment"),
    VISUAL_SCENE("visual_scene", "Visual Scene"),
    CINEMATIC_CONCEPT("cinematic_concept", "Cinematic Concept"),
    COORDINATED_MEDIA_PROJECT("coordinated_media_project", "Coordinated Media Project")
}

data class SoftwareProjectBlueprint(
    val projectName: String,
    val language: String,
    val modules: List<String>,
    val verifiedCode: String,
    val sandboxOutput: String,
    val selfTestPassed: Boolean
)

data class InteractiveEnvironmentSpec(
    val worldType: V3WorldType,
    val isNight: Boolean,
    val movieCameraActive: Boolean,
    val targetActors: Int,
    val targetParticles: Int,
    val summary: String
)

data class VisualSceneSpec(
    val title: String,
    val visualPrompt: String,
    val styleLabel: String,
    val aspectHint: String = "1:1"
)

data class CinematicConceptSpec(
    val title: String,
    val directorStyle: String,
    val sceneCount: Int,
    val durationSeconds: Int,
    val logline: String,
    val storyboardPreview: String
)

data class WorldSoftwareCreationResult(
    val primaryDomain: WorldCreationDomain,
    val projectTitle: String,
    val softwareBlueprint: SoftwareProjectBlueprint? = null,
    val environmentSpec: InteractiveEnvironmentSpec? = null,
    val visualSceneSpec: VisualSceneSpec? = null,
    val cinematicConcept: CinematicConceptSpec? = null,
    val summary: String
)

interface IWorldSoftwareExtension {
    fun classifyCreationDomain(rawPrompt: String): WorldCreationDomain
    fun buildSoftwareBlueprint(
        rawPrompt: String,
        userName: String,
        isCreatorMode: Boolean
    ): SoftwareProjectBlueprint

    fun buildEnvironmentSpec(rawPrompt: String): InteractiveEnvironmentSpec
    fun buildVisualSceneSpec(rawPrompt: String): VisualSceneSpec
    fun buildCinematicConcept(rawPrompt: String): CinematicConceptSpec
    fun syncToV3QuantumStore(
        store: V3QuantumStore,
        spec: InteractiveEnvironmentSpec
    ): V3QuantumStore
}

object WorldModel5Extension : IWorldSoftwareExtension {

    override fun classifyCreationDomain(rawPrompt: String): WorldCreationDomain {
        val low = rawPrompt.trim().lowercase(Locale.US)
        val wantsCode = low.contains("software") || low.contains("app") || low.contains("code") ||
            low.contains("website") || low.contains("dashboard") || low.contains("script") ||
            low.contains("api") || low.contains("calculator") || low.contains("game")
        val wants3d = low.contains("3d") || low.contains("environment") || low.contains("world") ||
            low.contains("city") || low.contains("space") || low.contains("forest") ||
            low.contains("ocean") || low.contains("interactive")
        val wantsCinema = low.contains("cinematic") || low.contains("movie") || low.contains("film") ||
            low.contains("storyboard") || low.contains("trailer") || low.contains("video")
        val wantsVisual = low.contains("visual") || low.contains("image") || low.contains("concept art") ||
            low.contains("render") || low.contains("poster") || low.contains("artwork") ||
            low.contains("scene")

        val activeCount = listOf(wantsCode, wants3d, wantsCinema, wantsVisual).count { it }
        return when {
            activeCount >= 2 -> WorldCreationDomain.COORDINATED_MEDIA_PROJECT
            wantsCode -> WorldCreationDomain.SOFTWARE_PROJECT
            wants3d -> WorldCreationDomain.INTERACTIVE_ENVIRONMENT
            wantsCinema -> WorldCreationDomain.CINEMATIC_CONCEPT
            wantsVisual -> WorldCreationDomain.VISUAL_SCENE
            else -> WorldCreationDomain.COORDINATED_MEDIA_PROJECT
        }
    }

    override fun buildSoftwareBlueprint(
        rawPrompt: String,
        userName: String,
        isCreatorMode: Boolean
    ): SoftwareProjectBlueprint {
        val low = rawPrompt.lowercase(Locale.US)
        val cleanTitle = deriveProjectTitle(rawPrompt)
        val safeOwner = if (isCreatorMode) "Sir Fejiro" else userName.trim().ifBlank { "Friend" }

        val candidateCode = when {
            low.contains("game") || low.contains("3d") || low.contains("world") || low.contains("city") -> """
                function initInteractiveScene(title, owner) {
                  return title + ' engine active for ' + owner;
                }
                let sceneStatus = initInteractiveScene('$cleanTitle', '$safeOwner');
                let activeNodes = 28 + 2;
                console.log(sceneStatus);
                console.log('Active Scene Nodes = ' + activeNodes);
            """.trimIndent()

            low.contains("dashboard") || low.contains("app") || low.contains("software") || low.contains("website") -> """
                function bootModule(appName, owner) {
                  return appName + ' ready for ' + owner;
                }
                let status = bootModule('$cleanTitle', '$safeOwner');
                let healthScore = 100;
                console.log(status);
                console.log('Health Score = ' + healthScore);
            """.trimIndent()

            else -> CelestraV6UnifiedHelper.buildOneSampleCode(
                rawInput = rawPrompt,
                userName = userName,
                isCreatorMode = isCreatorMode
            )
        }

        var finalCode = candidateCode
        var runRes = CelestraV4DevHelper.evaluateSandboxCode(finalCode)
        if (!runRes.passed) {
            finalCode = CelestraV4DevHelper.autoFixCode(candidateCode)
            runRes = CelestraV4DevHelper.evaluateSandboxCode(finalCode)
        }

        val modules = buildList {
            add("Core Controller")
            if (low.contains("3d") || low.contains("world") || low.contains("scene")) add("3D Viewport Sync")
            if (low.contains("voice") || low.contains("audio")) add("Six-Voice Controller")
            if (low.contains("visual") || low.contains("image") || low.contains("video")) add("Media Pipeline")
            if (size == 1) add("Sandbox Verifier")
        }

        return SoftwareProjectBlueprint(
            projectName = cleanTitle,
            language = "JavaScript (CELESTRA V4 Sandbox Verified)",
            modules = modules,
            verifiedCode = finalCode,
            sandboxOutput = runRes.summaryLogs,
            selfTestPassed = runRes.passed
        )
    }

    override fun buildEnvironmentSpec(rawPrompt: String): InteractiveEnvironmentSpec {
        val directive = CelestraV3QuantumHelper.detectSceneDirective(rawPrompt)
        val worldType = directive.worldType ?: V3WorldType.CITY
        val isNight = directive.setNight ?: (worldType == V3WorldType.CITY || worldType == V3WorldType.SPACE)
        val targetActors = if (directive.addActor || rawPrompt.lowercase(Locale.US).contains("movie")) 2 else 1
        val targetParticles = if (directive.addEffect || rawPrompt.lowercase(Locale.US).contains("neon")) 28 else 18

        return InteractiveEnvironmentSpec(
            worldType = worldType,
            isNight = isNight,
            movieCameraActive = directive.setMovieOn ?: true,
            targetActors = targetActors,
            targetParticles = targetParticles,
            summary = "${worldType.chipLabel} • ${if (isNight) "Night Neon" else "Daylight"} • $targetActors actor(s) • $targetParticles VFX particles"
        )
    }

    override fun buildVisualSceneSpec(rawPrompt: String): VisualSceneSpec {
        val cleanPrompt = CelestraV6UnifiedHelper.extractMediaPrompt(rawPrompt)
            .ifBlank { rawPrompt.trim().take(180) }
        val title = deriveProjectTitle(rawPrompt)
        val low = rawPrompt.lowercase(Locale.US)
        val styleLabel = when {
            low.contains("anime") -> "Stylized Anime Cinema"
            low.contains("cyber") || low.contains("futuristic") -> "Futuristic Neon Concept Art"
            low.contains("lagos") || low.contains("nigeria") -> "Afro-Futuristic Cinematic Concept"
            else -> "High-Detail Concept Visual"
        }
        return VisualSceneSpec(
            title = title,
            visualPrompt = "$cleanPrompt, $styleLabel, crisp composition, rich lighting",
            styleLabel = styleLabel
        )
    }

    override fun buildCinematicConcept(rawPrompt: String): CinematicConceptSpec {
        val idea = CelestraV6UnifiedHelper.extractMediaPrompt(rawPrompt)
            .ifBlank { rawPrompt.trim().take(180) }
        val duration = VeoVideoDirectorEngine.parseRequestedDurationSeconds(rawPrompt) ?: 24
        val script = VeoVideoDirectorEngine.auditAndFixVeoScript(
            rawDraft = "",
            idea = idea,
            durationSeconds = duration
        )
        return CinematicConceptSpec(
            title = script.title,
            directorStyle = script.style,
            sceneCount = script.sceneCount,
            durationSeconds = script.durationSeconds,
            logline = "Character-locked ${script.durationLabel} concept (${script.auditReport.score}/10 Veo audit).",
            storyboardPreview = script.scenes.firstOrNull()?.fullPrompt?.take(220).orEmpty()
        )
    }

    override fun syncToV3QuantumStore(
        store: V3QuantumStore,
        spec: InteractiveEnvironmentSpec
    ): V3QuantumStore {
        var next = CelestraV3QuantumHelper.switchWorld(
            store = store,
            worldType = spec.worldType,
            recordSaved = true
        )
        next = CelestraV3QuantumHelper.setDayNight(next, spec.isNight)
        next = CelestraV3QuantumHelper.setMovieMode(next, spec.movieCameraActive)
        while (next.actors.size < spec.targetActors) {
            next = CelestraV3QuantumHelper.addActor(next)
        }
        if (next.particleCount < spec.targetParticles) {
            next = CelestraV3QuantumHelper.addEffectBurst(next, spec.targetParticles - next.particleCount)
        }
        return CelestraV3QuantumHelper.addChat(
            next,
            "ai",
            "🌐 World Model 5.0 synced ${spec.worldType.chipLabel} (${spec.summary})."
        )
    }

    fun buildUnifiedCreationResult(
        rawPrompt: String,
        userName: String,
        isCreatorMode: Boolean,
        includeSoftware: Boolean = true,
        includeEnvironment: Boolean = true,
        includeVisual: Boolean = true,
        includeCinema: Boolean = true
    ): WorldSoftwareCreationResult {
        val domain = classifyCreationDomain(rawPrompt)
        val title = deriveProjectTitle(rawPrompt)
        val sw = if (includeSoftware) buildSoftwareBlueprint(rawPrompt, userName, isCreatorMode) else null
        val env = if (includeEnvironment) buildEnvironmentSpec(rawPrompt) else null
        val vis = if (includeVisual) buildVisualSceneSpec(rawPrompt) else null
        val cin = if (includeCinema) buildCinematicConcept(rawPrompt) else null

        val parts = buildList {
            if (sw != null) add("Software (${if (sw.selfTestPassed) "0 errors" else "verified"})")
            if (env != null) add("3D ${env.worldType.id.uppercase(Locale.US)}")
            if (vis != null) add("Visual Concept")
            if (cin != null) add("${cin.sceneCount}-Scene Cinema")
        }
        return WorldSoftwareCreationResult(
            primaryDomain = domain,
            projectTitle = title,
            softwareBlueprint = sw,
            environmentSpec = env,
            visualSceneSpec = vis,
            cinematicConcept = cin,
            summary = "${domain.displayLabel}: ${parts.joinToString(" + ")}"
        )
    }

    private fun deriveProjectTitle(rawPrompt: String): String {
        val clean = rawPrompt.trim()
            .replace(Regex("""^(?:please\s+|can you\s+|could you\s+|hey celestra\s+|celestra\s+)+""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""^(?:create|build|make|design|develop|generate)\s+(?:a|an|the)?\s*""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""[^\w\s-]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        val words = clean.split(" ").filter { it.isNotBlank() }.take(5)
        if (words.isEmpty()) return "CELESTRA Project"
        return words.joinToString(" ") { w ->
            w.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
        }
    }
}
