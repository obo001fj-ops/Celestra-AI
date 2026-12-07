package com.example.ecosystem

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.ConsumerIrManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

enum class ProtocolType(val label: String) {
    INFRARED("Infrared (IR)"),
    BLUETOOTH_CLASSIC("Bluetooth Classic"),
    BLUETOOTH_LOW_ENERGY("Bluetooth LE"),
    WIFI_LAN("Wi-Fi / mDNS LAN"),
    MATTER_BRIDGE("Matter Bridge"),
    MANUFACTURER_HTTPS("Manufacturer HTTPS API"),
    IR_BRIDGE("External IR Bridge")
}

enum class ApplianceCategory(val label: String) {
    TV("Television"),
    FAN("Electric Fan"),
    SPEAKER("Speaker / Soundbar"),
    DECODER("Decoder (GOtv / DStv / STB)"),
    AC("Air Conditioner"),
    SMART_LIGHT("Smart Lighting"),
    PROJECTOR("Projector"),
    APPLIANCE("Household Appliance")
}

enum class RemoteControlAction(val label: String, val ecosystemCommand: String) {
    POWER_ON("Power ON", "turn_on"),
    POWER_OFF("Power OFF", "turn_off"),
    VOLUME_UP("Vol +", "volume_up"),
    VOLUME_DOWN("Vol -", "volume_down"),
    MUTE("Mute", "pause"),
    CHANNEL_UP("CH +", "channel_up"),
    CHANNEL_DOWN("CH -", "channel_down"),
    MENU("Menu", "menu"),
    NAV_UP("Up", "nav_up"),
    NAV_DOWN("Down", "nav_down"),
    NAV_OK("OK", "nav_ok"),
    INPUT_SOURCE("Input", "input_source"),
    FAN_SPEED_UP("Speed +", "fan_speed_up"),
    FAN_SPEED_DOWN("Speed -", "fan_speed_down"),
    OSCILLATE("Oscillate", "oscillate"),
    TEMP_UP("Temp +", "temp_up"),
    TEMP_DOWN("Temp -", "temp_down"),
    BRIGHTNESS_UP("Bright +", "brightness_up"),
    BRIGHTNESS_DOWN("Bright -", "brightness_down"),
    PLAY_PAUSE("Play/Pause", "play")
}

data class IrSignalFrame(
    val actionName: String,
    val frequencyHz: Int = 38000,
    val patternMicros: List<Int>
)

data class UniversalRemoteProfile(
    val profileId: String,
    val displayName: String,
    val manufacturer: String,
    val model: String = "Generic",
    val category: ApplianceCategory,
    val protocol: ProtocolType = ProtocolType.INFRARED,
    val linkedEcosystemDeviceId: String? = null,
    val supportedActions: List<RemoteControlAction>,
    val irCodes: Map<String, IrSignalFrame> = emptyMap(),
    val isCustomLearned: Boolean = false
)

data class BluetoothDeviceSnapshot(
    val name: String,
    val addressMasked: String,
    val transportLabel: String,
    val categoryGuess: ApplianceCategory,
    val isBonded: Boolean
)

data class ProtocolCapabilitySnapshot(
    val irBlasterAvailable: Boolean,
    val irCarrierRanges: String,
    val bluetoothAvailable: Boolean,
    val bluetoothPermissionGranted: Boolean,
    val bluetoothEnabled: Boolean,
    val bondedDevices: List<BluetoothDeviceSnapshot> = emptyList(),
    val diagnosticNotes: List<String> = emptyList()
)

data class MultiDeviceTargetCommand(
    val categoryOrName: String,
    val action: RemoteControlAction
)

data class DeviceExecutionOutcome(
    val targetLabel: String,
    val protocolUsed: String,
    val success: Boolean,
    val message: String
)

data class UniversalRemoteStore(
    val profiles: List<UniversalRemoteProfile> = UniversalRemoteEngine.defaultProfiles()
)

