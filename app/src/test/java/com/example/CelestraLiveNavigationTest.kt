package com.example

import android.app.Application
import android.content.Context
import android.location.Location
import com.example.navigation.CelestraNavigationCoordinator
import com.example.navigation.GoogleNavigationApiClient
import com.example.navigation.GpsSignalQuality
import com.example.navigation.GpsTelemetry
import com.example.navigation.NavLatLng
import com.example.navigation.NavServiceState
import com.example.navigation.NavViewMode
import com.example.navigation.NavWaypoint
import com.example.navigation.NavigationIntelligenceEngine
import com.example.navigation.NavigationIntentType
import com.example.navigation.NavigationPhase
import com.example.navigation.NavigationRoute
import com.example.navigation.NavigationStorageHelper
import com.example.navigation.NavigationUiState
import com.example.navigation.RouteStep
import com.example.navigation.SavedNavPlace
import com.example.navigation.TripHistoryEntry
import com.example.navigation.UnifiedGpsEngine
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.net.InetSocketAddress

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class CelestraLiveNavigationTest {

    private fun buildSampleRoute(
        points: List<NavLatLng> = listOf(
            NavLatLng(5.8940, 5.6760),
            NavLatLng(5.8960, 5.6760),
            NavLatLng(5.8980, 5.6780)
        )
    ): NavigationRoute {
        val steps = listOf(
            RouteStep(
                index = 0,
                instruction = "Head north on Sapele Road",
                roadName = "Sapele Road",
                maneuver = "STRAIGHT",
                distanceMeters = 220.0,
                durationSeconds = 25L,
                startLat = points[0].lat,
                startLng = points[0].lng,
                endLat = points[1].lat,
                endLng = points[1].lng,
                polylinePoints = points.take(2)
            ),
            RouteStep(
                index = 1,
                instruction = "Turn right toward UBA / Eze Electronic",
                roadName = "Market Avenue",
                maneuver = "TURN_RIGHT",
                distanceMeters = 250.0,
                durationSeconds = 35L,
                startLat = points[1].lat,
                startLng = points[1].lng,
                endLat = points[2].lat,
                endLng = points[2].lng,
                polylinePoints = points.drop(1)
            )
        )
        return NavigationRoute(
            routeId = "route-primary",
            summary = "Via Sapele Road",
            distanceMeters = 470.0,
            durationSeconds = 60L,
            durationInTrafficSeconds = 75L,
            trafficDelaySeconds = 15L,
            trafficSummary = "Moderate traffic (+1 min)",
            polylinePoints = points,
            steps = steps,
            sourceLabel = "Google Routes API (Traffic-Aware)",
            isTrafficEstimated = true
        )
    }

    // 1. NL destination, nearby landmark & area parsing ("I'm going to Eze Electronic, after UBA in Sapele.")
    @Test
    fun scenario01_naturalLanguageDestinationLandmarkAndAreaParsing() {
        val parsed = NavigationIntelligenceEngine.parseNaturalNavigationRequest(
            "I'm going to Eze Electronic, after UBA in Sapele."
        )
        assertNotNull(parsed)
        assertEquals(NavigationIntentType.NAVIGATE_TO, parsed?.intentType)
        assertEquals("Eze Electronic", parsed?.businessName)
        assertEquals("UBA", parsed?.nearbyLandmark)
        assertEquals("Sapele", parsed?.areaOrCity)
        val searchQuery = NavigationIntelligenceEngine.buildPlacesSearchQuery(parsed!!)
        assertEquals("Eze Electronic, UBA, Sapele", searchQuery)

        // General factual questions must not trigger navigation
        assertNull(NavigationIntelligenceEngine.parseNaturalNavigationRequest("What is the capital of Nigeria?"))

        // IntentRouter with NavigationModule dispatches conversational destination cleanly
        val navRouter = com.example.util.IntentRouter(com.example.util.IntentRouter.allModulesWithNavigation())
        val routed = navRouter.route("I'm going to Eze Electronic, after UBA in Sapele.")
        assertTrue(routed is com.example.util.RoutedIntent.NavigationIntent)
    }

    // 2. Ambiguous Places disambiguation & candidate selection
    @Test
    fun scenario02_disambiguationWhenMultiplePlacesMatch() = runBlocking {
        val app: Application = RuntimeEnvironment.getApplication()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/v1/places:searchText") { exchange ->
            val body = JSONObject().apply {
                put("places", JSONArray().apply {
                    put(JSONObject().apply {
                        put("id", "place-1")
                        put("displayName", JSONObject().put("text", "Eze Electronics Annex"))
                        put("formattedAddress", "14 Okpe Road, Sapele")
                        put("location", JSONObject().put("latitude", 5.8980).put("longitude", 5.6780))
                    })
                    put(JSONObject().apply {
                        put("id", "place-2")
                        put("displayName", JSONObject().put("text", "Eze Electronic Superstore"))
                        put("formattedAddress", "22 MacPherson Road, Sapele")
                        put("location", JSONObject().put("latitude", 5.9010).put("longitude", 5.6810))
                    })
                })
            }.toString().toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()

        val prefs = app.getSharedPreferences("nav_test_s2", Context.MODE_PRIVATE).apply { edit().clear().commit() }
        val api = GoogleNavigationApiClient(
            apiKeyProvider = { "AIzaTestValidKey12345" },
            placesBaseUrl = "http://127.0.0.1:${server.address.port}"
        )
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val gps = UnifiedGpsEngine(app, api)
        val coordinator = CelestraNavigationCoordinator(
            appContext = app,
            scope = scope,
            gpsEngine = gps,
            apiClient = api,
            storage = NavigationStorageHelper(prefs),
            isOnlineProvider = { true },
            onSpeakCue = {},
            onAnalyzeCameraBitmap = { _, _ -> "" },
            onVoiceReadyCheck = { true }
        )

        try {
            val reply = coordinator.handleNaturalLanguageCommand(
                "Take me to Eze Electronic, after UBA in Sapele",
                openUiOnMatch = false
            )
            assertEquals(NavigationPhase.DISAMBIGUATING, coordinator.state.value.phase)
            assertEquals(2, coordinator.state.value.disambiguationCandidates.size)
            assertTrue(reply.contains("multiple", ignoreCase = true))

            val selected = coordinator.state.value.disambiguationCandidates[1]
            coordinator.selectDisambiguationCandidate(selected)
            assertEquals(NavigationPhase.PREVIEWING, coordinator.state.value.phase)
            assertEquals("Eze Electronic Superstore", coordinator.state.value.currentWaypoint?.label)
        } finally {
            coordinator.release()
            scope.cancel()
            server.stop(0)
        }
    }

    // 3. Real GPS telemetry state & zero fabricated coordinates when ungranted/disabled
    @Test
    fun scenario03_noFabricatedCoordinatesWithoutPermissionAndRealFixAcceptance() {
        val app: Application = RuntimeEnvironment.getApplication()
        val api = GoogleNavigationApiClient(apiKeyProvider = { "" })
        val gps = UnifiedGpsEngine(app, api)
        try {
            gps.refreshAvailabilitySnapshot()
            val initial = gps.telemetry.value
            assertFalse(initial.hasValidFix)
            assertEquals(GpsSignalQuality.UNAVAILABLE, initial.signalQuality)
            assertEquals(0.0, initial.lat, 0.00001)
            assertEquals(0.0, initial.lng, 0.00001)

            val loc = Location("gps").apply {
                latitude = 5.8940
                longitude = 5.6760
                accuracy = 8.5f
                speed = 10.0f
                bearing = 35f
            }
            gps.handleNewLocation(loc)
            val live = gps.telemetry.value
            assertTrue(live.hasValidFix)
            assertEquals(5.8940, live.lat, 0.00001)
            assertEquals(5.6760, live.lng, 0.00001)
            assertEquals(GpsSignalQuality.EXCELLENT, live.signalQuality)
            assertFalse(live.isStale)
        } finally {
            gps.release()
        }
    }

    // 4. Google Encoded Polyline decoding & live distance progression math
    @Test
    fun scenario04_polylineDecodingAndDistanceProgression() {
        // Canonical Google polyline example (`_p~iF~ps|U_ulLnnqC_mqNvxq`@`)
        val decoded = NavigationIntelligenceEngine.decodePolyline("_p~iF~ps|U_ulLnnqC_mqNvxq`@")
        assertEquals(3, decoded.size)
        assertEquals(38.5, decoded[0].lat, 0.001)
        assertEquals(-120.2, decoded[0].lng, 0.001)
        assertEquals(40.7, decoded[1].lat, 0.001)
        assertEquals(-120.95, decoded[1].lng, 0.001)
        assertEquals(43.252, decoded[2].lat, 0.001)
        assertEquals(-126.453, decoded[2].lng, 0.001)

        val d = NavigationIntelligenceEngine.haversineMeters(5.8940, 5.6760, 5.8960, 5.6760)
        assertTrue("Expected ~222m", d in 210.0..235.0)
    }

    // 5. Turn-by-turn step progression & junction anticipation cue
    @Test
    fun scenario05_stepProgressionAndJunctionAnticipationCue() {
        val route = buildSampleRoute()
        val dest = NavWaypoint("dest", "Eze Electronic", "Sapele", 5.8980, 5.6780)
        // Position ~95m before turn point (within 25..150m anticipation band)
        val approachingFix = GpsTelemetry(
            lat = 5.8952,
            lng = 5.6760,
            hasValidFix = true,
            accuracyMeters = 10f,
            speedMps = 8f,
            isStale = false,
            isLocationServiceEnabled = true,
            isPermissionGranted = true
        )
        val eval1 = NavigationIntelligenceEngine.evaluateRouteProgress(
            telemetry = approachingFix,
            route = route,
            destination = dest,
            currentStepIndex = 0,
            consecutiveOffRouteCount = 0,
            lastRerouteTimestampMs = 0L
        )
        assertNotNull(eval1.approachingTurnAnnouncement)
        assertTrue(eval1.approachingTurnAnnouncement!!.contains("Turn right", ignoreCase = true))

        // At step end (<= 28m) advances cleanly to step index 1
        val atTurnFix = approachingFix.copy(lat = 5.89595, lng = 5.6760)
        val eval2 = NavigationIntelligenceEngine.evaluateRouteProgress(
            telemetry = atTurnFix,
            route = route,
            destination = dest,
            currentStepIndex = 0,
            consecutiveOffRouteCount = 0,
            lastRerouteTimestampMs = 0L
        )
        assertEquals(1, eval2.activeStepIndex)
    }

    // 6. Accuracy-gated off-route detection (noisy 60m rejected; 12m x2 confirmed)
    @Test
    fun scenario06_accuracyGatedOffRouteDetection() {
        val route = buildSampleRoute()
        val dest = NavWaypoint("dest", "Eze Electronic", "Sapele", 5.8980, 5.6780)

        // Far off polyline (~220m east), but poor GPS accuracy (60m > 35m cap) -> ignore false deviation
        val noisyFix = GpsTelemetry(
            lat = 5.8950,
            lng = 5.6780,
            hasValidFix = true,
            accuracyMeters = 60f,
            isStale = false,
            isLocationServiceEnabled = true,
            isPermissionGranted = true
        )
        val noisyEval = NavigationIntelligenceEngine.evaluateRouteProgress(
            noisyFix, route, dest, currentStepIndex = 0, consecutiveOffRouteCount = 0, lastRerouteTimestampMs = 0L
        )
        assertFalse(noisyEval.isOffRouteConfirmed)
        assertEquals(0, noisyEval.nextConsecutiveOffRouteCount)

        // Accurate 12m fixes: 1st increments counter to 1 (no reroute yet), 2nd confirms off-route!
        val goodFix = noisyFix.copy(accuracyMeters = 12f)
        val firstDeviation = NavigationIntelligenceEngine.evaluateRouteProgress(
            goodFix, route, dest, currentStepIndex = 0, consecutiveOffRouteCount = 0, lastRerouteTimestampMs = 0L, nowMs = 20_000L
        )
        assertEquals(1, firstDeviation.nextConsecutiveOffRouteCount)
        assertFalse(firstDeviation.isOffRouteConfirmed)

        val secondDeviation = NavigationIntelligenceEngine.evaluateRouteProgress(
            goodFix, route, dest, currentStepIndex = 0, consecutiveOffRouteCount = firstDeviation.nextConsecutiveOffRouteCount, lastRerouteTimestampMs = 0L, nowMs = 23_000L
        )
        assertTrue(secondDeviation.isOffRouteConfirmed)
        assertTrue(secondDeviation.shouldTriggerReroute)
    }

    // 7. Automatic reroute throttling (>= 12s cooldown) & voice cue confirmation
    @Test
    fun scenario07_automaticRerouteCooldownAndVoiceAnnouncement() {
        val route = buildSampleRoute()
        val dest = NavWaypoint("dest", "Eze Electronic", "Sapele", 5.8980, 5.6780)
        val offFix = GpsTelemetry(
            lat = 5.8950,
            lng = 5.6780,
            hasValidFix = true,
            accuracyMeters = 10f,
            isStale = false,
            isLocationServiceEnabled = true,
            isPermissionGranted = true
        )

        // Only 5 seconds after last reroute -> cooldown blocks immediate spam reroute
        val throttled = NavigationIntelligenceEngine.evaluateRouteProgress(
            offFix, route, dest, currentStepIndex = 0, consecutiveOffRouteCount = 1, lastRerouteTimestampMs = 100_000L, nowMs = 105_000L
        )
        assertTrue(throttled.isOffRouteConfirmed)
        assertFalse(throttled.shouldTriggerReroute)

        // 13 seconds after last reroute -> triggers reroute cleanly
        val allowed = NavigationIntelligenceEngine.evaluateRouteProgress(
            offFix, route, dest, currentStepIndex = 0, consecutiveOffRouteCount = 1, lastRerouteTimestampMs = 100_000L, nowMs = 113_000L
        )
        assertTrue(allowed.shouldTriggerReroute)
    }

    // 8. GPS signal loss & recovery behavior
    @Test
    fun scenario08_gpsSignalLossAndRecovery() {
        val route = buildSampleRoute()
        val dest = NavWaypoint("dest", "Eze Electronic", "Sapele", 5.8980, 5.6780)
        val staleLostFix = GpsTelemetry(
            lat = 5.8950,
            lng = 5.6760,
            hasValidFix = true,
            accuracyMeters = 10f,
            isStale = true,
            signalQuality = GpsSignalQuality.LOST
        )
        val lostEval = NavigationIntelligenceEngine.evaluateRouteProgress(
            staleLostFix, route, dest, currentStepIndex = 1, consecutiveOffRouteCount = 1, lastRerouteTimestampMs = 0L
        )
        assertFalse(lostEval.arrivedAtCurrentStop)
        assertFalse(lostEval.isOffRouteConfirmed)
        assertEquals(GpsSignalQuality.LOST, NavigationIntelligenceEngine.classifyGpsQuality(10f, isStale = true, isAvailable = true))

        // Recovery when fresh fix arrives
        assertEquals(GpsSignalQuality.GOOD, NavigationIntelligenceEngine.classifyGpsQuality(18f, isStale = false, isAvailable = true))
    }

    // 9. Live Camera Mode safety notice & camera permission diagnostic check
    @Test
    fun scenario09_liveCameraSafetyBannerAndDiagnosticReport() {
        val app: Application = RuntimeEnvironment.getApplication()
        val prefs = app.getSharedPreferences("nav_test_s9", Context.MODE_PRIVATE).apply { edit().clear().commit() }
        val api = GoogleNavigationApiClient(apiKeyProvider = { "" })
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val coordinator = CelestraNavigationCoordinator(
            appContext = app,
            scope = scope,
            gpsEngine = UnifiedGpsEngine(app, api),
            apiClient = api,
            storage = NavigationStorageHelper(prefs),
            isOnlineProvider = { true },
            onSpeakCue = {},
            onAnalyzeCameraBitmap = { _, _ -> "Stop sign" },
            onVoiceReadyCheck = { true }
        )

        try {
            coordinator.setViewMode(NavViewMode.LIVE_CAMERA)
            assertEquals(NavViewMode.LIVE_CAMERA, coordinator.state.value.viewMode)
            assertTrue(
                coordinator.state.value.safetyWarningBanner.orEmpty()
                    .contains("stationary or passenger", ignoreCase = true)
            )
            val report = coordinator.runSelfDiagnostic()
            assertTrue(report.items.any { it.component.contains("Live Camera") })
            assertTrue(report.items.any { it.state == NavServiceState.REQUIRES_API_KEY_OR_BILLING })
        } finally {
            coordinator.release()
            scope.cancel()
        }
    }

    // 10. Street View metadata historical date parsing & ZERO_RESULTS / missing-key handling
    @Test
    fun scenario10_streetViewHistoricalMetadataParsingAndZeroResults() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/maps/api/streetview/metadata") { exchange ->
            val q = exchange.requestURI.rawQuery.orEmpty()
            val body = if (q.contains("0.0,0.0")) {
                """{"status":"ZERO_RESULTS"}""".toByteArray(Charsets.UTF_8)
            } else {
                JSONObject().apply {
                    put("status", "OK")
                    put("date", "2023-07")
                    put("pano_id", "pano-sapele-01")
                    put("location", JSONObject().put("lat", 5.8980).put("lng", 5.6780))
                }.toString().toByteArray(Charsets.UTF_8)
            }
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()

        try {
            val api = GoogleNavigationApiClient(
                apiKeyProvider = { "AIzaTestValidKey12345" },
                streetViewBaseUrl = "http://127.0.0.1:${server.address.port}"
            )
            val ok = api.fetchStreetViewMetadata(5.8980, 5.6780)
            assertTrue(ok.available)
            assertTrue(ok.isHistoricalImagery)
            assertEquals("2023-07", ok.captureDate)
            assertTrue(ok.statusMessage.contains("Previously Captured", ignoreCase = true))

            val zero = api.fetchStreetViewMetadata(0.0, 0.0)
            assertFalse(zero.available)
            assertTrue(zero.statusMessage.contains("No Street View", ignoreCase = true))

            val noKey = GoogleNavigationApiClient(apiKeyProvider = { "MY_MAPS_API_KEY" })
                .fetchStreetViewMetadata(5.8980, 5.6780)
            assertFalse(noKey.available)
            assertTrue(noKey.statusMessage.contains("MAPS_API_KEY", ignoreCase = true))
        } finally {
            server.stop(0)
        }
    }

    // 11. Nearby landmark / service search along route ("Find the nearest petrol station on my route")
    @Test
    fun scenario11_nearbyServiceSearchAlongRoute() = runBlocking {
        val parsed = NavigationIntelligenceEngine.parseNaturalNavigationRequest(
            "Find the nearest petrol station on my route",
            isNavigating = true
        )
        assertEquals(NavigationIntentType.FIND_NEARBY_ON_ROUTE, parsed?.intentType)
        assertEquals("gas_station", parsed?.nearbyCategory)

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/v1/places:searchNearby") { exchange ->
            val body = JSONObject().apply {
                put("places", JSONArray().apply {
                    put(JSONObject().apply {
                        put("id", "fuel-1")
                        put("displayName", JSONObject().put("text", "NNPC Mega Station"))
                        put("formattedAddress", "Sapele-Benin Rd, Sapele")
                        put("location", JSONObject().put("latitude", 5.8965).put("longitude", 5.6762))
                    })
                })
            }.toString().toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()

        try {
            val api = GoogleNavigationApiClient(
                apiKeyProvider = { "AIzaTestValidKey12345" },
                placesBaseUrl = "http://127.0.0.1:${server.address.port}"
            )
            val res = api.searchNearby("gas_station", 5.8960, 5.6760)
            assertEquals(1, res.candidates.size)
            assertEquals("NNPC Mega Station", res.candidates[0].name)
        } finally {
            server.stop(0)
        }
    }

    // 12. Multi-stop journey parsing, stop arrival pause, and next-stop advancement
    @Test
    fun scenario12_multiStopJourneyParsingAndAdvancement() = runBlocking {
        val parsed = NavigationIntelligenceEngine.parseNaturalNavigationRequest(
            "Take me to UBA Bank, then Sapele Market, and finally Eze Electronic"
        )
        assertNotNull(parsed)
        assertEquals(NavigationIntentType.MULTI_STOP_JOURNEY, parsed?.intentType)
        assertEquals(listOf("UBA Bank", "Sapele Market", "Eze Electronic"), parsed?.stops)

        val app: Application = RuntimeEnvironment.getApplication()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/v1/places:searchText") { exchange ->
            val req = JSONObject(exchange.requestBody.readBytes().toString(Charsets.UTF_8)).getString("textQuery")
            val latLng = when {
                req.contains("UBA", true) -> 5.8950 to 5.6760
                req.contains("Market", true) -> 5.8970 to 5.6770
                else -> 5.8990 to 5.6790
            }
            val body = JSONObject().apply {
                put("places", JSONArray().apply {
                    put(JSONObject().apply {
                        put("id", "id-${req.hashCode()}")
                        put("displayName", JSONObject().put("text", req))
                        put("formattedAddress", "$req, Sapele")
                        put("location", JSONObject().put("latitude", latLng.first).put("longitude", latLng.second))
                    })
                })
            }.toString().toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.createContext("/directions/v2:computeRoutes") { exchange ->
            val body = JSONObject().apply {
                put("routes", JSONArray().apply {
                    put(JSONObject().apply {
                        put("distanceMeters", 450)
                        put("duration", "55s")
                        put("staticDuration", "45s")
                        put("description", "Sapele Rd")
                        put("polyline", JSONObject().put("encodedPolyline", "_p~iF~ps|U_ulLnnqC"))
                        put("legs", JSONArray())
                    })
                })
            }.toString().toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()

        val prefs = app.getSharedPreferences("nav_test_s12", Context.MODE_PRIVATE).apply { edit().clear().commit() }
        val api = GoogleNavigationApiClient(
            apiKeyProvider = { "AIzaTestValidKey12345" },
            placesBaseUrl = "http://127.0.0.1:${server.address.port}",
            routesBaseUrl = "http://127.0.0.1:${server.address.port}"
        )
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val gps = UnifiedGpsEngine(app, api)
        val spokenCues = mutableListOf<String>()
        val coordinator = CelestraNavigationCoordinator(
            appContext = app,
            scope = scope,
            gpsEngine = gps,
            apiClient = api,
            storage = NavigationStorageHelper(prefs),
            isOnlineProvider = { true },
            onSpeakCue = { spokenCues += it },
            onAnalyzeCameraBitmap = { _, _ -> "" },
            onVoiceReadyCheck = { true }
        )

        try {
            // Feed live GPS before starting multi-stop journey
            gps.handleNewLocation(Location("gps").apply {
                latitude = 5.8935
                longitude = 5.6755
                accuracy = 8f
            })
            coordinator.handleNaturalLanguageCommand(
                "Take me to UBA Bank, then Sapele Market, and finally Eze Electronic",
                openUiOnMatch = false
            )
            assertEquals(3, coordinator.state.value.waypoints.size)
            coordinator.startActiveNavigation()
            assertEquals(NavigationPhase.NAVIGATING, coordinator.state.value.phase)

            // Arrive at stop 1 (within 30m)
            gps.handleNewLocation(Location("gps").apply {
                latitude = 5.89505
                longitude = 5.67602
                accuracy = 6f
            })
            delay(50L)
            assertEquals(NavigationPhase.AWAITING_NEXT_STOP, coordinator.state.value.phase)
            assertTrue(spokenCues.any { it.contains("Sapele Market", ignoreCase = true) })

            coordinator.advanceToNextStop()
            delay(150L)
            assertEquals(1, coordinator.state.value.currentWaypointIndex)
            assertEquals("Sapele Market", coordinator.state.value.currentWaypoint?.label)
        } finally {
            coordinator.release()
            scope.cancel()
            server.stop(0)
        }
    }

    // 13. Consent-gated Eternal Route Memory (favorites & trip history delete/clear)
    @Test
    fun scenario13_consentGatedEternalRouteMemory() {
        val app: Application = RuntimeEnvironment.getApplication()
        val prefs = app.getSharedPreferences("nav_test_s13", Context.MODE_PRIVATE).apply { edit().clear().commit() }
        val storage = NavigationStorageHelper(prefs)

        assertFalse(storage.isRememberPlacesConsentGranted())
        assertFalse(storage.isSaveTripHistoryConsentGranted())

        val place = SavedNavPlace("p1", "Home", "Home Sweet Home", "Sapele", 5.89, 5.67)
        val trip = TripHistoryEntry("t1", "Eze Electronic", listOf("Eze Electronic"), 1000L, 2000L, 500.0, "Sapele Rd", true)

        // Blocked while consent is false
        assertTrue(storage.saveFavorite(place).isEmpty())
        assertTrue(storage.recordTrip(trip).isEmpty())

        // Allowed after explicit consent
        storage.setRememberPlacesConsent(true)
        storage.setSaveTripHistoryConsent(true)
        assertEquals(1, storage.saveFavorite(place).size)
        assertEquals(1, storage.recordTrip(trip).size)

        // Delete & clear
        assertTrue(storage.removeFavorite("p1").isEmpty())
        assertTrue(storage.deleteTrip("t1").isEmpty())

        storage.saveFavorite(place)
        assertTrue(storage.clearAllFavorites().isEmpty())
    }

    // 14. Mute toggle enforcement & Travel Brain honest telemetry separation
    @Test
    fun scenario14_navigationMuteEnforcementAndTravelBrainContext() {
        val app: Application = RuntimeEnvironment.getApplication()
        val prefs = app.getSharedPreferences("nav_test_s14", Context.MODE_PRIVATE).apply { edit().clear().commit() }
        val api = GoogleNavigationApiClient(apiKeyProvider = { "" })
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val spokenCues = mutableListOf<String>()
        val coordinator = CelestraNavigationCoordinator(
            appContext = app,
            scope = scope,
            gpsEngine = UnifiedGpsEngine(app, api),
            apiClient = api,
            storage = NavigationStorageHelper(prefs),
            isOnlineProvider = { true },
            onSpeakCue = { spokenCues += it },
            onAnalyzeCameraBitmap = { _, _ -> "" },
            onVoiceReadyCheck = { true }
        )

        try {
            coordinator.toggleVoiceMute()
            assertTrue(coordinator.state.value.muteVoiceAnnouncements)
            coordinator.addStopWaypoint("Home")
            coordinator.stopActiveNavigation(speakGoodbye = true)
            assertTrue("Muted navigation must not emit voice cues", spokenCues.isEmpty())

            val ctx = NavigationIntelligenceEngine.buildTravelBrainPromptContext(
                NavigationUiState(
                    telemetry = GpsTelemetry(lat = 5.894, lng = 5.676, hasValidFix = true, accuracyMeters = 9f, isStale = false, isPermissionGranted = true, isLocationServiceEnabled = true),
                    activeRoute = buildSampleRoute(),
                    waypoints = listOf(NavWaypoint("1", "Eze Electronic", "Sapele", 5.898, 5.678))
                )
            )
            assertTrue(ctx.contains("[CONFIRMED GPS]"))
            assertTrue(ctx.contains("[TRAFFIC ESTIMATE]"))
            assertTrue(ctx.contains("HONESTY RULE"))
        } finally {
            coordinator.release()
            scope.cancel()
        }
    }

    // 15. API failure & unconfigured placeholder key diagnostic reporting
    @Test
    fun scenario15_apiFailureAndPlaceholderKeyDiagnostics() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/directions/v2:computeRoutes") { exchange ->
            val err = """{"error":{"message":"Routes API has not been used in project or billing disabled"}}""".toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(403, err.size.toLong())
            exchange.responseBody.use { it.write(err) }
        }
        server.start()

        try {
            val api403 = GoogleNavigationApiClient(
                apiKeyProvider = { "AIzaValidLookingKey123" },
                routesBaseUrl = "http://127.0.0.1:${server.address.port}"
            )
            val res403 = api403.computeRoutes(5.894, 5.676, 5.898, 5.678)
            assertNull(res403.primaryRoute)
            assertTrue(res403.requiresApiKeyConfig)
            assertTrue(res403.diagnosticMessage.orEmpty().contains("403", ignoreCase = true) || res403.diagnosticMessage.orEmpty().contains("denied", ignoreCase = true))

            val unconfigured = GoogleNavigationApiClient(apiKeyProvider = { "MY_MAPS_API_KEY" })
            assertFalse(unconfigured.isMapsKeyConfigured())
        } finally {
            server.stop(0)
        }
    }

    // 16. Navigation pause/resume snapshot persistence
    @Test
    fun scenario16_pauseResumeSnapshotPersistence() {
        val app: Application = RuntimeEnvironment.getApplication()
        val prefs = app.getSharedPreferences("nav_test_s16", Context.MODE_PRIVATE).apply { edit().clear().commit() }
        val storage = NavigationStorageHelper(prefs)

        val stops = listOf(
            NavWaypoint("1", "UBA Bank", "Sapele", 5.895, 5.676, isCompleted = true),
            NavWaypoint("2", "Eze Electronic", "Sapele", 5.898, 5.678, isCompleted = false)
        )
        storage.saveActiveNavigationSnapshot(stops, 1, NavigationPhase.PAUSED)

        val restored = storage.restoreActiveNavigationSnapshot()
        assertNotNull(restored)
        assertEquals(2, restored!!.first.size)
        assertEquals(1, restored.second)
        assertEquals(NavigationPhase.PAUSED, restored.third)
        assertEquals("Eze Electronic", restored.first[1].label)

        storage.clearActiveNavigationSnapshot()
        assertNull(storage.restoreActiveNavigationSnapshot())
    }

    // 17. Time-limited opt-in live location sharing + immediate STOP SHARING revocation
    @Test
    fun scenario17_liveLocationSharingExpirationAndImmediateStop() {
        val app: Application = RuntimeEnvironment.getApplication()
        val prefs = app.getSharedPreferences("nav_test_s17", Context.MODE_PRIVATE).apply { edit().clear().commit() }
        val api = GoogleNavigationApiClient(apiKeyProvider = { "" })
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val coordinator = CelestraNavigationCoordinator(
            appContext = app,
            scope = scope,
            gpsEngine = UnifiedGpsEngine(app, api),
            apiClient = api,
            storage = NavigationStorageHelper(prefs),
            isOnlineProvider = { true },
            onSpeakCue = {},
            onAnalyzeCameraBitmap = { _, _ -> "" },
            onVoiceReadyCheck = { true }
        )

        try {
            val session = coordinator.startLocationSharing("Brother", 15)
            assertTrue(session.active)
            assertFalse(session.revokedByUser)
            assertFalse(session.isExpired(session.startedAtMs + 60_000L))
            assertTrue(session.isExpired(session.expiresAtMs + 1000L))

            coordinator.stopLocationSharingImmediately()
            val afterStop = coordinator.state.value.shareSession
            assertFalse(afterStop.active)
            assertTrue(afterStop.revokedByUser)
        } finally {
            coordinator.release()
            scope.cancel()
        }
    }
}
