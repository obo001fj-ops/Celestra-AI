package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Streetview
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.navigation.GoogleNavigationApiClient
import com.example.navigation.LocationShareSession
import com.example.navigation.NavMapLayer
import com.example.navigation.NavViewMode
import com.example.navigation.NavigationIntelligenceEngine
import com.example.navigation.NavigationPhase
import com.example.navigation.NavigationUiState
import com.example.navigation.ResolvedPlaceCandidate
import com.example.ui.theme.CelestraBorder
import com.example.ui.theme.CelestraCyan
import com.example.ui.theme.CelestraCyanDark
import com.example.ui.theme.CelestraEmerald

@Composable
fun NavigationDashboardScreen(
    state: NavigationUiState,
    onClose: () -> Unit,
    onSetViewMode: (NavViewMode) -> Unit,
    onSubmitQuery: (String) -> Unit,
    onAddStop: (String) -> Unit,
    onRemoveStop: (String) -> Unit,
    onMoveStop: (Int, Int) -> Unit,
    onSelectCandidate: (ResolvedPlaceCandidate) -> Unit,
    onStartNavigation: () -> Unit,
    onPauseNavigation: () -> Unit,
    onResumeNavigation: () -> Unit,
    onStopNavigation: () -> Unit,
    onAdvanceNextStop: () -> Unit,
    onSwitchAlternativeRoute: (String) -> Unit,
    onFindNearby: (String) -> Unit,
    onNavigateToNearby: (ResolvedPlaceCandidate) -> Unit,
    onRefreshStreetView: () -> Unit,
    onAnalyzeCameraFrame: (Bitmap) -> Unit,
    onToggleMuteVoice: () -> Unit,
    onToggleTraffic: () -> Unit,
    onToggleFollowUser: () -> Unit,
    onSetRememberPlacesConsent: (Boolean) -> Unit,
    onSetSaveTripHistoryConsent: (Boolean) -> Unit,
    onSaveCurrentFavorite: (String) -> Unit,
    onDeleteFavorite: (String) -> Unit,
    onClearFavorites: () -> Unit,
    onDeleteTrip: (String) -> Unit,
    onClearTrips: () -> Unit,
    onStartLocationSharing: (String, Int) -> LocationShareSession,
    onStopLocationSharing: () -> Unit,
    onRunDiagnostics: () -> Unit,
    onSelectMapLayer: (NavMapLayer) -> Unit = {},
    onToggle3dTilt: () -> Unit = {},
    onRefreshEarthIntelligence: () -> Unit = {}
) {
    BackHandler { onClose() }

    val context = LocalContext.current
    val isMapsKeyConfigured = remember { GoogleNavigationApiClient().isMapsKeyConfigured() }

    var searchQuery by remember { mutableStateOf(state.rawDestinationQuery) }
    var showMemoryDialog by remember { mutableStateOf(false) }
    var showShareDialog by remember { mutableStateOf(false) }
    var showDiagnosticDialog by remember { mutableStateOf(false) }

    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }

    val locationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        hasLocationPermission = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        onRunDiagnostics()
    }
    val cameraPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        onRunDiagnostics()
    }
    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        onStartNavigation()
    }

    LaunchedEffect(Unit) {
        if (!hasLocationPermission) {
            locationPermLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF040915))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("navigation_dashboard_screen")
    ) {
        // Header Bar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(48.dp).testTag("nav_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to CELESTRA", tint = Color.White)
                }
                Column {
                    Text("CELESTRA LIVE GPS 3.0", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(
                        text = "${state.phase.label} • ${state.telemetry.signalQuality.label}",
                        color = if (state.telemetry.isStale) Color(0xFFF59E0B) else CelestraEmerald,
                        fontSize = 11.sp
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(
                    onClick = onToggleMuteVoice,
                    modifier = Modifier.size(48.dp).testTag("nav_mute_button")
                ) {
                    Icon(
                        imageVector = if (state.muteVoiceAnnouncements) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = if (state.muteVoiceAnnouncements) "Unmute voice announcements" else "Mute voice announcements",
                        tint = if (state.muteVoiceAnnouncements) Color(0xFFF59E0B) else CelestraCyan
                    )
                }
                IconButton(
                    onClick = {
                        onRunDiagnostics()
                        showDiagnosticDialog = true
                    },
                    modifier = Modifier.size(48.dp).testTag("nav_diagnostics_button")
                ) {
                    Icon(Icons.Default.HealthAndSafety, contentDescription = "Navigation diagnostics", tint = CelestraEmerald)
                }
            }
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 4.dp)
        ) {
            // Permission prompt banner if missing
            if (!hasLocationPermission) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x33F59E0B))
                        .border(1.dp, Color(0xFFF59E0B), RoundedCornerShape(10.dp))
                        .padding(10.dp)
                ) {
                    Text(
                        text = "Precise GPS permission needed for live tracking & turn-by-turn routing.",
                        color = Color(0xFFFDE68A),
                        fontSize = 11.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            locationPermLauncher.launch(
                                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                            )
                        },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("nav_grant_location_button")
                    ) {
                        Text("Allow GPS")
                    }
                }
            }

            // Natural language destination + multi-stop input
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("e.g. Eze Electronic, after UBA in Sapele", color = Color(0xFF94A3B8), fontSize = 12.sp) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = CelestraCyan,
                        unfocusedBorderColor = Color(0xFF334155)
                    ),
                    modifier = Modifier.weight(1f).testTag("nav_search_input")
                )
                IconButton(
                    onClick = { onSubmitQuery(searchQuery) },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(CelestraCyanDark)
                        .testTag("nav_search_submit")
                ) {
                    Icon(Icons.Default.Search, contentDescription = "Find destination", tint = Color.White)
                }
                IconButton(
                    onClick = { onAddStop(searchQuery) },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF1E293B))
                        .border(1.dp, CelestraCyan.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                        .testTag("nav_add_stop_button")
                ) {
                    Icon(Icons.Default.AddLocationAlt, contentDescription = "Add stop to journey", tint = CelestraCyan)
                }
            }

            if (state.isBusy) {
                LinearProgressIndicator(
                    color = CelestraCyan,
                    trackColor = Color(0xFF1E293B),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // 3-Mode View Switcher
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                val modeConfigs = listOf(
                    Triple(NavViewMode.MAP, "Map", Icons.Default.Map to "nav_mode_map"),
                    Triple(NavViewMode.LIVE_CAMERA, "Camera", Icons.Default.CameraAlt to "nav_mode_camera"),
                    Triple(NavViewMode.STREET_VIEW, "Street View", Icons.Default.Streetview to "nav_mode_street_view")
                )
                modeConfigs.forEach { (mode, label, iconAndTag) ->
                    val selected = state.viewMode == mode
                    FilterChip(
                        selected = selected,
                        onClick = { onSetViewMode(mode) },
                        leadingIcon = { Icon(iconAndTag.first, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag(iconAndTag.second)
                    )
                }
            }

            // Active Mode Viewport
            when (state.viewMode) {
                NavViewMode.MAP -> NavMapViewport(
                    state = state,
                    isMapsKeyConfigured = isMapsKeyConfigured,
                    onToggleFollowUser = onToggleFollowUser,
                    onToggleTraffic = onToggleTraffic,
                    onSelectAlternativeRoute = onSwitchAlternativeRoute
                )
                NavViewMode.LIVE_CAMERA -> NavLiveCameraModeView(
                    state = state,
                    hasCameraPermission = hasCameraPermission,
                    onRequestCameraPermission = { cameraPermLauncher.launch(Manifest.permission.CAMERA) },
                    onAnalyzeFrame = onAnalyzeCameraFrame
                )
                NavViewMode.STREET_VIEW -> NavStreetViewModeView(
                    state = state,
                    onRefreshStreetView = onRefreshStreetView
                )
            }

            VisualSourceAndEarthPanel(
                state = state,
                onSelectMapLayer = onSelectMapLayer,
                onToggle3dTilt = onToggle3dTilt,
                onRefreshEarthIntelligence = onRefreshEarthIntelligence
            )

            // Error / Wrong-Direction / Status Banners
            state.wrongDirectionAlert?.let { alert ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x33EF4444))
                        .border(1.dp, Color(0xFFEF4444), RoundedCornerShape(10.dp))
                        .padding(10.dp)
                ) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFFCA5A5))
                    Text(alert, color = Color(0xFFFEE2E2), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            state.errorNotice?.let { err ->
                Text(
                    text = err,
                    color = Color(0xFFFCD34D),
                    fontSize = 11.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0x22F59E0B))
                        .padding(8.dp)
                )
            }

            // Disambiguation Candidates Card
            if (state.phase == NavigationPhase.DISAMBIGUATING && state.disambiguationCandidates.isNotEmpty()) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF0B142B))
                        .border(1.dp, CelestraCyan, RoundedCornerShape(12.dp))
                        .padding(10.dp)
                        .testTag("nav_disambiguation_card")
                ) {
                    Text("Multiple Locations Found — Choose One:", color = CelestraCyan, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    state.disambiguationCandidates.forEachIndexed { idx, candidate ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF13203E))
                                .clickable { onSelectCandidate(candidate) }
                                .padding(10.dp)
                                .testTag("nav_candidate_$idx")
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(candidate.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text(candidate.address, color = Color(0xFFCBD5E1), fontSize = 11.sp)
                            }
                            candidate.distanceMetersFromUser?.let { d ->
                                Text(
                                    text = NavigationIntelligenceEngine.formatDistance(d),
                                    color = CelestraEmerald,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }
            }

            // Turn-by-Turn & Multi-Stop Guidance Card
            if (state.waypoints.isNotEmpty()) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0A1429))
                        .border(1.dp, CelestraBorder, RoundedCornerShape(14.dp))
                        .padding(12.dp)
                        .testTag("nav_guidance_card")
                ) {
                    val stop = state.currentWaypoint
                    Text(
                        text = "Destination (${state.currentWaypointIndex + 1}/${state.waypoints.size}): ${stop?.label ?: ""}",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    state.activeRoute?.let { route ->
                        Text(
                            text = "${NavigationIntelligenceEngine.formatDistance(state.distanceRemainingMeters)} • ETA ${NavigationIntelligenceEngine.formatDuration(state.etaRemainingSeconds)} • ${route.trafficSummary}",
                            color = CelestraEmerald,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        state.currentStep?.let { step ->
                            Text(
                                text = "Next (${NavigationIntelligenceEngine.formatDistance(state.distanceToNextTurnMeters)}): ${step.instruction}",
                                color = CelestraCyan,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Alternative routes quick switch
                    if (state.alternativeRoutes.isNotEmpty()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            state.alternativeRoutes.forEach { alt ->
                                OutlinedButton(
                                    onClick = { onSwitchAlternativeRoute(alt.routeId) },
                                    border = BorderStroke(1.dp, CelestraCyan.copy(alpha = 0.5f)),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text(
                                        text = "Alt: ${NavigationIntelligenceEngine.formatDistance(alt.distanceMeters)} (${NavigationIntelligenceEngine.formatDuration(alt.effectiveDurationSeconds)})",
                                        color = Color.White,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }

                    // Multi-stop list when > 1 stop
                    if (state.waypoints.size > 1) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            state.waypoints.forEachIndexed { idx, wp ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "${idx + 1}. ${wp.label} ${if (wp.isCompleted) "✓" else ""}",
                                        color = if (idx == state.currentWaypointIndex) CelestraCyan else Color(0xFFCBD5E1),
                                        fontSize = 11.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (idx > 0) {
                                        IconButton(onClick = { onMoveStop(idx, idx - 1) }, modifier = Modifier.size(48.dp)) {
                                            Icon(Icons.Default.ArrowUpward, contentDescription = "Move stop up", tint = Color(0xFF94A3B8))
                                        }
                                    }
                                    if (idx < state.waypoints.lastIndex) {
                                        IconButton(onClick = { onMoveStop(idx, idx + 1) }, modifier = Modifier.size(48.dp)) {
                                            Icon(Icons.Default.ArrowDownward, contentDescription = "Move stop down", tint = Color(0xFF94A3B8))
                                        }
                                    }
                                    IconButton(onClick = { onRemoveStop(wp.id) }, modifier = Modifier.size(48.dp)) {
                                        Icon(Icons.Default.Close, contentDescription = "Remove stop", tint = Color(0xFFEF4444))
                                    }
                                }
                            }
                        }
                    }

                    // Primary Navigation Controls
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        when (state.phase) {
                            NavigationPhase.PREVIEWING, NavigationPhase.ARRIVED -> {
                                Button(
                                    onClick = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                                        ) {
                                            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        } else {
                                            onStartNavigation()
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = CelestraEmerald),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("nav_start_button")
                                ) {
                                    Icon(Icons.Default.Navigation, contentDescription = null, tint = Color.Black)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Start Route", color = Color.Black, fontWeight = FontWeight.Bold)
                                }
                            }
                            NavigationPhase.NAVIGATING, NavigationPhase.OFF_ROUTE_REROUTING -> {
                                OutlinedButton(
                                    onClick = onPauseNavigation,
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("nav_pause_button")
                                ) {
                                    Icon(Icons.Default.Pause, contentDescription = null, tint = Color.White)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Pause", color = Color.White)
                                }
                            }
                            NavigationPhase.PAUSED -> {
                                Button(
                                    onClick = onResumeNavigation,
                                    colors = ButtonDefaults.buttonColors(containerColor = CelestraEmerald),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("nav_resume_button")
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.Black)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Resume", color = Color.Black, fontWeight = FontWeight.Bold)
                                }
                            }
                            NavigationPhase.AWAITING_NEXT_STOP -> {
                                Button(
                                    onClick = onAdvanceNextStop,
                                    colors = ButtonDefaults.buttonColors(containerColor = CelestraCyan),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("nav_next_stop_button")
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.Black)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Go to Next Stop", color = Color.Black, fontWeight = FontWeight.Bold)
                                }
                            }
                            else -> Unit
                        }

                        OutlinedButton(
                            onClick = onStopNavigation,
                            border = BorderStroke(1.dp, Color(0xFFEF4444)),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("nav_stop_button")
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = "End navigation", tint = Color(0xFFEF4444))
                            Spacer(Modifier.width(4.dp))
                            Text("End", color = Color(0xFFEF4444))
                        }
                    }
                }
            }

            // Nearby Quick Discovery Chips
            Text("Nearby on Route / Around You", color = Color(0xFFCBD5E1), fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                val categories = listOf(
                    "gas_station" to "Petrol",
                    "hospital" to "Hospital",
                    "restaurant" to "Food",
                    "bank" to "Bank / ATM",
                    "lodging" to "Hotel",
                    "shopping_mall" to "Mall",
                    "parking" to "Parking",
                    "car_repair" to "Repair"
                )
                categories.forEach { (type, label) ->
                    FilterChip(
                        selected = state.activeNearbyCategory == type,
                        onClick = { onFindNearby(type) },
                        label = { Text(label, fontSize = 11.sp) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("nav_nearby_$type")
                    )
                }
            }

            if (state.nearbyPlaces.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.nearbyPlaces.take(5).forEach { poi ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF0E172E))
                                .border(1.dp, Color(0xFF334155), RoundedCornerShape(10.dp))
                                .clickable { onNavigateToNearby(poi) }
                                .padding(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(poi.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                Text(poi.address, color = Color(0xFF94A3B8), fontSize = 10.sp)
                            }
                            poi.distanceMetersFromUser?.let { d ->
                                Text(NavigationIntelligenceEngine.formatDistance(d), color = CelestraCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }
            }
        }

        // Bottom Utility Bar: Eternal Memory & Live Location Share
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
        ) {
            OutlinedButton(
                onClick = { showMemoryDialog = true },
                border = BorderStroke(1.dp, CelestraCyan.copy(alpha = 0.6f)),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("nav_memory_button")
            ) {
                Icon(Icons.Default.Bookmark, contentDescription = null, tint = CelestraCyan, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Eternal Memory", color = Color.White, fontSize = 12.sp)
            }
            Button(
                onClick = { showShareDialog = true },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (state.shareSession.active) Color(0xFFDC2626) else Color(0xFF1E293B)
                ),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("nav_share_button")
            ) {
                Icon(Icons.Default.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (state.shareSession.active) "Sharing ON • Stop" else "Share Location",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    if (showMemoryDialog) {
        EternalMemorySheetDialog(
            state = state,
            onSetRememberPlacesConsent = onSetRememberPlacesConsent,
            onSetSaveTripHistoryConsent = onSetSaveTripHistoryConsent,
            onSaveCurrentPlace = onSaveCurrentFavorite,
            onSelectFavorite = { fav -> onSubmitQuery("navigate to ${fav.label}") },
            onDeleteFavorite = onDeleteFavorite,
            onClearFavorites = onClearFavorites,
            onRepeatTrip = { trip -> onSubmitQuery("navigate to ${trip.destinationName}") },
            onDeleteTrip = onDeleteTrip,
            onClearTrips = onClearTrips,
            onDismiss = { showMemoryDialog = false }
        )
    }

    if (showShareDialog) {
        LocationShareDialog(
            shareSession = state.shareSession,
            onStartSharing = onStartLocationSharing,
            onStopSharing = onStopLocationSharing,
            onDismiss = { showShareDialog = false }
        )
    }

    if (showDiagnosticDialog) {
        NavSelfDiagnosticDialog(
            report = state.diagnosticReport,
            onRerun = onRunDiagnostics,
            onDismiss = { showDiagnosticDialog = false }
        )
    }
}
