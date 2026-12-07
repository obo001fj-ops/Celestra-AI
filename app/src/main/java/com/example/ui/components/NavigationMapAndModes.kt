package com.example.ui.components

import android.content.Intent
import android.graphics.Bitmap
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Traffic
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.navigation.LocationShareSession
import com.example.navigation.NavHealthItem
import com.example.navigation.NavLatLng
import com.example.navigation.NavMapLayer
import com.example.navigation.NavSelfDiagnosticReport
import com.example.navigation.NavServiceState
import com.example.navigation.NavigationIntelligenceEngine
import com.example.navigation.NavigationUiState
import com.example.navigation.ResolvedPlaceCandidate
import com.example.navigation.SavedNavPlace
import com.example.navigation.TripHistoryEntry
import com.example.navigation.VisualSourceType
import com.example.ui.theme.CelestraBorder
import com.example.ui.theme.CelestraCyan
import com.example.ui.theme.CelestraCyanDark
import com.example.ui.theme.CelestraEmerald
import com.example.ui.theme.CelestraSurface
import com.example.ui.theme.CelestraTextPrimary
import com.example.ui.theme.CelestraTextSecondary
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapType
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun NavMapViewport(
    state: NavigationUiState,
    isMapsKeyConfigured: Boolean,
    onToggleFollowUser: () -> Unit,
    onToggleTraffic: () -> Unit,
    onSelectAlternativeRoute: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val telemetry = state.telemetry
    val centerLat = when {
        telemetry.hasValidFix -> telemetry.lat
        state.currentWaypoint != null -> state.currentWaypoint!!.lat
        else -> 6.5244
    }
    val centerLng = when {
        telemetry.hasValidFix -> telemetry.lng
        state.currentWaypoint != null -> state.currentWaypoint!!.lng
        else -> 3.3792
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(270.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF071224))
            .border(1.dp, CelestraBorder, RoundedCornerShape(16.dp))
            .testTag("nav_map_viewport")
    ) {
        if (isMapsKeyConfigured) {
            val cameraState = rememberCameraPositionState {
                position = CameraPosition.Builder()
                    .target(LatLng(centerLat, centerLng))
                    .zoom(15f)
                    .tilt(if (state.enable3dTilt) 45f else 0f)
                    .build()
            }
            LaunchedEffect(telemetry.lat, telemetry.lng, telemetry.hasValidFix, state.followUserCamera, state.enable3dTilt) {
                if (state.followUserCamera && telemetry.hasValidFix) {
                    val nextCam = CameraPosition.Builder()
                        .target(LatLng(telemetry.lat, telemetry.lng))
                        .zoom(16f)
                        .tilt(if (state.enable3dTilt) 45f else 0f)
                        .bearing(if (state.enable3dTilt) telemetry.effectiveHeadingDeg else 0f)
                        .build()
                    cameraState.animate(
                        CameraUpdateFactory.newCameraPosition(nextCam),
                        durationMs = 550
                    )
                }
            }
            val googleMapType = when (state.mapLayer) {
                NavMapLayer.STANDARD -> MapType.NORMAL
                NavMapLayer.SATELLITE -> MapType.SATELLITE
                NavMapLayer.HYBRID -> MapType.HYBRID
                NavMapLayer.TERRAIN -> MapType.TERRAIN
            }
            GoogleMap(
                modifier = Modifier.fillMaxSize(),
                cameraPositionState = cameraState,
                properties = MapProperties(
                    mapType = googleMapType,
                    isBuildingEnabled = true,
                    isMyLocationEnabled = telemetry.hasValidFix && telemetry.isPermissionGranted,
                    isTrafficEnabled = state.showTrafficOverlay
                ),
                uiSettings = MapUiSettings(
                    myLocationButtonEnabled = false,
                    compassEnabled = true,
                    tiltGesturesEnabled = true,
                    rotationGesturesEnabled = true,
                    zoomControlsEnabled = false
                )
            ) {
                state.alternativeRoutes.forEach { alt ->
                    if (alt.polylinePoints.size >= 2) {
                        Polyline(
                            points = alt.polylinePoints.map { LatLng(it.lat, it.lng) },
                            color = Color(0xFF64748B),
                            width = 8f,
                            clickable = true,
                            onClick = { onSelectAlternativeRoute(alt.routeId) }
                        )
                    }
                }
                state.activeRoute?.let { route ->
                    if (route.polylinePoints.size >= 2) {
                        Polyline(
                            points = route.polylinePoints.map { LatLng(it.lat, it.lng) },
                            color = Color(0xFF22D3EE),
                            width = 12f
                        )
                    }
                }
                state.waypoints.forEachIndexed { idx, wp ->
                    Marker(
                        state = MarkerState(position = LatLng(wp.lat, wp.lng)),
                        title = "Stop ${idx + 1}: ${wp.label}",
                        snippet = wp.address
                    )
                }
                state.nearbyPlaces.forEach { poi ->
                    Marker(
                        state = MarkerState(position = LatLng(poi.lat, poi.lng)),
                        title = poi.name,
                        snippet = poi.address
                    )
                }
            }
        } else {
            TacticalVectorNavCanvas(
                state = state,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp)
                    .background(Color(0xD80A1022), RoundedCornerShape(8.dp))
                    .border(1.dp, Color(0xFFF59E0B), RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "Canvas Vector Map (Add MAPS_API_KEY in Secrets for Google Maps tiles & live Traffic)",
                    color = Color(0xFFFCD34D),
                    fontSize = 10.sp
                )
            }
        }

        // Top-left live telemetry badge
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
                .background(Color(0xCC060C1A), RoundedCornerShape(8.dp))
                .border(1.dp, CelestraCyan.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            val badgeText = if (telemetry.hasValidFix && !telemetry.isStale) {
                "${telemetry.speedKmh.toInt()} km/h • ${telemetry.effectiveHeadingDeg.toInt()}° • ±${telemetry.accuracyMeters.toInt()}m"
            } else {
                telemetry.signalQuality.label
            }
            Text(
                text = badgeText,
                color = if (telemetry.isStale) Color(0xFFF59E0B) else CelestraCyan,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        }

        // Top-right Traffic & Auto-Follow buttons (min 48dp touch targets)
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
        ) {
            IconButton(
                onClick = onToggleTraffic,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color(0xCC060C1A))
                    .border(
                        1.dp,
                        if (state.showTrafficOverlay) CelestraEmerald else Color(0xFF475569),
                        CircleShape
                    )
                    .testTag("nav_traffic_toggle")
            ) {
                Icon(
                    imageVector = Icons.Default.Traffic,
                    contentDescription = "Toggle traffic overlay",
                    tint = if (state.showTrafficOverlay) CelestraEmerald else Color(0xFF94A3B8)
                )
            }
            IconButton(
                onClick = onToggleFollowUser,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color(0xCC060C1A))
                    .border(
                        1.dp,
                        if (state.followUserCamera) CelestraCyan else Color(0xFF475569),
                        CircleShape
                    )
                    .testTag("nav_recenter_button")
            ) {
                Icon(
                    imageVector = Icons.Default.MyLocation,
                    contentDescription = "Center map on live GPS position",
                    tint = if (state.followUserCamera) CelestraCyan else Color(0xFF94A3B8)
                )
            }
        }
    }
}

