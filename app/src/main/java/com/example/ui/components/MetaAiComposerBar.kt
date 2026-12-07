package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

/**
 * Clean Meta-AI style bottom bar:
 * - Normal mode: [Ask anything... | Mic] [Single Round Blue-Gradient Camera Icon] [Send >]
 * - Voice recording typing mode (isListening == true): hides ALL typing options/keyboard and
 *   displays a pulsing bright blue circle with live voice typing transcript.
 */
@Composable
fun MetaAiComposerBar(
    currentInput: String,
    isListening: Boolean,
    voiceRmsLevel: Float = 0f,
    isGenerating: Boolean,
    isCameraOpen: Boolean,
    isDarkSurface: Boolean,
    wakeListeningEnabled: Boolean = false,
    onInputChange: (String) -> Unit,
    onSendMessage: () -> Unit,
    onToggleCamera: (Boolean) -> Unit,
    onDetectBitmap: (Bitmap) -> Unit,
    onUploadPhoto: (Uri) -> Unit,
    onStartVoice: () -> Unit,
    onStopVoice: () -> Unit = {},
    liveTypingDraft: com.example.util.LiveTypingDraft? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var activePreviewView by remember { mutableStateOf<PreviewView?>(null) }
    var showMediaMenu by remember { mutableStateOf(false) }
    var cameraPermissionDenied by remember { mutableStateOf(false) }

    LaunchedEffect(isListening) {
        if (isListening) {
            showMediaMenu = false
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            cameraPermissionDenied = false
            onToggleCamera(true)
        } else {
            cameraPermissionDenied = true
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

    val containerBg = if (isDarkSurface) Color(0xFF0C1528) else Color(0xFFF7FCFF)
    val borderCol = if (isListening) {
        Color(0xFF00B4FF)
    } else if (isDarkSurface) {
        Color(0x4438BDF8)
    } else {
        Color(0xFF82C8FF)
    }
    val fieldBg = if (isDarkSurface) Color(0xFF13203D) else Color.White
    val textCol = if (isDarkSurface) Color.White else Color(0xFF0A2442)
    val placeholderCol = if (isDarkSurface) Color(0xFF94A3B8) else Color(0xFF4F79A3)

    val cameraGradientBrush = Brush.linearGradient(
        colors = listOf(
            Color(0xFF00C6FF),
            Color(0xFF2563EB)
        )
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(containerBg)
            .border(if (isListening) 1.6.dp else 1.dp, borderCol, RoundedCornerShape(22.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AnimatedVisibility(visible = !isListening && isCameraOpen) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    CameraScannerView(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(175.dp),
                        isScanningActive = true,
                        onPreviewViewCreated = { view -> activePreviewView = view }
                    )
                    IconButton(
                        onClick = { onToggleCamera(false) },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color(0xAA050814))
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close Camera",
                            tint = Color.White
                        )
                    }
                }
                Button(
                    onClick = {
                        val bmp = activePreviewView?.bitmap ?: createFallbackTestPattern()
                        onDetectBitmap(bmp)
                    },
                    enabled = !isGenerating,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("chat_take_photo_detect_button")
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = "Take Photo", tint = Color.White)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Take Photo & Analyze", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (!isListening && cameraPermissionDenied) {
            Text(
                text = "Camera permission is required to take live photos.",
                color = Color(0xFFD92D20),
                fontSize = 12.sp
            )
        }

        if (isListening) {
            // Voice Recording Typing View ONLY: no typing box, no keyboard options, bright blue circle with Siri-like aura ring!
            val infiniteTransition = rememberInfiniteTransition(label = "voice_blue_circle_pulse")
            val haloPulse by infiniteTransition.animateFloat(
                initialValue = 0.94f,
                targetValue = 1.18f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 750, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "voice_halo_pulse"
            )
            val orbSpinDeg by infiniteTransition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 2200, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "orb_spin"
            )
            val dynamicScale = haloPulse + (voiceRmsLevel * 0.24f)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp, horizontal = 8.dp)
                    .testTag("voice_recording_panel"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(112.dp)
                ) {
                    // Siri-like rotating multi-color ambient orb ring
                    Canvas(
                        modifier = Modifier
                            .size(106.dp)
                            .graphicsLayer {
                                rotationZ = orbSpinDeg
                                scaleX = dynamicScale
                                scaleY = dynamicScale
                            }
                    ) {
                        drawCircle(
                            brush = Brush.sweepGradient(
                                colors = listOf(
                                    Color(0xFF00D2FF),
                                    Color(0xFF3B82F6),
                                    Color(0xFF8B5CF6),
                                    Color(0xFFEC4899),
                                    Color(0xFF00D2FF)
                                )
                            ),
                            alpha = 0.42f
                        )
                    }
                    // Outer pulsing bright-blue glow ring
                    Box(
                        modifier = Modifier
                            .size(96.dp)
                            .graphicsLayer {
                                scaleX = dynamicScale
                                scaleY = dynamicScale
                            }
                            .clip(CircleShape)
                            .background(Color(0x5500B4FF))
                    )
                    // Inner bright blue circle button (tap to stop voice typing)
                    Box(
                        modifier = Modifier
                            .size(74.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        Color(0xFF38BDF8),
                                        Color(0xFF0099FF),
                                        Color(0xFF1D4ED8)
                                    )
                                )
                            )
                            .border(2.dp, Color(0xCCFFFFFF), CircleShape)
                            .clickable(onClick = onStopVoice)
                            .testTag("voice_recording_blue_circle"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = "Voice recording active, tap to stop",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }

                Text(
                    text = currentInput.ifBlank { "Listening... speak now" },
                    color = if (isDarkSurface) Color(0xFFE0F2FE) else Color(0xFF0369A1),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("voice_typing_live_text")
                )

                Text(
                    text = "Tap the bright blue circle to stop",
                    color = placeholderCol,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            if (wakeListeningEnabled) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .testTag("wake_listening_status_row")
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFF38BDF8), Color(0xFF8B5CF6))
                                )
                            )
                    )
                    Text(
                        text = "\"Hey CELESTRA\" wake listening active",
                        color = Color(0xFF38BDF8),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            if (liveTypingDraft != null && !liveTypingDraft.isEmpty) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                        .testTag("celestra_live_draft_awareness"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (liveTypingDraft.typingPaused) {
                            "Draft paused · Ready"
                        } else {
                            "Live typing..."
                        },
                        color = Color(0xFF38BDF8),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${liveTypingDraft.words}w · ${liveTypingDraft.characters}c",
                        color = placeholderCol,
                        fontSize = 11.sp,
                        maxLines = 1
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = currentInput,
                    onValueChange = onInputChange,
                    placeholder = {
                        Text(
                            text = "Ask me anything...",
                            color = placeholderCol,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    trailingIcon = {
                        IconButton(
                            onClick = onStartVoice,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("voice_typing_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = "Voice typing",
                                tint = Color(0xFF0099FF),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_input_field"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = fieldBg,
                        unfocusedContainerColor = fieldBg,
                        focusedTextColor = textCol,
                        unfocusedTextColor = textCol,
                        focusedBorderColor = Color(0xFF38BDF8),
                        unfocusedBorderColor = borderCol
                    ),
                    shape = RoundedCornerShape(16.dp),
                    maxLines = 3
                )

                // Single Round Blue-Gradient Camera Button opening 3-option Menu
                Box {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(cameraGradientBrush)
                            .clickable { showMediaMenu = true }
                            .testTag("single_camera_menu_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PhotoCamera,
                            contentDescription = "Camera, Gallery, and Voice menu",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = showMediaMenu,
                        onDismissRequest = { showMediaMenu = false },
                        modifier = Modifier.background(if (isDarkSurface) Color(0xFF13203D) else Color.White)
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (isCameraOpen) "Close Camera" else "Take Photo",
                                    color = textCol,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.PhotoCamera,
                                    contentDescription = null,
                                    tint = Color(0xFF38BDF8)
                                )
                            },
                            onClick = {
                                showMediaMenu = false
                                if (isCameraOpen) {
                                    onToggleCamera(false)
                                } else {
                                    val hasPerm = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.CAMERA
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (hasPerm) {
                                        onToggleCamera(true)
                                    } else {
                                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                    }
                                }
                            },
                            modifier = Modifier.testTag("camera_menu_take_photo")
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Gallery",
                                    color = textCol,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.PhotoLibrary,
                                    contentDescription = null,
                                    tint = Color(0xFFA78BFA)
                                )
                            },
                            onClick = {
                                showMediaMenu = false
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.testTag("camera_menu_gallery")
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Speak / Voice",
                                    color = textCol,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Mic,
                                    contentDescription = null,
                                    tint = Color(0xFF0099FF)
                                )
                            },
                            onClick = {
                                showMediaMenu = false
                                onStartVoice()
                            },
                            modifier = Modifier.testTag("camera_menu_voice")
                        )
                    }
                }

                Button(
                    onClick = onSendMessage,
                    enabled = !isGenerating && currentInput.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                    shape = CircleShape,
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("send_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
