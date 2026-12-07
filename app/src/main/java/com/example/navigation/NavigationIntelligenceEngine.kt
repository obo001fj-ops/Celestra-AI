package com.example.navigation

import java.util.Locale
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure Kotlin navigation intelligence engine:
 * - Natural language destination, landmark, multi-stop, nearby-on-route, and travel Q&A parsing
 * - Google Encoded Polyline decoding
 * - Haversine distance, bearing, perpendicular point-to-route distance
 * - Accuracy-gated off-route detection, reroute throttling, wrong-direction & arrival detection
 * - Transparent Travel Brain context builder distinguishing confirmed GPS vs map/traffic estimates
 */
object NavigationIntelligenceEngine {

    private const val EARTH_RADIUS_METERS = 6_371_000.0
    const val MAX_ACCURACY_FOR_OFF_ROUTE_METERS = 35f
    const val OFF_ROUTE_THRESHOLD_METERS = 48.0
    const val REQUIRED_CONSECUTIVE_OFF_ROUTE_FIXES = 2
    const val REROUTE_COOLDOWN_MS = 12_000L
    const val ARRIVAL_THRESHOLD_METERS = 30.0
    const val JUNCTION_ANTICIPATION_METERS = 150.0

    private val NON_NAV_FACT_QUESTIONS = Regex(
        """(?i)^(?:what is|what are|who is|who built|who made|why is|explain|define|solve|calculate|translate|write\s+(?:a|an|some|me)|generate\s+(?:an?\s+)?(?:image|video|movie|code))\b"""
    )

    private val TRAVEL_QUESTION_PATTERNS = listOf(
        Regex("""(?i)\bwhere\s+am\s+i(?:\s+now)?\b"""),
        Regex("""(?i)\bwhat\s+(?:street|road|avenue|highway|area|city|town)\s+am\s+i\s+on\b"""),
        Regex("""(?i)\bwhat(?:'s|\s+is)\s+(?:my\s+)?(?:next\s+(?:junction|turn|step|exit)|current\s+location|eta|speed|heading)\b"""),
        Regex("""(?i)\bhave\s+i\s+(?:left|missed|passed)\s+(?:my\s+)?(?:route|turn|junction|destination|the\s+place)\b"""),
        Regex("""(?i)\bdid\s+i\s+pass\b"""),
        Regex("""(?i)\bhow\s+(?:far|long|much\s+longer)\s+(?:until|till|to|from)\s+(?:i\s+arrive|destination|my\s+stop|there)\b"""),
        Regex("""(?i)\bam\s+i\s+(?:on\s+route|off\s+route|close|near|going\s+the\s+right\s+way)\b""")
    )

    private val CONTROL_NAV_PATTERNS = mapOf(
        NavigationIntentType.STOP_NAVIGATION to Regex("""(?i)^(?:stop|end|cancel|exit)\s+navigation$"""),
        NavigationIntentType.PAUSE_NAVIGATION to Regex("""(?i)^pause\s+navigation$"""),
        NavigationIntentType.RESUME_NAVIGATION to Regex("""(?i)^resume\s+navigation$"""),
        NavigationIntentType.OPEN_NAVIGATION_UI to Regex("""(?i)^(?:open|show|launch)\s+(?:live\s+)?(?:navigation|nav|gps\s+navigation|route\s+map|street\s+view|camera\s+navigation)(?:\s+mode)?$""")
    )

    private val ALTERNATIVE_ROUTE_REGEX = Regex(
        """(?i)\b(?:another\s+(?:road|route|way)|alternative\s+route|reroute|avoid\s+traffic|less\s+traffic|faster\s+route)\b"""
    )

    private val REPEAT_PREVIOUS_REGEX = Regex(
        """(?i)\b(?:same\s+place\s+i\s+(?:went|visited)|place\s+i\s+(?:went|visited)\s+(?:last|yesterday|earlier|before)|last\s+destination|previous\s+destination)\b"""
    )

