package com.example.navigation

import com.example.domain.SatellitePresets
import com.example.domain.SatelliteQuery
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * Modular Satellite Imagery Service for CELESTRA Satellite & Live Vision 2.0.
 * - Combines Google Maps Satellite/Hybrid layer metadata with NASA GIBS MODIS / Sentinel descriptors.
 * - Always explicitly labels imagery as recorded satellite imagery (NEVER live video).
 * - Requires zero phone CAMERA permission.
 */
class SatelliteService {

    fun buildSatelliteInfo(
        lat: Double,
        lng: Double,
        label: String = "Current Area",
        isMapsKeyConfigured: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ): SatelliteImageryInfo {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = nowMs
            // NASA GIBS MODIS daily composite is reliably published 2 days behind UTC today
            add(Calendar.DAY_OF_YEAR, -2)
        }
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(cal.time)

        val delta = 0.35
        val q = SatelliteQuery(
            regionName = label,
            west = (lng - delta).coerceIn(-180.0, 179.9),
            south = (lat - delta).coerceIn(-89.9, 89.8),
            east = (lng + delta).coerceIn(-179.9, 180.0),
            north = (lat + delta).coerceIn(-89.8, 89.9),
            observationDate = dateStr
        )
        val gibsUrl = SatellitePresets.buildGibsUrl(q)
        val provider = if (isMapsKeyConfigured) {
            "Google Maps Satellite / Hybrid + NASA GIBS MODIS + Copernicus Sentinel Reference"
        } else {
            "NASA GIBS MODIS Terra TrueColor (Public Earth Observation)"
        }
        return SatelliteImageryInfo(
            available = true,
            provider = provider,
            captureDate = dateStr,
            previewImageUrl = gibsUrl,
            note = "Satellite / Aerial Imagery (captured ~$dateStr). Historical orbital composite — NOT live video."
        )
    }
}

/**
 * Facade over GoogleNavigationApiClient Street View Metadata + Panorama stepping.
 * Explicitly labels Street View as historical/recorded imagery, never live camera video.
 */
class StreetViewService(
    private val apiClient: GoogleNavigationApiClient
) {
    suspend fun fetchStreetView(lat: Double, lng: Double): StreetViewMetadataInfo {
        return apiClient.fetchStreetViewMetadata(lat, lng)
    }

    fun buildSteppedPanoramaUrl(
        lat: Double,
        lng: Double,
        headingDeg: Float,
        pitchDeg: Float = 0f,
        fovDeg: Int = 90
    ): String? {
        if (!apiClient.isMapsKeyConfigured()) return null
        val key = URLEncoder.encode(com.example.BuildConfig.MAPS_API_KEY.trim(), "UTF-8")
        val h = ((headingDeg % 360f) + 360f) % 360f
        val p = pitchDeg.coerceIn(-45f, 45f)
        val f = fovDeg.coerceIn(40, 120)
        return "https://maps.googleapis.com/maps/api/streetview?size=640x360&location=$lat,$lng&heading=${h.toInt()}&pitch=${p.toInt()}&fov=$f&key=$key"
    }
}

/**
 * Modular provider contract for authorized public road/traffic camera feeds (HLS / JPEG / Traffic API).
 * Never scrapes private cameras or bypasses authentication.
 */
interface TrafficCameraProvider {
    val providerId: String
    val providerName: String
    suspend fun findNearbyFeeds(lat: Double, lng: Double, radiusKm: Double = 25.0): List<TrafficCameraFeed>
}

