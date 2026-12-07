package com.example.util

import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class GlobalVisionTrackPoint(
    val lat: Double,
    val lng: Double,
    val timestampMs: Long
)

data class GlobalVisionDevice(
    val deviceId: String,
    val lat: Double,
    val lng: Double,
    val lastSeenMs: Long,
    val isLive: Boolean,
    val isSimulated: Boolean = false,
    val authTokenHashPrefix: String = ""
)

data class GlobalVisionState(
    val devices: List<GlobalVisionDevice> = emptyList(),
    val historyByDevice: Map<String, List<GlobalVisionTrackPoint>> = emptyMap()
) {
    val liveCount: Int get() = devices.count { it.isLive }
    val hasSimulatedDevices: Boolean get() = devices.any { it.isSimulated }
}

/**
 * Pure Kotlin state & geospatial calculation engine for CELESTRA Global Vision.
 * Zero simulated telemetry is added on launch; simulated demo nodes are only created
 * when explicitly triggered by the user and flagged with `isSimulated = true`.
 */
object GlobalVisionEngine {

    const val MAX_HISTORY_PER_DEVICE = 500
    private const val EARTH_RADIUS_KM = 6371.0

    fun hashToken(rawToken: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(rawToken.trim().toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun resolveOrGenerateDeviceId(rawInput: String): String {
        val clean = rawInput.trim()
        if (clean.isNotEmpty()) return clean
        val suffix = UUID.randomUUID().toString().replace("-", "").take(4)
        return "device-$suffix"
    }

    fun isTokenValid(rawToken: String): Boolean {
        return rawToken.trim().length >= 4
    }

    fun recordLocation(
        state: GlobalVisionState,
        deviceId: String,
        lat: Double,
        lng: Double,
        isSimulated: Boolean = false,
        authToken: String = "",
        timestampMs: Long = System.currentTimeMillis()
    ): GlobalVisionState {
        val cleanId = deviceId.trim().ifBlank { resolveOrGenerateDeviceId("") }
        val clampedLat = lat.coerceIn(-85.0, 85.0)
        val clampedLng = lng.coerceIn(-180.0, 180.0)
        val hashPrefix = if (authToken.isNotBlank()) hashToken(authToken).take(12) else ""

        val existingIdx = state.devices.indexOfFirst { it.deviceId.equals(cleanId, ignoreCase = true) }
        val resolvedId = if (existingIdx >= 0) state.devices[existingIdx].deviceId else cleanId
        val updatedDevice = GlobalVisionDevice(
            deviceId = resolvedId,
            lat = clampedLat,
            lng = clampedLng,
            lastSeenMs = timestampMs,
            isLive = true,
            isSimulated = isSimulated,
            authTokenHashPrefix = hashPrefix.ifBlank {
                if (existingIdx >= 0) state.devices[existingIdx].authTokenHashPrefix else ""
            }
        )

        val nextDevices = if (existingIdx >= 0) {
            state.devices.toMutableList().apply { set(existingIdx, updatedDevice) }
        } else {
            state.devices + updatedDevice
        }

        val currentHistory = state.historyByDevice[resolvedId].orEmpty()
        val nextHistory = (currentHistory + GlobalVisionTrackPoint(clampedLat, clampedLng, timestampMs))
            .takeLast(MAX_HISTORY_PER_DEVICE)

        return state.copy(
            devices = nextDevices,
            historyByDevice = state.historyByDevice + (resolvedId to nextHistory)
        )
    }

    fun stopLive(state: GlobalVisionState, deviceId: String?): GlobalVisionState {
        if (deviceId.isNullOrBlank()) {
            return state.copy(
                devices = state.devices.map { if (!it.isSimulated) it.copy(isLive = false) else it }
            )
        }
        return state.copy(
            devices = state.devices.map { dev ->
                if (dev.deviceId.equals(deviceId.trim(), ignoreCase = true)) dev.copy(isLive = false) else dev
            }
        )
    }

    fun removeDevice(state: GlobalVisionState, deviceId: String): GlobalVisionState {
        return state.copy(
            devices = state.devices.filterNot { it.deviceId.equals(deviceId.trim(), ignoreCase = true) },
            historyByDevice = state.historyByDevice.filterKeys { !it.equals(deviceId.trim(), ignoreCase = true) }
        )
    }

    fun clearHistory(state: GlobalVisionState): GlobalVisionState {
        return state.copy(historyByDevice = emptyMap())
    }

    /**
     * Explicit opt-in simulation dataset matching the 5 cities in Global Vision spec.
     * Every entry is explicitly tagged with `isSimulated = true`.
     */
    fun addDemoDevices(
        state: GlobalVisionState,
        timestampMs: Long = System.currentTimeMillis()
    ): GlobalVisionState {
        val demos = listOf(
            Triple("Demo-Lagos", 6.5244, 3.3792),
            Triple("Demo-London", 51.5074, -0.1278),
            Triple("Demo-NewYork", 40.7128, -74.0060),
            Triple("Demo-Tokyo", 35.6762, 139.6503),
            Triple("Demo-Paris", 48.8566, 2.3522)
        )
        var next = state
        demos.forEach { (name, lat, lng) ->
            next = recordLocation(
                state = next,
                deviceId = name,
                lat = lat,
                lng = lng,
                isSimulated = true,
                timestampMs = timestampMs
            )
        }
        return next
    }

    fun haversineKm(a: GlobalVisionTrackPoint, b: GlobalVisionTrackPoint): Double {
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLng = Math.toRadians(b.lng - a.lng)
        val rLat1 = Math.toRadians(a.lat)
        val rLat2 = Math.toRadians(b.lat)
        val h = sin(dLat / 2).pow(2) + cos(rLat1) * cos(rLat2) * sin(dLng / 2).pow(2)
        return 2.0 * EARTH_RADIUS_KM * atan2(sqrt(h), sqrt((1.0 - h).coerceAtLeast(0.0)))
    }

    fun totalDistanceKm(points: List<GlobalVisionTrackPoint>): Double {
        if (points.size < 2) return 0.0
        var total = 0.0
        for (i in 1 until points.size) {
            total += haversineKm(points[i - 1], points[i])
        }
        return total
    }

    /**
     * Equirectangular projection from (lat, lng) into normalized [0f, 1f] canvas coordinates.
     */
    fun projectNormalized(lat: Double, lng: Double): Pair<Float, Float> {
        val x = ((lng.coerceIn(-180.0, 180.0) + 180.0) / 360.0).toFloat()
        val y = ((90.0 - lat.coerceIn(-85.0, 85.0)) / 180.0).toFloat()
        return x to y
    }

    fun formatTimestamp(timestampMs: Long): String {
        val sdf = SimpleDateFormat("HH:mm:ss", Locale.US)
        return sdf.format(Date(timestampMs))
    }

    /**
     * Lightweight simplified world landmass polygons (lat, lng) for offline-ready
     * interactive vector world mapping inside Compose Canvas.
     */
    val WORLD_CONTINENT_POLYGONS: List<List<Pair<Double, Double>>> = listOf(
        // North America
        listOf(
            70.0 to -162.0, 71.0 to -130.0, 68.0 to -95.0, 62.0 to -75.0, 52.0 to -56.0,
            45.0 to -64.0, 38.0 to -75.0, 26.0 to -80.0, 29.0 to -90.0, 26.0 to -97.0,
            20.0 to -96.0, 21.0 to -87.0, 15.0 to -84.0, 9.0 to -79.0, 15.0 to -93.0,
            23.0 to -106.0, 32.0 to -117.0, 48.0 to -125.0, 58.0 to -137.0, 61.0 to -165.0
        ),
        // Greenland
        listOf(
            82.0 to -35.0, 77.0 to -18.0, 68.0 to -26.0, 60.0 to -44.0, 70.0 to -54.0,
            78.0 to -70.0, 83.0 to -46.0
        ),
        // South America
        listOf(
            11.0 to -74.0, 10.0 to -62.0, 5.0 to -52.0, -5.0 to -35.0, -15.0 to -39.0,
            -23.0 to -42.0, -34.0 to -53.0, -42.0 to -64.0, -54.0 to -68.0, -52.0 to -75.0,
            -38.0 to -74.0, -18.0 to -71.0, -5.0 to -81.0, 4.0 to -77.0
        ),
        // Europe
        listOf(
            36.0 to -9.0, 43.0 to -9.0, 48.0 to -4.0, 51.0 to 2.0, 55.0 to 8.0,
            60.0 to 5.0, 70.0 to 20.0, 70.0 to 40.0, 60.0 to 55.0, 50.0 to 45.0,
            45.0 to 38.0, 41.0 to 29.0, 37.0 to 23.0, 40.0 to 18.0, 44.0 to 12.0,
            41.0 to 2.0, 36.0 to -5.0
        ),
        // UK & Ireland
        listOf(
            50.0 to -5.5, 55.0 to -5.0, 58.6 to -3.0, 54.5 to -0.5, 51.0 to 1.4
        ),
        // Africa
        listOf(
            35.5 to -6.0, 37.0 to 10.0, 32.0 to 20.0, 31.0 to 32.5, 22.0 to 37.0,
            12.0 to 44.0, 11.8 to 51.0, 2.0 to 45.5, -10.0 to 40.5, -26.0 to 33.0,
            -34.8 to 20.0, -28.0 to 15.5, -15.0 to 12.0, -5.0 to 12.0, 4.0 to 9.5,
            5.0 to 2.0, 5.0 to -8.0, 14.5 to -17.5, 25.0 to -15.0
        ),
        // Madagascar
        listOf(
            -12.0 to 49.2, -16.0 to 50.2, -25.0 to 47.0, -25.0 to 44.0, -16.0 to 45.0
        ),
        // Asia
        listOf(
            41.0 to 29.0, 42.0 to 41.0, 47.0 to 52.0, 58.0 to 60.0, 72.0 to 70.0,
            74.0 to 105.0, 69.0 to 150.0, 66.0 to 176.0, 60.0 to 165.0, 54.0 to 140.0,
            43.0 to 132.0, 35.0 to 129.0, 39.0 to 121.0, 31.0 to 122.0, 22.0 to 114.0,
            20.0 to 106.0, 10.0 to 105.0, 2.0 to 103.5, 10.0 to 98.5, 21.0 to 92.0,
            22.0 to 88.0, 8.0 to 77.5, 23.0 to 68.5, 25.0 to 57.0, 26.0 to 50.0,
            13.0 to 45.0, 29.0 to 35.0, 36.5 to 36.0
        ),
        // Japan
        listOf(
            31.0 to 130.5, 35.5 to 140.0, 43.0 to 145.0, 44.5 to 141.5, 37.0 to 136.5, 33.5 to 130.0
        ),
        // Australia
        listOf(
            -12.0 to 131.0, -12.5 to 142.5, -24.0 to 153.0, -37.5 to 150.0, -38.5 to 141.0,
            -34.0 to 135.0, -32.0 to 126.0, -35.0 to 117.5, -22.0 to 114.0, -15.0 to 124.5
        )
    )
}