    private val NEARBY_PATTERNS = listOf(
        "gas_station" to listOf("petrol station", "gas station", "fuel station", "filling station"),
        "hospital" to listOf("hospital", "clinic", "pharmacy", "medical center", "emergency room"),
        "restaurant" to listOf("restaurant", "food", "eatery", "cafe", "fast food", "dining"),
        "lodging" to listOf("hotel", "lodge", "guest house", "motel"),
        "shopping_mall" to listOf("mall", "shopping mall", "supermarket", "market", "plaza"),
        "bank" to listOf("bank", "atm"),
        "car_repair" to listOf("mechanic", "repair", "car repair", "vulcanizer", "auto workshop"),
        "parking" to listOf("parking", "car park"),
        "tourist_attraction" to listOf("landmark", "tourist", "attraction", "park", "museum")
    )

    private val DESTINATION_LEAD_REGEX = Regex(
        """(?i)^(?:celestra[,:\s]+)?(?:i\s*(?:'m|am)\s+going\s+to|take\s+me\s+to|navigate\s+(?:me\s+)?to|route\s+(?:me\s+)?to|give\s+me\s+directions\s+to|directions\s+to|drive\s+to|walk\s+to|head\s+to|guide\s+me\s+to|how\s+do\s+i\s+get\s+to|go\s+to)\s+(.+)$"""
    )

    private val NEARBY_FIND_LEAD_REGEX = Regex(
        """(?i)^(?:celestra[,:\s]+)?(?:find|locate|search\s+for|show\s+me|where\s+is)\s+(?:the\s+)?(?:nearest|closest|nearby|any)\s+(.+)$"""
    )