class AuthorizedTrafficRegistryProvider(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build(),
    private val registeredFeeds: List<TrafficCameraFeed> = emptyList()
) : TrafficCameraProvider {
    override val providerId: String = "authorized_public_traffic_registry"
    override val providerName: String = "Authorized Public Traffic Camera Registry"

    override suspend fun findNearbyFeeds(
        lat: Double,
        lng: Double,
        radiusKm: Double
    ): List<TrafficCameraFeed> = withContext(Dispatchers.IO) {
        if (registeredFeeds.isEmpty()) return@withContext emptyList()
        val nowIso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date())

        registeredFeeds.filter { feed ->
            NavigationIntelligenceEngine.haversineMeters(lat, lng, feed.lat, feed.lng) <= radiusKm * 1000.0
        }.map { feed ->
            val reachable = verifyStreamReachable(feed.streamUrl)
            feed.copy(
                available = reachable,
                lastCheckedIso = nowIso,
                statusNote = if (reachable) {
                    "Verified live ${feed.format} stream (${feed.providerName})"
                } else {
                    "Feed offline or unreachable (${feed.providerName})"
                }
            )
        }
    }

    private fun verifyStreamReachable(url: String): Boolean {
        if (!url.startsWith("https://", ignoreCase = true)) return false
        return runCatching {
            val req = Request.Builder().url(url).head().build()
            httpClient.newCall(req).execute().use { resp -> resp.isSuccessful }
        }.getOrDefault(false)
    }
}

/**
 * Modular Live External Traffic Camera service supporting multiple TrafficCameraProviders.
 * Never activates the Android device camera or caches old frames as live.
 */
class LiveCameraService(
    providers: List<TrafficCameraProvider> = listOf(AuthorizedTrafficRegistryProvider())
) {
    private val mutableProviders = providers.toMutableList()

    fun registerProvider(provider: TrafficCameraProvider) {
        if (mutableProviders.none { it.providerId == provider.providerId }) {
            mutableProviders.add(provider)
        }
    }

    suspend fun queryNearbyAuthorizedCameras(
        lat: Double,
        lng: Double,
        radiusKm: Double = 25.0
    ): List<TrafficCameraFeed> {
        val out = mutableListOf<TrafficCameraFeed>()
        for (provider in mutableProviders) {
            runCatching {
                out.addAll(provider.findNearbyFeeds(lat, lng, radiusKm))
            }
        }
        return out
    }
}

/**
 * Earth Observation & Environmental Intelligence Service.
 * Queries open keyless APIs (Open-Meteo current observations/forecast + NASA EONET hazard events).
 * Strictly separates [OBSERVED] data from [FORECAST / ESTIMATE].
 */
