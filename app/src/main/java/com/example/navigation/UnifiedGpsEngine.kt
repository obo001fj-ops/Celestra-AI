package com.example.navigation

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Unified real-time GPS & Compass telemetry engine for CELESTRA LIVE GPS 3.0 & Global Vision.
 * - Uses FusedLocationProviderClient for genuine device GPS fixes (zero fabricated coordinates).
 * - Uses SensorManager (Rotation Vector with Accelerometer+Magnetometer fallback) for live compass azimuth.
 * - Monitors fix freshness with a 12-second stale watchdog -> GpsSignalQuality.LOST until fresh fixes arrive.
 */
class UnifiedGpsEngine(
    context: Context,
    private val apiClient: GoogleNavigationApiClient,
    private val clock: () -> Long = { System.currentTimeMillis() }
) : SensorEventListener {

    private val appContext = context.applicationContext
    private val fusedClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(appContext)
    private val locationManager = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    private val sensorManager = appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _telemetry = MutableStateFlow(GpsTelemetry())
    val telemetry: StateFlow<GpsTelemetry> = _telemetry.asStateFlow()

    private var isLocationStarted = false
    private var isCompassStarted = false
    private var currentHighPrecision = false
    private var watchdogJob: Job? = null
    private var lastGeocodeAtMs = 0L
    private var lastGeocodeLat = 0.0
    private var lastGeocodeLng = 0.0

    private val gravityReading = FloatArray(3)
    private val geomagneticReading = FloatArray(3)
    private var hasGravity = false
    private var hasMagnetic = false

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val loc = result.lastLocation ?: return
            handleNewLocation(loc)
        }
    }

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            appContext, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            appContext, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun isDeviceLocationEnabled(): Boolean {
        return runCatching {
            if (locationManager == null) false
            else locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }.getOrDefault(false)
    }

    fun refreshAvailabilitySnapshot() {
        val perm = hasLocationPermission()
        val enabled = isDeviceLocationEnabled()
        val cur = _telemetry.value
        val quality = NavigationIntelligenceEngine.classifyGpsQuality(
            accuracyMeters = cur.accuracyMeters,
            isStale = cur.isStale,
            isAvailable = perm && enabled && cur.hasValidFix
        )
        _telemetry.value = cur.copy(
            isPermissionGranted = perm,
            isLocationServiceEnabled = enabled,
            signalQuality = if (perm && enabled) quality else GpsSignalQuality.UNAVAILABLE
        )
    }

    @SuppressLint("MissingPermission")
    fun startUpdates(highPrecision: Boolean = true) {
        refreshAvailabilitySnapshot()
        startCompassSensors()
        startWatchdog()

        if (!hasLocationPermission() || !isDeviceLocationEnabled()) {
            return
        }
        if (isLocationStarted && currentHighPrecision == highPrecision) {
            return
        }
        stopLocationCallbackOnly()

        currentHighPrecision = highPrecision
        val intervalMs = if (highPrecision) 2000L else 5000L
        val priority = if (highPrecision) Priority.PRIORITY_HIGH_ACCURACY else Priority.PRIORITY_BALANCED_POWER_ACCURACY

        val request = LocationRequest.Builder(priority, intervalMs)
            .setMinUpdateIntervalMillis(if (highPrecision) 1000L else 2500L)
            .setMinUpdateDistanceMeters(if (highPrecision) 2f else 5f)
            .build()

        runCatching {
            fusedClient.lastLocation.addOnSuccessListener { loc ->
                if (loc != null && !_telemetry.value.hasValidFix) {
                    handleNewLocation(loc)
                }
            }
            fusedClient.requestLocationUpdates(request, locationCallback, Looper.getMainLooper())
            isLocationStarted = true
        }
    }

    fun stopUpdates() {
        stopLocationCallbackOnly()
        stopCompassSensors()
        watchdogJob?.cancel()
        watchdogJob = null
    }

    private fun stopLocationCallbackOnly() {
        if (isLocationStarted) {
            runCatching { fusedClient.removeLocationUpdates(locationCallback) }
            isLocationStarted = false
        }
    }

    private fun startCompassSensors() {
        if (isCompassStarted || sensorManager == null) return
        val rotVector = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (rotVector != null) {
            sensorManager.registerListener(this, rotVector, SensorManager.SENSOR_DELAY_UI)
            isCompassStarted = true
            return
        }
        val accel = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val mag = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        if (accel != null && mag != null) {
            sensorManager.registerListener(this, accel, SensorManager.SENSOR_DELAY_UI)
            sensorManager.registerListener(this, mag, SensorManager.SENSOR_DELAY_UI)
            isCompassStarted = true
        }
    }

    private fun stopCompassSensors() {
        if (isCompassStarted) {
            runCatching { sensorManager?.unregisterListener(this) }
            isCompassStarted = false
        }
    }

    private fun startWatchdog() {
        if (watchdogJob?.isActive == true) return
        watchdogJob = scope.launch {
            while (isActive) {
                delay(3_000L)
                val now = clock()
                val cur = _telemetry.value
                val perm = hasLocationPermission()
                val enabled = isDeviceLocationEnabled()
                if (!perm || !enabled) {
                    _telemetry.value = cur.copy(
                        isPermissionGranted = perm,
                        isLocationServiceEnabled = enabled,
                        isStale = true,
                        signalQuality = GpsSignalQuality.UNAVAILABLE
                    )
                } else if (cur.hasValidFix && (now - cur.timestampMs) > STALE_SIGNAL_THRESHOLD_MS && !cur.isStale) {
                    _telemetry.value = cur.copy(
                        isStale = true,
                        signalQuality = GpsSignalQuality.LOST
                    )
                }
            }
        }
    }

    internal fun handleNewLocation(loc: Location) {
        val now = clock()
        val acc = if (loc.hasAccuracy()) loc.accuracy else 999f
        val speed = if (loc.hasSpeed()) loc.speed else 0f
        val bearing = if (loc.hasBearing()) loc.bearing else null
        val cur = _telemetry.value
        val quality = NavigationIntelligenceEngine.classifyGpsQuality(
            accuracyMeters = acc,
            isStale = false,
            isAvailable = true
        )
        _telemetry.value = cur.copy(
            lat = loc.latitude,
            lng = loc.longitude,
            hasValidFix = true,
            accuracyMeters = acc,
            speedMps = speed,
            bearingDeg = bearing,
            timestampMs = now,
            signalQuality = quality,
            providerSource = "Fused Location (${loc.provider ?: "gps"})",
            isLocationServiceEnabled = true,
            isPermissionGranted = true,
            isStale = false
        )

        val movedMeters = if (lastGeocodeAtMs == 0L) Double.MAX_VALUE
        else NavigationIntelligenceEngine.haversineMeters(lastGeocodeLat, lastGeocodeLng, loc.latitude, loc.longitude)
        if ((now - lastGeocodeAtMs) > 15_000L || movedMeters > 90.0) {
            lastGeocodeAtMs = now
            lastGeocodeLat = loc.latitude
            lastGeocodeLng = loc.longitude
            scope.launch {
                val (road, city) = apiClient.reverseGeocodeRoad(loc.latitude, loc.longitude, appContext)
                if (road.isNotBlank() || city.isNotBlank()) {
                    _telemetry.value = _telemetry.value.copy(
                        currentRoad = road.ifBlank { _telemetry.value.currentRoad },
                        currentLocality = city.ifBlank { _telemetry.value.currentLocality }
                    )
                }
            }
        }
    }

    /**
     * Exposed internally for deterministic JVM unit tests verifying signal-loss recovery & accuracy gating.
     */
    internal fun applySimulatedTestTelemetry(telemetry: GpsTelemetry) {
        _telemetry.value = telemetry
    }

    override fun onSensorChanged(event: SensorEvent?) {
        event ?: return
        when (event.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR -> {
                val rotationMatrix = FloatArray(9)
                val orientation = FloatArray(3)
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                SensorManager.getOrientation(rotationMatrix, orientation)
                val azimuthDeg = ((Math.toDegrees(orientation[0].toDouble()) + 360.0) % 360.0).toFloat()
                updateCompassHeading(azimuthDeg)
            }
            Sensor.TYPE_ACCELEROMETER -> {
                System.arraycopy(event.values, 0, gravityReading, 0, minOf(3, event.values.size))
                hasGravity = true
                computeFallbackOrientation()
            }
            Sensor.TYPE_MAGNETIC_FIELD -> {
                System.arraycopy(event.values, 0, geomagneticReading, 0, minOf(3, event.values.size))
                hasMagnetic = true
                computeFallbackOrientation()
            }
        }
    }

    private fun computeFallbackOrientation() {
        if (!hasGravity || !hasMagnetic) return
        val r = FloatArray(9)
        val i = FloatArray(9)
        if (SensorManager.getRotationMatrix(r, i, gravityReading, geomagneticReading)) {
            val orientation = FloatArray(3)
            SensorManager.getOrientation(r, orientation)
            val azimuthDeg = ((Math.toDegrees(orientation[0].toDouble()) + 360.0) % 360.0).toFloat()
            updateCompassHeading(azimuthDeg)
        }
    }

    private fun updateCompassHeading(azimuthDeg: Float) {
        val prev = _telemetry.value.compassHeadingDeg
        if (kotlin.math.abs(azimuthDeg - prev) >= 1.5f) {
            _telemetry.value = _telemetry.value.copy(compassHeadingDeg = azimuthDeg)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    fun release() {
        stopUpdates()
        scope.cancel()
    }

    companion object {
        const val STALE_SIGNAL_THRESHOLD_MS = 12_000L
    }
}