    fun parseNaturalNavigationRequest(
        rawInput: String,
        isNavigating: Boolean = false,
        savedPlaces: List<SavedNavPlace> = emptyList(),
        tripHistory: List<TripHistoryEntry> = emptyList()
    ): ParsedDestinationIntent? {
        val trimmed = rawInput.trim().trimEnd('.', '!', '?')
        if (trimmed.isBlank()) return null

        // Direct lifecycle commands
        CONTROL_NAV_PATTERNS.forEach { (type, regex) ->
            if (regex.matches(trimmed)) {
                return ParsedDestinationIntent(intentType = type, rawQuery = trimmed)
            }
        }

        // Travel awareness questions (always catch even while not navigating so user gets real GPS answer)
        if (TRAVEL_QUESTION_PATTERNS.any { it.containsMatchIn(trimmed) }) {
            return ParsedDestinationIntent(
                intentType = NavigationIntentType.TRAVEL_QUESTION,
                rawQuery = trimmed,
                confidenceNote = "Travel telemetry question"
            )
        }

        // Alternative route request
        if (ALTERNATIVE_ROUTE_REGEX.containsMatchIn(trimmed)) {
            return ParsedDestinationIntent(
                intentType = NavigationIntentType.ALTERNATIVE_ROUTE,
                rawQuery = trimmed
            )
        }

        // Save favorite place command
        val saveFavMatch = Regex("""(?i)^save\s+(?:this\s+place|current\s+location|destination)\s+(?:as|in\s+favorites?\s+as)\s+(.+)$""")
            .find(trimmed)
        if (saveFavMatch != null) {
            return ParsedDestinationIntent(
                intentType = NavigationIntentType.SAVE_FAVORITE,
                rawQuery = trimmed,
                explicitSavedPlaceLabel = saveFavMatch.groupValues[1].trim()
            )
        }

        // Repeat previous destination ("Take me to the same place I visited last week")
        if (REPEAT_PREVIOUS_REGEX.containsMatchIn(trimmed)) {
            val prevName = tripHistory.firstOrNull()?.destinationName
            return ParsedDestinationIntent(
                intentType = NavigationIntentType.REPEAT_PREVIOUS_PLACE,
                rawQuery = trimmed,
                businessName = prevName,
                confidenceNote = if (prevName != null) {
                    "Matched recent trip history entry"
                } else {
                    "No trip history recorded yet"
                }
            )
        }

        // Nearby search ("Find the nearest petrol station on my route", "nearest hospital", etc.)
        NEARBY_FIND_LEAD_REGEX.find(trimmed)?.let { m ->
            val tail = m.groupValues[1].trim()
            val cat = detectNearbyCategory(tail)
            if (cat != null || tail.contains("on my route", ignoreCase = true) || tail.contains("along the way", ignoreCase = true)) {
                return ParsedDestinationIntent(
                    intentType = NavigationIntentType.FIND_NEARBY_ON_ROUTE,
                    rawQuery = trimmed,
                    nearbyCategory = cat ?: tail.replace(Regex("""(?i)\s+(?:on\s+my\s+route|along\s+the\s+way|near\s+me|around\s+here)$"""), "").trim(),
                    businessName = tail
                )
            }
        }
        if (isNavigating && (trimmed.contains("on my route", ignoreCase = true) || trimmed.contains("along my route", ignoreCase = true))) {
            val cat = detectNearbyCategory(trimmed)
            if (cat != null) {
                return ParsedDestinationIntent(
                    intentType = NavigationIntentType.FIND_NEARBY_ON_ROUTE,
                    rawQuery = trimmed,
                    nearbyCategory = cat
                )
            }
        }

        // Protect general informational factual questions ("What is the capital of France?")
        if (NON_NAV_FACT_QUESTIONS.containsMatchIn(trimmed)) {
            return null
        }

        // Destination / Multi-stop journey extraction ("I'm going to Eze Electronic, after UBA in Sapele" or "Take me to X, then Y, and finally Z")
        val destMatch = DESTINATION_LEAD_REGEX.find(trimmed) ?: return null
        val payload = destMatch.groupValues[1].trim()
        if (payload.isBlank()) return null

        // Check for multi-stop separators ("then", "and then", "after that", "finally")
        val multiStops = splitMultiStopSequence(payload)
        if (multiStops.size > 1) {
            return ParsedDestinationIntent(
                intentType = NavigationIntentType.MULTI_STOP_JOURNEY,
                rawQuery = trimmed,
                stops = multiStops,
                confidenceNote = "Extracted ${multiStops.size} ordered stops"
            )
        }

        // Check if payload matches an explicitly saved place label like "home" or "office"
        val matchedSaved = savedPlaces.firstOrNull {
            it.label.equals(payload, ignoreCase = true) || it.name.equals(payload, ignoreCase = true)
        }
        if (matchedSaved != null) {
            return ParsedDestinationIntent(
                intentType = NavigationIntentType.NAVIGATE_TO,
                rawQuery = trimmed,
                businessName = matchedSaved.name,
                explicitSavedPlaceLabel = matchedSaved.label,
                confidenceNote = "Matched saved destination '${matchedSaved.label}'"
            )
        }

        return parseSingleLandmarkDestination(rawQuery = trimmed, payload = payload)
    }

