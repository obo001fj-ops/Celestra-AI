package com.example.data.api

import android.util.Log
import com.example.domain.CameraMotionStyle
import com.example.domain.MediaAspectRatio
import com.example.domain.MovieProject
import com.example.domain.MovieSceneSpec
import com.example.domain.VideoEditConfig
import com.example.domain.VideoFilterPreset
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "MovieDirectorClient"

/**
 * AI Cinematographer, Screenwriter & Video Edit Planner powered by Gemini 3.8 Flash
 * with strict structured JSON Schema output.
 */
class MovieDirectorClient {

    private val screenplaySchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short punchy cinematic movie title"),
            "genre" to Schema.string(description = "Movie genre such as Sci-Fi Action, Adventure, Drama, Animation"),
            "characterBible" to Schema.string(description = "Consistent visual appearance of main characters, wardrobe, and world setting so every scene matches"),
            "scenes" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "actTitle" to Schema.string(description = "Act name such as Act I: Setup, Act II: Turning Point, Act III: Climax"),
                        "visualPrompt" to Schema.string(description = "Rich cinematic visual shot description referencing the character bible, lighting, environment, and action"),
                        "subtitleText" to Schema.string(description = "Short dramatic narration or dialogue line under 16 words"),
                        "cameraMotion" to Schema.enumeration(
                            values = listOf("ZOOM_IN", "ZOOM_OUT", "PAN_LEFT", "PAN_RIGHT", "DRAMATIC_PUSH"),
                            description = "Camera movement style for this shot"
                        ),
                        "durationSeconds" to Schema.integer(description = "Shot duration in seconds between 4 and 7")
                    )
                ),
                description = "Ordered list of cohesive movie scenes telling a complete story from beginning to ending"
            )
        )
    )

    private val editCommandSchema = Schema.obj(
        properties = mapOf(
            "startSec" to Schema.double(description = "Trim start timestamp in seconds (>= 0)"),
            "endSec" to Schema.double(description = "Trim end timestamp in seconds"),
            "speedMultiplier" to Schema.double(description = "Playback speed multiplier: 0.5, 1.0, 1.5, or 2.0"),
            "filter" to Schema.enumeration(
                values = VideoFilterPreset.entries.map { it.name },
                description = "Color grade filter preset"
            ),
            "overlayText" to Schema.string(description = "Title or caption text to burn onto the video, or empty string if none"),
            "rotationDegrees" to Schema.integer(description = "Rotation degrees: 0, 90, 180, or 270"),
            "aspectRatio" to Schema.enumeration(
                values = listOf("ORIGINAL", "WIDESCREEN_16_9", "VERTICAL_9_16", "SQUARE_1_1"),
                description = "Target framing aspect ratio"
            )
        )
    )

    private val directorModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FirebaseGeminiBrain.DEFAULT_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = screenplaySchema
                temperature = 0.8f
            }
        )
    }

    private val editPlannerModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FirebaseGeminiBrain.DEFAULT_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = editCommandSchema
                temperature = 0.2f
            }
        )
    }

    suspend fun createMoviePlan(
        userInstructions: String,
        sceneCount: Int = 8,
        styleLabel: String = "Cinematic 8K",
        aspectRatio: MediaAspectRatio = MediaAspectRatio.WIDESCREEN_16_9,
        filter: VideoFilterPreset = VideoFilterPreset.ORIGINAL,
        includeLetterbox: Boolean = true
    ): MovieProject {
        val safeSceneCount = sceneCount.coerceIn(4, 14)
        val prompt = """
You are an award-winning film director and screenwriter.
Turn the user's movie instructions into a cohesive $safeSceneCount-scene movie script with strong visual continuity across every single shot.
User Instructions: "$userInstructions"
Visual Style: "$styleLabel"
Requirements:
- Write a strong beginning, rising tension, climax, and satisfying resolution matching the user's instructions.
- Keep the characterBible detailed (exact appearance, clothing, colors, environment) and weave those details into every scene's visualPrompt so characters and world stay consistent.
- Keep each subtitleText short, punchy, and cinematic (under 15 words).
- Output exactly $safeSceneCount scenes.
""".trimIndent()

        try {
            val response = withTimeout(45_000L) {
                directorModel.generateContent(prompt)
            }
            val rawJson = response.text?.trim().orEmpty()
            if (rawJson.isNotBlank()) {
                val root = JSONObject(rawJson)
                val title = root.optString("title", "CELESTRA Feature").ifBlank { "CELESTRA Feature" }
                val genre = root.optString("genre", "Sci-Fi Adventure").ifBlank { "Cinema" }
                val bible = root.optString("characterBible", styleLabel)
                val arr = root.optJSONArray("scenes")
                if (arr != null && arr.length() > 0) {
                    val scenes = mutableListOf<MovieSceneSpec>()
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        val motionName = obj.optString("cameraMotion", "ZOOM_IN")
                        val motion = CameraMotionStyle.entries.firstOrNull { it.name == motionName }
                            ?: CameraMotionStyle.entries[i % CameraMotionStyle.entries.size]
                        val dur = obj.optInt("durationSeconds", 5).coerceIn(4, 7)
                        scenes.add(
                            MovieSceneSpec(
                                sceneNumber = i + 1,
                                actTitle = obj.optString("actTitle", "Scene ${i + 1}").ifBlank { "Scene ${i + 1}" },
                                visualPrompt = obj.optString("visualPrompt", userInstructions).ifBlank { userInstructions },
                                subtitleText = obj.optString("subtitleText", "").trim(),
                                durationSeconds = dur,
                                cameraMotion = motion
                            )
                        )
                    }
                    if (scenes.isNotEmpty()) {
                        return MovieProject(
                            title = title,
                            genre = genre,
                            characterBible = bible,
                            styleLabel = styleLabel,
                            aspectRatio = aspectRatio,
                            filter = filter,
                            includeLetterbox = includeLetterbox,
                            includeTitleAndCredits = true,
                            scenes = scenes,
                            totalDurationSeconds = scenes.sumOf { it.durationSeconds }
                        )
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Director AI screenplay fallback used: ${e.message}")
        }

        return buildStructuredFallbackMovie(
            userInstructions = userInstructions,
            sceneCount = safeSceneCount,
            styleLabel = styleLabel,
            aspectRatio = aspectRatio,
            filter = filter,
            includeLetterbox = includeLetterbox
        )
    }

    suspend fun createShortVideoScenes(
        prompt: String,
        styleLabel: String,
        targetSeconds: Int
    ): List<MovieSceneSpec> {
        val count = when {
            targetSeconds >= 16 -> 5
            targetSeconds >= 10 -> 4
            else -> 3
        }
        val project = createMoviePlan(
            userInstructions = prompt,
            sceneCount = count,
            styleLabel = styleLabel
        )
        val perSceneDur = (targetSeconds / project.scenes.size.coerceAtLeast(1)).coerceIn(2, 6)
        return project.scenes.map { it.copy(durationSeconds = perSceneDur) }
    }

    suspend fun parseNaturalVideoEdit(
        instruction: String,
        currentConfig: VideoEditConfig,
        totalDurationSec: Float
    ): VideoEditConfig {
        val safeTotal = totalDurationSec.coerceAtLeast(1f)
        val plannerPrompt = """
Convert the user's video editing request into exact structured parameters.
Video duration: ${"%.1f".format(safeTotal)} seconds.
Current config: start=${currentConfig.startSec}s, end=${currentConfig.endSec}s, speed=${currentConfig.speedMultiplier}x, filter=${currentConfig.filter.name}, overlay="${currentConfig.overlayText}", rotation=${currentConfig.rotationDegrees}.
User edit instruction: "$instruction"
Preserve existing fields that the user did not ask to change. Keep startSec >= 0 and endSec <= $safeTotal with endSec > startSec.
""".trimIndent()

        try {
            val response = withTimeout(25_000L) {
                editPlannerModel.generateContent(plannerPrompt)
            }
            val rawJson = response.text?.trim().orEmpty()
            if (rawJson.isNotBlank()) {
                val json = JSONObject(rawJson)
                val start = json.optDouble("startSec", currentConfig.startSec.toDouble())
                    .toFloat().coerceIn(0f, (safeTotal - 0.5f).coerceAtLeast(0f))
                val end = json.optDouble("endSec", currentConfig.endSec.toDouble())
                    .toFloat().coerceIn((start + 0.5f).coerceAtMost(safeTotal), safeTotal)
                val rawSpeed = json.optDouble("speedMultiplier", currentConfig.speedMultiplier.toDouble()).toFloat()
                val speed = listOf(0.5f, 1.0f, 1.5f, 2.0f).minByOrNull { kotlin.math.abs(it - rawSpeed) } ?: 1.0f
                val filterName = json.optString("filter", currentConfig.filter.name)
                val filter = VideoFilterPreset.entries.firstOrNull { it.name == filterName } ?: currentConfig.filter
                val overlay = json.optString("overlayText", currentConfig.overlayText)
                val rot = json.optInt("rotationDegrees", currentConfig.rotationDegrees)
                    .let { if (it in setOf(0, 90, 180, 270)) it else currentConfig.rotationDegrees }
                val ratioName = json.optString("aspectRatio", "ORIGINAL")
                val ratio = when (ratioName) {
                    "WIDESCREEN_16_9" -> MediaAspectRatio.WIDESCREEN_16_9
                    "VERTICAL_9_16" -> MediaAspectRatio.VERTICAL_9_16
                    "SQUARE_1_1" -> MediaAspectRatio.SQUARE_1_1
                    else -> currentConfig.aspectRatio
                }
                return currentConfig.copy(
                    startSec = start,
                    endSec = end,
                    speedMultiplier = speed,
                    filter = filter,
                    overlayText = overlay,
                    rotationDegrees = rot,
                    aspectRatio = ratio
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "AI video edit parser fallback: ${e.message}")
        }

        return applyHeuristicEditFallback(instruction, currentConfig, safeTotal)
    }

    private fun applyHeuristicEditFallback(
        instruction: String,
        current: VideoEditConfig,
        totalSec: Float
    ): VideoEditConfig {
        val lower = instruction.lowercase()
        val filter = when {
            lower.contains("black and white") || lower.contains("b&w") || lower.contains("noir") -> VideoFilterPreset.NOIR_BW
            lower.contains("sepia") || lower.contains("vintage") || lower.contains("retro") -> VideoFilterPreset.VINTAGE_SEPIA
            lower.contains("teal") || lower.contains("cinematic") -> VideoFilterPreset.CINEMA_TEAL_ORANGE
            lower.contains("sunset") || lower.contains("warm") || lower.contains("golden") -> VideoFilterPreset.WARM_SUNSET
            lower.contains("cyber") || lower.contains("neon") -> VideoFilterPreset.CYBER_NEON
            lower.contains("hdr") || lower.contains("vivid") -> VideoFilterPreset.VIVID_HDR
            else -> current.filter
        }
        val speed = when {
            lower.contains("slow") || lower.contains("0.5") -> 0.5f
            lower.contains("2x") || lower.contains("double speed") || lower.contains("timelapse") -> 2.0f
            lower.contains("1.5") || lower.contains("fast") -> 1.5f
            lower.contains("normal speed") || lower.contains("1x") -> 1.0f
            else -> current.speedMultiplier
        }
        val trimMatch = Regex("""(\d+(?:\.\d+)?)\s*(?:s|sec|seconds)?\s*(?:to|-)\s*(\d+(?:\.\d+)?)""").find(lower)
        val start = trimMatch?.groupValues?.get(1)?.toFloatOrNull()?.coerceIn(0f, totalSec - 0.5f) ?: current.startSec
        val end = trimMatch?.groupValues?.get(2)?.toFloatOrNull()?.coerceIn(start + 0.5f, totalSec) ?: current.endSec
        val quoteMatch = Regex("""['"]([^'"]{2,48})['"]""").find(instruction)
        val overlay = quoteMatch?.groupValues?.get(1) ?: current.overlayText
        val ratio = when {
            lower.contains("9:16") || lower.contains("vertical") || lower.contains("reel") || lower.contains("tiktok") -> MediaAspectRatio.VERTICAL_9_16
            lower.contains("16:9") || lower.contains("wide") || lower.contains("landscape") -> MediaAspectRatio.WIDESCREEN_16_9
            lower.contains("1:1") || lower.contains("square") -> MediaAspectRatio.SQUARE_1_1
            else -> current.aspectRatio
        }
        return current.copy(
            startSec = start,
            endSec = end,
            speedMultiplier = speed,
            filter = filter,
            overlayText = overlay,
            aspectRatio = ratio
        )
    }

    private fun buildStructuredFallbackMovie(
        userInstructions: String,
        sceneCount: Int,
        styleLabel: String,
        aspectRatio: MediaAspectRatio,
        filter: VideoFilterPreset,
        includeLetterbox: Boolean
    ): MovieProject {
        val cleanIdea = userInstructions.trim().ifBlank { "A cinematic journey through tomorrow" }
        val actTemplates = listOf(
            "Act I: Opening World" to "Wide establishing cinematic shot introducing the world of $cleanIdea, dramatic atmospheric lighting, $styleLabel",
            "Act I: The Call" to "Medium shot of hero stepping forward amidst rising energy: $cleanIdea, expressive lighting, $styleLabel",
            "Act II: First Challenge" to "Dynamic tracking shot in intense motion during adventure: $cleanIdea, rich depth of field, $styleLabel",
            "Act II: Turning Point" to "Close-up dramatic confrontation with glowing highlights: $cleanIdea, emotional tension, $styleLabel",
            "Act II: Gathering Strength" to "Sweeping panoramic shot building toward the climax: $cleanIdea, volumetric mist, $styleLabel",
            "Act III: Peak Climax" to "Explosive peak cinematic action frame: $cleanIdea, epic scale, lens flare, $styleLabel",
            "Act III: Resolution" to "Warm golden-hour hero triumph portrait: $cleanIdea, serene awe, $styleLabel",
            "Act III: Closing Vista" to "Pull-back epic horizon finale shot: $cleanIdea, unforgettable cinema ending, $styleLabel"
        )
        val scenes = (0 until sceneCount).map { idx ->
            val tpl = actTemplates[idx % actTemplates.size]
            val progressPct = idx + 1
            MovieSceneSpec(
                sceneNumber = progressPct,
                actTitle = tpl.first,
                visualPrompt = tpl.second,
                subtitleText = when (idx) {
                    0 -> "Every great legend begins with a single spark."
                    sceneCount - 1 -> "And the horizon was never the same again."
                    else -> "Scene $progressPct — The story unfolds."
                },
                durationSeconds = 5,
                cameraMotion = CameraMotionStyle.entries[idx % CameraMotionStyle.entries.size]
            )
        }
        return MovieProject(
            title = cleanIdea.take(36).uppercase(),
            genre = "Cinema Feature",
            characterBible = "$cleanIdea • $styleLabel visual continuity",
            styleLabel = styleLabel,
            aspectRatio = aspectRatio,
            filter = filter,
            includeLetterbox = includeLetterbox,
            includeTitleAndCredits = true,
            scenes = scenes,
            totalDurationSeconds = scenes.sumOf { it.durationSeconds }
        )
    }
}
