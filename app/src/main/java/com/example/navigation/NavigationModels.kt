package com.example.navigation

data class NavLatLng(
    val lat: Double,
    val lng: Double
)

enum class GpsSignalQuality(val label: String) {
    EXCELLENT("Excellent (≤10m)"),
    GOOD("Good (≤25m)"),
    FAIR("Fair (≤50m)"),
    POOR("Weak (>50m)"),
    LOST("Signal Lost"),
    UNAVAILABLE("Unavailable")
}

data class GpsTelemetry(
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val hasValidFix: Boolean = false,
    val accuracyMeters: Float = 999f,
    val speedMps: Float = 0f,
    val bearingDeg: Float? = null,
    val compassHeadingDeg: Float = 0f,
    val currentRoad: String = "",
    val currentLocality: String = "",
    val timestampMs: Long = 0L,
    val signalQuality: GpsSignalQuality = GpsSignalQuality.UNAVAILABLE,
    val providerSource: String = "Fused Location Provider",
    val isLocationServiceEnabled: Boolean = false,
    val isPermissionGranted: Boolean = false,
    val isStale: Boolean = true
) {
    val speedKmh: Float get() = (speedMps * 3.6f).coerceAtLeast(0f)
    val effectiveHeadingDeg: Float
        get() = if (speedMps >= 1.2f && bearingDeg != null) bearingDeg else compassHeadingDeg
}

enum class NavigationIntentType {
    NAVIGATE_TO,
    MULTI_STOP_JOURNEY,
    FIND_NEARBY_ON_ROUTE,
    ALTERNATIVE_ROUTE,
    REPEAT_PREVIOUS_PLACE,
    SAVE_FAVORITE,
    TRAVEL_QUESTION,
    OPEN_NAVIGATION_UI,
    STOP_NAVIGATION,
    PAUSE_NAVIGATION,
    RESUME_NAVIGATION
}

data class ParsedDestinationIntent(
    val intentType: NavigationIntentType,
    val rawQuery: String,
    val businessName: String? = null,
    val nearbyLandmark: String? = null,
    val areaOrCity: String? = null,
    val stops: List<String> = emptyList(),
    val nearbyCategory: String? = null,
    val explicitSavedPlaceLabel: String? = null,
    val confidenceNote: String = ""
)

data class ResolvedPlaceCandidate(
    val placeId: String,
    val name: String,
    val address: String,
    val lat: Double,
    val lng: Double,
    val types: List<String> = emptyList(),
    val sourceLabel: String = "Google Places",
    val distanceMetersFromUser: Double? = null,
    val rating: Double? = null,
    val openNow: Boolean? = null,
    val isVerifiedGooglePlaces: Boolean = true
)

data class NavWaypoint(
    val id: String,
    val label: String,
    val address: String,
    val lat: Double,
    val lng: Double,
    val placeId: String? = null,
    val isCompleted: Boolean = false,
    val verifiedFromPlaces: Boolean = false
)

data class RouteStep(
    val index: Int,
    val instruction: String,
    val roadName: String = "",
    val maneuver: String = "STRAIGHT",
    val distanceMeters: Double = 0.0,
    val durationSeconds: Long = 0L,
    val startLat: Double = 0.0,
    val startLng: Double = 0.0,
    val endLat: Double = 0.0,
    val endLng: Double = 0.0,
    val polylinePoints: List<NavLatLng> = emptyList()
)

data class NavigationRoute(
    val routeId: String,
    val summary: String,
    val distanceMeters: Double,
    val durationSeconds: Long,
    val durationInTrafficSeconds: Long? = null,
    val trafficDelaySeconds: Long = 0L,
    val trafficSummary: String = "Traffic estimate unavailable",
    val polylinePoints: List<NavLatLng>,
    val steps: List<RouteStep>,
    val sourceLabel: String = "Google Routes API",
    val isTrafficEstimated: Boolean = false
) {
    val effectiveDurationSeconds: Long
        get() = durationInTrafficSeconds ?: durationSeconds
}

