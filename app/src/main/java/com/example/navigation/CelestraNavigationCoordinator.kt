package com.example.navigation

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.core.content.ContextCompat
import com.example.service.CelestraNavigationService
import com.example.util.ObjectDetectorHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

/**
 * Modular state & workflow coordinator for CELESTRA LIVE GPS 2.0/3.0.
 * Keeps CelestraViewModel lean while unifying GPS telemetry, Places/Routes/StreetView,
 * off-route detection, multi-stop progression, consent-gated eternal memory, and sharing.
 */
class CelestraNavigationCoordinator(
    private val appContext: Context,
    private val scope: CoroutineScope,
    val gpsEngine: UnifiedGpsEngine,
    val apiClient: GoogleNavigationApiClient,
    val storage: NavigationStorageHelper,
    private val isOnlineProvider: () -> Boolean,
    private val onSpeakCue: (String) -> Unit,
    private val onAnalyzeCameraBitmap: suspend (Bitmap, String) -> String,
    private val onVoiceReadyCheck: () -> Boolean,
    private val onTelemetryUpdateForGlobalVision: (GpsTelemetry) -> Unit = {},
    val satelliteService: SatelliteService = SatelliteService(),
    val streetViewService: StreetViewService = StreetViewService(apiClient),
    val liveCameraService: LiveCameraService = LiveCameraService(),
    val earthObservationService: EarthObservationService = EarthObservationService(),
    val gpsNavigationService: GPSNavigationService = GPSNavigationService(gpsEngine)
) {

    private val _state = MutableStateFlow(loadInitialState())
    val state: StateFlow<NavigationUiState> = _state.asStateFlow()

    private var telemetryJob: Job? = null
    private var notificationActionJob: Job? = null
    private var activeTripStartedAtMs: Long = 0L
    private var lastAnnouncedStepIdx: Int = -1
    private var lastWrongDirectionWarnMs: Long = 0L
    private var lastSignalLostWarnMs: Long = 0L
    private var pendingMultiStopLabels: MutableList<String> = mutableListOf()

    init {
        startObservers()
    }

    private fun loadInitialState(): NavigationUiState {
        val snapshot = storage.restoreActiveNavigationSnapshot()
        val favs = storage.loadFavorites()
        val trips = storage.loadTripHistory()
        return NavigationUiState(
            phase = snapshot?.third ?: NavigationPhase.IDLE,
            waypoints = snapshot?.first.orEmpty(),
            currentWaypointIndex = snapshot?.second ?: 0,
            muteVoiceAnnouncements = storage.isVoiceMuted(),
            favoritePlaces = favs,
            tripHistory = trips,
            rememberPlacesConsent = storage.isRememberPlacesConsentGranted(),
            saveTripHistoryConsent = storage.isSaveTripHistoryConsentGranted(),
            statusBanner = if (snapshot != null) {
                "Paused journey restored (${snapshot.first.getOrNull(snapshot.second)?.label ?: "destination"}). Tap Resume to continue."
            } else null
        )
    }

    private fun startObservers() {
        telemetryJob = scope.launch {
            gpsEngine.telemetry.collect { fix ->
                onTelemetryUpdateForGlobalVision(fix)
                onGpsTelemetryReceived(fix)
            }
        }
        notificationActionJob = scope.launch {
            CelestraNavigationService.pendingActionFromNotification.collect { action ->
                when (action) {
                    CelestraNavigationService.ACTION_PAUSE -> {
                        CelestraNavigationService.consumeNotificationAction()
                        pauseActiveNavigation()
                    }
                    CelestraNavigationService.ACTION_STOP -> {
                        CelestraNavigationService.consumeNotificationAction()
                        stopActiveNavigation(speakGoodbye = false)
                    }
                }
            }
        }
    }

    private fun onGpsTelemetryReceived(fix: GpsTelemetry) {
        val cur = _state.value
        val now = System.currentTimeMillis()

        // Expire live location sharing automatically if duration elapsed
        val checkedShare = if (cur.shareSession.active && cur.shareSession.isExpired(now)) {
            cur.shareSession.copy(
                active = false,
                shareSummaryText = "Live share expired automatically."
            )
        } else {
            cur.shareSession
        }

        // Handle signal loss cleanly while navigating
        if (cur.phase == NavigationPhase.NAVIGATING && (!fix.hasValidFix || fix.isStale)) {
            val shouldWarn = (now - lastSignalLostWarnMs) > 25_000L
            if (shouldWarn && fix.signalQuality == GpsSignalQuality.LOST) {
                lastSignalLostWarnMs = now
                speakIfUnmuted("GPS signal temporarily lost. Holding your last confirmed route until signal returns.")
            }
            _state.value = cur.copy(
                telemetry = fix,
                shareSession = checkedShare,
                statusBanner = "GPS signal lost — holding last confirmed position (no simulated movement)."
            )
            return
        }

        val activeRoute = cur.activeRoute
        val currentStop = cur.currentWaypoint
        if (cur.phase == NavigationPhase.NAVIGATING && activeRoute != null && currentStop != null) {
            val eval = NavigationIntelligenceEngine.evaluateRouteProgress(
                telemetry = fix,
                route = activeRoute,
                destination = currentStop,
                currentStepIndex = cur.activeStepIndex,
                consecutiveOffRouteCount = cur.consecutiveOffRouteCount,
                lastRerouteTimestampMs = cur.lastRerouteTimestampMs,
                nowMs = now
            )

            // Handle arrival at intermediate stop or final destination
            if (eval.arrivedAtCurrentStop) {
                handleStopArrival(cur, fix, checkedShare, now)
                return
            }

            // Approaching turn voice announcement (deduplicated per step)
            if (eval.approachingTurnAnnouncement != null && eval.activeStepIndex != lastAnnouncedStepIdx) {
                lastAnnouncedStepIdx = eval.activeStepIndex
                speakIfUnmuted(eval.approachingTurnAnnouncement)
            }

            // Wrong direction gentle alert
            val wrongBanner = if (eval.wrongDirectionWarning) {
                if ((now - lastWrongDirectionWarnMs) > 20_000L) {
                    lastWrongDirectionWarnMs = now
                    speakIfUnmuted("You appear to be heading away from your route. Turn around safely when possible.")
                }
                "Wrong direction detected (${fix.effectiveHeadingDeg.toInt()}°). Check upcoming U-turn."
            } else null

            // Foreground notification live update
            val nextInstr = activeRoute.steps.getOrNull(eval.activeStepIndex)?.instruction ?: "Proceed toward ${currentStop.label}"
            CelestraNavigationService.startOrUpdate(
                appContext,
                title = "${currentStop.label} • ${NavigationIntelligenceEngine.formatDuration(eval.etaRemainingSeconds)}",
                detail = "${NavigationIntelligenceEngine.formatDistance(eval.distanceRemainingMeters)} • $nextInstr"
            )

            if (eval.shouldTriggerReroute) {
                _state.value = cur.copy(
                    telemetry = fix,
                    shareSession = checkedShare,
                    phase = NavigationPhase.OFF_ROUTE_REROUTING,
                    activeStepIndex = eval.activeStepIndex,
                    distanceRemainingMeters = eval.distanceRemainingMeters,
                    etaRemainingSeconds = eval.etaRemainingSeconds,
                    distanceToNextTurnMeters = eval.distanceToNextTurnMeters,
                    distanceFromRouteMeters = eval.distanceToRouteMeters,
                    consecutiveOffRouteCount = 0,
                    lastRerouteTimestampMs = now,
                    wrongDirectionAlert = wrongBanner,
                    statusBanner = "Off route (${eval.distanceToRouteMeters.toInt()} m). Calculating another route..."
                )
                triggerAutomaticReroute(fix, currentStop, cur.waypoints.drop(cur.currentWaypointIndex + 1))
                return
            }

            val arrivalZone = gpsNavigationService.evaluateArrivalZone(fix, currentStop)
            val spatial = gpsNavigationService.buildSpatialEnvironmentSnapshot(
                telemetry = fix,
                nearbyPlaces = cur.nearbyPlaces,
                currentStep = activeRoute.steps.getOrNull(eval.activeStepIndex)
            )

            _state.value = cur.copy(
                telemetry = fix,
                shareSession = checkedShare,
                activeStepIndex = eval.activeStepIndex,
                distanceRemainingMeters = eval.distanceRemainingMeters,
                etaRemainingSeconds = eval.etaRemainingSeconds,
                distanceToNextTurnMeters = eval.distanceToNextTurnMeters,
                distanceFromRouteMeters = eval.distanceToRouteMeters,
                consecutiveOffRouteCount = eval.nextConsecutiveOffRouteCount,
                wrongDirectionAlert = wrongBanner,
                arrivalZone = arrivalZone,
                spatialContextSummary = spatial.summary,
                statusBanner = if (cur.telemetry.isStale && !fix.isStale) {
                    "GPS signal recovered (${fix.accuracyMeters.toInt()} m accuracy)."
                } else {
                    cur.statusBanner
                }
            )
        } else {
            val arrivalZone = gpsNavigationService.evaluateArrivalZone(fix, currentStop)
            val spatial = gpsNavigationService.buildSpatialEnvironmentSnapshot(
                telemetry = fix,
                nearbyPlaces = cur.nearbyPlaces,
                currentStep = cur.currentStep
            )
            _state.value = cur.copy(
                telemetry = fix,
                shareSession = checkedShare,
                arrivalZone = arrivalZone,
                spatialContextSummary = spatial.summary
            )
        }
    }

    private fun handleStopArrival(
        cur: NavigationUiState,
        fix: GpsTelemetry,
        share: LocationShareSession,
        now: Long
    ) {
        val currentStop = cur.currentWaypoint ?: return
        val updatedWaypoints = cur.waypoints.mapIndexed { idx, wp ->
            if (idx == cur.currentWaypointIndex) wp.copy(isCompleted = true) else wp
        }
        val hasMoreStops = cur.currentWaypointIndex < updatedWaypoints.lastIndex

        if (hasMoreStops) {
            val nextStop = updatedWaypoints[cur.currentWaypointIndex + 1]
            val msg = "You have arrived at ${currentStop.label}. Ready for your next stop: ${nextStop.label}?"
            speakIfUnmuted(msg)
            storage.saveActiveNavigationSnapshot(updatedWaypoints, cur.currentWaypointIndex, NavigationPhase.AWAITING_NEXT_STOP)
            _state.value = cur.copy(
                telemetry = fix,
                shareSession = share,
                phase = NavigationPhase.AWAITING_NEXT_STOP,
                waypoints = updatedWaypoints,
                distanceRemainingMeters = 0.0,
                etaRemainingSeconds = 0L,
                statusBanner = msg
            )
        } else {
            val finalMsg = "You have arrived at ${currentStop.label}."
            speakIfUnmuted(finalMsg)
            CelestraNavigationService.stop(appContext)
            storage.clearActiveNavigationSnapshot()
            val nextTrips = if (cur.saveTripHistoryConsent) {
                storage.recordTrip(
                    TripHistoryEntry(
                        id = UUID.randomUUID().toString(),
                        destinationName = updatedWaypoints.lastOrNull()?.label ?: currentStop.label,
                        stopNames = updatedWaypoints.map { it.label },
                        startedAtMs = activeTripStartedAtMs.takeIf { it > 0L } ?: now,
                        endedAtMs = now,
                        totalDistanceMeters = cur.activeRoute?.distanceMeters ?: 0.0,
                        routeSummary = cur.activeRoute?.summary.orEmpty(),
                        completed = true
                    )
                )
            } else {
                cur.tripHistory
            }
            _state.value = cur.copy(
                telemetry = fix,
                shareSession = share,
                phase = NavigationPhase.ARRIVED,
                waypoints = updatedWaypoints,
                tripHistory = nextTrips,
                distanceRemainingMeters = 0.0,
                etaRemainingSeconds = 0L,
                statusBanner = finalMsg
            )
        }
    }

    private fun triggerAutomaticReroute(
        fix: GpsTelemetry,
        currentStop: NavWaypoint,
        remainingStops: List<NavWaypoint>
    ) {
        speakIfUnmuted("You have left the selected route. Calculating another route to your destination.")
        scope.launch {
            val resp = apiClient.computeRoutes(
                originLat = fix.lat,
                originLng = fix.lng,
                destLat = currentStop.lat,
                destLng = currentStop.lng,
                intermediates = emptyList(),
                includeAlternatives = true
            )
            if (resp.primaryRoute != null) {
                lastAnnouncedStepIdx = -1
                val firstInstr = resp.primaryRoute.steps.firstOrNull()?.instruction ?: "Follow the updated route"
                _state.value = _state.value.copy(
                    phase = NavigationPhase.NAVIGATING,
                    activeRoute = resp.primaryRoute,
                    alternativeRoutes = resp.alternatives,
                    activeStepIndex = 0,
                    distanceRemainingMeters = resp.primaryRoute.distanceMeters,
                    etaRemainingSeconds = resp.primaryRoute.effectiveDurationSeconds,
                    statusBanner = "New route calculated: $firstInstr",
                    errorNotice = resp.diagnosticMessage
                )
                speakIfUnmuted("Updated route ready. $firstInstr")
            } else {
                _state.value = _state.value.copy(
                    phase = NavigationPhase.NAVIGATING,
                    errorNotice = resp.diagnosticMessage ?: "Could not recalculate route right now; keeping current guidance.",
                    statusBanner = "Reroute unavailable — check connection or MAPS_API_KEY."
                )
            }
        }
    }

    fun openDashboard() {
        _state.value = _state.value.copy(isOpen = true)
        gpsEngine.startUpdates(highPrecision = true)
        runSelfDiagnostic()
        refreshSatelliteAndVisualSource()
    }

    fun closeDashboard() {
        _state.value = _state.value.copy(isOpen = false)
        val p = _state.value.phase
        if (p != NavigationPhase.NAVIGATING && p != NavigationPhase.OFF_ROUTE_REROUTING) {
            gpsEngine.startUpdates(highPrecision = false)
        }
    }

    fun setViewMode(mode: NavViewMode) {
        val safetyMsg = if (mode == NavViewMode.LIVE_CAMERA) {
            "SAFETY NOTICE: Live Camera Mode is for stationary or passenger use only. Keep your eyes on the road while driving."
        } else null
        _state.value = _state.value.copy(
            viewMode = mode,
            safetyWarningBanner = safetyMsg
        )
        if (mode == NavViewMode.STREET_VIEW) {
            refreshStreetViewForCurrentTarget()
        }
    }

    fun setMapLayer(layer: NavMapLayer) {
        _state.value = _state.value.copy(
            mapLayer = layer,
            statusBanner = if (layer == NavMapLayer.SATELLITE || layer == NavMapLayer.HYBRID) {
                "Satellite / Hybrid imagery layer active (orbital imagery — not live video)."
            } else {
                "${layer.label} map layer active."
            }
        )
        refreshSatelliteAndVisualSource()
    }

    fun toggle3dTilt() {
        val next = !_state.value.enable3dTilt
        _state.value = _state.value.copy(
            enable3dTilt = next,
            statusBanner = if (next) "3D perspective tilt (45°) enabled." else "Top-down 2D map orientation restored."
        )
    }

    fun registerTrafficCameraProvider(provider: TrafficCameraProvider) {
        liveCameraService.registerProvider(provider)
    }

    fun refreshSatelliteAndVisualSource() {
        val cur = _state.value
        val target = cur.currentWaypoint
        val lat = target?.lat ?: if (cur.telemetry.hasValidFix) cur.telemetry.lat else 6.5244
        val lng = target?.lng ?: if (cur.telemetry.hasValidFix) cur.telemetry.lng else 3.3792
        val label = target?.label ?: cur.telemetry.currentLocality.ifBlank { "Current Area" }
        val sat = satelliteService.buildSatelliteInfo(
            lat = lat,
            lng = lng,
            label = label,
            isMapsKeyConfigured = apiClient.isMapsKeyConfigured()
        )
        val visual = VisualSourceEngine.selectBestSource(
            trafficCameras = cur.trafficCameras,
            streetView = cur.streetViewInfo,
            satellite = sat
        )
        _state.value = cur.copy(
            satelliteInfo = sat,
            visualSource = visual
        )
    }

    fun refreshEarthAndExternalCameras() {
        val cur = _state.value
        val target = cur.currentWaypoint
        val lat = target?.lat ?: if (cur.telemetry.hasValidFix) cur.telemetry.lat else 6.5244
        val lng = target?.lng ?: if (cur.telemetry.hasValidFix) cur.telemetry.lng else 3.3792
        val label = target?.label ?: cur.telemetry.currentLocality.ifBlank {
            String.format(Locale.US, "%.3f, %.3f", lat, lng)
        }
        scope.launch {
            val sat = satelliteService.buildSatelliteInfo(
                lat = lat,
                lng = lng,
                label = label,
                isMapsKeyConfigured = apiClient.isMapsKeyConfigured()
            )
            val cameras = liveCameraService.queryNearbyAuthorizedCameras(lat, lng)
            val earth = earthObservationService.fetchEarthIntelligence(lat, lng, label)
            val visual = VisualSourceEngine.selectBestSource(
                trafficCameras = cameras,
                streetView = _state.value.streetViewInfo,
                satellite = sat
            )
            _state.value = _state.value.copy(
                satelliteInfo = sat,
                trafficCameras = cameras,
                earthReport = earth,
                visualSource = visual
            )
        }
    }

    /**
     * Handles conversational or typed navigation requests from either main chat or the dashboard search bar.
     */
    suspend fun handleNaturalLanguageCommand(rawQuery: String, openUiOnMatch: Boolean = true): String {
        val cur = _state.value
        val parsed = NavigationIntelligenceEngine.parseNaturalNavigationRequest(
            rawInput = rawQuery,
            isNavigating = cur.phase == NavigationPhase.NAVIGATING || cur.phase == NavigationPhase.OFF_ROUTE_REROUTING,
            savedPlaces = cur.favoritePlaces,
            tripHistory = cur.tripHistory
        ) ?: ParsedDestinationIntent(
            intentType = NavigationIntentType.NAVIGATE_TO,
            rawQuery = rawQuery,
            businessName = rawQuery.trim()
        )

        gpsEngine.startUpdates(highPrecision = true)

        return when (parsed.intentType) {
            NavigationIntentType.OPEN_NAVIGATION_UI -> {
                openDashboard()
                "Opened CELESTRA Live GPS 3.0 Navigation."
            }
            NavigationIntentType.STOP_NAVIGATION -> {
                stopActiveNavigation(speakGoodbye = false)
                "Navigation ended."
            }
            NavigationIntentType.PAUSE_NAVIGATION -> {
                pauseActiveNavigation()
                "Navigation paused. Your route is saved so you can resume anytime."
            }
            NavigationIntentType.RESUME_NAVIGATION -> {
                resumeActiveNavigation()
                "Resuming your saved navigation route."
            }
            NavigationIntentType.SAVE_FAVORITE -> {
                val label = parsed.explicitSavedPlaceLabel ?: "Favorite"
                if (!cur.rememberPlacesConsent) {
                    openDashboard()
                    "Eternal Place Memory is currently off for your privacy. Enable 'Remember Favorite Places' in Navigation Memory to save '$label'."
                } else {
                    val saved = saveCurrentDestinationOrLocationAsFavorite(label)
                    if (saved != null) "Saved '${saved.name}' as '$label' in Eternal Route Memory."
                    else "Set a destination or get a live GPS fix first before saving '$label'."
                }
            }
            NavigationIntentType.TRAVEL_QUESTION -> {
                answerTravelQuestionHonestly(rawQuery)
            }
            NavigationIntentType.ALTERNATIVE_ROUTE -> {
                cycleOrFetchAlternativeRoute()
            }
            NavigationIntentType.FIND_NEARBY_ON_ROUTE -> {
                val category = parsed.nearbyCategory ?: "gas_station"
                if (openUiOnMatch) openDashboard()
                findNearbyCategory(category)
            }
            NavigationIntentType.REPEAT_PREVIOUS_PLACE -> {
                val lastTrip = cur.tripHistory.firstOrNull()
                if (lastTrip == null) {
                    if (openUiOnMatch) openDashboard()
                    "I don't have a previous recorded trip yet. Enable Trip History saving or enter your destination name."
                } else {
                    if (openUiOnMatch) openDashboard()
                    resolveSingleDestination(lastTrip.destinationName, parsed.copy(businessName = lastTrip.destinationName))
                }
            }
            NavigationIntentType.MULTI_STOP_JOURNEY -> {
                if (openUiOnMatch) openDashboard()
                planMultiStopJourney(parsed.stops, parsed)
            }
            NavigationIntentType.NAVIGATE_TO -> {
                if (openUiOnMatch) openDashboard()
                val matchedFav = parsed.explicitSavedPlaceLabel?.let { lbl ->
                    cur.favoritePlaces.firstOrNull { it.label.equals(lbl, ignoreCase = true) }
                }
                if (matchedFav != null) {
                    val wp = NavWaypoint(
                        id = matchedFav.id,
                        label = matchedFav.name,
                        address = matchedFav.address,
                        lat = matchedFav.lat,
                        lng = matchedFav.lng,
                        placeId = matchedFav.placeId,
                        verifiedFromPlaces = true
                    )
                    lockWaypointsAndComputeRoute(listOf(wp))
                } else {
                    val searchStr = NavigationIntelligenceEngine.buildPlacesSearchQuery(parsed)
                    resolveSingleDestination(searchStr, parsed)
                }
            }
        }
    }

    private fun answerTravelQuestionHonestly(question: String): String {
        val cur = _state.value
        val t = cur.telemetry
        val route = cur.activeRoute
        val stop = cur.currentWaypoint
        val low = question.lowercase(Locale.US)

        if (!t.isPermissionGranted) {
            return "Location permission is not granted yet, so I cannot confirm your current street or GPS position. Grant location access in Navigation to enable live tracking."
        }
        if (!t.isLocationServiceEnabled) {
            return "Device Location Services are turned off, so I cannot read your GPS position right now."
        }
        if (!t.hasValidFix || t.isStale) {
            return "My GPS signal is currently ${t.signalQuality.label} — waiting for a fresh fix rather than guessing your location."
        }

        val roadDesc = when {
            t.currentRoad.isNotBlank() && t.currentLocality.isNotBlank() -> "${t.currentRoad}, ${t.currentLocality}"
            t.currentRoad.isNotBlank() -> t.currentRoad
            t.currentLocality.isNotBlank() -> t.currentLocality
            else -> String.format(Locale.US, "%.5f, %.5f", t.lat, t.lng)
        }

        if (route == null || stop == null) {
            return "Confirmed GPS: You are near $roadDesc (accuracy ±${t.accuracyMeters.toInt()}m, speed ${t.speedKmh.toInt()} km/h). No active route is loaded yet."
        }

        return when {
            low.contains("next") || low.contains("turn") || low.contains("junction") -> {
                val curStep = cur.currentStep
                val nextStep = cur.nextStep
                val distTurn = NavigationIntelligenceEngine.formatDistance(cur.distanceToNextTurnMeters)
                "Confirmed GPS: You're on $roadDesc. Next maneuver in $distTurn: ${nextStep?.instruction ?: curStep?.instruction ?: "Continue toward ${stop.label}"}."
            }
            low.contains("miss") || low.contains("pass") || low.contains("off") || low.contains("left") -> {
                val off = cur.distanceFromRouteMeters.toInt()
                if (cur.phase == NavigationPhase.OFF_ROUTE_REROUTING || off > NavigationIntelligenceEngine.OFF_ROUTE_THRESHOLD_METERS.toInt()) {
                    "You are about $off meters off the selected route near $roadDesc. I can recalculate a fresh path to ${stop.label}."
                } else {
                    "You are on route near $roadDesc (${off}m from path), heading toward ${stop.label} with ${NavigationIntelligenceEngine.formatDistance(cur.distanceRemainingMeters)} remaining."
                }
            }
            else -> {
                "Confirmed GPS: $roadDesc (±${t.accuracyMeters.toInt()}m). Heading to ${stop.label}: ${NavigationIntelligenceEngine.formatDistance(cur.distanceRemainingMeters)} remaining, estimated ETA ${NavigationIntelligenceEngine.formatDuration(cur.etaRemainingSeconds)} (${route.trafficSummary})."
            }
        }
    }

    private suspend fun resolveSingleDestination(searchQuery: String, parsed: ParsedDestinationIntent): String {
        val fix = _state.value.telemetry
        _state.value = _state.value.copy(
            phase = NavigationPhase.RESOLVING,
            rawDestinationQuery = parsed.rawQuery,
            parsedIntent = parsed,
            isBusy = true,
            errorNotice = null,
            disambiguationCandidates = emptyList(),
            statusBanner = "Searching Places for \"$searchQuery\"..."
        )

        val resp = apiClient.searchPlaces(
            query = searchQuery,
            biasLat = fix.lat.takeIf { fix.hasValidFix },
            biasLng = fix.lng.takeIf { fix.hasValidFix },
            context = appContext
        )

        if (resp.candidates.isEmpty()) {
            _state.value = _state.value.copy(
                phase = NavigationPhase.ERROR,
                isBusy = false,
                errorNotice = resp.diagnosticMessage ?: "No matching destination found for '$searchQuery'.",
                statusBanner = "Destination not found."
            )
            return resp.diagnosticMessage ?: "I couldn't find '$searchQuery'. Try adding the street or city name."
        }

        // Ask for clarification when multiple genuinely different places match
        val top = resp.candidates.first()
        val hasMultipleDistinct = resp.candidates.size > 1 &&
            !top.name.equals(parsed.businessName ?: searchQuery, ignoreCase = true)

        if (hasMultipleDistinct) {
            _state.value = _state.value.copy(
                phase = NavigationPhase.DISAMBIGUATING,
                isBusy = false,
                disambiguationCandidates = resp.candidates.take(5),
                errorNotice = resp.diagnosticMessage,
                statusBanner = "Multiple matches found for \"$searchQuery\". Choose the right location."
            )
            val listSummary = resp.candidates.take(3).mapIndexed { i, c -> "${i + 1}. ${c.name} (${c.address})" }.joinToString("\n")
            return "I found multiple matching locations for '$searchQuery'. Please select one on screen:\n$listSummary"
        }

        val wp = NavWaypoint(
            id = top.placeId,
            label = top.name,
            address = top.address,
            lat = top.lat,
            lng = top.lng,
            placeId = top.placeId,
            verifiedFromPlaces = top.isVerifiedGooglePlaces
        )
        return lockWaypointsAndComputeRoute(listOf(wp), diagnosticHint = resp.diagnosticMessage)
    }

    private suspend fun planMultiStopJourney(stops: List<String>, parsed: ParsedDestinationIntent): String {
        val fix = _state.value.telemetry
        _state.value = _state.value.copy(
            phase = NavigationPhase.RESOLVING,
            rawDestinationQuery = parsed.rawQuery,
            parsedIntent = parsed,
            isBusy = true,
            errorNotice = null,
            statusBanner = "Resolving ${stops.size} stops..."
        )

        val resolvedWaypoints = mutableListOf<NavWaypoint>()
        pendingMultiStopLabels.clear()

        for ((index, stopText) in stops.withIndex()) {
            val resp = apiClient.searchPlaces(
                query = stopText,
                biasLat = fix.lat.takeIf { fix.hasValidFix },
                biasLng = fix.lng.takeIf { fix.hasValidFix },
                context = appContext
            )
            val best = resp.candidates.firstOrNull()
            if (best == null) {
                _state.value = _state.value.copy(
                    phase = NavigationPhase.ERROR,
                    isBusy = false,
                    errorNotice = "Could not locate stop ${index + 1}: '$stopText'."
                )
                return "I couldn't find stop '${stopText}'. Check the name or area and try again."
            }
            resolvedWaypoints += NavWaypoint(
                id = best.placeId,
                label = best.name,
                address = best.address,
                lat = best.lat,
                lng = best.lng,
                placeId = best.placeId,
                verifiedFromPlaces = best.isVerifiedGooglePlaces
            )
        }
        return lockWaypointsAndComputeRoute(resolvedWaypoints)
    }

    suspend fun selectDisambiguationCandidate(candidate: ResolvedPlaceCandidate): String {
        val wp = NavWaypoint(
            id = candidate.placeId,
            label = candidate.name,
            address = candidate.address,
            lat = candidate.lat,
            lng = candidate.lng,
            placeId = candidate.placeId,
            verifiedFromPlaces = candidate.isVerifiedGooglePlaces
        )
        return lockWaypointsAndComputeRoute(listOf(wp))
    }

    private suspend fun lockWaypointsAndComputeRoute(
        waypoints: List<NavWaypoint>,
        diagnosticHint: String? = null
    ): String {
        val target = waypoints.firstOrNull() ?: return "No destination selected."
        val fix = _state.value.telemetry
        _state.value = _state.value.copy(
            waypoints = waypoints,
            currentWaypointIndex = 0,
            disambiguationCandidates = emptyList(),
            isBusy = true,
            statusBanner = "Computing traffic-aware route to ${target.label}..."
        )

        if (!fix.hasValidFix) {
            _state.value = _state.value.copy(
                phase = NavigationPhase.PREVIEWING,
                isBusy = false,
                errorNotice = diagnosticHint ?: "Waiting for live GPS fix to compute turn-by-turn route from your exact position.",
                statusBanner = "Destination locked: ${target.label}. Waiting for GPS fix..."
            )
            return "Locked destination ${target.label} (${target.address}). Waiting for a live GPS fix to calculate your route."
        }

        val resp = apiClient.computeRoutes(
            originLat = fix.lat,
            originLng = fix.lng,
            destLat = target.lat,
            destLng = target.lng,
            intermediates = emptyList(),
            includeAlternatives = true
        )

        if (resp.primaryRoute == null) {
            _state.value = _state.value.copy(
                phase = NavigationPhase.PREVIEWING,
                isBusy = false,
                errorNotice = resp.diagnosticMessage ?: diagnosticHint,
                statusBanner = "Destination locked (${target.label}), route preview unavailable."
            )
            return resp.diagnosticMessage ?: "Destination ${target.label} locked, but route calculation failed."
        }

        val route = resp.primaryRoute
        val distStr = NavigationIntelligenceEngine.formatDistance(route.distanceMeters)
        val etaStr = NavigationIntelligenceEngine.formatDuration(route.effectiveDurationSeconds)
        val summaryMsg = "Route ready to ${target.label}: $distStr • ETA $etaStr (${route.trafficSummary})."

        _state.value = _state.value.copy(
            phase = NavigationPhase.PREVIEWING,
            activeRoute = route,
            alternativeRoutes = resp.alternatives,
            activeStepIndex = 0,
            distanceRemainingMeters = route.distanceMeters,
            etaRemainingSeconds = route.effectiveDurationSeconds,
            distanceToNextTurnMeters = route.steps.firstOrNull()?.distanceMeters ?: route.distanceMeters,
            isBusy = false,
            errorNotice = resp.diagnosticMessage ?: diagnosticHint,
            statusBanner = summaryMsg
        )
        return summaryMsg
    }

    fun startActiveNavigation() {
        val cur = _state.value
        val target = cur.currentWaypoint ?: return
        activeTripStartedAtMs = System.currentTimeMillis()
        lastAnnouncedStepIdx = -1
        gpsEngine.startUpdates(highPrecision = true)

        val firstInstr = cur.activeRoute?.steps?.firstOrNull()?.instruction ?: "Proceed toward ${target.label}"
        val nextPhase = NavigationPhase.NAVIGATING
        storage.saveActiveNavigationSnapshot(cur.waypoints, cur.currentWaypointIndex, nextPhase)

        _state.value = cur.copy(
            phase = nextPhase,
            consecutiveOffRouteCount = 0,
            wrongDirectionAlert = null,
            statusBanner = "Navigating to ${target.label}: $firstInstr"
        )

        CelestraNavigationService.startOrUpdate(
            appContext,
            title = "Navigating to ${target.label}",
            detail = "${NavigationIntelligenceEngine.formatDistance(cur.distanceRemainingMeters)} • $firstInstr"
        )
        speakIfUnmuted("Starting navigation to ${target.label}. $firstInstr")
    }

    fun pauseActiveNavigation() {
        val cur = _state.value
        if (cur.phase != NavigationPhase.NAVIGATING && cur.phase != NavigationPhase.OFF_ROUTE_REROUTING) return
        storage.saveActiveNavigationSnapshot(cur.waypoints, cur.currentWaypointIndex, NavigationPhase.PAUSED)
        CelestraNavigationService.stop(appContext)
        _state.value = cur.copy(
            phase = NavigationPhase.PAUSED,
            statusBanner = "Navigation paused. Tap Resume anytime."
        )
    }

    fun resumeActiveNavigation() {
        val cur = _state.value
        if (cur.waypoints.isEmpty()) return
        val target = cur.currentWaypoint ?: return
        gpsEngine.startUpdates(highPrecision = true)

        if (cur.activeRoute == null && cur.telemetry.hasValidFix) {
            scope.launch {
                lockWaypointsAndComputeRoute(cur.waypoints)
                if (_state.value.activeRoute != null) {
                    startActiveNavigation()
                }
            }
            return
        }

        storage.saveActiveNavigationSnapshot(cur.waypoints, cur.currentWaypointIndex, NavigationPhase.NAVIGATING)
        _state.value = cur.copy(
            phase = NavigationPhase.NAVIGATING,
            statusBanner = "Resumed navigation to ${target.label}."
        )
        CelestraNavigationService.startOrUpdate(
            appContext,
            title = "Navigating to ${target.label}",
            detail = "${NavigationIntelligenceEngine.formatDistance(cur.distanceRemainingMeters)} remaining"
        )
        speakIfUnmuted("Resuming navigation to ${target.label}.")
    }

    fun stopActiveNavigation(speakGoodbye: Boolean = true) {
        CelestraNavigationService.stop(appContext)
        storage.clearActiveNavigationSnapshot()
        _state.value = _state.value.copy(
            phase = NavigationPhase.IDLE,
            activeRoute = null,
            alternativeRoutes = emptyList(),
            waypoints = emptyList(),
            currentWaypointIndex = 0,
            activeStepIndex = 0,
            consecutiveOffRouteCount = 0,
            wrongDirectionAlert = null,
            statusBanner = "Navigation stopped."
        )
        if (speakGoodbye) {
            speakIfUnmuted("Navigation ended.")
        }
    }

    fun advanceToNextStop() {
        val cur = _state.value
        val nextIdx = cur.currentWaypointIndex + 1
        if (nextIdx >= cur.waypoints.size) return
        val nextTarget = cur.waypoints[nextIdx]
        val fix = cur.telemetry

        _state.value = cur.copy(
            currentWaypointIndex = nextIdx,
            isBusy = true,
            statusBanner = "Calculating route to next stop: ${nextTarget.label}..."
        )

        if (!fix.hasValidFix) {
            _state.value = _state.value.copy(
                phase = NavigationPhase.PREVIEWING,
                isBusy = false,
                errorNotice = "Waiting for GPS fix before routing to ${nextTarget.label}."
            )
            return
        }

        scope.launch {
            val resp = apiClient.computeRoutes(
                originLat = fix.lat,
                originLng = fix.lng,
                destLat = nextTarget.lat,
                destLng = nextTarget.lng,
                includeAlternatives = true
            )
            if (resp.primaryRoute != null) {
                lastAnnouncedStepIdx = -1
                _state.value = _state.value.copy(
                    phase = NavigationPhase.NAVIGATING,
                    activeRoute = resp.primaryRoute,
                    alternativeRoutes = resp.alternatives,
                    activeStepIndex = 0,
                    distanceRemainingMeters = resp.primaryRoute.distanceMeters,
                    etaRemainingSeconds = resp.primaryRoute.effectiveDurationSeconds,
                    isBusy = false,
                    statusBanner = "Continuing to ${nextTarget.label} (${NavigationIntelligenceEngine.formatDistance(resp.primaryRoute.distanceMeters)})."
                )
                speakIfUnmuted("Continuing to ${nextTarget.label}.")
            } else {
                _state.value = _state.value.copy(
                    phase = NavigationPhase.ERROR,
                    isBusy = false,
                    errorNotice = resp.diagnosticMessage ?: "Failed to route to next stop."
                )
            }
        }
    }

    fun switchToAlternativeRoute(routeId: String) {
        val cur = _state.value
        val currentActive = cur.activeRoute ?: return
        val chosen = cur.alternativeRoutes.firstOrNull { it.routeId == routeId } ?: return
        val nextAlts = (listOf(currentActive) + cur.alternativeRoutes.filterNot { it.routeId == routeId })
        lastAnnouncedStepIdx = -1
        _state.value = cur.copy(
            activeRoute = chosen,
            alternativeRoutes = nextAlts,
            activeStepIndex = 0,
            distanceRemainingMeters = chosen.distanceMeters,
            etaRemainingSeconds = chosen.effectiveDurationSeconds,
            statusBanner = "Switched to ${chosen.summary} (${NavigationIntelligenceEngine.formatDuration(chosen.effectiveDurationSeconds)})."
        )
        speakIfUnmuted("Switched to alternative route: ${chosen.summary}.")
    }

    private fun cycleOrFetchAlternativeRoute(): String {
        val cur = _state.value
        val firstAlt = cur.alternativeRoutes.firstOrNull()
        return if (firstAlt != null) {
            switchToAlternativeRoute(firstAlt.routeId)
            "Switched to alternative route: ${firstAlt.summary} (${NavigationIntelligenceEngine.formatDistance(firstAlt.distanceMeters)}, ETA ${NavigationIntelligenceEngine.formatDuration(firstAlt.effectiveDurationSeconds)})."
        } else if (cur.activeRoute == null) {
            "Start or preview a destination route first so I can find an alternative road."
        } else {
            "No alternative drivable route was returned for this corridor."
        }
    }

    suspend fun findNearbyCategory(category: String): String {
        val cur = _state.value
        val fix = cur.telemetry
        val routePoly = cur.activeRoute?.polylinePoints.orEmpty()
        val searchCenter = when {
            routePoly.size >= 4 -> routePoly[routePoly.size / 3]
            fix.hasValidFix -> NavLatLng(fix.lat, fix.lng)
            else -> {
                _state.value = cur.copy(
                    errorNotice = "Live GPS fix or active route needed to search nearby places."
                )
                return "Waiting for your GPS location before searching nearby places."
            }
        }

        _state.value = cur.copy(
            activeNearbyCategory = category,
            isBusy = true
        )
        val resp = apiClient.searchNearby(
            category = category,
            lat = searchCenter.lat,
            lng = searchCenter.lng,
            radiusMeters = 5000.0,
            routePolyline = routePoly
        )
        _state.value = _state.value.copy(
            nearbyPlaces = resp.candidates,
            isBusy = false,
            errorNotice = resp.diagnosticMessage,
            statusBanner = if (resp.candidates.isNotEmpty()) {
                "Found ${resp.candidates.size} nearby ${category.replace('_', ' ')} options."
            } else {
                resp.diagnosticMessage ?: "No nearby places found."
            }
        )
        return if (resp.candidates.isNotEmpty()) {
            val top = resp.candidates.first()
            val d = top.distanceMetersFromUser?.let { NavigationIntelligenceEngine.formatDistance(it) } ?: "nearby"
            "Nearest option (${resp.sourceUsed}): ${top.name} ($d) at ${top.address}."
        } else {
            resp.diagnosticMessage ?: "No matching places found nearby."
        }
    }

    fun navigateToNearbyCandidate(candidate: ResolvedPlaceCandidate) {
        scope.launch {
            selectDisambiguationCandidate(candidate)
        }
    }

    fun addStopWaypoint(query: String) {
        if (query.isBlank()) return
        scope.launch {
            val fix = _state.value.telemetry
            _state.value = _state.value.copy(isBusy = true)
            val resp = apiClient.searchPlaces(
                query = query,
                biasLat = fix.lat.takeIf { fix.hasValidFix },
                biasLng = fix.lng.takeIf { fix.hasValidFix },
                context = appContext
            )
            val best = resp.candidates.firstOrNull()
            if (best == null) {
                _state.value = _state.value.copy(
                    isBusy = false,
                    errorNotice = resp.diagnosticMessage ?: "Could not find stop '$query'."
                )
                return@launch
            }
            val newWp = NavWaypoint(
                id = best.placeId,
                label = best.name,
                address = best.address,
                lat = best.lat,
                lng = best.lng,
                placeId = best.placeId,
                verifiedFromPlaces = best.isVerifiedGooglePlaces
            )
            val nextList = _state.value.waypoints + newWp
            if (nextList.size == 1) {
                lockWaypointsAndComputeRoute(nextList)
            } else {
                _state.value = _state.value.copy(
                    waypoints = nextList,
                    isBusy = false,
                    statusBanner = "Added stop: ${newWp.label} (${nextList.size} stops total)."
                )
            }
        }
    }

    fun removeWaypoint(waypointId: String) {
        val cur = _state.value
        val next = cur.waypoints.filterNot { it.id == waypointId }
        if (next.isEmpty()) {
            stopActiveNavigation(speakGoodbye = false)
            return
        }
        val nextIdx = cur.currentWaypointIndex.coerceIn(0, next.lastIndex)
        _state.value = cur.copy(
            waypoints = next,
            currentWaypointIndex = nextIdx,
            statusBanner = "Updated stops (${next.size} remaining)."
        )
    }

    fun moveWaypoint(fromIndex: Int, toIndex: Int) {
        val cur = _state.value
        val list = cur.waypoints.toMutableList()
        if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) return
        val item = list.removeAt(fromIndex)
        list.add(toIndex, item)
        _state.value = cur.copy(
            waypoints = list,
            statusBanner = "Reordered stops (${list.joinToString(" -> ") { it.label }})."
        )
    }

    fun refreshStreetViewForCurrentTarget() {
        val cur = _state.value
        val target = cur.currentWaypoint
        val latLng = when {
            target != null -> target.lat to target.lng
            cur.telemetry.hasValidFix -> cur.telemetry.lat to cur.telemetry.lng
            else -> null
        }
        if (latLng == null) {
            _state.value = cur.copy(
                streetViewInfo = StreetViewMetadataInfo(
                    available = false,
                    isHistoricalImagery = true,
                    statusMessage = "Enter a destination or acquire a live GPS fix to preview Street View imagery."
                )
            )
            return
        }
        scope.launch {
            val info = streetViewService.fetchStreetView(latLng.first, latLng.second)
            val curState = _state.value
            val visual = VisualSourceEngine.selectBestSource(
                trafficCameras = curState.trafficCameras,
                streetView = info,
                satellite = curState.satelliteInfo
            )
            _state.value = curState.copy(
                streetViewInfo = info,
                visualSource = visual
            )
        }
    }

    fun analyzeCameraFrameForNavigation(bitmap: Bitmap) {
        val cur = _state.value
        if (cur.isAnalyzingCamera) return
        _state.value = cur.copy(isAnalyzingCamera = true)
        scope.launch {
            try {
                val prompt = buildString {
                    appendLine("You are CELESTRA Live Camera Navigation Assistant.")
                    appendLine("Identify visible road signs, street names, business signboards, landmarks, intersections, or hazards.")
                    cur.currentWaypoint?.let { appendLine("User's target destination: ${it.label} (${it.address}).") }
                    append("Be strictly factual: never invent unreadable text or claim certainty if obscured.")
                }
                val summary = if (isOnlineProvider()) {
                    onAnalyzeCameraBitmap(bitmap, prompt)
                } else {
                    val detected = ObjectDetectorHelper.detectPrimaryObject(bitmap)
                    if (detected != null) {
                        "On-device vision detected: ${detected.cleanName} (${(detected.confidence * 100).toInt()}% confidence)."
                    } else {
                        "Offline mode: point clearly at a sign or connect online for Gemini scene recognition."
                    }
                }
                val honestOutput = "$summary\n\nNote: Camera recognition may miss partially obscured text — always verify road signs directly."
                _state.value = _state.value.copy(
                    cameraAnalysisSummary = honestOutput,
                    isAnalyzingCamera = false
                )
            } catch (ex: Exception) {
                _state.value = _state.value.copy(
                    cameraAnalysisSummary = "Camera analysis error: ${ex.message ?: "unable to inspect frame"}",
                    isAnalyzingCamera = false
                )
            }
        }
    }

    fun toggleVoiceMute() {
        val next = !_state.value.muteVoiceAnnouncements
        storage.setVoiceMuted(next)
        _state.value = _state.value.copy(muteVoiceAnnouncements = next)
    }

    fun toggleTrafficOverlay() {
        _state.value = _state.value.copy(showTrafficOverlay = !_state.value.showTrafficOverlay)
    }

    fun toggleFollowUserCamera() {
        _state.value = _state.value.copy(followUserCamera = !_state.value.followUserCamera)
    }

    fun setRememberPlacesConsent(granted: Boolean) {
        storage.setRememberPlacesConsent(granted)
        _state.value = _state.value.copy(rememberPlacesConsent = granted)
    }

    fun setSaveTripHistoryConsent(granted: Boolean) {
        storage.setSaveTripHistoryConsent(granted)
        _state.value = _state.value.copy(saveTripHistoryConsent = granted)
    }

    fun saveCurrentDestinationOrLocationAsFavorite(customLabel: String): SavedNavPlace? {
        val cur = _state.value
        if (!cur.rememberPlacesConsent) return null
        val target = cur.currentWaypoint
        val fix = cur.telemetry
        val cleanLabel = customLabel.trim().ifBlank { target?.label ?: "Saved Place" }
        val place = when {
            target != null -> SavedNavPlace(
                id = target.id.ifBlank { UUID.randomUUID().toString() },
                label = cleanLabel,
                name = target.label,
                address = target.address,
                lat = target.lat,
                lng = target.lng,
                placeId = target.placeId,
                lastVisitedMs = System.currentTimeMillis()
            )
            fix.hasValidFix -> SavedNavPlace(
                id = UUID.randomUUID().toString(),
                label = cleanLabel,
                name = fix.currentRoad.ifBlank { cleanLabel },
                address = listOf(fix.currentRoad, fix.currentLocality).filter { it.isNotBlank() }.joinToString(", ")
                    .ifBlank { String.format(Locale.US, "%.5f, %.5f", fix.lat, fix.lng) },
                lat = fix.lat,
                lng = fix.lng,
                lastVisitedMs = System.currentTimeMillis()
            )
            else -> return null
        }
        val nextFavs = storage.saveFavorite(place)
        _state.value = _state.value.copy(
            favoritePlaces = nextFavs,
            statusBanner = "Saved '$cleanLabel' to Eternal Route Memory."
        )
        return place
    }

    fun deleteFavoritePlace(placeId: String) {
        val next = storage.removeFavorite(placeId)
        _state.value = _state.value.copy(favoritePlaces = next)
    }

    fun clearAllFavorites() {
        storage.clearAllFavorites()
        _state.value = _state.value.copy(favoritePlaces = emptyList())
    }

    fun deleteTripHistoryEntry(tripId: String) {
        val next = storage.deleteTrip(tripId)
        _state.value = _state.value.copy(tripHistory = next)
    }

    fun clearAllTripHistory() {
        storage.clearTripHistory()
        _state.value = _state.value.copy(tripHistory = emptyList())
    }

    fun startLocationSharing(recipientLabel: String, durationMinutes: Int): LocationShareSession {
        val cleanRecipient = recipientLabel.trim().ifBlank { "Trusted Contact" }
        val mins = durationMinutes.coerceIn(5, 240)
        val now = System.currentTimeMillis()
        val expiresAt = now + mins * 60_000L
        val fix = _state.value.telemetry
        val dest = _state.value.currentWaypoint?.label
        val summary = if (fix.hasValidFix) {
            buildString {
                append("CELESTRA Live Location Share for $cleanRecipient ($mins min):\n")
                append("Position: https://maps.google.com/?q=${String.format(Locale.US, "%.6f,%.6f", fix.lat, fix.lng)}\n")
                if (fix.currentRoad.isNotBlank()) append("Near: ${fix.currentRoad}\n")
                if (!dest.isNullOrBlank()) append("Destination: $dest (ETA ${NavigationIntelligenceEngine.formatDuration(_state.value.etaRemainingSeconds)})")
            }.trim()
        } else {
            "Live GPS Share armed for $cleanRecipient ($mins min). Waiting for GPS fix."
        }
        val session = LocationShareSession(
            active = true,
            recipientLabel = cleanRecipient,
            startedAtMs = now,
            expiresAtMs = expiresAt,
            shareSummaryText = summary,
            revokedByUser = false
        )
        _state.value = _state.value.copy(
            shareSession = session,
            statusBanner = "Live Location Share active for $cleanRecipient ($mins min). Tap STOP SHARING anytime."
        )
        return session
    }

    fun stopLocationSharingImmediately() {
        _state.value = _state.value.copy(
            shareSession = LocationShareSession(
                active = false,
                revokedByUser = true,
                shareSummaryText = "Sharing stopped immediately by user."
            ),
            statusBanner = "Live location sharing stopped."
        )
    }

    fun runSelfDiagnostic(): NavSelfDiagnosticReport {
        val camPerm = ContextCompat.checkSelfPermission(
            appContext, Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        gpsEngine.refreshAvailabilitySnapshot()
        val report = apiClient.runSelfDiagnostic(
            context = appContext,
            telemetry = gpsEngine.telemetry.value,
            isOnline = isOnlineProvider(),
            voiceReady = onVoiceReadyCheck(),
            isCameraPermGranted = camPerm
        )
        _state.value = _state.value.copy(diagnosticReport = report)
        return report
    }

    private fun speakIfUnmuted(text: String) {
        if (!_state.value.muteVoiceAnnouncements && text.isNotBlank()) {
            onSpeakCue(text)
        }
    }

    fun release() {
        telemetryJob?.cancel()
        notificationActionJob?.cancel()
        gpsEngine.release()
    }
}