class EarthObservationService(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build(),
    private val openMeteoBaseUrl: String = "https://api.open-meteo.com",
    private val nasaEonetBaseUrl: String = "https://eonet.gsfc.nasa.gov"
) {
    suspend fun fetchEarthIntelligence(
        lat: Double,
        lng: Double,
        locationLabel: String
    ): EarthObservationReport = withContext(Dispatchers.IO) {
        val nowIso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date())

        val observed = mutableListOf<String>()
        val forecasts = mutableListOf<String>()
        val hazards = mutableListOf<String>()

        // 1. Open-Meteo weather + cloud cover (separating current observation vs daily forecast)
        runCatching {
            val url = "${openMeteoBaseUrl.trimEnd('/')}/v1/forecast?latitude=$lat&longitude=$lng" +
                "&current=temperature_2m,cloud_cover,precipitation,wind_speed_10m" +
                "&daily=precipitation_probability_max,temperature_2m_max&forecast_days=1&timezone=UTC"
            val req = Request.Builder().url(url).get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    val root = JSONObject(body)
                    root.optJSONObject("current")?.let { cur ->
                        val temp = cur.optDouble("temperature_2m", Double.NaN)
                        val cloud = cur.optInt("cloud_cover", -1)
                        val precip = cur.optDouble("precipitation", 0.0)
                        val wind = cur.optDouble("wind_speed_10m", 0.0)
                        if (!temp.isNaN()) {
                            observed.add("[OBSERVED] Temp ${String.format(Locale.US, "%.1f", temp)}°C • Cloud Cover $cloud% • Precip $precip mm • Wind $wind km/h")
                        }
                    }
                    root.optJSONObject("daily")?.let { daily ->
                        val probArr = daily.optJSONArray("precipitation_probability_max")
                        val maxTempArr = daily.optJSONArray("temperature_2m_max")
                        val prob = probArr?.optInt(0, -1) ?: -1
                        val maxT = maxTempArr?.optDouble(0, Double.NaN) ?: Double.NaN
                        if (prob >= 0 || !maxT.isNaN()) {
                            forecasts.add("[FORECAST] 24h Peak ${if (!maxT.isNaN()) "${maxT}°C" else "N/A"} • Rain probability $prob%")
                        }
                    }
                }
            }
        }

        // 2. NASA EONET open Earth natural hazard / flood / storm / wildfire events within regional radius
        runCatching {
            val eonetUrl = "${nasaEonetBaseUrl.trimEnd('/')}/api/v3/events?status=open&limit=15"
            val req = Request.Builder().url(eonetUrl).get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val events = JSONObject(resp.body?.string().orEmpty()).optJSONArray("events")
                    if (events != null) {
                        for (i in 0 until events.length()) {
                            val ev = events.optJSONObject(i) ?: continue
                            val title = ev.optString("title").trim()
                            val geomArr = ev.optJSONArray("geometry")
                            val firstGeom = geomArr?.optJSONObject(0)
                            val coords = firstGeom?.optJSONArray("coordinates")
                            if (coords != null && coords.length() >= 2) {
                                val evLng = coords.optDouble(0)
                                val evLat = coords.optDouble(1)
                                val distKm = NavigationIntelligenceEngine.haversineMeters(lat, lng, evLat, evLng) / 1000.0
                                if (distKm <= 800.0 && title.isNotBlank()) {
                                    hazards.add("[OBSERVED NASA EONET] $title (${distKm.toInt()} km away)")
                                }
                            }
                        }
                    }
                }
            }
        }

        val statusMsg = when {
            observed.isNotEmpty() || hazards.isNotEmpty() ->
                "Earth Intelligence updated for $locationLabel ($nowIso)."
            else ->
                "Earth Observation APIs temporarily unavailable (offline or restricted network)."
        }

        EarthObservationReport(
            checkedAtIso = nowIso,
            locationLabel = locationLabel,
            observedConditions = observed,
            forecastAndEstimates = forecasts,
            hazardAlerts = hazards,
            statusMessage = statusMsg
        )
    }
}

/**
 * Automatic Visual Source Engine.
 * Priority:
 * 1. Verified LIVE external traffic camera feed -> LIVE_VIDEO
 * 2. Newest available Street View panorama -> RECORDED_STREET_IMAGERY
 * 3. Available Satellite / Aerial imagery -> SATELLITE_IMAGERY
 * 4. Standard vector/tile map -> MAP_ONLY
 *
 * Strictly enforces honest timestamps & labels. Never activates device CAMERA.
 */
object VisualSourceEngine {

    fun selectBestSource(
        trafficCameras: List<TrafficCameraFeed>,
        streetView: StreetViewMetadataInfo,
        satellite: SatelliteImageryInfo
    ): VisualSourceAssessment {
        val liveCam = trafficCameras.firstOrNull { it.available }
        if (liveCam != null) {
            return VisualSourceAssessment(
                sourceType = VisualSourceType.LIVE_VIDEO,
                displayTitle = "${liveCam.providerName}: ${liveCam.locationLabel}",
                captureDateOrTimestamp = liveCam.lastCheckedIso.ifBlank { "Live Stream" },
                isLiveFeed = true,
                disclaimer = "Verified external public ${liveCam.format} stream (NOT device camera).",
                previewImageUrl = liveCam.streamUrl
            )
        }
        if (streetView.available && !streetView.imageUrl.isNullOrBlank()) {
            return VisualSourceAssessment(
                sourceType = VisualSourceType.RECORDED_STREET_IMAGERY,
                displayTitle = "Google Street View Panorama",
                captureDateOrTimestamp = "Captured ${streetView.captureDate ?: "Historical"}",
                isLiveFeed = false,
                disclaimer = "Previously captured Street View imagery — NOT live video.",
                previewImageUrl = streetView.imageUrl
            )
        }
        if (satellite.available && !satellite.previewImageUrl.isNullOrBlank()) {
            return VisualSourceAssessment(
                sourceType = VisualSourceType.SATELLITE_IMAGERY,
                displayTitle = satellite.provider,
                captureDateOrTimestamp = "Composite ${satellite.captureDate}",
                isLiveFeed = false,
                disclaimer = "Orbital satellite / aerial imagery — NOT live video.",
                previewImageUrl = satellite.previewImageUrl
            )
        }
        return VisualSourceAssessment(
            sourceType = VisualSourceType.MAP_ONLY,
            displayTitle = "Navigation Map View",
            captureDateOrTimestamp = "Live GPS Telemetry",
            isLiveFeed = false,
            disclaimer = "Map tiles & vector routing only (no camera/street imagery active)."
        )
    }
}