    internal fun parseSingleLandmarkDestination(rawQuery: String, payload: String): ParsedDestinationIntent {
        // Pattern: "<Business>, after/near/beside/opposite/by <Landmark> in/at <Area>"
        val landmarkAreaRegex = Regex(
            """(?i)^(.+?)\s*(?:,\s*|\s+)(?:after|near|beside|next\s+to|opposite|behind|by|close\s+to|around)\s+(.+?)\s+(?:in|at)\s+([a-zA-Z0-9 .'-]{2,})$"""
        )
        landmarkAreaRegex.find(payload)?.let { m ->
            return ParsedDestinationIntent(
                intentType = NavigationIntentType.NAVIGATE_TO,
                rawQuery = rawQuery,
                businessName = m.groupValues[1].trim().trimEnd(','),
                nearbyLandmark = m.groupValues[2].trim().trimEnd(','),
                areaOrCity = m.groupValues[3].trim(),
                confidenceNote = "Extracted business, nearby landmark, and area"
            )
        }

        // Pattern: "<Business>, <Landmark> in <Area>" or "<Business> in <Area>"
        val areaOnlyRegex = Regex("""(?i)^(.+?)\s+(?:in|at)\s+([a-zA-Z0-9 .'-]{2,})$""")
        areaOnlyRegex.find(payload)?.let { m ->
            val left = m.groupValues[1].trim().trimEnd(',')
            val area = m.groupValues[2].trim()
            val commaParts = left.split(',').map { it.trim() }.filter { it.isNotBlank() }
            val business = commaParts.firstOrNull() ?: left
            val landmark = if (commaParts.size > 1) commaParts.drop(1).joinToString(", ") else null
            return ParsedDestinationIntent(
                intentType = NavigationIntentType.NAVIGATE_TO,
                rawQuery = rawQuery,
                businessName = business,
                nearbyLandmark = landmark,
                areaOrCity = area,
                confidenceNote = "Extracted destination and area"
            )
        }

        // Pattern: "<Business> near/after <Landmark>"
        val landmarkOnlyRegex = Regex(
            """(?i)^(.+?)\s*(?:,\s*|\s+)(?:after|near|beside|next\s+to|opposite|behind|by|close\s+to)\s+(.+)$"""
        )
        landmarkOnlyRegex.find(payload)?.let { m ->
            return ParsedDestinationIntent(
                intentType = NavigationIntentType.NAVIGATE_TO,
                rawQuery = rawQuery,
                businessName = m.groupValues[1].trim().trimEnd(','),
                nearbyLandmark = m.groupValues[2].trim(),
                confidenceNote = "Extracted destination and landmark"
            )
        }

        return ParsedDestinationIntent(
            intentType = NavigationIntentType.NAVIGATE_TO,
            rawQuery = rawQuery,
            businessName = payload,
            confidenceNote = "Extracted direct destination"
        )
    }

    private fun splitMultiStopSequence(payload: String): List<String> {
        val hasStopKeyword = Regex("""(?i)\b(?:then|and\s+then|after\s+that|finally|lastly)\b""").containsMatchIn(payload)
        if (!hasStopKeyword) return listOf(payload)
        return payload
            .split(Regex("""(?i)\s*(?:,\s*(?:and\s+)?finally|,\s*then|,\s*and\s+then|\band\s+finally\b|\band\s+then\b|\bafter\s+that\b|\bthen\b|\bfinally\b|\blastly\b)\s*"""))
            .map { it.trim().trim(',').trim() }
            .filter { it.isNotBlank() }
    }

    fun detectNearbyCategory(text: String): String? {
        val low = text.lowercase(Locale.US)
        for ((apiType, keywords) in NEARBY_PATTERNS) {
            if (keywords.any { low.contains(it) }) return apiType
        }
        return null
    }

    fun buildPlacesSearchQuery(parsed: ParsedDestinationIntent): String {
        val parts = listOfNotNull(
            parsed.businessName?.takeIf { it.isNotBlank() },
            parsed.nearbyLandmark?.takeIf { it.isNotBlank() },
            parsed.areaOrCity?.takeIf { it.isNotBlank() }
        )
        return if (parts.isNotEmpty()) parts.joinToString(", ") else parsed.rawQuery
    }

