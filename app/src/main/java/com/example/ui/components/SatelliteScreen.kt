package com.example.ui.components

import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.domain.SatellitePresets
import com.example.domain.SatelliteQuery
import com.example.ui.theme.CelestraBorder
import com.example.ui.theme.CelestraCyan
import com.example.ui.theme.CelestraCyanDark
import com.example.ui.theme.CelestraEmerald
import com.example.ui.theme.CelestraInputBg
import com.example.ui.theme.CelestraRose
import com.example.ui.theme.CelestraSurface
import com.example.ui.theme.CelestraSurfaceElevated
import com.example.ui.theme.CelestraSurfaceVariant
import com.example.ui.theme.CelestraTextMuted
import com.example.ui.theme.CelestraTextPrimary
import com.example.ui.theme.CelestraTextSecondary

@Composable
fun SatelliteScreen(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val scrollState = rememberScrollState()

    var selectedPreset by remember { mutableStateOf(SatellitePresets.presets.first()) }
    var regionName by remember { mutableStateOf(selectedPreset.regionName) }
    var westInput by remember { mutableStateOf(selectedPreset.west.toString()) }
    var southInput by remember { mutableStateOf(selectedPreset.south.toString()) }
    var eastInput by remember { mutableStateOf(selectedPreset.east.toString()) }
    var northInput by remember { mutableStateOf(selectedPreset.north.toString()) }
    var dateInput by remember { mutableStateOf(selectedPreset.observationDate) }

    var currentQuery by remember { mutableStateOf(selectedPreset) }
    var imageUrl by remember { mutableStateOf(SatellitePresets.buildGibsUrl(selectedPreset)) }
    var showTelemetryDetails by remember { mutableStateOf(true) }

    fun applyQuery(query: SatelliteQuery) {
        selectedPreset = query
        regionName = query.regionName
        westInput = query.west.toString()
        southInput = query.south.toString()
        eastInput = query.east.toString()
        northInput = query.north.toString()
        dateInput = query.observationDate
        currentQuery = query
        imageUrl = SatellitePresets.buildGibsUrl(query)
    }

    fun submitManualCoordinates() {
        val w = westInput.toDoubleOrNull() ?: currentQuery.west
        val s = southInput.toDoubleOrNull() ?: currentQuery.south
        val e = eastInput.toDoubleOrNull() ?: currentQuery.east
        val n = northInput.toDoubleOrNull() ?: currentQuery.north
        val q = SatelliteQuery(
            regionName = regionName.ifBlank { "Custom Target Region" },
            west = w,
            south = s,
            east = e,
            north = n,
            observationDate = dateInput.trim()
        )
        currentQuery = q
        imageUrl = SatellitePresets.buildGibsUrl(q)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp)
            .testTag("satellite_screen_root")
    ) {
        // Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.Default.Public,
                contentDescription = "Satellite Observation",
                tint = CelestraCyan,
                modifier = Modifier.size(28.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = "EARTH OBSERVATION SATELLITE",
                    color = CelestraCyan,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Text(
                    text = "NASA EOSDIS GIBS • MODIS Terra TrueColor Multispectral Telemetry",
                    color = CelestraTextMuted,
                    fontSize = 12.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Preset Chips
        Text(
            text = "TARGET REGION PRESETS",
            color = CelestraTextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SatellitePresets.presets.forEach { preset ->
                val isSelected = selectedPreset.regionName == preset.regionName
                FilterChip(
                    selected = isSelected,
                    onClick = { applyQuery(preset) },
                    label = {
                        Text(
                            text = preset.regionName,
                            fontSize = 12.sp,
                            color = if (isSelected) CelestraCyan else CelestraTextSecondary
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CelestraSurfaceElevated,
                        containerColor = CelestraSurface
                    ),
                    modifier = Modifier.testTag("preset_chip_${preset.regionName.replace(" ", "_")}")
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Imagery Viewer Card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 10f)
                .clip(RoundedCornerShape(13.dp))
                .background(CelestraSurfaceVariant)
                .border(1.dp, CelestraBorder, RoundedCornerShape(13.dp))
                .testTag("satellite_image_container"),
            contentAlignment = Alignment.Center
        ) {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(context)
                    .data(imageUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = "Satellite imagery of ${currentQuery.regionName}",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loading = {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = CelestraCyan, modifier = Modifier.size(36.dp))
                            Spacer(modifier = Modifier.height(10.dp))
                            Text("Retrieving NASA GIBS Spectral Tile...", color = CelestraCyan, fontSize = 12.sp)
                        }
                    }
                },
                error = {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.TravelExplore, contentDescription = null, tint = CelestraRose, modifier = Modifier.size(36.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("WMS Tile Retrieval Offline or Rate Limited", color = CelestraRose, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("Target: ${currentQuery.regionName}\nEPSG:4326 BBOX: [${currentQuery.west}, ${currentQuery.south}, ${currentQuery.east}, ${currentQuery.north}]", color = CelestraTextMuted, fontSize = 11.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = { imageUrl = SatellitePresets.buildGibsUrl(currentQuery) + "&_t=${System.currentTimeMillis()}" },
                                colors = ButtonDefaults.buttonColors(containerColor = CelestraCyanDark),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Retry Tile Request", fontSize = 12.sp)
                            }
                        }
                    }
                }
            )

            // Top-left HUD overlay
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xCC071326))
                    .border(1.dp, Color(0x6653CAFF), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "TARGET: ${currentQuery.regionName.uppercase()}",
                    color = CelestraCyan,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }

            // Bottom-right date badge
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xCC071326))
                    .border(1.dp, Color(0x6653E5B5), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "DATE: ${currentQuery.observationDate}",
                    color = CelestraEmerald,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Bounding Box Coordinates & Date Form
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(13.dp))
                .background(CelestraSurface)
                .border(1.dp, CelestraBorder, RoundedCornerShape(13.dp))
                .padding(14.dp)
        ) {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "COORDINATE TELEMETRY & BOUNDING BOX",
                        color = CelestraCyan,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(onClick = { showTelemetryDetails = !showTelemetryDetails }) {
                        Text(if (showTelemetryDetails) "Hide Spec" else "Show Spec", color = CelestraCyan, fontSize = 12.sp)
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = westInput,
                        onValueChange = { westInput = it },
                        label = { Text("West Lon", fontSize = 11.sp) },
                        modifier = Modifier.weight(1f).testTag("input_west"),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = CelestraInputBg,
                            unfocusedContainerColor = CelestraInputBg,
                            focusedBorderColor = CelestraCyan,
                            unfocusedBorderColor = CelestraBorder,
                            focusedTextColor = CelestraTextPrimary,
                            unfocusedTextColor = CelestraTextPrimary
                        )
                    )
                    OutlinedTextField(
                        value = southInput,
                        onValueChange = { southInput = it },
                        label = { Text("South Lat", fontSize = 11.sp) },
                        modifier = Modifier.weight(1f).testTag("input_south"),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = CelestraInputBg,
                            unfocusedContainerColor = CelestraInputBg,
                            focusedBorderColor = CelestraCyan,
                            unfocusedBorderColor = CelestraBorder,
                            focusedTextColor = CelestraTextPrimary,
                            unfocusedTextColor = CelestraTextPrimary
                        )
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = eastInput,
                        onValueChange = { eastInput = it },
                        label = { Text("East Lon", fontSize = 11.sp) },
                        modifier = Modifier.weight(1f).testTag("input_east"),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = CelestraInputBg,
                            unfocusedContainerColor = CelestraInputBg,
                            focusedBorderColor = CelestraCyan,
                            unfocusedBorderColor = CelestraBorder,
                            focusedTextColor = CelestraTextPrimary,
                            unfocusedTextColor = CelestraTextPrimary
                        )
                    )
                    OutlinedTextField(
                        value = northInput,
                        onValueChange = { northInput = it },
                        label = { Text("North Lat", fontSize = 11.sp) },
                        modifier = Modifier.weight(1f).testTag("input_north"),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = CelestraInputBg,
                            unfocusedContainerColor = CelestraInputBg,
                            focusedBorderColor = CelestraCyan,
                            unfocusedBorderColor = CelestraBorder,
                            focusedTextColor = CelestraTextPrimary,
                            unfocusedTextColor = CelestraTextPrimary
                        )
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = dateInput,
                    onValueChange = { dateInput = it },
                    label = { Text("Observation Date (YYYY-MM-DD)", fontSize = 11.sp) },
                    trailingIcon = {
                        Icon(Icons.Default.CalendarToday, contentDescription = null, tint = CelestraCyan, modifier = Modifier.size(18.dp))
                    },
                    modifier = Modifier.fillMaxWidth().testTag("input_date"),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = CelestraInputBg,
                        unfocusedContainerColor = CelestraInputBg,
                        focusedBorderColor = CelestraCyan,
                        unfocusedBorderColor = CelestraBorder,
                        focusedTextColor = CelestraTextPrimary,
                        unfocusedTextColor = CelestraTextPrimary
                    )
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = { submitManualCoordinates() },
                        colors = ButtonDefaults.buttonColors(containerColor = CelestraCyanDark),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f).testTag("submit_satellite_query_button")
                    ) {
                        Icon(Icons.Default.TravelExplore, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Update Satellite View", fontSize = 12.sp, color = Color.White)
                    }

                    Button(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(imageUrl))
                            Toast.makeText(context, "NASA WMS URL copied to clipboard", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CelestraSurfaceElevated),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("copy_wms_url_button")
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy URL", tint = CelestraCyan, modifier = Modifier.size(16.dp))
                    }
                }

                AnimatedVisibility(visible = showTelemetryDetails) {
                    Column(
                        modifier = Modifier
                            .padding(top = 12.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(CelestraSurfaceVariant)
                            .border(1.dp, CelestraBorder, RoundedCornerShape(8.dp))
                            .padding(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Info, contentDescription = null, tint = CelestraEmerald, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("NASA EOSDIS Metadata Specification", color = CelestraEmerald, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "• Sensor: MODIS (Moderate Resolution Imaging Spectroradiometer)\n" +
                                    "• Spacecraft: Terra (EOS AM-1, Sun-synchronous circular orbit at 705 km)\n" +
                                    "• Layer: MODIS_Terra_CorrectedReflectance_TrueColor\n" +
                                    "• Bands: Band 1 (645 nm Red), Band 4 (555 nm Green), Band 3 (469 nm Blue)\n" +
                                    "• Coordinate Reference System: Geographic WGS 84 / EPSG:4326\n" +
                                    "• Tile Dimensions: 1024 × 512 px (JPEG format via WMS 1.1.1)",
                            color = CelestraTextSecondary,
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }
    }
}