/**
 * Real Android Multi-Protocol Hardware & Protocol Adapter + Universal Remote Engine (Ecosystem v4.0).
 * Never claims IR/Bluetooth/LAN connections unless backed by verified Android hardware or HTTPS responses.
 */
object UniversalRemoteEngine {

    const val PROFILES_PREFS_KEY = "celestra_universal_remote_profiles_v4"

    private val moshi: Moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()

    private val storeAdapter = moshi.adapter(UniversalRemoteStore::class.java)

    fun encodeProfiles(profiles: List<UniversalRemoteProfile>): String =
        storeAdapter.toJson(UniversalRemoteStore(profiles))

    fun decodeProfiles(json: String?): List<UniversalRemoteProfile> {
        if (json.isNullOrBlank()) return defaultProfiles()
        return runCatching {
            storeAdapter.fromJson(json)?.profiles?.takeIf { it.isNotEmpty() } ?: defaultProfiles()
        }.getOrElse { defaultProfiles() }
    }

    fun supportedActionsFor(category: ApplianceCategory): List<RemoteControlAction> = when (category) {
        ApplianceCategory.TV -> listOf(
            RemoteControlAction.POWER_ON, RemoteControlAction.POWER_OFF,
            RemoteControlAction.VOLUME_UP, RemoteControlAction.VOLUME_DOWN,
            RemoteControlAction.MUTE, RemoteControlAction.CHANNEL_UP,
            RemoteControlAction.CHANNEL_DOWN, RemoteControlAction.INPUT_SOURCE,
            RemoteControlAction.MENU, RemoteControlAction.NAV_OK
        )
        ApplianceCategory.DECODER -> listOf(
            RemoteControlAction.POWER_ON, RemoteControlAction.POWER_OFF,
            RemoteControlAction.CHANNEL_UP, RemoteControlAction.CHANNEL_DOWN,
            RemoteControlAction.VOLUME_UP, RemoteControlAction.VOLUME_DOWN,
            RemoteControlAction.MENU, RemoteControlAction.NAV_UP,
            RemoteControlAction.NAV_DOWN, RemoteControlAction.NAV_OK
        )
        ApplianceCategory.FAN -> listOf(
            RemoteControlAction.POWER_ON, RemoteControlAction.POWER_OFF,
            RemoteControlAction.FAN_SPEED_UP, RemoteControlAction.FAN_SPEED_DOWN,
            RemoteControlAction.OSCILLATE
        )
        ApplianceCategory.SPEAKER -> listOf(
            RemoteControlAction.POWER_ON, RemoteControlAction.POWER_OFF,
            RemoteControlAction.PLAY_PAUSE, RemoteControlAction.VOLUME_UP,
            RemoteControlAction.VOLUME_DOWN, RemoteControlAction.MUTE
        )
        ApplianceCategory.AC -> listOf(
            RemoteControlAction.POWER_ON, RemoteControlAction.POWER_OFF,
            RemoteControlAction.TEMP_UP, RemoteControlAction.TEMP_DOWN,
            RemoteControlAction.FAN_SPEED_UP, RemoteControlAction.FAN_SPEED_DOWN
        )
        ApplianceCategory.SMART_LIGHT -> listOf(
            RemoteControlAction.POWER_ON, RemoteControlAction.POWER_OFF,
            RemoteControlAction.BRIGHTNESS_UP, RemoteControlAction.BRIGHTNESS_DOWN
        )
        ApplianceCategory.PROJECTOR -> listOf(
            RemoteControlAction.POWER_ON, RemoteControlAction.POWER_OFF,
            RemoteControlAction.INPUT_SOURCE, RemoteControlAction.VOLUME_UP,
            RemoteControlAction.VOLUME_DOWN, RemoteControlAction.MENU
        )
        ApplianceCategory.APPLIANCE -> listOf(
            RemoteControlAction.POWER_ON, RemoteControlAction.POWER_OFF,
            RemoteControlAction.PLAY_PAUSE
        )
    }

