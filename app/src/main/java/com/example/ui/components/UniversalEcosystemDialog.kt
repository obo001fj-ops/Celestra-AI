package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLink
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Key
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CelestraBorder
import com.example.ui.theme.CelestraCyan
import com.example.ui.theme.CelestraCyanDark
import com.example.ui.theme.CelestraEmerald
import com.example.ui.theme.CelestraRose
import com.example.ui.theme.CelestraSurface
import com.example.ui.theme.CelestraSurfaceVariant
import com.example.ui.theme.CelestraTextMuted
import com.example.ui.theme.CelestraTextPrimary
import com.example.ui.theme.CelestraTextSecondary
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import com.example.ecosystem.AmbientIntelligenceState
import com.example.ecosystem.AmbientMode
import com.example.ecosystem.ProtocolCapabilitySnapshot
import com.example.ecosystem.RemoteControlAction
import com.example.ecosystem.UniversalRemoteEngine
import com.example.ecosystem.UniversalRemoteProfile
import com.example.util.DeviceEcosystemEngine
import com.example.util.EcosystemState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UniversalEcosystemDialog(
    state: EcosystemState,
    statusBanner: String,
    isBusy: Boolean,
    onRegisterDevice: (deviceId: String, platform: String, endpoint: String, token: String) -> Unit,
    onExecuteCommand: (deviceId: String, command: String) -> Unit,
    onDisconnectDevice: (deviceId: String) -> Unit,
    onCheckSmartHome: (baseUrl: String, accessToken: String) -> Unit,
    onPingServerHub: (hubUrl: String, adminKey: String) -> Unit,
    remoteProfiles: List<UniversalRemoteProfile> = UniversalRemoteEngine.defaultProfiles(),
    protocolCapabilities: ProtocolCapabilitySnapshot? = null,
    ambientState: AmbientIntelligenceState = AmbientIntelligenceState(),
    onExecuteRemoteAction: (profileId: String, action: RemoteControlAction) -> Unit = { _, _ -> },
    onExecuteNaturalRemoteCommand: (String) -> Unit = {},
    onLearnCustomIrCode: (profileId: String, action: RemoteControlAction, addressHex: String, commandHex: String) -> Unit = { _, _, _, _ -> },
    onRefreshProtocols: () -> Unit = {},
    onExecuteAmbientMode: (AmbientMode) -> Unit = {},
    onToggleAmbientPaused: (Boolean) -> Unit = {},
    onToggleAmbientOverride: (Boolean) -> Unit = {},
    onApproveAmbientRule: (String) -> Unit = {},
    onDismissAmbientRule: (String) -> Unit = {},
    onEvaluateAmbientSuggestions: () -> Unit = {},
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }

    // Pair Device inputs
    var deviceIdInput by remember { mutableStateOf("") }
    var selectedPlatform by remember { mutableStateOf("android") }
    var endpointInput by remember { mutableStateOf("https://") }
    var tokenInput by remember { mutableStateOf("") }

    // Smart Home & Optional FastAPI Hub inputs
    var smartHomeUrlInput by remember(state.smartHomeUrl) {
        mutableStateOf(state.smartHomeUrl.ifBlank { "https://" })
    }
    var smartHomeTokenInput by remember { mutableStateOf("") }
    var serverHubUrlInput by remember(state.serverHubUrl) {
        mutableStateOf(state.serverHubUrl.ifBlank { "https://" })
    }
    var adminKeyInput by remember { mutableStateOf("") }

    // Remote & IR tab inputs
    var selectedProfileId by remember(remoteProfiles) {
        mutableStateOf(remoteProfiles.firstOrNull()?.profileId ?: "tv_generic_samsung_lg")
    }
    var naturalRemoteInput by remember { mutableStateOf("") }
    var customIrAddrHex by remember { mutableStateOf("04") }
    var customIrCmdHex by remember { mutableStateOf("08") }
    val btPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        onRefreshProtocols()
    }

    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Hub,
                    contentDescription = "Universal Device Ecosystem",
                    tint = CelestraCyan
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Universal Device Ecosystem v${DeviceEcosystemEngine.VERSION}",
                        color = CelestraTextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    )
                    Text(
                        text = "${state.devices.size} paired • HTTPS + SHA-256 Auth",
                        color = CelestraCyanDark,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (statusBanner.isNotBlank()) {
                    Text(
                        text = statusBanner,
                        color = CelestraCyanDark,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(CelestraSurfaceVariant)
                            .border(1.dp, CelestraCyan.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                            .padding(10.dp)
                            .testTag("ecosystem_status_banner")
                    )
                }

                // Tab selector row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val tabs = listOf(
                        0 to "Devices (${state.devices.size})",
                        1 to "Pair Device",
                        2 to "Smart Home",
                        3 to "Audit (${state.auditHistory.size})",
                        4 to "Remote & IR",
                        5 to "Ambient"
                    )
                    tabs.forEach { (idx, label) ->
                        FilterChip(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            label = { Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CelestraCyanDark,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("ecosystem_tab_$idx")
                        )
                    }
                }

                HorizontalDivider(color = CelestraBorder.copy(alpha = 0.5f))

                when (selectedTab) {
                    0 -> {
                        // DEVICES TAB
                        if (state.devices.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(CelestraSurfaceVariant)
                                    .border(1.dp, CelestraBorder, RoundedCornerShape(12.dp))
                                    .padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Devices,
                                    contentDescription = "No paired devices",
                                    tint = CelestraTextMuted,
                                    modifier = Modifier.size(32.dp)
                                )
                                Text(
                                    text = "No authorized devices registered yet.",
                                    color = CelestraTextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = "Commands only route to devices paired with a valid HTTPS companion endpoint and 32+ char token.",
                                    color = CelestraTextSecondary,
                                    fontSize = 12.sp
                                )
                                Button(
                                    onClick = { selectedTab = 1 },
                                    colors = ButtonDefaults.buttonColors(containerColor = CelestraCyanDark),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("ecosystem_empty_pair_button")
                                ) {
                                    Text("Pair First Device", color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            }
                        } else {
                            state.devices.forEach { device ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(CelestraSurfaceVariant)
                                        .border(1.dp, CelestraBorder, RoundedCornerShape(12.dp))
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${device.deviceId} • ${device.deviceType.uppercase(Locale.US)}",
                                                color = CelestraTextPrimary,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp
                                            )
                                            Text(
                                                text = device.endpoint,
                                                color = CelestraCyanDark,
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                            val seenLabel = device.lastSeenMs?.let { timeFmt.format(Date(it)) } ?: "awaiting companion"
                                            Text(
                                                text = "Status: ${device.lastStatus} • Last seen: $seenLabel",
                                                color = CelestraTextSecondary,
                                                fontSize = 11.sp
                                            )
                                        }
                                        IconButton(
                                            onClick = { onDisconnectDevice(device.deviceId) },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("disconnect_${device.deviceId}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.DeleteOutline,
                                                contentDescription = "Disconnect ${device.deviceId}",
                                                tint = CelestraRose
                                            )
                                        }
                                    }

                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        DeviceEcosystemEngine.PERMITTED_COMMANDS.forEach { cmd ->
                                            OutlinedButton(
                                                onClick = { onExecuteCommand(device.deviceId, cmd) },
                                                enabled = !isBusy,
                                                shape = RoundedCornerShape(8.dp),
                                                border = BorderStroke(1.dp, CelestraCyanDark.copy(alpha = 0.5f)),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("cmd_${device.deviceId}_$cmd")
                                            ) {
                                                Text(
                                                    text = cmd,
                                                    fontSize = 11.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    color = CelestraCyanDark,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        // PAIR DEVICE TAB
                        Text(
                            text = "Register Authorized Companion Device",
                            color = CelestraTextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        OutlinedTextField(
                            value = deviceIdInput,
                            onValueChange = { deviceIdInput = it },
                            label = { Text("Device ID (e.g. office-pc, living-tv)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ecosystem_device_id_input")
                        )

                        Text(
                            text = "Platform",
                            color = CelestraTextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            DeviceEcosystemEngine.SUPPORTED_PLATFORMS.forEach { plat ->
                                FilterChip(
                                    selected = selectedPlatform == plat,
                                    onClick = { selectedPlatform = plat },
                                    label = { Text(plat, fontSize = 11.sp) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                        Text(
                            text = DeviceEcosystemEngine.platformIntegrationNote(selectedPlatform),
                            color = CelestraTextMuted,
                            fontSize = 11.sp
                        )

                        OutlinedTextField(
                            value = endpointInput,
                            onValueChange = { endpointInput = it },
                            label = { Text("HTTPS Companion Endpoint (https://...)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ecosystem_endpoint_input")
                        )

                        OutlinedTextField(
                            value = tokenInput,
                            onValueChange = { tokenInput = it },
                            label = { Text("Device Secret Token (32+ chars, stored SHA-256)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ecosystem_token_input")
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                onClick = { tokenInput = DeviceEcosystemEngine.generateSecureToken(36) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("ecosystem_generate_token_button")
                            ) {
                                Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Generate Token", fontSize = 12.sp)
                            }
                            Button(
                                onClick = {
                                    onRegisterDevice(deviceIdInput, selectedPlatform, endpointInput, tokenInput)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = CelestraCyanDark),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("ecosystem_register_button")
                            ) {
                                Icon(Icons.Default.AddLink, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Register", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }

                    2 -> {
                        // SMART HOME & ECOSYSTEM HUB TAB
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Home, contentDescription = null, tint = CelestraCyan, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Home Assistant Smart Home (HTTPS)",
                                color = CelestraTextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }
                        OutlinedTextField(
                            value = smartHomeUrlInput,
                            onValueChange = { smartHomeUrlInput = it },
                            label = { Text("Home Assistant Base URL (https://...)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ecosystem_smarthome_url_input")
                        )
                        OutlinedTextField(
                            value = smartHomeTokenInput,
                            onValueChange = { smartHomeTokenInput = it },
                            label = { Text("Long-Lived Access Token") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ecosystem_smarthome_token_input")
                        )
                        Button(
                            onClick = { onCheckSmartHome(smartHomeUrlInput, smartHomeTokenInput) },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = CelestraEmerald),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("ecosystem_smarthome_test_button")
                        ) {
                            Text("Verify Smart Home Connection", color = Color.White, fontWeight = FontWeight.Bold)
                        }

                        HorizontalDivider(color = CelestraBorder.copy(alpha = 0.5f))

                        Text(
                            text = "Optional Remote FastAPI Ecosystem Server",
                            color = CelestraTextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        OutlinedTextField(
                            value = serverHubUrlInput,
                            onValueChange = { serverHubUrlInput = it },
                            label = { Text("Server Hub HTTPS URL (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = adminKeyInput,
                            onValueChange = { adminKeyInput = it },
                            label = { Text("X-Admin-Key (session only, never stored plain)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedButton(
                            onClick = { onPingServerHub(serverHubUrlInput, adminKeyInput) },
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Text("Check Hub Health", fontWeight = FontWeight.Bold)
                        }
                    }

                    3 -> {
                        // AUDIT LOG TAB
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.History, contentDescription = null, tint = CelestraCyan, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Device Command & Pairing Audit History",
                                color = CelestraTextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }
                        if (state.auditHistory.isEmpty()) {
                            Text(
                                text = "No ecosystem events logged yet.",
                                color = CelestraTextSecondary,
                                fontSize = 12.sp
                            )
                        } else {
                            state.auditHistory.take(40).forEach { entry ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(CelestraSurfaceVariant)
                                        .border(1.dp, CelestraBorder, RoundedCornerShape(8.dp))
                                        .padding(10.dp)
                                ) {
                                    Text(
                                        text = "${entry.deviceId} • ${entry.action.uppercase(Locale.US)} (${timeFmt.format(Date(entry.timestampMs))})",
                                        color = CelestraTextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                    Text(
                                        text = entry.result,
                                        color = CelestraTextSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }

                    4 -> {
                        // UNIVERSAL REMOTE & IR / BLUETOOTH PROTOCOL ADAPTER TAB
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.SettingsRemote, contentDescription = null, tint = CelestraCyan, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Universal Remote & Protocols (v4.0)",
                                    color = CelestraTextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }
                            TextButton(
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                        btPermissionLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.BLUETOOTH_CONNECT,
                                                Manifest.permission.BLUETOOTH_SCAN
                                            )
                                        )
                                    } else {
                                        onRefreshProtocols()
                                    }
                                },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("ecosystem_scan_protocols_button")
                            ) {
                                Icon(Icons.Default.Bluetooth, contentDescription = null, tint = CelestraCyanDark, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Scan HW", fontSize = 11.sp, color = CelestraCyanDark, fontWeight = FontWeight.Bold)
                            }
                        }

                        if (protocolCapabilities != null) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(CelestraSurfaceVariant)
                                    .border(1.dp, CelestraBorder, RoundedCornerShape(10.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "IR Blaster: ${if (protocolCapabilities.irBlasterAvailable) "PRESENT (${protocolCapabilities.irCarrierRanges})" else "Not present"} • BT Bonded: ${protocolCapabilities.bondedDevices.size}",
                                    color = CelestraTextPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                protocolCapabilities.diagnosticNotes.forEach { note ->
                                    Text(text = "• $note", color = CelestraTextMuted, fontSize = 10.sp)
                                }
                            }
                        }

                        // Natural Language Multi-Device Command
                        OutlinedTextField(
                            value = naturalRemoteInput,
                            onValueChange = { naturalRemoteInput = it },
                            label = { Text("Command (e.g. Turn on speaker and television)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("ecosystem_nl_remote_input")
                        )
                        Button(
                            onClick = {
                                if (naturalRemoteInput.isNotBlank()) {
                                    onExecuteNaturalRemoteCommand(naturalRemoteInput.trim())
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CelestraCyanDark),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ecosystem_nl_remote_run")
                        ) {
                            Text("Execute Parallel Remote Command", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }

                        // Profile selector
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            remoteProfiles.forEach { prof ->
                                FilterChip(
                                    selected = selectedProfileId == prof.profileId,
                                    onClick = { selectedProfileId = prof.profileId },
                                    label = { Text(prof.displayName, fontSize = 11.sp) },
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("remote_profile_${prof.profileId}")
                                )
                            }
                        }

                        val activeProfile = remoteProfiles.firstOrNull { it.profileId == selectedProfileId }
                            ?: remoteProfiles.firstOrNull()
                        if (activeProfile != null) {
                            Text(
                                text = "${activeProfile.category.label} (${activeProfile.protocol.label})${if (activeProfile.isCustomLearned) " • Custom IR" else ""}",
                                color = CelestraCyanDark,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                activeProfile.supportedActions.forEach { act ->
                                    OutlinedButton(
                                        onClick = { onExecuteRemoteAction(activeProfile.profileId, act) },
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, CelestraCyanDark.copy(alpha = 0.5f)),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("remote_action_${act.name}")
                                    ) {
                                        Text(act.label, fontSize = 11.sp, color = CelestraCyanDark, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }

                            HorizontalDivider(color = CelestraBorder.copy(alpha = 0.4f))
                            Text(
                                text = "Learn / Save Custom NEC IR Code (38 kHz)",
                                color = CelestraTextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedTextField(
                                    value = customIrAddrHex,
                                    onValueChange = { customIrAddrHex = it.take(4) },
                                    label = { Text("Addr Hex") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = customIrCmdHex,
                                    onValueChange = { customIrCmdHex = it.take(4) },
                                    label = { Text("Cmd Hex") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    onClick = {
                                        onLearnCustomIrCode(
                                            activeProfile.profileId,
                                            activeProfile.supportedActions.firstOrNull() ?: RemoteControlAction.POWER_ON,
                                            customIrAddrHex,
                                            customIrCmdHex
                                        )
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("remote_save_ir_button")
                                ) {
                                    Text("Save IR", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    5 -> {
                        // AMBIENT INTELLIGENCE ENGINE TAB
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Thermostat, contentDescription = null, tint = CelestraEmerald, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Ambient Intelligence • Mode: ${ambientState.activeMode.label}",
                                color = CelestraTextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }

                        // Real hardware sensor snapshot
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(CelestraSurfaceVariant)
                                .border(1.dp, CelestraBorder, RoundedCornerShape(10.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val snap = ambientState.sensorSnapshot
                            Text(
                                text = "Period: ${snap.timePeriodLabel} • Temp: ${snap.temperatureCelsius?.let { "${it}°C" } ?: "No HW sensor"} • Light: ${snap.ambientLux?.let { "${it.toInt()} lux" } ?: "No HW sensor"}",
                                color = CelestraTextPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (snap.honestyNote.isNotBlank()) {
                                Text(text = snap.honestyNote, color = CelestraTextMuted, fontSize = 10.sp)
                            }
                        }

                        // Pause & Manual Override toggles
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (ambientState.isPaused) Icons.Default.PauseCircle else Icons.Default.PlayCircle,
                                    contentDescription = null,
                                    tint = CelestraCyanDark,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Pause Ambient Engine", color = CelestraTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Switch(
                                checked = ambientState.isPaused,
                                onCheckedChange = onToggleAmbientPaused,
                                colors = SwitchDefaults.colors(checkedTrackColor = CelestraRose),
                                modifier = Modifier.testTag("ambient_pause_switch")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Manual Override Mode", color = CelestraTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Switch(
                                checked = ambientState.manualOverrideActive,
                                onCheckedChange = onToggleAmbientOverride,
                                colors = SwitchDefaults.colors(checkedTrackColor = CelestraCyanDark),
                                modifier = Modifier.testTag("ambient_override_switch")
                            )
                        }

                        Text("Ambient Modes (Tap to Activate Routine)", color = CelestraTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AmbientMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = ambientState.activeMode == mode,
                                    onClick = { onExecuteAmbientMode(mode) },
                                    label = { Text(mode.label, fontSize = 11.sp) },
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("ambient_mode_${mode.name}")
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = onEvaluateAmbientSuggestions,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ambient_refresh_suggestions")
                        ) {
                            Text("Sample Sensors & Check Comfort Suggestions", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }

                        if (ambientState.suggestedRules.isNotEmpty()) {
                            Text("Suggested Automations (Approval Required)", color = CelestraTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            ambientState.suggestedRules.forEach { rule ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(CelestraSurfaceVariant)
                                        .border(1.dp, CelestraBorder, RoundedCornerShape(8.dp))
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(rule.title, color = CelestraTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Text(rule.triggerSummary, color = CelestraTextSecondary, fontSize = 11.sp)
                                    if (!rule.approved) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = { onApproveAmbientRule(rule.ruleId) },
                                                colors = ButtonDefaults.buttonColors(containerColor = CelestraEmerald),
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Text("Approve", color = Color.White, fontSize = 11.sp)
                                            }
                                            OutlinedButton(
                                                onClick = { onDismissAmbientRule(rule.ruleId) },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Text("Dismiss", fontSize = 11.sp)
                                            }
                                        }
                                    } else {
                                        Text("Approved by user", color = CelestraEmerald, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        if (ambientState.history.isNotEmpty()) {
                            Text("Recent Ambient Activity", color = CelestraTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            ambientState.history.take(8).forEach { h ->
                                Text(
                                    text = "• [${h.modeName}] ${h.outcomesSummary}",
                                    color = CelestraTextMuted,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Close", color = CelestraCyanDark, fontWeight = FontWeight.Bold)
            }
        },
        containerColor = CelestraSurface
    )
}
