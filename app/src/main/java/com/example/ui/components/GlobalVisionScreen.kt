package com.example.ui.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.util.DeviceAppLauncher
import com.example.util.GlobalVisionDevice
import com.example.util.GlobalVisionEngine
import com.example.util.GlobalVisionState
import com.example.util.GlobalVisionTrackPoint
import java.util.Locale

private val GvBg = Color(0xFF050A12)
private val GvHeaderBg = Color(0xFF0A1628)
private val GvCardBg = Color(0xFF0E1E33)
private val GvCardBorder = Color(0xFF1E3A5A)
private val GvInputBg = Color(0xFF07101F)
private val GvCyan = Color(0xFF00E5FF)
private val GvGreen = Color(0xFF00C853)
private val GvRed = Color(0xFFFF1744)
private val GvGold = Color(0xFFFFD700)
private val GvMint = Color(0xFF00FF9D)
private val GvMuted = Color(0xFF94A3B8)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GlobalVisionScreen(
    state: GlobalVisionState,
    focusDeviceId: String?,
    historyDeviceId: String?,
    showHistoryLine: Boolean,
    playbackIndex: Int,
    isPlayingHistory: Boolean,
    isLiveTracking: Boolean,
    isCameraRunning: Boolean,
    camStatus: String,
    isAnalyzingVision: Boolean,
    logs: List<String>,
    locationDeniedNotice: String?,
    onStartLiveTracking: (deviceId: String, authToken: String, locationEnabled: Boolean) -> Unit,
    onStopLiveTracking: (deviceId: String) -> Unit,
    onAddDemoDevices: () -> Unit,
    onFocusDevice: (String?) -> Unit,
    onSelectHistoryDevice: (String?) -> Unit,
    onShowHistoryLine: (Boolean) -> Unit,
    onPlayHistory: () -> Unit,
    onStopPlayback: () -> Unit,
    onSeekHistory: (Int) -> Unit,
    onClearHistory: () -> Unit,
    onRemoveDevice: (String) -> Unit,
    onStartCamera: (Boolean) -> Unit,
    onStopCamera: () -> Unit,
    onRunAiAnalysis: (Bitmap) -> Unit,
    onLogEvent: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    BackHandler { onClose() }

    var deviceIdInput by remember { mutableStateOf("") }
    var authTokenInput by remember { mutableStateOf("") }
    var showTokenPlaintext by remember { mutableStateOf(false) }
    var locationSharingEnabled by remember { mutableStateOf(true) }
    var cameraSharingEnabled by remember { mutableStateOf(false) }

    var mapZoom by remember { mutableFloatStateOf(1.15f) }
    var mapPanOffset by remember { mutableStateOf(Offset.Zero) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val fineGranted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true
        val coarseGranted = grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (fineGranted || coarseGranted) {
            val resolvedId = GlobalVisionEngine.resolveOrGenerateDeviceId(deviceIdInput)
            deviceIdInput = resolvedId
            onStartLiveTracking(resolvedId, authTokenInput, locationSharingEnabled)
        } else {
            onLogEvent("Location permission denied — grant Fine or Coarse Location to stream real GPS.")
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPerm = granted
        if (granted) {
            onStartCamera(cameraSharingEnabled)
        } else {
            onLogEvent("Camera permission denied — grant Camera access for authorized optical feed.")
        }
    }

    // Re-center map smoothly whenever user chooses a Focus device
    val focusedDevice = remember(state.devices, focusDeviceId) {
        if (focusDeviceId.isNullOrBlank()) null
        else state.devices.firstOrNull { it.deviceId.equals(focusDeviceId, ignoreCase = true) }
    }

    val activeHistoryId = historyDeviceId
        ?: focusDeviceId
        ?: state.devices.firstOrNull()?.deviceId
    val historyPoints = remember(state.historyByDevice, activeHistoryId) {
        if (activeHistoryId.isNullOrBlank()) emptyList()
        else state.historyByDevice[activeHistoryId].orEmpty()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(GvBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("global_vision_screen")
    ) {
        // Sticky Cybernetic Header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(GvHeaderBg)
                .border(width = 1.dp, color = GvCyan.copy(alpha = 0.45f))
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("global_vision_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to CELESTRA Chat",
                        tint = GvCyan
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "CELESTRA Global Vision",
                        color = GvCyan,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Authorized GPS • Authorized Camera • Global Mapping • AI Vision",
                        color = GvMuted,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val liveLabel = if (isLiveTracking) "LIVE GPS STREAM" else "ONLINE"
                    Text(
                        text = "● $liveLabel | Devices: ${state.devices.size} | Live: ${state.liveCount}",
                        color = if (isLiveTracking) GvCyan else GvMint,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 900.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Explicit Simulation Banner ONLY when user added demo nodes
                if (state.hasSimulatedDevices) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF2B2105))
                            .border(1.dp, GvGold, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("global_vision_simulation_banner")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = "Simulation mode active",
                            tint = GvGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "SIMULATION MODE ACTIVE: 5 demo devices plotted on map. Real GPS & Camera remain live and independent.",
                            color = GvGold,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // 1. Authorization & Controls Card
                GlobalVisionCard(title = "Authorization & Controls") {
                    OutlinedTextField(
                        value = deviceIdInput,
                        onValueChange = { deviceIdInput = it },
                        label = { Text("Device ID (auto-generated if blank)") },
                        placeholder = { Text("e.g. celestra-field-unit-1") },
                        singleLine = true,
                        colors = gvTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("gv_device_id_input")
                    )

                    OutlinedTextField(
                        value = authTokenInput,
                        onValueChange = { authTokenInput = it },
                        label = { Text("Authorization Token (SHA-256 verified)") },
                        placeholder = { Text("Enter secret authorization token (4+ chars)") },
                        singleLine = true,
                        visualTransformation = if (showTokenPlaintext) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(
                                onClick = { showTokenPlaintext = !showTokenPlaintext },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = if (showTokenPlaintext) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showTokenPlaintext) "Hide token" else "Show token",
                                    tint = GvCyan
                                )
                            }
                        },
                        colors = gvTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("gv_auth_token_input")
                    )

                    if (authTokenInput.isNotBlank()) {
                        Text(
                            text = "Session SHA-256 Fingerprint: ${GlobalVisionEngine.hashToken(authTokenInput).take(16)}…",
                            color = GvMint,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Location Sharing Enabled",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Switch(
                            checked = locationSharingEnabled,
                            onCheckedChange = { locationSharingEnabled = it },
                            colors = SwitchDefaults.colors(checkedTrackColor = GvGreen),
                            modifier = Modifier.testTag("gv_location_switch")
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Camera Sharing Enabled",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Switch(
                            checked = cameraSharingEnabled,
                            onCheckedChange = { cameraSharingEnabled = it },
                            colors = SwitchDefaults.colors(checkedTrackColor = GvGreen),
                            modifier = Modifier.testTag("gv_camera_switch")
                        )
                    }

                    if (!locationDeniedNotice.isNullOrBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF2B1018))
                                .border(1.dp, GvRed.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = locationDeniedNotice,
                                color = Color(0xFFFFB4AB),
                                fontSize = 12.sp,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                data = Uri.fromParts("package", context.packageName, null)
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                        )
                                    }
                                },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Settings", color = GvCyan, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = {
                                if (!GlobalVisionEngine.isTokenValid(authTokenInput)) {
                                    onLogEvent("Enter an authorization token (min 4 characters) first.")
                                    return@Button
                                }
                                if (!locationSharingEnabled) {
                                    onLogEvent("Location sharing is disabled. Toggle Location Sharing ON first.")
                                    return@Button
                                }
                                val hasFine = ContextCompat.checkSelfPermission(
                                    context, Manifest.permission.ACCESS_FINE_LOCATION
                                ) == PackageManager.PERMISSION_GRANTED
                                val hasCoarse = ContextCompat.checkSelfPermission(
                                    context, Manifest.permission.ACCESS_COARSE_LOCATION
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasFine || hasCoarse) {
                                    val resolvedId = GlobalVisionEngine.resolveOrGenerateDeviceId(deviceIdInput)
                                    deviceIdInput = resolvedId
                                    onStartLiveTracking(resolvedId, authTokenInput, locationSharingEnabled)
                                } else {
                                    locationPermissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                            Manifest.permission.ACCESS_COARSE_LOCATION
                                        )
                                    )
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = GvGreen),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("gv_start_live_button")
                        ) {
                            Text("START LIVE TRACKING", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }

                        Button(
                            onClick = {
                                val resolved = deviceIdInput.trim()
                                onStopLiveTracking(resolved)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = GvRed),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("gv_stop_live_button")
                        ) {
                            Text("STOP LIVE", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }

                        Button(
                            onClick = {
                                mapZoom = 1.0f
                                mapPanOffset = Offset.Zero
                                onAddDemoDevices()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = GvGold),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("gv_add_demo_button")
                        ) {
                            Text("+ ADD 5 DEMO DEVICES", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }

                // 2. Global Map Card
                GlobalVisionCard(title = "Global Map — All Devices Live") {
                    GlobalWorldMapCanvas(
                        devices = state.devices,
                        historyPoints = if (showHistoryLine) historyPoints else emptyList(),
                        playbackPoint = if (historyPoints.isNotEmpty() && playbackIndex in historyPoints.indices) {
                            historyPoints[playbackIndex]
                        } else null,
                        focusedDevice = focusedDevice,
                        zoom = mapZoom,
                        panOffset = mapPanOffset,
                        onPanDelta = { delta -> mapPanOffset += delta },
                        onZoomIn = { mapZoom = (mapZoom * 1.35f).coerceAtMost(6.0f) },
                        onZoomOut = { mapZoom = (mapZoom / 1.35f).coerceAtLeast(1.0f) },
                        onResetView = {
                            mapZoom = 1.0f
                            mapPanOffset = Offset.Zero
                        }
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        DeviceSelectorDropdown(
                            label = if (focusDeviceId.isNullOrBlank()) "Focus: All Devices" else "Focus: $focusDeviceId",
                            options = listOf<String?>(null) + state.devices.map { it.deviceId },
                            optionLabel = { it ?: "All Devices" },
                            onSelect = { selected ->
                                onFocusDevice(selected)
                                if (selected != null) {
                                    mapZoom = 2.4f
                                    mapPanOffset = Offset.Zero
                                } else {
                                    mapZoom = 1.0f
                                    mapPanOffset = Offset.Zero
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )

                        Button(
                            onClick = onClearHistory,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF334155)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("gv_clear_history_button")
                        ) {
                            Text("Clear History", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }

                    if (focusedDevice != null) {
                        OutlinedButton(
                            onClick = {
                                val label = Uri.encode(focusedDevice.deviceId)
                                val geoUri = "geo:${focusedDevice.lat},${focusedDevice.lng}?q=${focusedDevice.lat},${focusedDevice.lng}($label)"
                                val webFallback = "https://maps.google.com/?q=${focusedDevice.lat},${focusedDevice.lng}"
                                DeviceAppLauncher.launchUriWithFallback(context, geoUri, webFallback)
                            },
                            border = BorderStroke(1.dp, GvCyan),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("gv_open_in_maps_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = GvCyan, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Open ${focusedDevice.deviceId} in Google Maps (${String.format(Locale.US, "%.4f, %.4f", focusedDevice.lat, focusedDevice.lng)})",
                                color = GvCyan,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // 3. Devices List / Table Card
                GlobalVisionCard(title = "Tracked Devices (${state.devices.size})") {
                    if (state.devices.isEmpty()) {
                        Text(
                            text = "No devices tracked yet. Enter your Device ID + Authorization Token and tap START LIVE TRACKING, or tap + ADD 5 DEMO DEVICES to preview.",
                            color = GvMuted,
                            fontSize = 13.sp,
                            lineHeight = 19.sp
                        )
                    } else {
                        state.devices.forEachIndexed { idx, device ->
                            if (idx > 0) {
                                HorizontalDivider(color = GvCardBorder)
                            }
                            TrackedDeviceRow(
                                device = device,
                                isFocused = focusDeviceId.equals(device.deviceId, ignoreCase = true),
                                onFocus = {
                                    onFocusDevice(device.deviceId)
                                    onSelectHistoryDevice(device.deviceId)
                                    mapZoom = 2.4f
                                    mapPanOffset = Offset.Zero
                                },
                                onRemove = { onRemoveDevice(device.deviceId) }
                            )
                        }
                    }
                }

                // 4. History / Route Playback Card
                GlobalVisionCard(title = "History / Route Playback") {
                    DeviceSelectorDropdown(
                        label = activeHistoryId?.let { "History Device: $it (${historyPoints.size} pts)" }
                            ?: "Select Device for History",
                        options = state.devices.map { it.deviceId },
                        optionLabel = { id ->
                            val pts = state.historyByDevice[id]?.size ?: 0
                            "$id ($pts pts)"
                        },
                        onSelect = { selected -> onSelectHistoryDevice(selected) },
                        modifier = Modifier.fillMaxWidth()
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = { onShowHistoryLine(!showHistoryLine) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (showHistoryLine) GvCyan else Color(0xFF334155)
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("gv_show_history_button")
                        ) {
                            Text(
                                text = if (showHistoryLine) "HIDE HISTORY LINE" else "SHOW HISTORY LINE",
                                color = if (showHistoryLine) Color.Black else Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            )
                        }

                        Button(
                            onClick = onPlayHistory,
                            colors = ButtonDefaults.buttonColors(containerColor = GvGreen),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("gv_play_history_button")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("PLAY HISTORY", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }

                        Button(
                            onClick = onStopPlayback,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF334155)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("gv_stop_playback_button")
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("STOP PLAYBACK", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                    }

                    val maxIndex = (historyPoints.size - 1).coerceAtLeast(0)
                    Slider(
                        value = playbackIndex.coerceIn(0, maxIndex).toFloat(),
                        onValueChange = { onSeekHistory(it.toInt()) },
                        valueRange = 0f..maxIndex.toFloat().coerceAtLeast(1f),
                        enabled = historyPoints.size > 1,
                        colors = SliderDefaults.colors(
                            thumbColor = GvCyan,
                            activeTrackColor = GvCyan,
                            inactiveTrackColor = GvCardBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("gv_history_slider")
                    )

                    val distKm = remember(historyPoints) { GlobalVisionEngine.totalDistanceKm(historyPoints) }
                    val currentPoint = historyPoints.getOrNull(playbackIndex)
                    val timeLabel = currentPoint?.let { GlobalVisionEngine.formatTimestamp(it.timestampMs) } ?: "--:--:--"
                    val stateLabel = if (isPlayingHistory) "Playing" else "Paused"
                    Text(
                        text = "$stateLabel • Point ${if (historyPoints.isEmpty()) 0 else playbackIndex + 1} / ${historyPoints.size} • Distance: ${String.format(Locale.US, "%.2f", distKm)} km • Time: $timeLabel",
                        color = GvMuted,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                // 5. Authorized Camera Session + AI Analysis Card
                GlobalVisionCard(title = "Authorized Camera Session") {
                    if (isCameraRunning && hasCameraPerm) {
                        CameraScannerView(
                            isScanningActive = isAnalyzingVision,
                            onPreviewViewCreated = { pv -> previewViewRef = pv }
                        )
                    } else {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.Black)
                                .border(1.dp, GvCardBorder, RoundedCornerShape(12.dp))
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(12.dp)
                            ) {
                                Icon(Icons.Default.Videocam, contentDescription = null, tint = GvCyan, modifier = Modifier.size(32.dp))
                                Text(
                                    text = if (!cameraSharingEnabled) {
                                        "Enable 'Camera Sharing Enabled' above and tap START CAMERA"
                                    } else {
                                        "Authorized Camera Standby — Tap START CAMERA"
                                    },
                                    color = GvMuted,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = {
                                if (!cameraSharingEnabled) {
                                    onLogEvent("Camera sharing disabled. Toggle Camera Sharing ON first.")
                                    return@Button
                                }
                                val granted = ContextCompat.checkSelfPermission(
                                    context, Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                                hasCameraPerm = granted
                                if (granted) {
                                    onStartCamera(true)
                                } else {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = GvCyan),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("gv_start_camera_button")
                        ) {
                            Text("START CAMERA", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }

                        Button(
                            onClick = onStopCamera,
                            colors = ButtonDefaults.buttonColors(containerColor = GvRed),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("gv_stop_camera_button")
                        ) {
                            Text("STOP CAMERA", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }

                        Button(
                            onClick = {
                                val bmp = previewViewRef?.bitmap ?: createFallbackTestPattern()
                                onRunAiAnalysis(bmp)
                            },
                            enabled = !isAnalyzingVision,
                            colors = ButtonDefaults.buttonColors(containerColor = GvGreen),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("gv_ai_analysis_button")
                        ) {
                            if (isAnalyzingVision) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("ANALYZING FRAME...", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            } else {
                                Icon(Icons.Default.Psychology, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("AI ANALYSIS (CELESTRA VISION)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }

                    Text(
                        text = camStatus,
                        color = Color(0xFFE2E8F0),
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(GvInputBg)
                            .border(1.dp, GvCardBorder, RoundedCornerShape(8.dp))
                            .padding(10.dp)
                            .testTag("gv_cam_status_text")
                    )
                }

                // 6. Live Log Terminal Card
                GlobalVisionCard(title = "Live Log") {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp, max = 210.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black)
                            .border(1.dp, GvCardBorder, RoundedCornerShape(8.dp))
                            .verticalScroll(rememberScrollState())
                            .padding(10.dp)
                            .testTag("gv_live_log_box")
                    ) {
                        if (logs.isEmpty()) {
                            Text(
                                text = "System ready. Waiting for authorized GPS or Camera session...",
                                color = GvMint,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp
                            )
                        } else {
                            logs.forEach { line ->
                                Text(
                                    text = line,
                                    color = GvMint,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GlobalVisionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(GvCardBg)
            .border(1.dp, GvCardBorder, RoundedCornerShape(12.dp))
            .padding(14.dp)
    ) {
        Text(
            text = title,
            color = GvCyan,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )
        content()
    }
}

@Composable
private fun GlobalWorldMapCanvas(
    devices: List<GlobalVisionDevice>,
    historyPoints: List<GlobalVisionTrackPoint>,
    playbackPoint: GlobalVisionTrackPoint?,
    focusedDevice: GlobalVisionDevice?,
    zoom: Float,
    panOffset: Offset,
    onPanDelta: (Offset) -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onResetView: () -> Unit
) {
    val textMeasurer = rememberTextMeasurer()
    val pulseTransition = rememberInfiniteTransition(label = "gv_marker_pulse")
    val pulseFraction by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "gv_pulse_radius"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(300.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF040B16))
            .border(1.dp, GvCyan.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onPanDelta(dragAmount)
                }
            }
            .testTag("gv_world_map_canvas")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Focus target determines the projection center before user pan
            val focusNorm = focusedDevice?.let { GlobalVisionEngine.projectNormalized(it.lat, it.lng) }
            val focusCenterX = (focusNorm?.first ?: 0.5f) * w
            val focusCenterY = (focusNorm?.second ?: 0.5f) * h

            fun toScreen(lat: Double, lng: Double): Offset {
                val (nx, ny) = GlobalVisionEngine.projectNormalized(lat, lng)
                val baseX = nx * w
                val baseY = ny * h
                val sx = (baseX - focusCenterX) * zoom + (w / 2f) + panOffset.x
                val sy = (baseY - focusCenterY) * zoom + (h / 2f) + panOffset.y
                return Offset(sx, sy)
            }

            // Lat/Lng Graticule Grid
            val gridColor = Color(0xFF132642)
            for (lng in -150..150 step 30) {
                val p1 = toScreen(85.0, lng.toDouble())
                val p2 = toScreen(-85.0, lng.toDouble())
                drawLine(gridColor, p1, p2, strokeWidth = 1f)
            }
            for (lat in -60..60 step 30) {
                val p1 = toScreen(lat.toDouble(), -180.0)
                val p2 = toScreen(lat.toDouble(), 180.0)
                drawLine(
                    color = if (lat == 0) GvCyan.copy(alpha = 0.25f) else gridColor,
                    start = p1,
                    end = p2,
                    strokeWidth = if (lat == 0) 1.5f else 1f
                )
            }

            // World Continents
            val landFill = Color(0xFF102A46)
            val landStroke = Color(0xFF285E8E)
            GlobalVisionEngine.WORLD_CONTINENT_POLYGONS.forEach { poly ->
                if (poly.size >= 3) {
                    val path = Path()
                    poly.forEachIndexed { i, (lat, lng) ->
                        val pt = toScreen(lat, lng)
                        if (i == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
                    }
                    path.close()
                    drawPath(path, color = landFill, style = Fill)
                    drawPath(path, color = landStroke, style = Stroke(width = 1.4f))
                }
            }

            // History Polyline Route
            if (historyPoints.size >= 2) {
                val histPath = Path()
                historyPoints.forEachIndexed { idx, pt ->
                    val scr = toScreen(pt.lat, pt.lng)
                    if (idx == 0) histPath.moveTo(scr.x, scr.y) else histPath.lineTo(scr.x, scr.y)
                }
                drawPath(
                    path = histPath,
                    color = GvCyan,
                    style = Stroke(
                        width = 3.5f,
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                    )
                )
            }

            // Tracked Device Markers
            devices.forEach { dev ->
                val center = toScreen(dev.lat, dev.lng)
                val pinColor = when {
                    dev.isSimulated -> GvGold
                    dev.isLive -> GvCyan
                    else -> Color(0xFF64748B)
                }
                if (dev.isLive) {
                    val pulseR = 10f + pulseFraction * 22f
                    drawCircle(
                        color = pinColor.copy(alpha = (1f - pulseFraction) * 0.55f),
                        radius = pulseR,
                        center = center
                    )
                }
                drawCircle(color = Color(0xFF040B16), radius = 8.5f, center = center)
                drawCircle(color = pinColor, radius = 6f, center = center)

                val tagText = if (dev.isSimulated) "${dev.deviceId} [SIM]" else dev.deviceId
                val layoutResult = textMeasurer.measure(
                    text = tagText,
                    style = TextStyle(
                        color = pinColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                )
                drawText(
                    textLayoutResult = layoutResult,
                    topLeft = Offset(
                        x = (center.x - layoutResult.size.width / 2f).coerceIn(4f, (w - layoutResult.size.width - 4f).coerceAtLeast(4f)),
                        y = (center.y - layoutResult.size.height - 10f).coerceAtLeast(4f)
                    )
                )
            }

            // Playback Position Pin
            if (playbackPoint != null) {
                val pCenter = toScreen(playbackPoint.lat, playbackPoint.lng)
                drawCircle(color = GvMint.copy(alpha = 0.35f), radius = 18f, center = pCenter)
                drawCircle(color = GvMint, radius = 8f, center = pCenter)
            }
        }

        // Top-right HUD zoom controls
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xCC07101F))
                .border(1.dp, GvCardBorder, RoundedCornerShape(8.dp))
        ) {
            IconButton(onClick = onZoomIn, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.Add, contentDescription = "Zoom in map", tint = GvCyan)
            }
            IconButton(onClick = onZoomOut, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.Remove, contentDescription = "Zoom out map", tint = GvCyan)
            }
            IconButton(onClick = onResetView, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.Refresh, contentDescription = "Reset map zoom and pan", tint = GvCyan)
            }
        }

        // Legend Pill Bottom-Left
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xCC07101F))
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            LegendDot(color = GvCyan, label = "Live GPS")
            LegendDot(color = GvGold, label = "Simulated")
            LegendDot(color = GvMint, label = "Playback")
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(text = label, color = Color.White, fontSize = 10.sp)
    }
}

@Composable
private fun TrackedDeviceRow(
    device: GlobalVisionDevice,
    isFocused: Boolean,
    onFocus: () -> Unit,
    onRemove: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (isFocused) Color(0xFF132D4D) else GvInputBg)
            .border(
                width = 1.dp,
                color = if (isFocused) GvCyan else GvCardBorder,
                shape = RoundedCornerShape(8.dp)
            )
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Icon(
            imageVector = Icons.Default.LocationOn,
            contentDescription = null,
            tint = when {
                device.isSimulated -> GvGold
                device.isLive -> GvCyan
                else -> GvMuted
            },
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = device.deviceId,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (device.isSimulated) {
                    Text(
                        text = "SIMULATED",
                        color = Color.Black,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(GvGold)
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
                Text(
                    text = if (device.isLive) "ONLINE" else "OFFLINE",
                    color = if (device.isLive) GvMint else GvMuted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = String.format(Locale.US, "%.5f, %.5f • %s", device.lat, device.lng, GlobalVisionEngine.formatTimestamp(device.lastSeenMs)),
                color = GvMuted,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
        }
        IconButton(onClick = onFocus, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Default.CenterFocusStrong, contentDescription = "Focus ${device.deviceId}", tint = GvCyan)
        }
        IconButton(onClick = onRemove, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Default.Delete, contentDescription = "Remove ${device.deviceId}", tint = GvRed)
        }
    }
}

@Composable
private fun <T> DeviceSelectorDropdown(
    label: String,
    options: List<T>,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        OutlinedButton(
            onClick = { if (options.isNotEmpty()) expanded = true },
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, GvCardBorder),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = GvInputBg),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
        ) {
            Text(
                text = label,
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.background(GvCardBg)
        ) {
            options.forEach { item ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = optionLabel(item),
                            color = Color.White,
                            fontSize = 13.sp
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelect(item)
                    }
                )
            }
        }
    }
}

@Composable
private fun gvTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedBorderColor = GvCyan,
    unfocusedBorderColor = Color(0xFF334155),
    focusedContainerColor = GvInputBg,
    unfocusedContainerColor = GvInputBg,
    focusedLabelColor = GvCyan,
    unfocusedLabelColor = GvMuted,
    cursorColor = GvCyan
)