enum class NavigationPhase(val label: String) {
    IDLE("Ready"),
    RESOLVING("Searching Destination"),
    DISAMBIGUATING("Choose Matching Location"),
    PREVIEWING("Route Preview"),
    NAVIGATING("Active Navigation"),
    PAUSED("Navigation Paused"),
    OFF_ROUTE_REROUTING("Off-Route • Recalculating"),
    AWAITING_NEXT_STOP("Reached Stop • Ready for Next"),
    ARRIVED("Arrived"),
    ERROR("Attention Needed")
}

enum class NavViewMode(val label: String) {
    MAP("Map Mode"),
    LIVE_CAMERA("Live Camera Mode"),
    STREET_VIEW("Street View Mode")
}

data class StreetViewMetadataInfo(
    val available: Boolean = false,
    val panoId: String? = null,
    val captureDate: String? = null,
    val imageUrl: String? = null,
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val statusMessage: String = "Street View not checked yet.",
    val isHistoricalImagery: Boolean = true
)

data class SavedNavPlace(
    val id: String,
    val label: String,
    val name: String,
    val address: String,
    val lat: Double,
    val lng: Double,
    val placeId: String? = null,
    val category: String = "favorite",
    val visitCount: Int = 1,
    val lastVisitedMs: Long = 0L
)

data class TripHistoryEntry(
    val id: String,
    val destinationName: String,
    val stopNames: List<String> = emptyList(),
    val startedAtMs: Long,
    val endedAtMs: Long,
    val totalDistanceMeters: Double = 0.0,
    val routeSummary: String = "",
    val completed: Boolean = false
)

data class LocationShareSession(
    val active: Boolean = false,
    val recipientLabel: String = "",
    val startedAtMs: Long = 0L,
    val expiresAtMs: Long = 0L,
    val shareSummaryText: String = "",
    val revokedByUser: Boolean = false
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean =
        active && expiresAtMs > 0L && nowMs >= expiresAtMs
}

enum class NavServiceState {
    OPERATIONAL,
    DEGRADED_FALLBACK,
    REQUIRES_API_KEY_OR_BILLING,
    PERMISSION_REQUIRED,
    DISABLED,
    OFFLINE
}

data class NavHealthItem(
    val component: String,
    val state: NavServiceState,
    val detail: String
)

data class NavSelfDiagnosticReport(
    val checkedAtMs: Long = 0L,
    val items: List<NavHealthItem> = emptyList(),
    val missingManualSetupNotes: List<String> = emptyList()
)

data class RouteProgressEvaluation(
    val activeStepIndex: Int,
    val distanceToRouteMeters: Double,
    val distanceToNextTurnMeters: Double,
    val distanceRemainingMeters: Double,
    val etaRemainingSeconds: Long,
    val isOffRouteConfirmed: Boolean,
    val shouldTriggerReroute: Boolean,
    val nextConsecutiveOffRouteCount: Int,
    val wrongDirectionWarning: Boolean,
    val arrivedAtCurrentStop: Boolean,
    val approachingTurnAnnouncement: String?
)

enum class NavMapLayer(val label: String) {
    STANDARD("Standard"),
    SATELLITE("Satellite"),
    HYBRID("Hybrid"),
    TERRAIN("Terrain")
}

enum class VisualSourceType(val badgeLabel: String) {
    LIVE_VIDEO("LIVE VIDEO"),
    RECORDED_STREET_IMAGERY("RECORDED STREET IMAGERY"),
    SATELLITE_IMAGERY("SATELLITE IMAGERY"),
    MAP_ONLY("MAP ONLY")
}

data class VisualSourceAssessment(
    val sourceType: VisualSourceType = VisualSourceType.MAP_ONLY,
    val displayTitle: String = "Standard Map View",
    val captureDateOrTimestamp: String = "Current Vector Map",
    val isLiveFeed: Boolean = false,
    val disclaimer: String = "Standard vector/tile map (no live video claimed).",
    val previewImageUrl: String? = null
)

data class SatelliteImageryInfo(
    val available: Boolean = false,
    val provider: String = "NASA GIBS + Google Maps Satellite",
    val captureDate: String = "",
    val previewImageUrl: String? = null,
    val note: String = "Satellite / aerial imagery (not live video)."
)

data class TrafficCameraFeed(
    val feedId: String,
    val providerName: String,
    val locationLabel: String,
    val lat: Double,
    val lng: Double,
    val streamUrl: String,
    val format: String = "HLS",
    val available: Boolean = false,
    val lastCheckedIso: String = "",
    val statusNote: String = "Feed unverified / unavailable"
)