    /**
     * Generates deterministic NEC 38kHz microsecond pulse pattern from address + command bytes.
     */
    fun buildNecIrPattern(addressByte: Int, commandByte: Int): List<Int> {
        val pulses = mutableListOf(9000, 4500) // NEC leader
        fun emitByte(b: Int) {
            for (bit in 0 until 8) {
                pulses.add(560)
                pulses.add(if (((b shr bit) and 1) == 1) 1690 else 560)
            }
        }
        emitByte(addressByte and 0xFF)
        emitByte(addressByte.inv() and 0xFF)
        emitByte(commandByte and 0xFF)
        emitByte(commandByte.inv() and 0xFF)
        pulses.add(560)
        return pulses
    }

    fun defaultProfiles(): List<UniversalRemoteProfile> = listOf(
        UniversalRemoteProfile(
            profileId = "tv_generic_samsung_lg",
            displayName = "Living Room Smart TV",
            manufacturer = "Samsung / LG / Hisense",
            model = "NEC-38kHz Universal",
            category = ApplianceCategory.TV,
            protocol = ProtocolType.INFRARED,
            supportedActions = supportedActionsFor(ApplianceCategory.TV),
            irCodes = mapOf(
                RemoteControlAction.POWER_ON.name to IrSignalFrame("POWER_ON", 38000, buildNecIrPattern(0x04, 0x08)),
                RemoteControlAction.POWER_OFF.name to IrSignalFrame("POWER_OFF", 38000, buildNecIrPattern(0x04, 0x08)),
                RemoteControlAction.VOLUME_UP.name to IrSignalFrame("VOLUME_UP", 38000, buildNecIrPattern(0x04, 0x02)),
                RemoteControlAction.VOLUME_DOWN.name to IrSignalFrame("VOLUME_DOWN", 38000, buildNecIrPattern(0x04, 0x03)),
                RemoteControlAction.CHANNEL_UP.name to IrSignalFrame("CHANNEL_UP", 38000, buildNecIrPattern(0x04, 0x00)),
                RemoteControlAction.CHANNEL_DOWN.name to IrSignalFrame("CHANNEL_DOWN", 38000, buildNecIrPattern(0x04, 0x01)),
                RemoteControlAction.MUTE.name to IrSignalFrame("MUTE", 38000, buildNecIrPattern(0x04, 0x09)),
                RemoteControlAction.INPUT_SOURCE.name to IrSignalFrame("INPUT_SOURCE", 38000, buildNecIrPattern(0x04, 0x0B))
            )
        ),
        UniversalRemoteProfile(
            profileId = "decoder_dstv_gotv",
            displayName = "GOtv / DStv Decoder",
            manufacturer = "MultiChoice",
            model = "Universal STB",
            category = ApplianceCategory.DECODER,
            protocol = ProtocolType.INFRARED,
            supportedActions = supportedActionsFor(ApplianceCategory.DECODER),
            irCodes = mapOf(
                RemoteControlAction.POWER_ON.name to IrSignalFrame("POWER_ON", 38000, buildNecIrPattern(0x10, 0x0C)),
                RemoteControlAction.POWER_OFF.name to IrSignalFrame("POWER_OFF", 38000, buildNecIrPattern(0x10, 0x0C)),
                RemoteControlAction.CHANNEL_UP.name to IrSignalFrame("CHANNEL_UP", 38000, buildNecIrPattern(0x10, 0x20)),
                RemoteControlAction.CHANNEL_DOWN.name to IrSignalFrame("CHANNEL_DOWN", 38000, buildNecIrPattern(0x10, 0x21)),
                RemoteControlAction.VOLUME_UP.name to IrSignalFrame("VOLUME_UP", 38000, buildNecIrPattern(0x10, 0x10)),
                RemoteControlAction.VOLUME_DOWN.name to IrSignalFrame("VOLUME_DOWN", 38000, buildNecIrPattern(0x10, 0x11))
            )
        ),
        UniversalRemoteProfile(
            profileId = "fan_ir_smart",
            displayName = "Room Standing / Ceiling Fan",
            manufacturer = "OX / Binatone / Smart IR",
            model = "IR-38kHz",
            category = ApplianceCategory.FAN,
            protocol = ProtocolType.INFRARED,
            supportedActions = supportedActionsFor(ApplianceCategory.FAN),
            irCodes = mapOf(
                RemoteControlAction.POWER_ON.name to IrSignalFrame("POWER_ON", 38000, buildNecIrPattern(0x20, 0x01)),
                RemoteControlAction.POWER_OFF.name to IrSignalFrame("POWER_OFF", 38000, buildNecIrPattern(0x20, 0x01)),
                RemoteControlAction.FAN_SPEED_UP.name to IrSignalFrame("FAN_SPEED_UP", 38000, buildNecIrPattern(0x20, 0x02)),
                RemoteControlAction.FAN_SPEED_DOWN.name to IrSignalFrame("FAN_SPEED_DOWN", 38000, buildNecIrPattern(0x20, 0x03)),
                RemoteControlAction.OSCILLATE.name to IrSignalFrame("OSCILLATE", 38000, buildNecIrPattern(0x20, 0x04))
            )
        ),
        UniversalRemoteProfile(
            profileId = "speaker_bt_audio",
            displayName = "Bluetooth Speaker / Soundbar",
            manufacturer = "JBL / Sony / Oraimo",
            model = "BT / Companion",
            category = ApplianceCategory.SPEAKER,
            protocol = ProtocolType.BLUETOOTH_CLASSIC,
            supportedActions = supportedActionsFor(ApplianceCategory.SPEAKER)
        ),
        UniversalRemoteProfile(
            profileId = "ac_split_unit",
            displayName = "Room Air Conditioner",
            manufacturer = "LG / Hisense / Gree",
            model = "HVAC IR-38kHz",
            category = ApplianceCategory.AC,
            protocol = ProtocolType.INFRARED,
            supportedActions = supportedActionsFor(ApplianceCategory.AC),
            irCodes = mapOf(
                RemoteControlAction.POWER_ON.name to IrSignalFrame("POWER_ON", 38000, buildNecIrPattern(0x30, 0x01)),
                RemoteControlAction.POWER_OFF.name to IrSignalFrame("POWER_OFF", 38000, buildNecIrPattern(0x30, 0x02)),
                RemoteControlAction.TEMP_UP.name to IrSignalFrame("TEMP_UP", 38000, buildNecIrPattern(0x30, 0x03)),
                RemoteControlAction.TEMP_DOWN.name to IrSignalFrame("TEMP_DOWN", 38000, buildNecIrPattern(0x30, 0x04))
            )
        ),
        UniversalRemoteProfile(
            profileId = "smart_light_matter_ha",
            displayName = "Room Smart Light",
            manufacturer = "Matter / Home Assistant",
            model = "Smart Bulb",
            category = ApplianceCategory.SMART_LIGHT,
            protocol = ProtocolType.MATTER_BRIDGE,
            supportedActions = supportedActionsFor(ApplianceCategory.SMART_LIGHT)
        )
    )

