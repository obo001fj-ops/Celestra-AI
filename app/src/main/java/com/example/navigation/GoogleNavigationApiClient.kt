package com.example.navigation

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

data class PlaceSearchResponse(
    val candidates: List<ResolvedPlaceCandidate>,
    val sourceUsed: String,
    val diagnosticMessage: String? = null,
    val requiresApiKeyConfig: Boolean = false
)

data class RouteComputationResponse(
    val primaryRoute: NavigationRoute?,
    val alternatives: List<NavigationRoute> = emptyList(),
    val diagnosticMessage: String? = null,
    val requiresApiKeyConfig: Boolean = false
)

/**
 * Production Google Maps Platform & diagnostic fallback HTTP client for CELESTRA LIVE GPS 3.0.
 * - Uses Places API (New), Routes API v2, Geocoding, and Street View Metadata when MAPS_API_KEY is configured.
 * - Never fabricates Google Traffic or fakes Street View footage.
 * - Base URLs and OkHttpClient are injectable for deterministic JVM unit testing.
 */
class GoogleNavigationApiClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .build(),
    private val apiKeyProvider: () -> String = { BuildConfig.MAPS_API_KEY },
    private val placesBaseUrl: String = "https://places.googleapis.com",
    private val routesBaseUrl: String = "https://routes.googleapis.com",
    private val geocodeBaseUrl: String = "https://maps.googleapis.com",
    private val streetViewBaseUrl: String = "https://maps.googleapis.com",
    private val nominatimBaseUrl: String = "https://nominatim.openstreetmap.org",
    private val osrmBaseUrl: String = "https://router.project-osrm.org"
) {

    fun isMapsKeyConfigured(): Boolean {
        val key = apiKeyProvider().trim()
        return key.isNotBlank() &&
            !key.equals("MY_MAPS_API_KEY", ignoreCase = true) &&
            !key.equals("YOUR_MAPS_API_KEY", ignoreCase = true) &&
            !key.equals("null", ignoreCase = true)
    }

    suspend fun searchPlaces(
        query: String,
        biasLat: Double? = null,
        biasLng: Double? = null,
        context: Context? = null
    ): PlaceSearchResponse = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) {
            return@withContext PlaceSearchResponse(
                candidates = emptyList(),
                sourceUsed = "Input Validation",
                diagnosticMessage = "Please enter a destination name, landmark, or address."
            )
        }

        if (isMapsKeyConfigured()) {
            val googleResp = searchGooglePlacesText(cleanQuery, biasLat, biasLng)
            if (googleResp.candidates.isNotEmpty() || googleResp.diagnosticMessage != null) {
                return@withContext googleResp
            }
        }

        // Honest fallback when MAPS_API_KEY is unconfigured (never used to mask a Google API error)
        val osmCandidates = searchNominatim(cleanQuery, biasLat, biasLng)
        if (osmCandidates.isNotEmpty()) {
            return@withContext PlaceSearchResponse(
                candidates = osmCandidates,
                sourceUsed = "OpenStreetMap Nominatim (Fallback)",
                diagnosticMessage = "Using OSM fallback because MAPS_API_KEY is not configured in Secrets.",
                requiresApiKeyConfig = !isMapsKeyConfigured()
            )
        }

        val geocoderCandidates = if (context != null) searchAndroidGeocoder(cleanQuery, biasLat, biasLng, context) else emptyList()
        PlaceSearchResponse(
            candidates = geocoderCandidates,
            sourceUsed = if (geocoderCandidates.isNotEmpty()) "Android Geocoder (Fallback)" else "Unavailable",
            diagnosticMessage = if (geocoderCandidates.isEmpty()) {
                if (isMapsKeyConfigured()) {
                    "No matching location found for '$cleanQuery'."
                } else {
                    "No matching location found via fallback. Add MAPS_API_KEY in AI Studio Secrets for full Google Places search."
                }
            } else {
                "Using device Geocoder fallback (add MAPS_API_KEY for full Google Places)."
            },
            requiresApiKeyConfig = !isMapsKeyConfigured()
        )
    }

    private fun searchGooglePlacesText(
        query: String,
        biasLat: Double?,
        biasLng: Double?
    ): PlaceSearchResponse {
        val key = apiKeyProvider().trim()
        val payload = JSONObject().apply {
            put("textQuery", query)
            put("maxResultCount", 6)
            if (biasLat != null && biasLng != null) {
                put("locationBias", JSONObject().apply {
                    put("circle", JSONObject().apply {
                        put("center", JSONObject().apply {
                            put("latitude", biasLat)
                            put("longitude", biasLng)
                        })
                        put("radius", 25_000.0)
                    })
                })
            }
        }

        val req = Request.Builder()
            .url("${placesBaseUrl.trimEnd('/')}/v1/places:searchText")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .addHeader("Content-Type", "application/json")
            .addHeader("X-Goog-Api-Key", key)
            .addHeader(
                "X-Goog-FieldMask",
                "places.id,places.displayName,places.formattedAddress,places.location,places.types,places.rating,places.currentOpeningHours.openNow"
            )
            .build()

        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val reason = parseGoogleErrorDetail(bodyStr, resp.code)
                    return@use PlaceSearchResponse(
                        candidates = emptyList(),
                        sourceUsed = "Google Places API (New)",
                        diagnosticMessage = reason,
                        requiresApiKeyConfig = resp.code in listOf(401, 403)
                    )
                }
                val candidates = parseGooglePlacesArray(bodyStr, biasLat, biasLng)
                PlaceSearchResponse(
                    candidates = candidates,
                    sourceUsed = "Google Places API (New)",
                    diagnosticMessage = if (candidates.isEmpty()) "Google Places returned 0 matches for '$query'." else null
                )
            }
        }.getOrElse { ex ->
            PlaceSearchResponse(
                candidates = emptyList(),
                sourceUsed = "Google Places API (New)",
                diagnosticMessage = "Network error contacting Google Places: ${ex.message ?: "connection failed"}"
            )
        }
    }

    suspend fun searchNearby(
        category: String,
        lat: Double,
        lng: Double,
        radiusMeters: Double = 5000.0,
        routePolyline: List<NavLatLng> = emptyList()
    ): PlaceSearchResponse = withContext(Dispatchers.IO) {
        if (isMapsKeyConfigured()) {
            val key = apiKeyProvider().trim()
            val payload = JSONObject().apply {
                put("includedTypes", JSONArray(listOf(category)))
                put("maxResultCount", 8)
                put("locationRestriction", JSONObject().apply {
                    put("circle", JSONObject().apply {
                        put("center", JSONObject().apply {
                            put("latitude", lat)
                            put("longitude", lng)
                        })
                        put("radius", radiusMeters.coerceIn(500.0, 25_000.0))
                    })
                })
            }
            val req = Request.Builder()
                .url("${placesBaseUrl.trimEnd('/')}/v1/places:searchNearby")
                .post(payload.toString().toRequestBody(JSON_MEDIA))
                .addHeader("Content-Type", "application/json")
                .addHeader("X-Goog-Api-Key", key)
                .addHeader(
                    "X-Goog-FieldMask",
                    "places.id,places.displayName,places.formattedAddress,places.location,places.types,places.rating,places.currentOpeningHours.openNow"
                )
                .build()

            val googleResult = runCatching {
                httpClient.newCall(req).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@use PlaceSearchResponse(
                            candidates = emptyList(),
                            sourceUsed = "Google Places Nearby",
                            diagnosticMessage = parseGoogleErrorDetail(bodyStr, resp.code),
                            requiresApiKeyConfig = resp.code in listOf(401, 403)
                        )
                    }
                    val parsed = parseGooglePlacesArray(bodyStr, lat, lng)
                        .sortedBy { c ->
                            if (routePolyline.size >= 2) {
                                NavigationIntelligenceEngine.distanceToPolylineMeters(c.lat, c.lng, routePolyline)
                            } else {
                                c.distanceMetersFromUser ?: Double.MAX_VALUE
                            }
                        }
                    PlaceSearchResponse(
                        candidates = parsed,
                        sourceUsed = "Google Places Nearby",
                        diagnosticMessage = if (parsed.isEmpty()) "No nearby '$category' found within ${(radiusMeters / 1000).toInt()} km." else null
                    )
                }
            }.getOrElse { ex ->
                PlaceSearchResponse(
                    candidates = emptyList(),
                    sourceUsed = "Google Places Nearby",
                    diagnosticMessage = "Network error searching nearby: ${ex.message}"
                )
            }
            return@withContext googleResult
        }

        // Honest Nominatim nearby fallback when key is unconfigured
        val readableTerm = category.replace('_', ' ')
        val fallback = searchNominatim("$readableTerm", lat, lng, boundedLatLng = true)
        PlaceSearchResponse(
            candidates = fallback,
            sourceUsed = "OpenStreetMap Nominatim (Fallback)",
            diagnosticMessage = if (fallback.isEmpty()) {
                "Add MAPS_API_KEY in AI Studio Secrets for real-time Google Places nearby search."
            } else {
                "Showing OSM fallback results (add MAPS_API_KEY for live Google Places hours & ratings)."
            },
            requiresApiKeyConfig = true
        )
    }

    suspend fun computeRoutes(
        originLat: Double,
        originLng: Double,
        destLat: Double,
        destLng: Double,
        intermediates: List<NavWaypoint> = emptyList(),
        includeAlternatives: Boolean = true
    ): RouteComputationResponse = withContext(Dispatchers.IO) {
        if (isMapsKeyConfigured()) {
            return@withContext computeGoogleRoutes(
                originLat, originLng, destLat, destLng, intermediates, includeAlternatives
            )
        }

        // Unconfigured key: attempt honest OSRM preview (no Google Traffic)
        val osrm = computeOsrmFallbackRoute(originLat, originLng, destLat, destLng, intermediates)
        if (osrm != null) {
            RouteComputationResponse(
                primaryRoute = osrm,
                alternatives = emptyList(),
                diagnosticMessage = "Using OSRM fallback preview without live Google Traffic. Configure MAPS_API_KEY in AI Studio Secrets for Google Routes & Traffic.",
                requiresApiKeyConfig = true
            )
        } else {
            RouteComputationResponse(
                primaryRoute = null,
                diagnosticMessage = "Route calculation requires MAPS_API_KEY in Secrets (or an active internet connection for OSRM preview).",
                requiresApiKeyConfig = true
            )
        }
    }

    private fun computeGoogleRoutes(
        originLat: Double,
        originLng: Double,
        destLat: Double,
        destLng: Double,
        intermediates: List<NavWaypoint>,
        includeAlternatives: Boolean
    ): RouteComputationResponse {
        val key = apiKeyProvider().trim()
        val payload = JSONObject().apply {
            put("origin", locationJson(originLat, originLng))
            put("destination", locationJson(destLat, destLng))
            if (intermediates.isNotEmpty()) {
                put("intermediates", JSONArray().apply {
                    intermediates.forEach { wp -> put(locationJson(wp.lat, wp.lng)) }
                })
            }
            put("travelMode", "DRIVE")
            put("routingPreference", "TRAFFIC_AWARE")
            put("computeAlternativeRoutes", includeAlternatives && intermediates.isEmpty())
            put("polylineEncoding", "ENCODED_POLYLINE")
            put("languageCode", "en-US")
            put("units", "METRIC")
        }

        val req = Request.Builder()
            .url("${routesBaseUrl.trimEnd('/')}/directions/v2:computeRoutes")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .addHeader("Content-Type", "application/json")
            .addHeader("X-Goog-Api-Key", key)
            .addHeader(
                "X-Goog-FieldMask",
                "routes.duration,routes.staticDuration,routes.distanceMeters,routes.description," +
                    "routes.polyline.encodedPolyline," +
                    "routes.legs.steps.distanceMeters,routes.legs.steps.staticDuration," +
                    "routes.legs.steps.navigationInstruction,routes.legs.steps.startLocation," +
                    "routes.legs.steps.endLocation,routes.legs.steps.polyline"
            )
            .build()

        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@use RouteComputationResponse(
                        primaryRoute = null,
                        diagnosticMessage = parseGoogleErrorDetail(bodyStr, resp.code),
                        requiresApiKeyConfig = resp.code in listOf(401, 403)
                    )
                }
                val parsed = parseGoogleRoutesArray(bodyStr)
                RouteComputationResponse(
                    primaryRoute = parsed.firstOrNull(),
                    alternatives = parsed.drop(1),
                    diagnosticMessage = if (parsed.isEmpty()) "Google Routes returned no drivable path between these points." else null
                )
            }
        }.getOrElse { ex ->
            RouteComputationResponse(
                primaryRoute = null,
                diagnosticMessage = "Network error contacting Google Routes API: ${ex.message ?: "connection failed"}"
            )
        }
    }

    suspend fun fetchStreetViewMetadata(lat: Double, lng: Double): StreetViewMetadataInfo =
        withContext(Dispatchers.IO) {
            if (!isMapsKeyConfigured()) {
                return@withContext StreetViewMetadataInfo(
                    available = false,
                    lat = lat,
                    lng = lng,
                    isHistoricalImagery = true,
                    statusMessage = "Street View requires MAPS_API_KEY in AI Studio Secrets (Street View Static API enabled)."
                )
            }
            val key = apiKeyProvider().trim()
            val metaUrl = "${streetViewBaseUrl.trimEnd('/')}/maps/api/streetview/metadata?location=$lat,$lng&key=${URLEncoder.encode(key, "UTF-8")}"
            val req = Request.Builder().url(metaUrl).get().build()

            runCatching {
                httpClient.newCall(req).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@use StreetViewMetadataInfo(
                            available = false,
                            lat = lat,
                            lng = lng,
                            isHistoricalImagery = true,
                            statusMessage = parseGoogleErrorDetail(bodyStr, resp.code)
                        )
                    }
                    val obj = JSONObject(bodyStr)
                    val status = obj.optString("status")
                    if (!status.equals("OK", ignoreCase = true)) {
                        return@use StreetViewMetadataInfo(
                            available = false,
                            lat = lat,
                            lng = lng,
                            isHistoricalImagery = true,
                            statusMessage = when (status) {
                                "ZERO_RESULTS" -> "No Street View panorama coverage exists at this location."
                                "REQUEST_DENIED" -> "Street View API request denied (${obj.optString("error_message", "check key & billing")})."
                                else -> "Street View unavailable ($status)."
                            }
                        )
                    }
                    val captureDate = obj.optString("date").takeIf { it.isNotBlank() } ?: "Unknown date"
                    val panoId = obj.optString("pano_id").takeIf { it.isNotBlank() }
                    val locObj = obj.optJSONObject("location")
                    val resolvedLat = locObj?.optDouble("lat", lat) ?: lat
                    val resolvedLng = locObj?.optDouble("lng", lng) ?: lng
                    val imgUrl = "${streetViewBaseUrl.trimEnd('/')}/maps/api/streetview?size=640x360&location=$resolvedLat,$resolvedLng&fov=90&key=${URLEncoder.encode(key, "UTF-8")}"
                    StreetViewMetadataInfo(
                        available = true,
                        panoId = panoId,
                        captureDate = captureDate,
                        imageUrl = imgUrl,
                        lat = resolvedLat,
                        lng = resolvedLng,
                        isHistoricalImagery = true,
                        statusMessage = "Previously Captured Street View Imagery (Captured: $captureDate)"
                    )
                }
            }.getOrElse { ex ->
                StreetViewMetadataInfo(
                    available = false,
                    lat = lat,
                    lng = lng,
                    isHistoricalImagery = true,
                    statusMessage = "Network error loading Street View metadata: ${ex.message}"
                )
            }
        }

    suspend fun reverseGeocodeRoad(lat: Double, lng: Double, context: Context): Pair<String, String> =
        withContext(Dispatchers.IO) {
            // Try Android platform Geocoder first (zero key overhead)
            runCatching {
                if (Geocoder.isPresent()) {
                    val geocoder = Geocoder(context, Locale.getDefault())
                    @Suppress("DEPRECATION")
                    val list = geocoder.getFromLocation(lat, lng, 1)
                    val addr = list?.firstOrNull()
                    if (addr != null) {
                        val road = addr.thoroughfare?.takeIf { it.isNotBlank() }
                            ?: addr.featureName?.takeIf { it.isNotBlank() }
                            ?: ""
                        val city = addr.locality?.takeIf { it.isNotBlank() }
                            ?: addr.subAdminArea?.takeIf { it.isNotBlank() }
                            ?: addr.adminArea.orEmpty()
                        if (road.isNotBlank() || city.isNotBlank()) {
                            return@withContext road to city
                        }
                    }
                }
            }
            if (!isMapsKeyConfigured()) return@withContext "" to ""

            val key = apiKeyProvider().trim()
            val url = "${geocodeBaseUrl.trimEnd('/')}/maps/api/geocode/json?latlng=$lat,$lng&key=${URLEncoder.encode(key, "UTF-8")}"
            val req = Request.Builder().url(url).get().build()
            runCatching {
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use "" to ""
                    val obj = JSONObject(resp.body?.string().orEmpty())
                    val results = obj.optJSONArray("results") ?: return@use "" to ""
                    if (results.length() == 0) return@use "" to ""
                    val comps = results.getJSONObject(0).optJSONArray("address_components") ?: return@use "" to ""
                    var road = ""
                    var locality = ""
                    for (i in 0 until comps.length()) {
                        val c = comps.getJSONObject(i)
                        val types = c.optJSONArray("types")?.toString().orEmpty()
                        if (types.contains("route") && road.isBlank()) {
                            road = c.optString("long_name")
                        } else if ((types.contains("locality") || types.contains("administrative_area_level_2")) && locality.isBlank()) {
                            locality = c.optString("long_name")
                        }
                    }
                    road to locality
                }
            }.getOrDefault("" to "")
        }

    fun runSelfDiagnostic(
        context: Context,
        telemetry: GpsTelemetry,
        isOnline: Boolean,
        voiceReady: Boolean,
        isCameraPermGranted: Boolean
    ): NavSelfDiagnosticReport {
        val items = mutableListOf<NavHealthItem>()
        val missingNotes = mutableListOf<String>()

        val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

        items += when {
            !hasFine && !hasCoarse -> {
                missingNotes += "Grant Precise Location permission on device so CELESTRA can read live GPS coordinates."
                NavHealthItem("Location Permission", NavServiceState.PERMISSION_REQUIRED, "Fine/Coarse location permission not granted.")
            }
            !telemetry.isLocationServiceEnabled -> {
                missingNotes += "Turn on device GPS / Location Services in Android Settings."
                NavHealthItem("GPS Hardware Fix", NavServiceState.DISABLED, "Device Location Services are turned off.")
            }
            !telemetry.hasValidFix || telemetry.isStale ->
                NavHealthItem("GPS Hardware Fix", NavServiceState.DEGRADED_FALLBACK, "Waiting for live satellite/fused fix (${telemetry.signalQuality.label}).")
            else ->
                NavHealthItem("GPS Hardware Fix", NavServiceState.OPERATIONAL, "Live fix (${telemetry.accuracyMeters.toInt()}m accuracy, ${telemetry.signalQuality.label}).")
        }

        val keyOk = isMapsKeyConfigured()
        items += if (keyOk) {
            NavHealthItem("Google Maps / Places / Routes / Street View", NavServiceState.OPERATIONAL, "MAPS_API_KEY is configured. Ensure billing & all 4 APIs are enabled in Google Cloud Console.")
        } else {
            missingNotes += "Add MAPS_API_KEY in AI Studio Secrets and enable Maps SDK for Android, Places API (New), Routes API, and Street View Static API with billing."
            NavHealthItem("Google Maps Platform Key", NavServiceState.REQUIRES_API_KEY_OR_BILLING, "Placeholder MAPS_API_KEY detected; using Canvas vector map & OSM/OSRM fallback without Google Traffic or Street View.")
        }

        items += NavHealthItem(
            "Network Connectivity",
            if (isOnline) NavServiceState.OPERATIONAL else NavServiceState.OFFLINE,
            if (isOnline) "Online for Places, Routes, and AI reasoning." else "Offline: GPS & Compass continue; cloud routing paused."
        )

        items += NavHealthItem(
            "Live Camera Navigation",
            if (isCameraPermGranted) NavServiceState.OPERATIONAL else NavServiceState.PERMISSION_REQUIRED,
            if (isCameraPermGranted) "Camera permission ready (stationary/passenger use)." else "Camera permission required for Live Camera Mode."
        )

        items += NavHealthItem(
            "CELESTRA Single Settings Voice",
            if (voiceReady) NavServiceState.OPERATIONAL else NavServiceState.DEGRADED_FALLBACK,
            if (voiceReady) "Bound exclusively to CELESTRA Settings voice controller." else "Initializing on-device Settings voice engine."
        )

        return NavSelfDiagnosticReport(
            checkedAtMs = System.currentTimeMillis(),
            items = items,
            missingManualSetupNotes = missingNotes
        )
    }

    private fun searchNominatim(
        query: String,
        biasLat: Double?,
        biasLng: Double?,
        boundedLatLng: Boolean = false
    ): List<ResolvedPlaceCandidate> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val viewBoxParam = if (boundedLatLng && biasLat != null && biasLng != null) {
            val d = 0.08
            "&viewbox=${biasLng - d},${biasLat + d},${biasLng + d},${biasLat - d}&bounded=1"
        } else {
            ""
        }
        val url = "${nominatimBaseUrl.trimEnd('/')}/search?q=$encoded&format=json&limit=5$viewBoxParam"
        val req = Request.Builder()
            .url(url)
            .addHeader("User-Agent", "CelestraAndroidNav/3.0")
            .get()
            .build()

        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val arr = JSONArray(resp.body?.string().orEmpty())
                (0 until arr.length()).mapNotNull { idx ->
                    val o = arr.optJSONObject(idx) ?: return@mapNotNull null
                    val lat = o.optString("lat").toDoubleOrNull() ?: return@mapNotNull null
                    val lng = o.optString("lon").toDoubleOrNull() ?: return@mapNotNull null
                    val display = o.optString("display_name")
                    val shortName = display.substringBefore(",").trim().ifBlank { query }
                    val dist = if (biasLat != null && biasLng != null) {
                        NavigationIntelligenceEngine.haversineMeters(biasLat, biasLng, lat, lng)
                    } else null
                    ResolvedPlaceCandidate(
                        placeId = "osm_${o.optString("place_id", idx.toString())}",
                        name = shortName,
                        address = display,
                        lat = lat,
                        lng = lng,
                        types = listOf(o.optString("type", "place")),
                        sourceLabel = "OpenStreetMap Nominatim (Fallback)",
                        distanceMetersFromUser = dist,
                        isVerifiedGooglePlaces = false
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun searchAndroidGeocoder(
        query: String,
        biasLat: Double?,
        biasLng: Double?,
        context: Context
    ): List<ResolvedPlaceCandidate> {
        if (!Geocoder.isPresent()) return emptyList()
        return runCatching {
            val geocoder = Geocoder(context, Locale.getDefault())
            @Suppress("DEPRECATION")
            val results = geocoder.getFromLocationName(query, 5).orEmpty()
            results.mapIndexed { idx, addr ->
                val line = (0..addr.maxAddressLineIndex).mapNotNull { addr.getAddressLine(it) }.joinToString(", ")
                val dist = if (biasLat != null && biasLng != null) {
                    NavigationIntelligenceEngine.haversineMeters(biasLat, biasLng, addr.latitude, addr.longitude)
                } else null
                ResolvedPlaceCandidate(
                    placeId = "geocoder_$idx",
                    name = addr.featureName ?: query,
                    address = line.ifBlank { query },
                    lat = addr.latitude,
                    lng = addr.longitude,
                    sourceLabel = "Android Geocoder (Fallback)",
                    distanceMetersFromUser = dist,
                    isVerifiedGooglePlaces = false
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun computeOsrmFallbackRoute(
        originLat: Double,
        originLng: Double,
        destLat: Double,
        destLng: Double,
        intermediates: List<NavWaypoint>
    ): NavigationRoute? {
        val pts = buildList {
            add("$originLng,$originLat")
            intermediates.forEach { add("${it.lng},${it.lat}") }
            add("$destLng,$destLat")
        }.joinToString(";")
        val url = "${osrmBaseUrl.trimEnd('/')}/route/v1/driving/$pts?overview=full&geometries=polyline&steps=true"
        val req = Request.Builder().url(url).get().build()
        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val root = JSONObject(resp.body?.string().orEmpty())
                val routes = root.optJSONArray("routes") ?: return@use null
                if (routes.length() == 0) return@use null
                val r = routes.getJSONObject(0)
                val dist = r.optDouble("distance", 0.0)
                val dur = r.optDouble("duration", 0.0).toLong()
                val polyStr = r.optString("geometry")
                val decoded = NavigationIntelligenceEngine.decodePolyline(polyStr)
                val legs = r.optJSONArray("legs")
                val stepsList = mutableListOf<RouteStep>()
                if (legs != null) {
                    var stepCounter = 0
                    for (l in 0 until legs.length()) {
                        val leg = legs.getJSONObject(l)
                        val steps = leg.optJSONArray("steps") ?: continue
                        for (s in 0 until steps.length()) {
                            val st = steps.getJSONObject(s)
                            val man = st.optJSONObject("maneuver")
                            val loc = man?.optJSONArray("location")
                            val sLng = loc?.optDouble(0) ?: originLng
                            val sLat = loc?.optDouble(1) ?: originLat
                            val type = man?.optString("type", "turn").orEmpty()
                            val mod = man?.optString("modifier", "").orEmpty()
                            val road = st.optString("name")
                            val instr = buildString {
                                append(type.replaceFirstChar { it.uppercase() })
                                if (mod.isNotBlank()) append(" $mod")
                                if (road.isNotBlank()) append(" onto $road")
                            }.ifBlank { "Continue" }
                            stepsList += RouteStep(
                                index = stepCounter++,
                                instruction = instr,
                                roadName = road,
                                maneuver = "${type}_$mod".uppercase(Locale.US),
                                distanceMeters = st.optDouble("distance", 0.0),
                                durationSeconds = st.optDouble("duration", 0.0).toLong(),
                                startLat = sLat,
                                startLng = sLng,
                                endLat = sLat,
                                endLng = sLng
                            )
                        }
                    }
                }
                NavigationRoute(
                    routeId = "osrm_0",
                    summary = "OSRM Driving Preview",
                    distanceMeters = dist,
                    durationSeconds = dur,
                    durationInTrafficSeconds = null,
                    trafficDelaySeconds = 0L,
                    trafficSummary = "Live traffic unavailable (OSRM preview; configure MAPS_API_KEY for Google Traffic)",
                    polylinePoints = decoded,
                    steps = stepsList,
                    sourceLabel = "OSRM Preview (No Google Traffic)",
                    isTrafficEstimated = false
                )
            }
        }.getOrNull()
    }

    private fun parseGooglePlacesArray(
        bodyStr: String,
        biasLat: Double?,
        biasLng: Double?
    ): List<ResolvedPlaceCandidate> {
        val root = JSONObject(bodyStr)
        val arr = root.optJSONArray("places") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { idx ->
            val p = arr.optJSONObject(idx) ?: return@mapNotNull null
            val loc = p.optJSONObject("location") ?: return@mapNotNull null
            val lat = loc.optDouble("latitude")
            val lng = loc.optDouble("longitude")
            val name = p.optJSONObject("displayName")?.optString("text").orEmpty().ifBlank { "Unnamed Place" }
            val address = p.optString("formattedAddress")
            val typesArr = p.optJSONArray("types")
            val types = if (typesArr != null) {
                (0 until typesArr.length()).map { typesArr.optString(it) }
            } else emptyList()
            val openNow = p.optJSONObject("currentOpeningHours")?.let {
                if (it.has("openNow")) it.optBoolean("openNow") else null
            }
            val dist = if (biasLat != null && biasLng != null) {
                NavigationIntelligenceEngine.haversineMeters(biasLat, biasLng, lat, lng)
            } else null
            ResolvedPlaceCandidate(
                placeId = p.optString("id", "place_$idx"),
                name = name,
                address = address,
                lat = lat,
                lng = lng,
                types = types,
                sourceLabel = "Google Places API (New)",
                distanceMetersFromUser = dist,
                rating = if (p.has("rating")) p.optDouble("rating") else null,
                openNow = openNow,
                isVerifiedGooglePlaces = true
            )
        }
    }

    private fun parseGoogleRoutesArray(bodyStr: String): List<NavigationRoute> {
        val root = JSONObject(bodyStr)
        val arr = root.optJSONArray("routes") ?: return emptyList()
        return (0 until arr.length()).mapIndexed { idx, _ ->
            val r = arr.getJSONObject(idx)
            val distMeters = r.optDouble("distanceMeters", 0.0)
            val durSec = parseProtoDurationSeconds(r.optString("duration"))
            val staticSec = parseProtoDurationSeconds(r.optString("staticDuration")).let { if (it > 0) it else durSec }
            val delaySec = (durSec - staticSec).coerceAtLeast(0L)
            val encoded = r.optJSONObject("polyline")?.optString("encodedPolyline").orEmpty()
            val polyPoints = NavigationIntelligenceEngine.decodePolyline(encoded)
            val summary = r.optString("description").ifBlank { "Google Route ${idx + 1}" }

            val stepsOut = mutableListOf<RouteStep>()
            val legs = r.optJSONArray("legs")
            var stepIdx = 0
            if (legs != null) {
                for (l in 0 until legs.length()) {
                    val stepsArr = legs.getJSONObject(l).optJSONArray("steps") ?: continue
                    for (s in 0 until stepsArr.length()) {
                        val st = stepsArr.getJSONObject(s)
                        val navInstr = st.optJSONObject("navigationInstruction")
                        val instr = navInstr?.optString("instructions").orEmpty().ifBlank { "Continue along route" }
                        val maneuver = navInstr?.optString("maneuver").orEmpty().ifBlank { "STRAIGHT" }
                        val startLatLng = st.optJSONObject("startLocation")?.optJSONObject("latLng")
                        val endLatLng = st.optJSONObject("endLocation")?.optJSONObject("latLng")
                        val stepPoly = st.optJSONObject("polyline")?.optString("encodedPolyline").orEmpty()
                        stepsOut += RouteStep(
                            index = stepIdx++,
                            instruction = instr,
                            roadName = instr.substringAfter("onto ", "").trim(),
                            maneuver = maneuver,
                            distanceMeters = st.optDouble("distanceMeters", 0.0),
                            durationSeconds = parseProtoDurationSeconds(st.optString("staticDuration")),
                            startLat = startLatLng?.optDouble("latitude") ?: 0.0,
                            startLng = startLatLng?.optDouble("longitude") ?: 0.0,
                            endLat = endLatLng?.optDouble("latitude") ?: 0.0,
                            endLng = endLatLng?.optDouble("longitude") ?: 0.0,
                            polylinePoints = if (stepPoly.isNotBlank()) NavigationIntelligenceEngine.decodePolyline(stepPoly) else emptyList()
                        )
                    }
                }
            }

            val trafficMsg = when {
                delaySec >= 600 -> "Heavy traffic (+${delaySec / 60} min estimated delay)"
                delaySec >= 180 -> "Moderate traffic (+${delaySec / 60} min estimated delay)"
                else -> "Light traffic (Google Routes estimate)"
            }

            NavigationRoute(
                routeId = "google_route_$idx",
                summary = summary,
                distanceMeters = distMeters,
                durationSeconds = staticSec,
                durationInTrafficSeconds = durSec,
                trafficDelaySeconds = delaySec,
                trafficSummary = trafficMsg,
                polylinePoints = polyPoints,
                steps = stepsOut,
                sourceLabel = "Google Routes API (Traffic-Aware)",
                isTrafficEstimated = true
            )
        }
    }

    private fun locationJson(lat: Double, lng: Double): JSONObject {
        return JSONObject().apply {
            put("location", JSONObject().apply {
                put("latLng", JSONObject().apply {
                    put("latitude", lat)
                    put("longitude", lng)
                })
            })
        }
    }

    private fun parseProtoDurationSeconds(raw: String): Long {
        if (raw.isBlank()) return 0L
        return raw.trim().removeSuffix("s").toDoubleOrNull()?.toLong() ?: 0L
    }

    private fun parseGoogleErrorDetail(bodyStr: String, code: Int): String {
        val msg = runCatching {
            val obj = JSONObject(bodyStr)
            obj.optJSONObject("error")?.optString("message")
                ?: obj.optString("error_message")
        }.getOrNull().orEmpty()
        return when (code) {
            401, 403 -> "Google API rejected request (HTTP $code): ${msg.ifBlank { "Check MAPS_API_KEY, API restrictions, and billing in Google Cloud." }}"
            429 -> "Google API quota/rate limit exceeded (HTTP 429): ${msg.ifBlank { "Try again shortly." }}"
            else -> "Google API returned HTTP $code: ${msg.ifBlank { "Request failed." }}"
        }
    }

    companion object {
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }
}