data class EarthObservationReport(
    val checkedAtIso: String = "",
    val locationLabel: String = "",
    val observedConditions: List<String> = emptyList(),
    val forecastAndEstimates: List<String> = emptyList(),
    val hazardAlerts: List<String> = emptyList(),
    val statusMessage: String = "Tap refresh to fetch live weather, cloud cover & NASA EONET Earth observations."
)

enum class ArrivalZoneClassification(val label: String) {
    EN_ROUTE("En Route"),
    APPROACHING("Approaching Destination"),
    BUILDING_VICINITY("Arrived in Building Vicinity"),
    VERIFIED_ENTRANCE("Confirmed at Entrance")
}

data class SpatialEnvironmentSnapshot(
    val currentRoad: String = "",
    val locality: String = "",
    val headingCardinal: String = "N",
    val junctionContext: String = "",
    val nearbyLandmarkCount: Int = 0,
    val summary: String = ""
)

data class NavigationUiState(
    val isOpen: Boolean = false,
    val phase: NavigationPhase = NavigationPhase.IDLE,
    val viewMode: NavViewMode = NavViewMode.MAP,
    val mapLayer: NavMapLayer = NavMapLayer.STANDARD,
    val enable3dTilt: Boolean = false,
    val telemetry: GpsTelemetry = GpsTelemetry(),
    val rawDestinationQuery: String = "",
    val parsedIntent: ParsedDestinationIntent? = null,
    val disambiguationCandidates: List<ResolvedPlaceCandidate> = emptyList(),
    val waypoints: List<NavWaypoint> = emptyList(),
    val currentWaypointIndex: Int = 0,
    val activeRoute: NavigationRoute? = null,
    val alternativeRoutes: List<NavigationRoute> = emptyList(),
    val activeStepIndex: Int = 0,
    val distanceRemainingMeters: Double = 0.0,
    val etaRemainingSeconds: Long = 0L,
    val distanceToNextTurnMeters: Double = 0.0,
    val distanceFromRouteMeters: Double = 0.0,
    val consecutiveOffRouteCount: Int = 0,
    val lastRerouteTimestampMs: Long = 0L,
    val followUserCamera: Boolean = true,
    val showTrafficOverlay: Boolean = true,
    val muteVoiceAnnouncements: Boolean = false,
    val wrongDirectionAlert: String? = null,
    val safetyWarningBanner: String? = null,
    val statusBanner: String? = null,
    val errorNotice: String? = null,
    val nearbyPlaces: List<ResolvedPlaceCandidate> = emptyList(),
    val activeNearbyCategory: String? = null,
    val streetViewInfo: StreetViewMetadataInfo = StreetViewMetadataInfo(),
    val visualSource: VisualSourceAssessment = VisualSourceAssessment(),
    val satelliteInfo: SatelliteImageryInfo = SatelliteImageryInfo(),
    val trafficCameras: List<TrafficCameraFeed> = emptyList(),
    val earthReport: EarthObservationReport = EarthObservationReport(),
    val arrivalZone: ArrivalZoneClassification = ArrivalZoneClassification.EN_ROUTE,
    val spatialContextSummary: String = "",
    val cameraAnalysisSummary: String? = null,
    val isAnalyzingCamera: Boolean = false,
    val favoritePlaces: List<SavedNavPlace> = emptyList(),
    val tripHistory: List<TripHistoryEntry> = emptyList(),
    val rememberPlacesConsent: Boolean = false,
    val saveTripHistoryConsent: Boolean = false,
    val shareSession: LocationShareSession = LocationShareSession(),
    val diagnosticReport: NavSelfDiagnosticReport = NavSelfDiagnosticReport(),
    val isBusy: Boolean = false
) {
    val currentWaypoint: NavWaypoint?
        get() = waypoints.getOrNull(currentWaypointIndex)

    val currentStep: RouteStep?
        get() = activeRoute?.steps?.getOrNull(activeStepIndex)

    val nextStep: RouteStep?
        get() = activeRoute?.steps?.getOrNull(activeStepIndex + 1)
}
