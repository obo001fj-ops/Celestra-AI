package com.example.domain

enum class MediaType(val label: String) {
    IMAGE("Generate Image"),
    VIDEO("Generate Video"),
    MOVIE("Full Movie")
}

enum class MediaQuality(val label: String) {
    LOW("Fast (Nano Banana 2.1)"),
    MEDIUM("Balanced HD"),
    HIGH("Studio Pro (3-Pro-Image)")
}

enum class StudioTab(val label: String) {
    IMAGE("Image AI"),
    VIDEO("Video AI"),
    EDITOR("Video Editor"),
    MOVIE("Movie Director")
}

enum class MediaAspectRatio(
    val label: String,
    val videoWidth: Int,
    val videoHeight: Int,
    val imageWidth: Int,
    val imageHeight: Int
) {
    WIDESCREEN_16_9("16:9 Cinema", 896, 512, 1344, 768),
    VERTICAL_9_16("9:16 Reels", 512, 896, 768, 1344),
    SQUARE_1_1("1:1 Square", 704, 704, 1024, 1024)
}

enum class VideoFilterPreset(val label: String) {
    ORIGINAL("Original"),
    CINEMA_TEAL_ORANGE("Cinema Teal"),
    NOIR_BW("Noir B&W"),
    WARM_SUNSET("Warm Sunset"),
    VIVID_HDR("Vivid HDR"),
    VINTAGE_SEPIA("Vintage Film"),
    CYBER_NEON("Cyber Neon")
}

enum class CameraMotionStyle(val label: String) {
    ZOOM_IN("Slow Zoom In"),
    ZOOM_OUT("Wide Reveal Out"),
    PAN_LEFT("Pan Left"),
    PAN_RIGHT("Pan Right"),
    DRAMATIC_PUSH("Dramatic Push")
}

data class MovieSceneSpec(
    val sceneNumber: Int,
    val actTitle: String,
    val visualPrompt: String,
    val subtitleText: String,
    val durationSeconds: Int = 5,
    val cameraMotion: CameraMotionStyle = CameraMotionStyle.ZOOM_IN,
    val frameUri: String? = null
)

data class MovieProject(
    val id: String = java.util.UUID.randomUUID().toString(),
    val title: String,
    val genre: String,
    val characterBible: String,
    val styleLabel: String = "Cinematic 8K",
    val aspectRatio: MediaAspectRatio = MediaAspectRatio.WIDESCREEN_16_9,
    val filter: VideoFilterPreset = VideoFilterPreset.ORIGINAL,
    val includeLetterbox: Boolean = true,
    val includeTitleAndCredits: Boolean = true,
    val scenes: List<MovieSceneSpec> = emptyList(),
    val renderedMp4Uri: String? = null,
    val frameUris: List<String> = emptyList(),
    val totalDurationSeconds: Int = scenes.sumOf { it.durationSeconds }.coerceAtLeast(6)
)

data class VideoEditConfig(
    val sourceUri: String,
    val startSec: Float = 0f,
    val endSec: Float = 10f,
    val speedMultiplier: Float = 1.0f,
    val filter: VideoFilterPreset = VideoFilterPreset.ORIGINAL,
    val overlayText: String = "",
    val aspectRatio: MediaAspectRatio? = null,
    val rotationDegrees: Int = 0
)

data class VideoInspectionInfo(
    val uri: String,
    val durationSeconds: Float,
    val width: Int,
    val height: Int,
    val rotationDegrees: Int
)

data class GeneratedMediaItem(
    val id: String = java.util.UUID.randomUUID().toString(),
    val type: MediaType,
    val prompt: String,
    val revisedPrompt: String,
    val quality: MediaQuality,
    val mediaUri: String? = null,
    val base64Data: String? = null,
    val durationSeconds: Int = 8,
    val frameUris: List<String> = emptyList(),
    val timestamp: Long = System.currentTimeMillis(),
    val seed: Long = (100000L..999999L).random()
)

data class VideoGenerationProgress(
    val videoId: String,
    val status: String,
    val progress: Int,
    val downloadUrl: String? = null
)