@Composable
private fun TacticalVectorNavCanvas(
    state: NavigationUiState,
    modifier: Modifier = Modifier
) {
    val allPoints = buildList {
        if (state.telemetry.hasValidFix) add(NavLatLng(state.telemetry.lat, state.telemetry.lng))
        state.activeRoute?.polylinePoints?.let { addAll(it) }
        state.waypoints.forEach { add(NavLatLng(it.lat, it.lng)) }
        state.nearbyPlaces.forEach { add(NavLatLng(it.lat, it.lng)) }
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Subtle radar grid
        val gridColor = Color(0xFF1E293B)
        for (i in 1..4) {
            val y = h * i / 5f
            drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
            val x = w * i / 5f
            drawLine(gridColor, Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
        }

        if (allPoints.isEmpty()) return@Canvas

        val minLat = allPoints.minOf { it.lat }
        val maxLat = allPoints.maxOf { it.lat }
        val minLng = allPoints.minOf { it.lng }
        val maxLng = allPoints.maxOf { it.lng }
        val latSpan = (maxLat - minLat).coerceAtLeast(0.004)
        val lngSpan = (maxLng - minLng).coerceAtLeast(0.004)
        val pad = 44f

        fun toOffset(lat: Double, lng: Double): Offset {
            val nx = ((lng - minLng) / lngSpan).toFloat().coerceIn(0f, 1f)
            val ny = ((maxLat - lat) / latSpan).toFloat().coerceIn(0f, 1f)
            return Offset(pad + nx * (w - pad * 2f), pad + ny * (h - pad * 2f))
        }

        // Alternative routes dashed
        state.alternativeRoutes.forEach { alt ->
            if (alt.polylinePoints.size >= 2) {
                val p = Path().apply {
                    val first = toOffset(alt.polylinePoints.first().lat, alt.polylinePoints.first().lng)
                    moveTo(first.x, first.y)
                    alt.polylinePoints.drop(1).forEach { pt ->
                        val o = toOffset(pt.lat, pt.lng)
                        lineTo(o.x, o.y)
                    }
                }
                drawPath(
                    path = p,
                    color = Color(0xFF64748B),
                    style = Stroke(
                        width = 6f,
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 10f))
                    )
                )
            }
        }

        // Active route polyline
        state.activeRoute?.polylinePoints?.takeIf { it.size >= 2 }?.let { pts ->
            val path = Path().apply {
                val first = toOffset(pts.first().lat, pts.first().lng)
                moveTo(first.x, first.y)
                pts.drop(1).forEach { pt ->
                    val o = toOffset(pt.lat, pt.lng)
                    lineTo(o.x, o.y)
                }
            }
            drawPath(
                path = path,
                color = Color(0xFF22D3EE),
                style = Stroke(width = 10f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        // Waypoints
        state.waypoints.forEachIndexed { idx, wp ->
            val pos = toOffset(wp.lat, wp.lng)
            val pinColor = if (wp.isCompleted) Color(0xFF10B981) else if (idx == state.currentWaypointIndex) Color(0xFFF43F5E) else Color(0xFFF59E0B)
            drawCircle(pinColor, radius = 14f, center = pos)
            drawCircle(Color.White, radius = 5f, center = pos)
        }

        // Nearby POIs
        state.nearbyPlaces.forEach { poi ->
            val pos = toOffset(poi.lat, poi.lng)
            drawCircle(Color(0xFFA78BFA), radius = 9f, center = pos)
        }

        // Live GPS user position & compass heading chevron
        if (state.telemetry.hasValidFix) {
            val u = toOffset(state.telemetry.lat, state.telemetry.lng)
            drawCircle(Color(0x3322D3EE), radius = 26f, center = u)
            rotate(degrees = state.telemetry.effectiveHeadingDeg, pivot = u) {
                val arrow = Path().apply {
                    moveTo(u.x, u.y - 16f)
                    lineTo(u.x + 11f, u.y + 12f)
                    lineTo(u.x, u.y + 6f)
                    lineTo(u.x - 11f, u.y + 12f)
                    close()
                }
                drawPath(arrow, color = Color(0xFF10B981))
            }
        }
    }
}

@Composable
fun NavLiveCameraModeView(
    state: NavigationUiState,
    hasCameraPermission: Boolean,
    onRequestCameraPermission: () -> Unit,
    onAnalyzeFrame: (Bitmap) -> Unit,
    modifier: Modifier = Modifier
) {
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    val target = state.currentWaypoint
    val telemetry = state.telemetry
    val bearingToTarget = if (telemetry.hasValidFix && target != null) {
        NavigationIntelligenceEngine.initialBearingDegrees(telemetry.lat, telemetry.lng, target.lat, target.lng)
    } else null
    val relativeAngle = if (bearingToTarget != null) {
        ((bearingToTarget - telemetry.effectiveHeadingDeg + 360.0) % 360.0).toFloat()
    } else 0f

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth().testTag("nav_live_camera_view")
    ) {
        // Explicit stationary/passenger safety notice
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0x33EF4444))
                .border(1.dp, Color(0xFFEF4444), RoundedCornerShape(10.dp))
                .padding(10.dp)
                .testTag("nav_camera_safety_banner")
        ) {
            Icon(Icons.Default.Warning, contentDescription = "Safety warning", tint = Color(0xFFFCA5A5))
            Text(
                text = "PASSENGER / STATIONARY USE ONLY — Never look at camera view while actively driving.",
                color = Color(0xFFFEE2E2),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }

        if (!hasCameraPermission) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF0B1328))
                    .border(1.dp, CelestraBorder, RoundedCornerShape(14.dp))
                    .padding(18.dp)
            ) {
                Icon(Icons.Default.CameraAlt, contentDescription = null, tint = CelestraCyan, modifier = Modifier.size(36.dp))
                Text(
                    text = "Camera permission is required for Live Camera Navigation & road sign inspection.",
                    color = Color.White,
                    fontSize = 13.sp
                )
                Button(
                    onClick = onRequestCameraPermission,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("nav_grant_camera_button")
                ) {
                    Text("Enable Camera Mode")
                }
            }
        } else {
            Box(modifier = Modifier.fillMaxWidth()) {
                CameraScannerView(
                    modifier = Modifier.fillMaxWidth(),
                    isScanningActive = state.isAnalyzingCamera,
                    onPreviewViewCreated = { pv -> previewViewRef = pv }
                )

                // Directional AR-lite compass arrow HUD toward destination
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp)
                        .background(Color(0xCC060C1A), RoundedCornerShape(10.dp))
                        .border(1.dp, CelestraEmerald.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Canvas(modifier = Modifier.size(28.dp)) {
                        val c = Offset(size.width / 2f, size.height / 2f)
                        rotate(relativeAngle, pivot = c) {
                            val arrow = Path().apply {
                                moveTo(c.x, c.y - 12f)
                                lineTo(c.x + 8f, c.y + 10f)
                                lineTo(c.x, c.y + 5f)
                                lineTo(c.x - 8f, c.y + 10f)
                                close()
                            }
                            drawPath(arrow, color = Color(0xFF10B981))
                        }
                    }
                    Column {
                        Text(
                            text = target?.label ?: "No Destination Locked",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        val sub = if (bearingToTarget != null) {
                            "Heading ${telemetry.effectiveHeadingDeg.toInt()}° • Target ${bearingToTarget.toInt()}° • ${NavigationIntelligenceEngine.formatDistance(state.distanceRemainingMeters)}"
                        } else {
                            "Compass ${telemetry.effectiveHeadingDeg.toInt()}°"
                        }
                        Text(text = sub, color = CelestraCyan, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }

            Button(
                onClick = {
                    val bmp = previewViewRef?.bitmap ?: createFallbackTestPattern()
                    onAnalyzeFrame(bmp)
                },
                enabled = !state.isAnalyzingCamera,
                colors = ButtonDefaults.buttonColors(containerColor = CelestraCyanDark),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("nav_analyze_camera_button")
            ) {
                Icon(Icons.Default.Explore, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    if (state.isAnalyzingCamera) "Inspecting Frame..." else "Inspect Sign / Landmark with CELESTRA",
                    fontWeight = FontWeight.Bold
                )
            }

            state.cameraAnalysisSummary?.let { summary ->
                Text(
                    text = summary,
                    color = Color(0xFFE2E8F0),
                    fontSize = 12.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF0F172A))
                        .border(1.dp, CelestraBorder, RoundedCornerShape(10.dp))
                        .padding(10.dp)
                )
            }
        }
    }
}

