package com.example.cavi

import java.util.UUID

enum class CaviVisualMode(val label: String, val description: String) {
    INSTANT_VISION("Instant Vision", "Fast real-time object recognition and OCR"),
    DEEP_VISION("Deep Vision", "Detailed scene analysis and object relationships"),
    CONTINUOUS_VISION("Continuous Vision", "Ongoing environmental tracking and anomaly detection"),
    SPATIAL_MODE("Spatial Mode", "Advanced environmental boundaries and spatial positioning"),
    VISUAL_TWIN_MODE("Visual Twin", "Interactive 3D/digital environment reconstruction"),
    DEEP_ANALYSIS_MODE("Deep Analysis", "Multi-image visual reasoning, defect & comparison analysis"),
    TEACH_ME_VISUAL("Teach Me Visual", "Interactive step-by-step visual learning and diagrams"),
    CREATIVE_STUDIO("Creative Studio", "Multimodal image, video & diagram generation"),
    VISUAL_MEMORY("Visual Memory", "Natural language retrieval of saved visual insights")
}

enum class CaviPerformanceMode(val label: String) {
    HIGH_PERFORMANCE("High Performance"),
    BALANCED("Balanced"),
    LOW_DATA("Low Data (Nigeria Optimized)"),
    BATTERY_SAVER("Battery Saver"),
    OFFLINE_ASSISTANCE("Offline Assistance")
}

data class OmnivisionObject(
    val id: String = UUID.randomUUID().toString(),
    val label: String,
    val category: String,
    val confidence: Float,
    val spatialRelationship: String = "",
    val attributes: List<String> = emptyList()
)

data class SceneUnderstandingReport(
    val sceneSummary: String,
    val objects: List<OmnivisionObject>,
    val spatialLayout: String,
    val detectedAnomalies: List<String>,
    val timestampMs: Long = System.currentTimeMillis()
)

data class SpatialPosition3D(
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f
)

data class VisualTwinObjectNode(
    val nodeId: String = UUID.randomUUID().toString(),
    val objectName: String,
    val category: String,
    val position3d: SpatialPosition3D = SpatialPosition3D(),
    val isEstimatedByAi: Boolean = false,
    val lastObservedIso: String
)

data class VisualTwinEnvironment(
    val environmentId: String = UUID.randomUUID().toString(),
    val environmentName: String,
    val nodes: List<VisualTwinObjectNode> = emptyList(),
    val lastUpdatedIso: String,
    val disclaimer: String = "Distinguishes actual observations from estimated details."
)

data class VisualMemoryEntry(
    val memoryId: String = UUID.randomUUID().toString(),
    val title: String,
    val description: String,
    val imageReference: String?,
    val userLabel: String,
    val createdIso: String,
    val locationContext: String? = null
)

data class TeachingStep(
    val stepIndex: Int,
    val title: String,
    val explanation: String,
    val keyHighlight: String
)

data class TeachMeVisualLesson(
    val topic: String,
    val steps: List<TeachingStep>,
    val summary: String
)

data class CaviGenerationRequest(
    val prompt: String,
    val category: String = "image", // image or video
    val width: Int = 1024,
    val height: Int = 1024,
    val durationSeconds: Int = 5
)

data class CaviGenerationResult(
    val success: Boolean,
    val mediaUri: String?,
    val modelName: String,
    val message: String
)

data class CaviState(
    val activeMode: CaviVisualMode = CaviVisualMode.DEEP_VISION,
    val performanceMode: CaviPerformanceMode = CaviPerformanceMode.BALANCED,
    val lastSceneReport: SceneUnderstandingReport? = null,
    val visualTwin: VisualTwinEnvironment = VisualTwinEnvironment(environmentName = "Room / Office Twin", lastUpdatedIso = "2026-12-02"),
    val visualMemories: List<VisualMemoryEntry> = emptyList(),
    val activeLesson: TeachMeVisualLesson? = null,
    val isProcessing: Boolean = false,
    val statusBanner: String = "CAVI 3.0 Omnivision Engine Ready."
)
