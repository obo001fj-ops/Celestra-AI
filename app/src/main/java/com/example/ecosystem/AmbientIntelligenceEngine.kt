package com.example.ecosystem

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale

enum class AmbientMode(val label: String, val description: String) {
    HOME("Home", "Balanced lights, fan comfort & daily readiness"),
    ENTERTAINMENT("Entertainment", "TV + Speaker + Decoder ready, ambient dim lighting"),
    RELAXATION("Relaxation", "Soft lighting & quiet climate comfort"),
    STUDY("Study", "Bright lighting & distraction-free audio"),
    NIGHT("Night", "Lights off, appliances down & quiet sleep posture"),
    AWAY("Away", "Switch off non-essential appliances & lock paired systems"),
    CUSTOM("Custom", "User-configured personalized room routine")
}

data class AmbientSensorSnapshot(
    val hasTemperatureSensor: Boolean = false,
    val temperatureCelsius: Float? = null,
    val hasLightSensor: Boolean = false,
    val ambientLux: Float? = null,
    val hasMotionSensor: Boolean = false,
    val timePeriodLabel: String = "Day",
    val sampledAtMs: Long = 0L,
    val honestyNote: String = ""
)

data class SuggestedAutomationRule(
    val ruleId: String,
    val title: String,
    val triggerSummary: String,
    val targetActions: List<MultiDeviceTargetCommand>,
    val approved: Boolean = false
)

data class AmbientHistoryEntry(
    val timestampMs: Long,
    val trigger: String,
    val modeName: String,
    val outcomesSummary: String
)

data class AmbientIntelligenceState(
    val activeMode: AmbientMode = AmbientMode.HOME,
    val isPaused: Boolean = false,
    val allowSensorAccess: Boolean = true,
    val allowPatternSuggestions: Boolean = true,
    val manualOverrideActive: Boolean = false,
    val sensorSnapshot: AmbientSensorSnapshot = AmbientSensorSnapshot(),
    val suggestedRules: List<SuggestedAutomationRule> = emptyList(),
    val history: List<AmbientHistoryEntry> = emptyList(),
    val modeActions: Map<String, List<MultiDeviceTargetCommand>> = AmbientIntelligenceEngine.defaultModeActions()
)

/**
 * CELESTRA AMBIENT INTELLIGENCE ENGINE
 * - Reads real Android SensorManager temperature / light / motion sensors (honestly reports missing sensors).
 * - Coordinates customizable room modes & parallel multi-device routines.
 * - Learns pattern suggestions ONLY with user approval; never silently enables automations.
 * - Supports Pause toggle, Manual Override, and full automation history.
 */
object AmbientIntelligenceEngine {

    const val PREFS_KEY = "celestra_ambient_intelligence_v1"

    private val moshi: Moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()
    private val stateAdapter = moshi.adapter(AmbientIntelligenceState::class.java)

    fun encodeState(state: AmbientIntelligenceState): String = stateAdapter.toJson(state)

    fun decodeState(json: String?): AmbientIntelligenceState {
        if (json.isNullOrBlank()) return AmbientIntelligenceState()
        return runCatching { stateAdapter.fromJson(json) ?: AmbientIntelligenceState() }
            .getOrElse { AmbientIntelligenceState() }
    }

    fun defaultModeActions(): Map<String, List<MultiDeviceTargetCommand>> = mapOf(
        AmbientMode.HOME.name to listOf(
            MultiDeviceTargetCommand("smart_light", RemoteControlAction.POWER_ON),
            MultiDeviceTargetCommand("fan", RemoteControlAction.POWER_ON),
            MultiDeviceTargetCommand("speaker", RemoteControlAction.POWER_ON),
            MultiDeviceTargetCommand("tv", RemoteControlAction.POWER_ON)
        ),
        AmbientMode.ENTERTAINMENT.name to listOf(
            MultiDeviceTargetCommand("tv", RemoteControlAction.POWER_ON),
            MultiDeviceTargetCommand("speaker", RemoteControlAction.POWER_ON),
            MultiDeviceTargetCommand("decoder", RemoteControlAction.POWER_ON),
            MultiDeviceTargetCommand("smart_light", RemoteControlAction.BRIGHTNESS_DOWN)
        ),
        AmbientMode.RELAXATION.name to listOf(
            MultiDeviceTargetCommand("smart_light", RemoteControlAction.BRIGHTNESS_DOWN),
            MultiDeviceTargetCommand("fan", RemoteControlAction.FAN_SPEED_DOWN)
        ),
        AmbientMode.STUDY.name to listOf(
            MultiDeviceTargetCommand("smart_light", RemoteControlAction.BRIGHTNESS_UP),
            MultiDeviceTargetCommand("tv", RemoteControlAction.POWER_OFF)
        ),
        AmbientMode.NIGHT.name to listOf(
            MultiDeviceTargetCommand("smart_light", RemoteControlAction.POWER_OFF),
            MultiDeviceTargetCommand("tv", RemoteControlAction.POWER_OFF),
            MultiDeviceTargetCommand("speaker", RemoteControlAction.POWER_OFF)
        ),
        AmbientMode.AWAY.name to listOf(
            MultiDeviceTargetCommand("all_devices", RemoteControlAction.POWER_OFF)
        ),
        AmbientMode.CUSTOM.name to listOf(
            MultiDeviceTargetCommand("smart_light", RemoteControlAction.POWER_ON),
            MultiDeviceTargetCommand("fan", RemoteControlAction.POWER_ON)
        )
    )

