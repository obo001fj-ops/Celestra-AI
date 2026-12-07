package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.example.ui.theme.CelestraBorder
import com.example.ui.theme.CelestraCyan
import com.example.ui.theme.CelestraCyanDark
import com.example.ui.theme.CelestraEmerald
import com.example.ui.theme.CelestraEmeraldDark
import com.example.ui.theme.CelestraRose
import com.example.ui.theme.CelestraSurface
import com.example.ui.theme.CelestraSurfaceElevated
import com.example.ui.theme.CelestraSurfaceVariant
import com.example.ui.theme.CelestraTextMuted
import com.example.ui.theme.CelestraTextPrimary
import com.example.ui.theme.CelestraTextSecondary
import com.example.ui.theme.CelestraViolet

@Composable
fun VisionSection(
    isCameraOpen: Boolean,
    telemetryReadout: String,
    visionAnalysisResult: String?,
    isAnalyzing: Boolean,
    onToggleCamera: (Boolean) -> Unit,
    onCaptureAndAnalyze: (String) -> Unit,
    onUploadPhoto: (Uri) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var permissionDeniedExplanation by remember { mutableStateOf(false) }
    var activePreviewView by remember { mutableStateOf<PreviewView?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            permissionDeniedExplanation = false
            onToggleCamera(true)
        } else {
            permissionDeniedExplanation = true
            onToggleCamera(false)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onUploadPhoto(uri)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(CelestraSurface)
            .border(1.dp, CelestraBorder, RoundedCornerShape(13.dp))
            .padding(16.dp)
            .testTag("vision_camera_panel")
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Vision Hardware Interface",
                    color = CelestraCyan,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
                Text(
                    text = if (isCameraOpen) "FEED: LIVE STREAM" else "FEED: OFFLINE",
                    color = if (isCameraOpen) CelestraEmerald else CelestraTextMuted,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Capture or upload real photos to detect objects and pull verified info.",
                color = CelestraTextSecondary,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                Button(
                    onClick = {
                        val hasPerm = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.CAMERA
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasPerm) {
                            onToggleCamera(true)
                        } else {
                            permissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CelestraCyanDark),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.testTag("open_camera_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = "Open Camera",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Open Camera", color = Color.White)
                }

                if (isCameraOpen) {
                    Button(
                        onClick = { onToggleCamera(false) },
                        colors = ButtonDefaults.buttonColors(containerColor = CelestraSurfaceElevated),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("stop_camera_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close Camera",
                            tint = CelestraTextPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Close Camera", color = CelestraTextPrimary)
                    }
                }

                Button(
                    onClick = {
                        val base64 = capturePreviewBase64(activePreviewView)
                        onCaptureAndAnalyze(base64)
                    },
                    enabled = !isAnalyzing,
                    colors = ButtonDefaults.buttonColors(containerColor = CelestraEmerald),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.testTag("analyze_snapshot_button")
                ) {
                    if (isAnalyzing) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Analyzing...", color = Color.White, fontWeight = FontWeight.Bold)
                    } else {
                        Text("Take Photo & Detect", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }

                Button(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    enabled = !isAnalyzing,
                    colors = ButtonDefaults.buttonColors(containerColor = CelestraViolet),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.testTag("vision_upload_photo_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.PhotoLibrary,
                        contentDescription = "Upload Photo & Detect",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Upload Photo", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }

            if (permissionDeniedExplanation) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Camera permission was declined. Please allow camera access in App Settings.",
                    color = CelestraRose,
                    fontSize = 12.sp
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (isCameraOpen) {
                CameraScannerView(
                    modifier = Modifier.fillMaxWidth(),
                    isScanningActive = true,
                    onPreviewViewCreated = { view -> activePreviewView = view }
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = telemetryReadout,
                    color = CelestraEmerald,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.testTag("vision_telemetry_readout")
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(CelestraSurfaceVariant)
                        .border(1.dp, CelestraBorder, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.CameraAlt,
                            contentDescription = null,
                            tint = CelestraCyan.copy(alpha = 0.65f),
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "OPTICAL HARDWARE IN STANDBY",
                            color = CelestraTextSecondary,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }

            // Vision Analysis Result Box
            visionAnalysisResult?.let { result ->
                Spacer(modifier = Modifier.height(12.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(CelestraEmeraldDark)
                        .border(1.dp, CelestraEmerald.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                        .padding(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Psychology,
                            contentDescription = "Analysis",
                            tint = CelestraEmerald,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "OBJECT DETECTION REPORT",
                            color = CelestraEmerald,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = result,
                        color = CelestraTextPrimary,
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                }
            }
        }
    }
}