@Composable
fun NavStreetViewModeView(
    state: NavigationUiState,
    onRefreshStreetView: () -> Unit,
    modifier: Modifier = Modifier
) {
    val info = state.streetViewInfo
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF091224))
            .border(1.dp, CelestraBorder, RoundedCornerShape(14.dp))
            .padding(12.dp)
            .testTag("nav_street_view_panel")
    ) {
        // Unmistakable historical label (never claimed as live video)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0x2EF59E0B))
                .border(1.dp, Color(0xFFF59E0B), RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Text(
                text = "PREVIOUSLY CAPTURED IMAGERY (NOT LIVE) • ${info.captureDate ?: "Date Unknown"}",
                color = Color(0xFFFCD34D),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onRefreshStreetView,
                modifier = Modifier.size(48.dp).testTag("nav_street_view_refresh")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh Street View imagery", tint = CelestraCyan)
            }
        }

        if (info.available && !info.imageUrl.isNullOrBlank()) {
            AsyncImage(
                model = info.imageUrl,
                contentDescription = "Historical Google Street View image captured ${info.captureDate ?: ""}",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0F172A))
                    .padding(14.dp)
            ) {
                Text(
                    text = info.statusMessage,
                    color = Color(0xFFCBD5E1),
                    fontSize = 12.sp
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EternalMemorySheetDialog(
    state: NavigationUiState,
    onSetRememberPlacesConsent: (Boolean) -> Unit,
    onSetSaveTripHistoryConsent: (Boolean) -> Unit,
    onSaveCurrentPlace: (String) -> Unit,
    onSelectFavorite: (SavedNavPlace) -> Unit,
    onDeleteFavorite: (String) -> Unit,
    onClearFavorites: () -> Unit,
    onRepeatTrip: (TripHistoryEntry) -> Unit,
    onDeleteTrip: (String) -> Unit,
    onClearTrips: () -> Unit,
    onDismiss: () -> Unit
) {
    var favLabel by remember { mutableStateOf(state.currentWaypoint?.label ?: "") }
    val dateFmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CelestraSurface,
        title = { Text("Eternal Route Memory", color = CelestraTextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Remember Favorite Places", color = CelestraTextPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Switch(
                        checked = state.rememberPlacesConsent,
                        onCheckedChange = onSetRememberPlacesConsent,
                        modifier = Modifier.testTag("nav_consent_favorites_switch")
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Save Trip History", color = CelestraTextPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Switch(
                        checked = state.saveTripHistoryConsent,
                        onCheckedChange = onSetSaveTripHistoryConsent,
                        modifier = Modifier.testTag("nav_consent_trips_switch")
                    )
                }

                if (state.rememberPlacesConsent) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = favLabel,
                            onValueChange = { favLabel = it },
                            label = { Text("Label (e.g. Home, Office)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = { onSaveCurrentPlace(favLabel) },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("nav_save_favorite_button")
                        ) {
                            Text("Save")
                        }
                    }
                }

                HorizontalDivider(color = CelestraBorder)
                Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("Saved Places (${state.favoritePlaces.size})", color = CelestraTextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    if (state.favoritePlaces.isNotEmpty()) {
                        TextButton(onClick = onClearFavorites) { Text("Clear All", color = Color(0xFFEF4444)) }
                    }
                }
                if (state.favoritePlaces.isEmpty()) {
                    Text("No saved favorite places yet.", color = CelestraTextSecondary, fontSize = 12.sp)
                } else {
                    state.favoritePlaces.forEach { fav ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .border(1.dp, CelestraBorder, RoundedCornerShape(8.dp))
                                .clickable { onSelectFavorite(fav); onDismiss() }
                                .padding(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${fav.label} • ${fav.name}", color = CelestraTextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                Text(fav.address, color = CelestraTextSecondary, fontSize = 10.sp)
                            }
                            IconButton(onClick = { onDeleteFavorite(fav.id) }, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete favorite", tint = Color(0xFFEF4444))
                            }
                        }
                    }
                }

                HorizontalDivider(color = CelestraBorder)
                Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("Trip History (${state.tripHistory.size})", color = CelestraTextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    if (state.tripHistory.isNotEmpty()) {
                        TextButton(onClick = onClearTrips) { Text("Clear History", color = Color(0xFFEF4444)) }
                    }
                }
                if (state.tripHistory.isEmpty()) {
                    Text("No trip history recorded.", color = CelestraTextSecondary, fontSize = 12.sp)
                } else {
                    state.tripHistory.forEach { trip ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .border(1.dp, CelestraBorder, RoundedCornerShape(8.dp))
                                .clickable { onRepeatTrip(trip); onDismiss() }
                                .padding(8.dp)
                        ) {
                            Icon(Icons.Default.History, contentDescription = null, tint = CelestraCyanDark, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(trip.destinationName, color = CelestraTextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                Text("${dateFmt.format(Date(trip.endedAtMs))} • ${NavigationIntelligenceEngine.formatDistance(trip.totalDistanceMeters)}", color = CelestraTextSecondary, fontSize = 10.sp)
                            }
                            IconButton(onClick = { onDeleteTrip(trip.id) }, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete trip", tint = Color(0xFFEF4444))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Close") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LocationShareDialog(
    shareSession: LocationShareSession,
    onStartSharing: (recipient: String, durationMinutes: Int) -> LocationShareSession,
    onStopSharing: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var recipient by remember { mutableStateOf(shareSession.recipientLabel.ifBlank { "Family / Trusted Contact" }) }
    var durationMins by remember { mutableIntStateOf(30) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CelestraSurface,
        title = { Text("Time-Limited Location Sharing", color = CelestraTextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Only shares when you explicitly start it, expires automatically, and can be revoked immediately.",
                    color = CelestraTextSecondary,
                    fontSize = 12.sp
                )
                if (shareSession.active) {
                    Text(
                        text = "ACTIVE SHARE: ${shareSession.recipientLabel}",
                        color = CelestraEmerald,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    Text(
                        text = shareSession.shareSummaryText,
                        color = CelestraTextPrimary,
                        fontSize = 11.sp
                    )
                    Button(
                        onClick = onStopSharing,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("nav_stop_sharing_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("STOP SHARING IMMEDIATELY", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                } else {
                    OutlinedTextField(
                        value = recipient,
                        onValueChange = { recipient = it },
                        label = { Text("Recipient Label") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("nav_share_recipient_input")
                    )
                    Text("Duration", color = CelestraTextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(15, 30, 60, 120).forEach { mins ->
                            FilterChip(
                                selected = durationMins == mins,
                                onClick = { durationMins = mins },
                                label = { Text("$mins min") },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                    Button(
                        onClick = {
                            val session = onStartSharing(recipient, durationMins)
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, session.shareSummaryText)
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(sendIntent, "Share Live GPS via"))
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CelestraCyanDark),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("nav_start_sharing_button")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Start $durationMins-min Share & Send", fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Done") }
        }
    )
}

@Composable
fun NavSelfDiagnosticDialog(
    report: NavSelfDiagnosticReport,
    onRerun: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CelestraSurface,
        title = { Text("Navigation Self-Diagnostic Report", color = CelestraTextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                report.items.forEach { item: NavHealthItem ->
                    val statusColor = when (item.state) {
                        NavServiceState.OPERATIONAL -> CelestraEmerald
                        NavServiceState.DEGRADED_FALLBACK -> Color(0xFFD97706)
                        else -> Color(0xFFDC2626)
                    }
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, statusColor.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                            .padding(8.dp)
                    ) {
                        Icon(
                            imageVector = if (item.state == NavServiceState.OPERATIONAL) Icons.Default.CheckCircle else Icons.Default.Warning,
                            contentDescription = item.state.name,
                            tint = statusColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text("${item.component} [${item.state.name}]", color = statusColor, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text(item.detail, color = CelestraTextPrimary, fontSize = 11.sp)
                        }
                    }
                }
                if (report.missingManualSetupNotes.isNotEmpty()) {
                    HorizontalDivider(color = CelestraBorder)
                    Text("Required Manual Config:", color = CelestraTextPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    report.missingManualSetupNotes.forEach { note ->
                        Text("• $note", color = Color(0xFFD97706), fontSize = 11.sp)
                    }
                }
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onRerun, modifier = Modifier.heightIn(min = 48.dp)) { Text("Re-check") }
        },
        confirmButton = {
            Button(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Close") }
        }
    )
}

@Composable
fun VisualSourceAndEarthPanel(
    state: NavigationUiState,
    onSelectMapLayer: (NavMapLayer) -> Unit,
    onToggle3dTilt: () -> Unit,
    onRefreshEarthIntelligence: () -> Unit,
    modifier: Modifier = Modifier
) {
    val vs = state.visualSource
    val vsBadgeColor = when (vs.sourceType) {
        VisualSourceType.LIVE_VIDEO -> Color(0xFFEF4444)
        VisualSourceType.RECORDED_STREET_IMAGERY -> Color(0xFFF59E0B)
        VisualSourceType.SATELLITE_IMAGERY -> Color(0xFF38BDF8)
        VisualSourceType.MAP_ONLY -> Color(0xFF94A3B8)
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF091224))
            .border(1.dp, CelestraBorder, RoundedCornerShape(12.dp))
            .padding(10.dp)
            .testTag("nav_visual_earth_panel")
    ) {
        // Layer selector & 3D Tilt controls
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            NavMapLayer.entries.forEach { layer ->
                FilterChip(
                    selected = state.mapLayer == layer,
                    onClick = { onSelectMapLayer(layer) },
                    label = { Text(layer.label, fontSize = 10.sp) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("nav_layer_${layer.name.lowercase(Locale.US)}")
                )
            }
            FilterChip(
                selected = state.enable3dTilt,
                onClick = onToggle3dTilt,
                label = { Text("3D", fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("nav_3d_tilt_toggle")
            )
        }

        // Visual Source Transparency Banner (never claims recorded/satellite is live video)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(vsBadgeColor.copy(alpha = 0.14f))
                .border(1.dp, vsBadgeColor.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .testTag("nav_visual_source_badge")
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${vs.sourceType.badgeLabel} • ${vs.captureDateOrTimestamp}",
                    color = vsBadgeColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = vs.disclaimer,
                    color = Color(0xFFCBD5E1),
                    fontSize = 10.sp
                )
            }
            IconButton(
                onClick = onRefreshEarthIntelligence,
                modifier = Modifier.size(48.dp).testTag("nav_refresh_earth_button")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh Satellite & Earth Observations", tint = CelestraCyan)
            }
        }

        if (state.spatialContextSummary.isNotBlank()) {
            Text(
                text = "Spatial: ${state.spatialContextSummary} • Arrival Zone: ${state.arrivalZone.label}",
                color = CelestraCyan,
                fontSize = 11.sp
            )
        }

        val camCount = state.trafficCameras.count { it.available }
        Text(
            text = if (camCount > 0) {
                "External Traffic Cameras: $camCount verified live feed(s)"
            } else {
                "External Traffic Cameras: No authorized public live feed nearby (device camera stays OFF)"
            },
            color = if (camCount > 0) CelestraEmerald else Color(0xFF94A3B8),
            fontSize = 10.sp
        )

        if (state.satelliteInfo.available && !state.satelliteInfo.previewImageUrl.isNullOrBlank() &&
            (state.mapLayer == NavMapLayer.SATELLITE || state.mapLayer == NavMapLayer.HYBRID)
        ) {
            AsyncImage(
                model = state.satelliteInfo.previewImageUrl,
                contentDescription = "NASA GIBS satellite imagery (${state.satelliteInfo.captureDate})",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
                    .clip(RoundedCornerShape(8.dp))
            )
            Text(
                text = state.satelliteInfo.note,
                color = Color(0xFF94A3B8),
                fontSize = 10.sp
            )
        }

        val earth = state.earthReport
        if (earth.observedConditions.isNotEmpty() || earth.forecastAndEstimates.isNotEmpty() || earth.hazardAlerts.isNotEmpty()) {
            HorizontalDivider(color = CelestraBorder.copy(alpha = 0.4f))
            Text(
                text = "Earth Intelligence (${earth.locationLabel})",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp
            )
            earth.observedConditions.forEach { obs ->
                Text(text = obs, color = CelestraEmerald, fontSize = 10.sp)
            }
            earth.forecastAndEstimates.forEach { fc ->
                Text(text = fc, color = Color(0xFFFCD34D), fontSize = 10.sp)
            }
            earth.hazardAlerts.forEach { haz ->
                Text(text = haz, color = Color(0xFFFCA5A5), fontSize = 10.sp)
            }
        }
    }
}