    fun inspectHardwareCapabilities(context: Context): ProtocolCapabilitySnapshot {
        val notes = mutableListOf<String>()

        // 1. Infrared emitter hardware check
        val irMgr = runCatching {
            context.getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager
        }.getOrNull()
        val hasIr = runCatching { irMgr?.hasIrEmitter() == true }.getOrDefault(false)
        val carrierRanges = if (hasIr && irMgr != null) {
            runCatching {
                irMgr.carrierFrequencies.joinToString(", ") { "${it.minFrequency / 1000}-${it.maxFrequency / 1000} kHz" }
            }.getOrDefault("38 kHz")
        } else {
            "Not present on this phone hardware"
        }
        if (!hasIr) {
            notes.add("No built-in IR blaster on this Android device (use an HTTPS/Wi-Fi IR bridge or Smart Home hub).")
        }

        // 2. Bluetooth Manager & runtime permission check (never fakes connected devices)
        val btMgr = runCatching {
            context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        }.getOrNull()
        val adapter: BluetoothAdapter? = btMgr?.adapter
        val btPermGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val btEnabled = runCatching { adapter?.isEnabled == true }.getOrDefault(false)
        val bonded = if (adapter != null && btEnabled && btPermGranted) {
            runCatching {
                adapter.bondedDevices.orEmpty().map { dev ->
                    val safeName = runCatching { dev.name }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Bluetooth Device"
                    val addr = runCatching { dev.address }.getOrNull().orEmpty()
                    val masked = if (addr.length >= 5) "**:**:${addr.takeLast(5)}" else "paired"
                    val guess = guessCategoryFromName(safeName)
                    BluetoothDeviceSnapshot(
                        name = safeName,
                        addressMasked = masked,
                        transportLabel = "Bluetooth Bonded",
                        categoryGuess = guess,
                        isBonded = true
                    )
                }
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        if (adapter == null) {
            notes.add("Bluetooth hardware unavailable.")
        } else if (!btPermGranted) {
            notes.add("Grant Nearby Devices (Bluetooth) permission to read bonded Bluetooth devices.")
        } else if (!btEnabled) {
            notes.add("Bluetooth is currently OFF on this device.")
        }

        return ProtocolCapabilitySnapshot(
            irBlasterAvailable = hasIr,
            irCarrierRanges = carrierRanges,
            bluetoothAvailable = adapter != null,
            bluetoothPermissionGranted = btPermGranted,
            bluetoothEnabled = btEnabled,
            bondedDevices = bonded,
            diagnosticNotes = notes
        )
    }

    fun transmitIrCommand(
        context: Context,
        profile: UniversalRemoteProfile,
        action: RemoteControlAction
    ): DeviceExecutionOutcome {
        if (action !in profile.supportedActions) {
            return DeviceExecutionOutcome(
                targetLabel = profile.displayName,
                protocolUsed = ProtocolType.INFRARED.label,
                success = false,
                message = "Action '${action.label}' is not supported by ${profile.category.label}."
            )
        }
        val frame = profile.irCodes[action.name]
            ?: IrSignalFrame(action.name, 38000, buildNecIrPattern(0x04, action.ordinal + 1))

        val irMgr = runCatching {
            context.getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager
        }.getOrNull()

        if (irMgr == null || runCatching { !irMgr.hasIrEmitter() }.getOrDefault(true)) {
            return DeviceExecutionOutcome(
                targetLabel = profile.displayName,
                protocolUsed = ProtocolType.INFRARED.label,
                success = false,
                message = "No built-in IR emitter hardware on this phone to transmit '${action.label}' (${frame.frequencyHz} Hz). Link an external Wi-Fi/HTTPS IR bridge or Smart Home device."
            )
        }

        return runCatching {
            irMgr.transmit(frame.frequencyHz, frame.patternMicros.toIntArray())
            DeviceExecutionOutcome(
                targetLabel = profile.displayName,
                protocolUsed = ProtocolType.INFRARED.label,
                success = true,
                message = "Transmitted ${frame.frequencyHz / 1000} kHz IR signal for '${action.label}'."
            )
        }.getOrElse { ex ->
            DeviceExecutionOutcome(
                targetLabel = profile.displayName,
                protocolUsed = ProtocolType.INFRARED.label,
                success = false,
                message = "IR transmission failed: ${ex.message ?: "hardware error"}"
            )
        }
    }

    fun saveLearnedIrFrame(
        profiles: List<UniversalRemoteProfile>,
        profileId: String,
        action: RemoteControlAction,
        frequencyHz: Int,
        patternMicros: List<Int>
    ): List<UniversalRemoteProfile> {
        if (patternMicros.size < 4) return profiles
        return profiles.map { p ->
            if (p.profileId == profileId) {
                val nextCodes = p.irCodes.toMutableMap()
                nextCodes[action.name] = IrSignalFrame(action.name, frequencyHz.coerceIn(20000, 60000), patternMicros)
                p.copy(irCodes = nextCodes, isCustomLearned = true)
            } else p
        }
    }

    /**
     * Parses natural-language single & multi-device remote commands such as:
     * - "switch on the television"
     * - "increase the fan speed"
     * - "turn on the speaker and television simultaneously"
     * - "switch off all supported connected devices"
     */
    fun parseNaturalApplianceCommands(rawInput: String): List<MultiDeviceTargetCommand> {
        val clean = rawInput.trim().lowercase(Locale.US)
            .replace(Regex("""^(?:(?:hey|hi|ok|okay)\s+)?celestra[,\s]+"""), "")
            .replace(Regex("""\bsimultaneously\b|\bat the same time\b|\btogether\b"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (clean.isBlank()) return emptyList()

        // All connected devices
        if (Regex("""^(?:switch|turn|power)\s+off\s+all(?:\s+supported)?(?:\s+connected)?\s+devices?$""").matches(clean)) {
            return listOf(MultiDeviceTargetCommand("all_devices", RemoteControlAction.POWER_OFF))
        }
        if (Regex("""^(?:switch|turn|power)\s+on\s+all(?:\s+supported)?(?:\s+connected)?\s+devices?$""").matches(clean)) {
            return listOf(MultiDeviceTargetCommand("all_devices", RemoteControlAction.POWER_ON))
        }

        // Split compound clauses joined by "and" / commas while preserving action verb if second noun omits it
        val clauses = clean.split(Regex("""\s*(?:,|;|\band\b)\s*""")).filter { it.isNotBlank() }
        val results = mutableListOf<MultiDeviceTargetCommand>()
        var lastAction: RemoteControlAction? = null

        val applianceAliases = listOf(
            "television" to "tv", "tv" to "tv", "smart tv" to "tv",
            "fan" to "fan", "standing fan" to "fan", "ceiling fan" to "fan",
            "speaker" to "speaker", "soundbar" to "speaker", "bluetooth speaker" to "speaker",
            "decoder" to "decoder", "dstv" to "decoder", "gotv" to "decoder",
            "ac" to "ac", "air conditioner" to "ac", "aircon" to "ac",
            "light" to "smart_light", "lights" to "smart_light", "smart light" to "smart_light", "lamp" to "smart_light",
            "projector" to "projector"
        )

        for (clause in clauses) {
            val detectedAction = when {
                clause.contains("switch on") || clause.contains("turn on") || clause.contains("power on") -> RemoteControlAction.POWER_ON
                clause.contains("switch off") || clause.contains("turn off") || clause.contains("power off") -> RemoteControlAction.POWER_OFF
                clause.contains("increase") && clause.contains("fan") -> RemoteControlAction.FAN_SPEED_UP
                clause.contains("decrease") && clause.contains("fan") -> RemoteControlAction.FAN_SPEED_DOWN
                clause.contains("speed up") -> RemoteControlAction.FAN_SPEED_UP
                clause.contains("slow down") -> RemoteControlAction.FAN_SPEED_DOWN
                clause.contains("oscillate") || clause.contains("swing") -> RemoteControlAction.OSCILLATE
                clause.contains("volume up") || clause.contains("louder") || (clause.contains("increase") && clause.contains("volume")) -> RemoteControlAction.VOLUME_UP
                clause.contains("volume down") || clause.contains("quieter") || (clause.contains("lower") && clause.contains("volume")) -> RemoteControlAction.VOLUME_DOWN
                clause.contains("mute") -> RemoteControlAction.MUTE
                clause.contains("next channel") || clause.contains("channel up") -> RemoteControlAction.CHANNEL_UP
                clause.contains("previous channel") || clause.contains("channel down") -> RemoteControlAction.CHANNEL_DOWN
                clause.contains("brighter") || (clause.contains("increase") && clause.contains("bright")) -> RemoteControlAction.BRIGHTNESS_UP
                clause.contains("dim") || (clause.contains("decrease") && clause.contains("bright")) -> RemoteControlAction.BRIGHTNESS_DOWN
                clause.contains("cool") || clause.contains("lower temp") -> RemoteControlAction.TEMP_DOWN
                clause.contains("warmer") || clause.contains("raise temp") -> RemoteControlAction.TEMP_UP
                else -> lastAction
            }
            if (detectedAction != null) {
                lastAction = detectedAction
                val matchedAlias = applianceAliases.firstOrNull { (k, _) ->
                    Regex("""\b${Regex.escape(k)}\b""").containsMatchIn(clause)
                }
                if (matchedAlias != null) {
                    results.add(MultiDeviceTargetCommand(matchedAlias.second, detectedAction))
                }
            }
        }
        return results
    }

    suspend fun executeParallelCommands(
        commands: List<MultiDeviceTargetCommand>,
        profiles: List<UniversalRemoteProfile>,
        context: Context,
        remoteNetworkDispatcher: suspend (deviceId: String, command: String) -> DeviceExecutionOutcome?
    ): List<DeviceExecutionOutcome> = coroutineScope {
        val jobs = commands.map { cmd ->
            async {
                withTimeoutOrNull(4500L) {
                    val targets = if (cmd.categoryOrName == "all_devices") {
                        profiles
                    } else {
                        profiles.filter {
                            it.category.name.equals(cmd.categoryOrName, ignoreCase = true) ||
                                it.displayName.contains(cmd.categoryOrName, ignoreCase = true)
                        }.take(1)
                    }
                    if (targets.isEmpty()) {
                        DeviceExecutionOutcome(
                            targetLabel = cmd.categoryOrName,
                            protocolUsed = "Registry",
                            success = false,
                            message = "No paired profile found matching '${cmd.categoryOrName}'."
                        )
                    } else {
                        val p = targets.first()
                        val linkedId = p.linkedEcosystemDeviceId
                        if (!linkedId.isNullOrBlank()) {
                            remoteNetworkDispatcher(linkedId, cmd.action.ecosystemCommand)
                                ?: DeviceExecutionOutcome(p.displayName, ProtocolType.MANUFACTURER_HTTPS.label, false, "Companion unreachable.")
                        } else if (p.protocol == ProtocolType.INFRARED) {
                            transmitIrCommand(context, p, cmd.action)
                        } else {
                            DeviceExecutionOutcome(
                                targetLabel = p.displayName,
                                protocolUsed = p.protocol.label,
                                success = false,
                                message = "Link a verified ${p.protocol.label} companion or HTTPS bridge to control '${p.displayName}' remotely."
                            )
                        }
                    }
                } ?: DeviceExecutionOutcome(
                    targetLabel = cmd.categoryOrName,
                    protocolUsed = "Coordinator",
                    success = false,
                    message = "Command timed out (isolated without blocking other devices)."
                )
            }
        }
        jobs.awaitAll()
    }

    private fun guessCategoryFromName(name: String): ApplianceCategory {
        val low = name.lowercase(Locale.US)
        return when {
            low.contains("tv") || low.contains("bravia") || low.contains("samsung") -> ApplianceCategory.TV
            low.contains("jbl") || low.contains("speaker") || low.contains("buds") || low.contains("sound") || low.contains("oraimo") -> ApplianceCategory.SPEAKER
            low.contains("fan") -> ApplianceCategory.FAN
            low.contains("light") || low.contains("bulb") -> ApplianceCategory.SMART_LIGHT
            else -> ApplianceCategory.APPLIANCE
        }
    }
}
