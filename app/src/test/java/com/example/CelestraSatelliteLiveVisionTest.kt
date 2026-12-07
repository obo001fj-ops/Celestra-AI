package com.example

import com.example.navigation.ArrivalZoneClassification
import com.example.navigation.AuthorizedTrafficRegistryProvider
import com.example.navigation.EarthObservationService
import com.example.navigation.GoogleNavigationApiClient
import com.example.navigation.GPSNavigationService
import com.example.navigation.GpsSignalQuality
import com.example.navigation.GpsTelemetry
import com.example.navigation.LiveCameraService
import com.example.navigation.NavWaypoint
import com.example.navigation.SatelliteImageryInfo
import com.example.navigation.SatelliteService
import com.example.navigation.StreetViewMetadataInfo
import com.example.navigation.TrafficCameraFeed
import com.example.navigation.TrafficCameraProvider
import com.example.navigation.UnifiedGpsEngine
import com.example.navigation.VisualSourceEngine
import com.example.navigation.VisualSourceType
import com.sun.net.httpserver.HttpServer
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
import java.net.InetSocketAddress

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class CelestraSatelliteLiveVisionTest {

    @Test
    fun satelliteServiceLabelsHistoricalDateAndNeverClaimsLiveVideo() {
        val sat = SatelliteService().buildSatelliteInfo(
            lat = 5.8940,
            lng = 5.6760,
            label = "Sapele",
            isMapsKeyConfigured = false
        )
        assertTrue(sat.available)
        assertTrue(sat.captureDate.isNotBlank())
        assertTrue(sat.note.contains("NOT live video"))
        assertTrue(sat.previewImageUrl?.contains("gibs.earthdata.nasa.gov") == true)
    }

    @Test
    fun visualSourceEnginePrioritizesLiveThenStreetViewThenSatelliteThenMapOnly() {
        val liveCam = TrafficCameraFeed(
            feedId = "cam_1",
            providerName = "TrafficNet",
            locationLabel = "Warri-Sapele Rd",
            lat = 5.89,
            lng = 5.67,
            streamUrl = "https://example.com/cam.m3u8",
            format = "HLS",
            available = true,
            lastCheckedIso = "2026-12-01T10:00:00Z"
        )
        val sv = StreetViewMetadataInfo(
            available = true,
            captureDate = "2025-11",
            imageUrl = "https://maps.googleapis.com/maps/api/streetview?size=640x360"
        )
        val sat = SatelliteService().buildSatelliteInfo(5.89, 5.67, "Sapele")

        val p1 = VisualSourceEngine.selectBestSource(listOf(liveCam), sv, sat)
        assertEquals(VisualSourceType.LIVE_VIDEO, p1.sourceType)
        assertTrue(p1.isLiveFeed)

        val p2 = VisualSourceEngine.selectBestSource(emptyList(), sv, sat)
        assertEquals(VisualSourceType.RECORDED_STREET_IMAGERY, p2.sourceType)
        assertFalse(p2.isLiveFeed)
        assertTrue(p2.disclaimer.contains("NOT live video"))

        val svUnavailable = StreetViewMetadataInfo(available = false)
        val p3 = VisualSourceEngine.selectBestSource(emptyList(), svUnavailable, sat)
        assertEquals(VisualSourceType.SATELLITE_IMAGERY, p3.sourceType)
        assertFalse(p3.isLiveFeed)

        val satEmpty = SatelliteImageryInfo(available = false)
        val p4 = VisualSourceEngine.selectBestSource(emptyList(), svUnavailable, satEmpty)
        assertEquals(VisualSourceType.MAP_ONLY, p4.sourceType)
        assertFalse(p4.isLiveFeed)
    }

    @Test
    fun liveCameraServiceRejectsNonHttpsAndSupportsAuthorizedProviders() = runBlocking {
        val registryProvider = AuthorizedTrafficRegistryProvider(
            registeredFeeds = listOf(
                TrafficCameraFeed(
                    feedId = "insecure_1",
                    providerName = "Test",
                    locationLabel = "Bridge",
                    lat = 5.89,
                    lng = 5.67,
                    streamUrl = "http://insecure.example/stream.jpg"
                )
            )
        )
        val mockVerifiedProvider = object : TrafficCameraProvider {
            override val providerId: String = "verified_test"
            override val providerName: String = "Verified Municipal Cam"
            override suspend fun findNearbyFeeds(lat: Double, lng: Double, radiusKm: Double): List<TrafficCameraFeed> {
                return listOf(
                    TrafficCameraFeed(
                        feedId = "mun_1",
                        providerName = providerName,
                        locationLabel = "Expressway Junction",
                        lat = lat,
                        lng = lng,
                        streamUrl = "https://traffic.example.org/cam.jpg",
                        available = true
                    )
                )
            }
        }
        val liveService = LiveCameraService(listOf(registryProvider))
        liveService.registerProvider(mockVerifiedProvider)

        val feeds = liveService.queryNearbyAuthorizedCameras(5.89, 5.67)
        val insecure = feeds.first { it.feedId == "insecure_1" }
        val verified = feeds.first { it.feedId == "mun_1" }
        assertFalse(insecure.available)
        assertTrue(verified.available)
    }

    @Test
    fun earthObservationServiceSeparatesObservedFromForecastAndHazards() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/v1/forecast") { ex ->
            val json = """
                {
                  "current": {"temperature_2m": 31.4, "cloud_cover": 40, "precipitation": 0.2, "wind_speed_10m": 11.5},
                  "daily": {"precipitation_probability_max": [75], "temperature_2m_max": [33.8]}
                }
            """.trimIndent().toByteArray()
            ex.sendResponseHeaders(200, json.size.toLong())
            ex.responseBody.use { it.write(json) }
        }
        server.createContext("/api/v3/events") { ex ->
            val json = """
                {
                  "events": [
                    {
                      "title": "Regional Flood Watch",
                      "geometry": [{"coordinates": [5.70, 5.95]}]
                    }
                  ]
                }
            """.trimIndent().toByteArray()
            ex.sendResponseHeaders(200, json.size.toLong())
            ex.responseBody.use { it.write(json) }
        }
        server.start()
        try {
            val base = "http://127.0.0.1:${server.address.port}"
            val svc = EarthObservationService(openMeteoBaseUrl = base, nasaEonetBaseUrl = base)
            val report = svc.fetchEarthIntelligence(5.8940, 5.6760, "Sapele")
            assertTrue(report.observedConditions.any { it.contains("[OBSERVED]") && it.contains("31.4") })
            assertTrue(report.forecastAndEstimates.any { it.contains("[FORECAST]") && it.contains("75%") })
            assertTrue(report.hazardAlerts.any { it.contains("Regional Flood Watch") })
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun gpsNavigationServiceClassifiesEntranceVsBuildingVicinityWithoutCameraPermission() {
        val ctx = RuntimeEnvironment.getApplication()
        val navClient = GoogleNavigationApiClient()
        val gps = GPSNavigationService(UnifiedGpsEngine(ctx, navClient))
        val verifiedWp = NavWaypoint("wp1", "Eze Electronic", address = "Sapele", lat = 5.8940, lng = 5.6760, verifiedFromPlaces = true)

        val exactFix = GpsTelemetry(lat = 5.8940, lng = 5.6760, accuracyMeters = 8f, hasValidFix = true, signalQuality = GpsSignalQuality.GOOD)
        assertEquals(ArrivalZoneClassification.VERIFIED_ENTRANCE, gps.evaluateArrivalZone(exactFix, verifiedWp))

        val coarseFix = GpsTelemetry(lat = 5.89415, lng = 5.6761, accuracyMeters = 25f, hasValidFix = true, signalQuality = GpsSignalQuality.FAIR)
        assertEquals(ArrivalZoneClassification.BUILDING_VICINITY, gps.evaluateArrivalZone(coarseFix, verifiedWp))

        val snap = gps.buildSpatialEnvironmentSnapshot(
            telemetry = exactFix.copy(currentRoad = "New Ogorode Road", currentLocality = "Sapele"),
            nearbyPlaces = emptyList(),
            currentStep = null
        )
        assertNotNull(snap.summary)
        assertTrue(snap.summary.contains("New Ogorode Road"))
    }
}