    fun haversineMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)
        val a = sin(dLat / 2).pow(2) + cos(rLat1) * cos(rLat2) * sin(dLng / 2).pow(2)
        val c = 2.0 * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))
        return EARTH_RADIUS_METERS * c
    }

    fun initialBearingDegrees(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val dLambda = Math.toRadians(lng2 - lng1)
        val y = sin(dLambda) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLambda)
        val brng = Math.toDegrees(atan2(y, x))
        return (brng + 360.0) % 360.0
    }

    fun angularDifferenceDegrees(a: Double, b: Double): Double {
        val diff = ((a - b + 540.0) % 360.0) - 180.0
        return kotlin.math.abs(diff)
    }

    /**
     * Decodes a Google Encoded Polyline string (precision 1e-5) into [NavLatLng] coordinates.
     */
    fun decodePolyline(encoded: String): List<NavLatLng> {
        if (encoded.isBlank()) return emptyList()
        val poly = mutableListOf<NavLatLng>()
        var index = 0
        val len = encoded.length
        var lat = 0
        var lng = 0

        while (index < len) {
            var b: Int
            var shift = 0
            var result = 0
            do {
                if (index >= len) break
                b = encoded[index++].code - 63
                result = result or ((b and 0x1f) shl shift)
                shift += 5
            } while (b >= 0x20)
            val dLat = if ((result and 1) != 0) (result shr 1).inv() else (result shr 1)
            lat += dLat

            shift = 0
            result = 0
            do {
                if (index >= len) break
                b = encoded[index++].code - 63
                result = result or ((b and 0x1f) shl shift)
                shift += 5
            } while (b >= 0x20)
            val dLng = if ((result and 1) != 0) (result shr 1).inv() else (result shr 1)
            lng += dLng

            poly.add(NavLatLng(lat / 1E5, lng / 1E5))
        }
        return poly
    }

    fun distanceToPolylineMeters(lat: Double, lng: Double, polyline: List<NavLatLng>): Double {
        if (polyline.isEmpty()) return 0.0
        if (polyline.size == 1) return haversineMeters(lat, lng, polyline[0].lat, polyline[0].lng)

        var minDist = Double.MAX_VALUE
        for (i in 0 until polyline.lastIndex) {
            val a = polyline[i]
            val b = polyline[i + 1]
            val d = pointToSegmentMeters(lat, lng, a.lat, a.lng, b.lat, b.lng)
            if (d < minDist) minDist = d
        }
        return minDist
    }

    private fun pointToSegmentMeters(
        pLat: Double,
        pLng: Double,
        aLat: Double,
        aLng: Double,
        bLat: Double,
        bLng: Double
    ): Double {
        val midLatRad = Math.toRadians((aLat + bLat) * 0.5)
        val metersPerDegLat = 111_132.92
        val metersPerDegLng = (111_412.84 * cos(midLatRad)).coerceAtLeast(1.0)

        val ax = 0.0
        val ay = 0.0
        val bx = (bLng - aLng) * metersPerDegLng
        val by = (bLat - aLat) * metersPerDegLat
        val px = (pLng - aLng) * metersPerDegLng
        val py = (pLat - aLat) * metersPerDegLat

        val lenSq = bx * bx + by * by
        if (lenSq <= 0.0001) return sqrt(px * px + py * py)
        val t = ((px * bx + py * by) / lenSq).coerceIn(0.0, 1.0)
        val projX = ax + t * bx
        val projY = ay + t * by
        val dx = px - projX
        val dy = py - projY
        return sqrt(dx * dx + dy * dy)
    }

    fun evaluateRouteProgress(
        telemetry: GpsTelemetry,
        route: NavigationRoute,
        destination: NavWaypoint,
        currentStepIndex: Int,
        consecutiveOffRouteCount: Int,
        lastRerouteTimestampMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): RouteProgressEvaluation {
        if (!telemetry.hasValidFix || telemetry.isStale) {
            return RouteProgressEvaluation(
                activeStepIndex = currentStepIndex,
                distanceToRouteMeters = 0.0,
                distanceToNextTurnMeters = 0.0,
                distanceRemainingMeters = route.distanceMeters,
                etaRemainingSeconds = route.effectiveDurationSeconds,
                isOffRouteConfirmed = false,
                shouldTriggerReroute = false,
                nextConsecutiveOffRouteCount = consecutiveOffRouteCount,
                wrongDirectionWarning = false,
                arrivedAtCurrentStop = false,
                approachingTurnAnnouncement = null
            )
        }

        val distToDest = haversineMeters(telemetry.lat, telemetry.lng, destination.lat, destination.lng)
        val arrived = distToDest <= ARRIVAL_THRESHOLD_METERS

        val distFromRoute = distanceToPolylineMeters(telemetry.lat, telemetry.lng, route.polylinePoints)

        // Advance active step cleanly if user passed current step end point and is closer to a later step
        val steps = route.steps
        var nextStepIdx = currentStepIndex.coerceIn(0, (steps.size - 1).coerceAtLeast(0))
        if (steps.isNotEmpty() && nextStepIdx < steps.lastIndex) {
            val curStep = steps[nextStepIdx]
            val distToCurEnd = haversineMeters(telemetry.lat, telemetry.lng, curStep.endLat, curStep.endLng)
            if (distToCurEnd <= 28.0) {
                nextStepIdx = (nextStepIdx + 1).coerceAtMost(steps.lastIndex)
            }
        }

        val activeStep = steps.getOrNull(nextStepIdx)
        val distToTurn = if (activeStep != null) {
            haversineMeters(telemetry.lat, telemetry.lng, activeStep.endLat, activeStep.endLng)
        } else {
            distToDest
        }

        // Remaining distance & proportional ETA
        val remainingMeters = if (route.distanceMeters > 0.0) {
            val suffixStepsDist = steps.drop(nextStepIdx + 1).sumOf { it.distanceMeters }
            (distToTurn + suffixStepsDist).coerceIn(0.0, route.distanceMeters * 1.5)
        } else {
            distToDest
        }

        val etaSeconds = if (route.distanceMeters > 10.0) {
            ((remainingMeters / route.distanceMeters) * route.effectiveDurationSeconds).toLong().coerceAtLeast(0L)
        } else {
            ((remainingMeters / 8.5)).toLong().coerceAtLeast(0L)
        }

        // Accuracy-gated off-route confirmation
        val accuracyReliable = telemetry.accuracyMeters <= MAX_ACCURACY_FOR_OFF_ROUTE_METERS
        val isDeviatedNow = accuracyReliable && !arrived && distFromRoute > OFF_ROUTE_THRESHOLD_METERS
        val nextConsecutive = if (isDeviatedNow) consecutiveOffRouteCount + 1 else 0
        val confirmedOffRoute = nextConsecutive >= REQUIRED_CONSECUTIVE_OFF_ROUTE_FIXES
        val cooldownPassed = (nowMs - lastRerouteTimestampMs) >= REROUTE_COOLDOWN_MS
        val shouldReroute = confirmedOffRoute && cooldownPassed

        // Wrong-direction check when actively moving
        val wrongDir = if (accuracyReliable && telemetry.speedMps >= 2.0f && activeStep != null && telemetry.bearingDeg != null) {
            val expectedBearing = initialBearingDegrees(telemetry.lat, telemetry.lng, activeStep.endLat, activeStep.endLng)
            angularDifferenceDegrees(telemetry.bearingDeg.toDouble(), expectedBearing) > 125.0
        } else {
            false
        }

        val upcomingStep = steps.getOrNull(nextStepIdx + 1)
        val turnCue = if (upcomingStep != null && distToTurn in 25.0..JUNCTION_ANTICIPATION_METERS) {
            "In ${formatDistance(distToTurn)}, ${upcomingStep.instruction}"
        } else {
            null
        }

        return RouteProgressEvaluation(
            activeStepIndex = nextStepIdx,
            distanceToRouteMeters = distFromRoute,
            distanceToNextTurnMeters = distToTurn,
            distanceRemainingMeters = remainingMeters,
            etaRemainingSeconds = etaSeconds,
            isOffRouteConfirmed = confirmedOffRoute,
            shouldTriggerReroute = shouldReroute,
            nextConsecutiveOffRouteCount = nextConsecutive,
            wrongDirectionWarning = wrongDir,
            arrivedAtCurrentStop = arrived,
            approachingTurnAnnouncement = turnCue
        )
    }

    fun formatDistance(meters: Double): String {
        return if (meters >= 1000.0) {
            String.format(Locale.US, "%.1f km", meters / 1000.0)
        } else {
            "${meters.toInt().coerceAtLeast(0)} m"
        }
    }

    fun formatDuration(seconds: Long): String {
        val mins = (seconds / 60L).coerceAtLeast(0L)
        return when {
            mins >= 60 -> "${mins / 60} hr ${mins % 60} min"
            mins >= 1 -> "$mins min"
            else -> "< 1 min"
        }
    }

    fun classifyGpsQuality(accuracyMeters: Float, isStale: Boolean, isAvailable: Boolean): GpsSignalQuality {
        if (!isAvailable) return GpsSignalQuality.UNAVAILABLE
        if (isStale) return GpsSignalQuality.LOST
        return when {
            accuracyMeters <= 10f -> GpsSignalQuality.EXCELLENT
            accuracyMeters <= 25f -> GpsSignalQuality.GOOD
            accuracyMeters <= 50f -> GpsSignalQuality.FAIR
            else -> GpsSignalQuality.POOR
        }
    }

    /**
     * Produces a strict, verified navigation context block for CELESTRA's AI Brain so answers
     * separate live GPS readings from map/route estimates and unverified items.
     */
    fun buildTravelBrainPromptContext(state: NavigationUiState): String {
        val t = state.telemetry
        val curStop = state.currentWaypoint
        val route = state.activeRoute
        val curStep = state.currentStep
        val nextStep = state.nextStep

        return buildString {
            appendLine("=== CELESTRA LIVE GPS & NAVIGATION CONTEXT ===")
            appendLine(
                "[CONFIRMED GPS] Permission=${t.isPermissionGranted}, LocationEnabled=${t.isLocationServiceEnabled}, " +
                    "ValidFix=${t.hasValidFix}, Stale=${t.isStale}, Signal=${t.signalQuality.label}, " +
                    "Lat=${if (t.hasValidFix) String.format(Locale.US, "%.6f", t.lat) else "unavailable"}, " +
                    "Lng=${if (t.hasValidFix) String.format(Locale.US, "%.6f", t.lng) else "unavailable"}, " +
                    "Accuracy=${if (t.hasValidFix) "${t.accuracyMeters.toInt()}m" else "unknown"}, " +
                    "Speed=${String.format(Locale.US, "%.1f km/h", t.speedKmh)}, " +
                    "CompassHeading=${t.effectiveHeadingDeg.toInt()}°, " +
                    "Road=${t.currentRoad.ifBlank { "unconfirmed" }}, Locality=${t.currentLocality.ifBlank { "unconfirmed" }}"
            )
            appendLine("[NAV PHASE] ${state.phase.label} | ViewMode=${state.viewMode.label}")
            if (curStop != null) {
                appendLine(
                    "[DESTINATION / STOP ${state.currentWaypointIndex + 1} of ${state.waypoints.size}] " +
                        "${curStop.label} (${curStop.address}) | VerifiedPlaces=${curStop.verifiedFromPlaces}"
                )
            }
            if (route != null) {
                appendLine(
                    "[MAP/ROUTE DERIVED] Source=${route.sourceLabel} | Summary=${route.summary} | " +
                        "Remaining=${formatDistance(state.distanceRemainingMeters)} | " +
                        "DistanceFromRoute=${state.distanceFromRouteMeters.toInt()}m | " +
                        "OffRoute=${state.phase == NavigationPhase.OFF_ROUTE_REROUTING}"
                )
                appendLine(
                    "[TRAFFIC ESTIMATE] ${route.trafficSummary} | ETA=${formatDuration(state.etaRemainingSeconds)} " +
                        "(Estimated=${route.isTrafficEstimated})"
                )
                if (curStep != null) {
                    appendLine("[CURRENT MANEUVER] ${curStep.instruction} (in ${formatDistance(state.distanceToNextTurnMeters)})")
                }
                if (nextStep != null) {
                    appendLine("[NEXT JUNCTION] ${nextStep.instruction} (${nextStep.roadName.ifBlank { "road unnamed" }})")
                }
            } else {
                appendLine("[ROUTE] No active route currently loaded.")
            }
            if (state.nearbyPlaces.isNotEmpty()) {
                val topNearby = state.nearbyPlaces.take(3).joinToString("; ") {
                    "${it.name} (${it.distanceMetersFromUser?.let { d -> formatDistance(d) } ?: "distance n/a"})"
                }
                appendLine("[NEARBY PLACES] $topNearby")
            }
            appendLine(
                "HONESTY RULE: Never claim GPS is exact if Stale=true or ValidFix=false. " +
                    "Always distinguish Confirmed GPS readings from Map/Route estimates or Street View historical imagery."
            )
        }.trim()
    }
}