/**
 * Non-duplicate Spatial & Arrival Intelligence facade reusing UnifiedGpsEngine.
 * Distinguishes VERIFIED_ENTRANCE vs BUILDING_VICINITY accounting for GPS accuracy radius.
 */
class GPSNavigationService(
    private val gpsEngine: UnifiedGpsEngine
) {
    fun currentTelemetry(): GpsTelemetry = gpsEngine.telemetry.value

    fun evaluateArrivalZone(
        telemetry: GpsTelemetry,
        waypoint: NavWaypoint?
    ): ArrivalZoneClassification {
        if (!telemetry.hasValidFix || waypoint == null) return ArrivalZoneClassification.EN_ROUTE
        val distanceMeters = NavigationIntelligenceEngine.haversineMeters(
            telemetry.lat, telemetry.lng, waypoint.lat, waypoint.lng
        )
        val accuracy = telemetry.accuracyMeters.coerceIn(3f, 80f)
        return when {
            waypoint.verifiedFromPlaces && distanceMeters <= 15.0 && accuracy <= 20f ->
                ArrivalZoneClassification.VERIFIED_ENTRANCE
            distanceMeters <= (30.0 + accuracy * 0.4) ->
                ArrivalZoneClassification.BUILDING_VICINITY
            distanceMeters <= 250.0 ->
                ArrivalZoneClassification.APPROACHING
            else ->
                ArrivalZoneClassification.EN_ROUTE
        }
    }

    fun buildSpatialEnvironmentSnapshot(
        telemetry: GpsTelemetry,
        nearbyPlaces: List<ResolvedPlaceCandidate>,
        currentStep: RouteStep?
    ): SpatialEnvironmentSnapshot {
        val headingDeg = telemetry.effectiveHeadingDeg
        val cardinal = cardinalDirection(headingDeg)
        val road = telemetry.currentRoad.ifBlank { currentStep?.roadName.orEmpty() }
        val locality = telemetry.currentLocality
        val junction = currentStep?.instruction?.take(90).orEmpty()
        val summary = buildString {
            if (road.isNotBlank()) append("On $road") else append("Position acquired")
            if (locality.isNotBlank()) append(" ($locality)")
            append(" • Heading $cardinal (${headingDeg.toInt()}°)")
            if (nearbyPlaces.isNotEmpty()) {
                val topLandmark = nearbyPlaces.first().name
                append(" • Near $topLandmark (+${nearbyPlaces.size} POIs)")
            }
        }
        return SpatialEnvironmentSnapshot(
            currentRoad = road,
            locality = locality,
            headingCardinal = cardinal,
            junctionContext = junction,
            nearbyLandmarkCount = nearbyPlaces.size,
            summary = summary
        )
    }

    private fun cardinalDirection(deg: Float): String {
        val norm = ((deg % 360f) + 360f) % 360f
        return when {
            norm < 22.5f || norm >= 337.5f -> "N"
            norm < 67.5f -> "NE"
            norm < 112.5f -> "E"
            norm < 157.5f -> "SE"
            norm < 202.5f -> "S"
            norm < 247.5f -> "SW"
            norm < 292.5f -> "W"
            else -> "NW"
        }
    }
}