    suspend fun sampleHardwareSensors(
        context: Context,
        allowSensors: Boolean
    ): AmbientSensorSnapshot = withContext(Dispatchers.Default) {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val period = when (hour) {
            in 5..11 -> "Morning"
            in 12..16 -> "Afternoon"
            in 17..20 -> "Evening"
            else -> "Night"
        }
        val now = System.currentTimeMillis()
        if (!allowSensors) {
            return@withContext AmbientSensorSnapshot(
                timePeriodLabel = period,
                sampledAtMs = now,
                honestyNote = "Ambient sensor access paused by user."
            )
        }

        val sm = runCatching { context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager }.getOrNull()
        if (sm == null) {
            return@withContext AmbientSensorSnapshot(
                timePeriodLabel = period,
                sampledAtMs = now,
                honestyNote = "Android SensorManager unavailable."
            )
        }

        val tempSensor = sm.getDefaultSensor(Sensor.TYPE_AMBIENT_TEMPERATURE)
        val lightSensor = sm.getDefaultSensor(Sensor.TYPE_LIGHT)
        val motionSensor = sm.getDefaultSensor(Sensor.TYPE_SIGNIFICANT_MOTION) ?: sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        var tempC: Float? = null
        var lux: Float? = null

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent?) {
                val e = event ?: return
                if (e.sensor.type == Sensor.TYPE_AMBIENT_TEMPERATURE && e.values.isNotEmpty()) {
                    tempC = e.values[0]
                } else if (e.sensor.type == Sensor.TYPE_LIGHT && e.values.isNotEmpty()) {
                    lux = e.values[0]
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }

        if (tempSensor != null) runCatching { sm.registerListener(listener, tempSensor, SensorManager.SENSOR_DELAY_NORMAL) }
        if (lightSensor != null) runCatching { sm.registerListener(listener, lightSensor, SensorManager.SENSOR_DELAY_NORMAL) }
        if (tempSensor != null || lightSensor != null) {
            delay(280L)
        }
        runCatching { sm.unregisterListener(listener) }

        val missing = buildList {
            if (tempSensor == null) add("ambient temperature")
            if (lightSensor == null) add("light sensor")
        }
        val note = if (missing.isEmpty()) {
            "Hardware sensors verified."
        } else {
            "Hardware sensor(s) not present on this device: ${missing.joinToString(", ")}."
        }

        AmbientSensorSnapshot(
            hasTemperatureSensor = tempSensor != null,
            temperatureCelsius = tempC,
            hasLightSensor = lightSensor != null,
            ambientLux = lux,
            hasMotionSensor = motionSensor != null,
            timePeriodLabel = period,
            sampledAtMs = now,
            honestyNote = note
        )
    }

    fun parseAmbientRoutineCommand(rawInput: String): AmbientMode? {
        val low = rawInput.trim().lowercase(Locale.US)
            .replace(Regex("""^(?:(?:hey|hi|ok|okay)\s+)?celestra[,\s]+"""), "")
            .trimEnd('.', '!', '?')
        return when {
            low.contains("prepare my room") || low == "home mode" -> AmbientMode.HOME
            low.contains("prepare my entertainment") || low == "entertainment mode" -> AmbientMode.ENTERTAINMENT
            low.contains("make the room comfortable") || low.contains("relaxation mode") || low.contains("relax mode") -> AmbientMode.RELAXATION
            low == "study mode" || low.contains("prepare study") -> AmbientMode.STUDY
            low.startsWith("good night") || low.startsWith("goodnight") || low == "night mode" -> AmbientMode.NIGHT
            low == "away mode" || low.contains("leaving home") -> AmbientMode.AWAY
            low == "custom ambient mode" -> AmbientMode.CUSTOM
            else -> null
        }
    }

    fun evaluateComfortRecommendation(snapshot: AmbientSensorSnapshot): String {
        return buildString {
            append("Environment Check (${snapshot.timePeriodLabel}): ")
            if (snapshot.hasTemperatureSensor && snapshot.temperatureCelsius != null) {
                val t = snapshot.temperatureCelsius
                append("Temp ${String.format(Locale.US, "%.1f", t)}°C. ")
                if (t >= 27f) append("Warm room detected — recommend Fan/AC cooling. ")
            } else {
                append("Hardware room temperature sensor unavailable on this phone. ")
            }
            if (snapshot.hasLightSensor && snapshot.ambientLux != null) {
                val lx = snapshot.ambientLux
                append("Light ${lx.toInt()} lux (${if (lx < 35f) "Dim" else "Lit"}). ")
            }
            append(snapshot.honestyNote)
        }.trim()
    }
}
