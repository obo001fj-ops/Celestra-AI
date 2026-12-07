package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.util.CelestraOrbState
import com.example.util.CelestraVoiceProfile
import com.example.util.EmotionTone
import com.example.util.LaughterStyle
import com.example.util.VoiceSettingsState
import com.example.voice.LatencyHealthStatus
import com.example.voice.VoicePipelineLatencyState
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * CELESTRA ULTIMATE 3.0 — Central Animated Intelligence Orb.
 * Renders all 7 live states smoothly:
 * IDLE, LISTENING, THINKING, SPEAKING, LAUGHING, INTERRUPTED, ERROR.
 */
@Composable
fun CelestraIntelligenceOrb(
    orbState: CelestraOrbState,
    audioLevel: Float,
    orbSize: Dp = 152.dp,
    onTapOrb: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "celestra_orb_anim")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_phase"
    )
    val pulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_pulse"
    )
    val laughBounce by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 260, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_laugh_bounce"
    )

    val smoothedLevel by animateFloatAsState(
        targetValue = audioLevel.coerceIn(0f, 1f),
        animationSpec = spring(stiffness = 400f, dampingRatio = 0.7f),
        label = "orb_rms"
    )

    val primaryColor by animateColorAsState(
        targetValue = when (orbState) {
            CelestraOrbState.IDLE -> Color(0xFF0EA5E9)
            CelestraOrbState.LISTENING -> Color(0xFF22C55E)
            CelestraOrbState.THINKING -> Color(0xFF8B5CF6)
            CelestraOrbState.SPEAKING -> Color(0xFF06B6D4)
            CelestraOrbState.LAUGHING -> Color(0xFFF59E0B)
            CelestraOrbState.INTERRUPTED -> Color(0xFFF97316)
            CelestraOrbState.ERROR -> Color(0xFFEF4444)
        },
        animationSpec = tween(250),
        label = "orb_primary_color"
    )

    val secondaryColor by animateColorAsState(
        targetValue = when (orbState) {
            CelestraOrbState.IDLE -> Color(0xFF7C3AED)
            CelestraOrbState.LISTENING -> Color(0xFF0EA5E9)
            CelestraOrbState.THINKING -> Color(0xFFEC4899)
            CelestraOrbState.SPEAKING -> Color(0xFF6366F1)
            CelestraOrbState.LAUGHING -> Color(0xFFEC4899)
            CelestraOrbState.INTERRUPTED -> Color(0xFF38BDF8)
            CelestraOrbState.ERROR -> Color(0xFFF97316)
        },
        animationSpec = tween(250),
        label = "orb_secondary_color"
    )

    Box(
        modifier = modifier
            .size(orbSize)
            .clip(CircleShape)
            .clickable { onTapOrb() }
            .semantics { contentDescription = "CELESTRA Orb, state ${orbState.label}" }
            .testTag("celestra_orb_canvas"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val center = Offset(w / 2f, h / 2f)
            val minDim = minOf(w, h)
            val baseRadius = minDim * 0.28f

            val dynamicBoost = when (orbState) {
                CelestraOrbState.LISTENING -> smoothedLevel * minDim * 0.12f
                CelestraOrbState.SPEAKING -> smoothedLevel * minDim * 0.14f
                CelestraOrbState.LAUGHING -> (0.04f + laughBounce * 0.08f + smoothedLevel * 0.11f) * minDim
                CelestraOrbState.THINKING -> pulse * minDim * 0.04f
                CelestraOrbState.INTERRUPTED -> (1f - pulse) * minDim * 0.05f
                CelestraOrbState.ERROR -> pulse * minDim * 0.03f
                CelestraOrbState.IDLE -> pulse * minDim * 0.025f
            }

            // Outer ambient glow halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.38f),
                        secondaryColor.copy(alpha = 0.16f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = minDim * 0.49f
                ),
                radius = minDim * 0.49f,
                center = center
            )

            // Reactive voice/laughter concentric wave rings
            val ringCount = when (orbState) {
                CelestraOrbState.LISTENING,
                CelestraOrbState.SPEAKING,
                CelestraOrbState.LAUGHING -> 3
                CelestraOrbState.INTERRUPTED,
                CelestraOrbState.ERROR -> 2
                else -> 1
            }

            for (i in 0 until ringCount) {
                val offsetWave = ((pulse + i * 0.33f) % 1f)
                val ringRadius = baseRadius + minDim * (0.07f + offsetWave * 0.15f) + dynamicBoost * (0.5f + i * 0.25f)
                val alpha = (1f - offsetWave).coerceIn(0.08f, 0.72f)
                drawCircle(
                    color = if (i % 2 == 0) primaryColor.copy(alpha = alpha) else secondaryColor.copy(alpha = alpha),
                    radius = ringRadius.coerceAtMost(minDim * 0.47f),
                    center = center,
                    style = Stroke(width = minDim * 0.018f)
                )
            }

            // THINKING rotating orbital ring / LAUGHING sparkle dots
            if (orbState == CelestraOrbState.THINKING) {
                rotate(degrees = phase, pivot = center) {
                    val arcR = baseRadius * 1.48f
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(primaryColor, secondaryColor, Color.Transparent, primaryColor),
                            center = center
                        ),
                        startAngle = 0f,
                        sweepAngle = 250f,
                        useCenter = false,
                        topLeft = Offset(center.x - arcR, center.y - arcR),
                        size = Size(arcR * 2f, arcR * 2f),
                        style = Stroke(width = minDim * 0.032f, cap = StrokeCap.Round)
                    )
                }
            } else if (orbState == CelestraOrbState.LAUGHING) {
                val sparkRadius = baseRadius + dynamicBoost + minDim * 0.11f
                for (k in 0 until 8) {
                    val angleRad = ((phase + k * 45f) * PI / 180.0)
                    val sx = center.x + (cos(angleRad) * sparkRadius).toFloat()
                    val sy = center.y + (sin(angleRad) * sparkRadius).toFloat()
                    drawCircle(
                        color = if (k % 2 == 0) Color(0xFFFDE047) else Color(0xFFEC4899),
                        radius = minDim * (0.018f + laughBounce * 0.012f),
                        center = Offset(sx, sy)
                    )
                }
            }

            // Main luminous core orb
            val coreRadius = (baseRadius + dynamicBoost * 0.45f).coerceAtMost(minDim * 0.39f)
            rotate(degrees = phase * 0.5f, pivot = center) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            primaryColor,
                            secondaryColor,
                            primaryColor.copy(alpha = 0.85f),
                            primaryColor
                        ),
                        center = center
                    ),
                    radius = coreRadius,
                    center = center
                )
            }

            // Specular highlight inside core
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.55f),
                        Color.White.copy(alpha = 0.10f),
                        Color.Transparent
                    ),
                    center = Offset(center.x - coreRadius * 0.28f, center.y - coreRadius * 0.28f),
                    radius = coreRadius * 0.85f
                ),
                radius = coreRadius * 0.92f,
                center = center
            )
        }
    }
}

/**
 * Full Live Conversation HUD shown cleanly inside CELESTRA ONE when live duplex voice mode is active.
 */
@Composable
fun CelestraLiveVoiceHud(
    orbState: CelestraOrbState,
    audioLevel: Float,
    activeEmotion: EmotionTone,
    activeLaughterStyle: LaughterStyle?,
    voiceSettings: VoiceSettingsState,
    liveUserTranscript: String,
    liveAssistantTranscript: String,
    liveVoiceError: String?,
    isDarkTheme: Boolean,
    onInterruptSpeech: () -> Unit,
    onRetryLive: () -> Unit,
    onEndConversation: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onPreviewLaugh: () -> Unit,
    onShareCameraFrame: (Bitmap) -> Unit,
    onOpenVoiceSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val surfaceBg = if (isDarkTheme) Color(0xFF131122) else Color(0xFFF8FAFC)
    val borderColor = if (isDarkTheme) Color(0xFF2D274D) else Color(0xFFE2E8F0)
    val textPrimary = if (isDarkTheme) Color.White else Color(0xFF0F172A)
    val textSecondary = if (isDarkTheme) Color(0xFFCBD5E1) else Color(0xFF475569)

    val quickCameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bmp: Bitmap? ->
        if (bmp != null) {
            onShareCameraFrame(bmp)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            runCatching { quickCameraLauncher.launch(null) }
        } else {
            Toast.makeText(context, "Camera permission is required to share live visual frames.", Toast.LENGTH_SHORT).show()
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .testTag("celestra_live_voice_hud")
    ) {
        val orbDiameter = if (maxWidth < 360.dp) 128.dp else 156.dp

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .align(Alignment.Center)
                .clip(RoundedCornerShape(24.dp))
                .background(surfaceBg)
                .border(1.2.dp, borderColor, RoundedCornerShape(24.dp))
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top Voice & Emotion Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (isDarkTheme) Color(0xFF1E1B3A) else Color(0xFFE0F2FE)
                ) {
                    Text(
                        text = buildString {
                            append(voiceSettings.profile.displayName)
                            append(" • ")
                            append(
                                if (orbState == CelestraOrbState.LAUGHING && activeLaughterStyle != null) {
                                    "Laughing (${activeLaughterStyle.displayName})"
                                } else {
                                    "${orbState.label} • ${activeEmotion.label}"
                                }
                            )
                        },
                        color = if (isDarkTheme) Color(0xFF7DD3FC) else Color(0xFF0369A1),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                            .testTag("celestra_orb_state_badge")
                    )
                }

                IconButton(
                    onClick = onOpenVoiceSettings,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("live_orb_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = "Voice and personality settings",
                        tint = textPrimary
                    )
                }
            }

            // Animated Central Orb
            CelestraIntelligenceOrb(
                orbState = orbState,
                audioLevel = audioLevel,
                orbSize = orbDiameter,
                onTapOrb = {
                    when (orbState) {
                        CelestraOrbState.SPEAKING,
                        CelestraOrbState.LAUGHING -> onInterruptSpeech()
                        CelestraOrbState.ERROR -> onRetryLive()
                        else -> Unit
                    }
                }
            )

            // Live Transcription / Status Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isDarkTheme) Color(0xFF0C0A18) else Color.White)
                    .border(1.dp, borderColor, RoundedCornerShape(14.dp))
                    .padding(12.dp)
                    .testTag("live_transcript_card"),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (!liveVoiceError.isNullOrBlank() && orbState == CelestraOrbState.ERROR) {
                    Text(
                        text = liveVoiceError,
                        color = Color(0xFFEF4444),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = onRetryLive,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9)),
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .heightIn(min = 48.dp)
                            .testTag("live_error_retry_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Reconnect Live Voice", fontWeight = FontWeight.Bold)
                    }
                } else {
                    if (liveUserTranscript.isNotBlank()) {
                        Text(
                            text = "You: $liveUserTranscript",
                            color = textSecondary,
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = when {
                            liveAssistantTranscript.isNotBlank() -> liveAssistantTranscript
                            orbState == CelestraOrbState.THINKING -> "Connecting CELESTRA Live Voice..."
                            orbState == CelestraOrbState.LAUGHING -> "Enjoying the moment with you..."
                            orbState == CelestraOrbState.INTERRUPTED -> "Paused — go ahead, I'm listening."
                            else -> "Speak naturally anytime — interrupt me whenever you want."
                        },
                        color = textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Quick Volume Control Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = "Voice volume",
                    tint = textSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Slider(
                    value = voiceSettings.volume,
                    onValueChange = onVolumeChange,
                    valueRange = 0.1f..1.0f,
                    colors = SliderDefaults.colors(
                        thumbColor = Color(0xFF0EA5E9),
                        activeTrackColor = Color(0xFF0EA5E9)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("live_orb_volume_slider")
                )
                Text(
                    text = "${(voiceSettings.volume * 100).toInt()}%",
                    color = textSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // Primary Accessible 48dp+ Action Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Interrupt / Barge-In button
                OutlinedButton(
                    onClick = onInterruptSpeech,
                    border = BorderStroke(1.dp, Color(0xFFF59E0B)),
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("live_orb_interrupt_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Stop,
                        contentDescription = "Interrupt speech",
                        tint = Color(0xFFF59E0B),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Interrupt", color = Color(0xFFF59E0B), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }

                // Natural Laughter reaction trigger
                OutlinedButton(
                    onClick = onPreviewLaugh,
                    border = BorderStroke(1.dp, Color(0xFFEC4899)),
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("live_orb_laugh_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Mood,
                        contentDescription = "Natural laughter reaction",
                        tint = Color(0xFFEC4899),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Laugh", color = Color(0xFFEC4899), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }

                // Camera Visual Share into active Live Voice
                IconButton(
                    onClick = {
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.CAMERA
                        ) == PackageManager.PERMISSION_GRANTED
                        if (granted) {
                            runCatching { quickCameraLauncher.launch(null) }
                        } else {
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(if (isDarkTheme) Color(0xFF1E293B) else Color(0xFFE2E8F0))
                        .testTag("live_orb_camera_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = "Share live camera frame",
                        tint = textPrimary
                    )
                }

                // End Conversation button
                Button(
                    onClick = onEndConversation,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                    shape = CircleShape,
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("live_orb_end_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.CallEnd,
                        contentDescription = "End live voice conversation",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

/**
 * Compact inline Orb Pill for active text-chat mode so users can launch duplex Live Voice
 * or interrupt active TTS speech with a single 48dp tap without switching screens or modes.
 */
@Composable
fun CelestraCompactOrbBar(
    orbState: CelestraOrbState,
    audioLevel: Float,
    voiceSettings: VoiceSettingsState,
    isLiveActive: Boolean,
    isDarkTheme: Boolean,
    onToggleLiveConversation: () -> Unit,
    onInterruptSpeech: () -> Unit,
    onOpenVoiceSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (isDarkTheme) Color(0xFF171329) else Color(0xFFF1F5F9)
    val border = if (isDarkTheme) Color(0xFF312B52) else Color(0xFFCBD5E1)
    val textMain = if (isDarkTheme) Color.White else Color(0xFF0F172A)
    val textSub = if (isDarkTheme) Color(0xFF94A3B8) else Color(0xFF475569)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(18.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .testTag("celestra_compact_orb_bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        CelestraIntelligenceOrb(
            orbState = orbState,
            audioLevel = audioLevel,
            orbSize = 44.dp,
            onTapOrb = {
                if (orbState == CelestraOrbState.SPEAKING || orbState == CelestraOrbState.LAUGHING) {
                    onInterruptSpeech()
                } else {
                    onToggleLiveConversation()
                }
            }
        )

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "${voiceSettings.profile.displayName} • ${orbState.label}",
                color = textMain,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (orbState == CelestraOrbState.SPEAKING || orbState == CelestraOrbState.LAUGHING) {
                    "Tap Stop or speak to interrupt instantly"
                } else {
                    "Tap Live Voice for real-time two-way talk"
                },
                color = textSub,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (orbState == CelestraOrbState.SPEAKING || orbState == CelestraOrbState.LAUGHING) {
            IconButton(
                onClick = onInterruptSpeech,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("compact_orb_stop_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Stop,
                    contentDescription = "Stop speaking",
                    tint = Color(0xFFF59E0B)
                )
            }
        }

        IconButton(
            onClick = onOpenVoiceSettings,
            modifier = Modifier
                .size(48.dp)
                .testTag("compact_orb_tune_button")
        ) {
            Icon(
                imageVector = Icons.Default.Tune,
                contentDescription = "Voice profile and personality settings",
                tint = textSub
            )
        }

        Button(
            onClick = onToggleLiveConversation,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isLiveActive) Color(0xFFEF4444) else Color(0xFF0EA5E9)
            ),
            shape = RoundedCornerShape(50),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("live_orb_mic_button")
        ) {
            Icon(
                imageVector = if (isLiveActive) Icons.Default.CallEnd else Icons.Default.GraphicEq,
                contentDescription = if (isLiveActive) "End live voice" else "Start live voice",
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = if (isLiveActive) "End" else "Live",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/**
 * Floating UI Overlay displaying live STT, LLM, and TTS service latencies so users can verify
 * self-hosted or cloud voice engine responsiveness at a glance.
 */
@Composable
fun VoiceLatencyOverlayIndicator(
    latencyState: VoicePipelineLatencyState,
    isDarkTheme: Boolean,
    onRefreshMetrics: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    val statusColor by animateColorAsState(
        targetValue = when (latencyState.healthStatus) {
            LatencyHealthStatus.OPTIMAL -> Color(0xFF22C55E)
            LatencyHealthStatus.FAIR -> Color(0xFFF59E0B)
            LatencyHealthStatus.SLOW -> Color(0xFFEF4444)
            LatencyHealthStatus.READY -> Color(0xFF38BDF8)
        },
        animationSpec = tween(250),
        label = "latency_status_color"
    )

    val cardBg = if (isDarkTheme) Color(0xE60F172A) else Color(0xEBFFFFFF)
    val cardBorder = if (isDarkTheme) Color(0x5538BDF8) else Color(0xFFBAE6FD)
    val pillBg = if (isDarkTheme) Color(0xFF1E293B) else Color(0xFFF1F5F9)
    val textPrimary = if (isDarkTheme) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    val textMuted = if (isDarkTheme) Color(0xFF94A3B8) else Color(0xFF475569)

    val sttText = latencyState.sttLatencyMs?.let { "${it}ms" } ?: "--"
    val llmText = latencyState.llmLatencyMs?.let { "${it}ms" } ?: "--"
    val ttsText = latencyState.ttsLatencyMs?.let { "${it}ms" } ?: "--"

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cardBg,
        border = BorderStroke(1.dp, cardBorder),
        shadowElevation = 8.dp,
        modifier = modifier
            .widthIn(max = 280.dp)
            .testTag("voice_latency_overlay")
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 4.dp, vertical = 2.dp)
                    .semantics {
                        contentDescription = "Voice pipeline latency indicator: STT $sttText, LLM $llmText, TTS $ttsText"
                    }
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                )
                Icon(
                    imageVector = Icons.Default.Speed,
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "STT $sttText · LLM $llmText · TTS $ttsText",
                    color = textPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Collapse latency details" else "Expand latency details",
                    tint = textMuted,
                    modifier = Modifier.size(16.dp)
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .testTag("voice_latency_overlay_details")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${latencyState.healthStatus.label} • ${latencyState.engineSource}",
                                color = statusColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (latencyState.isSelfHostedConfigured) {
                                    "Self-hosted engine telemetry"
                                } else {
                                    "On-device / Gemini pipeline"
                                },
                                color = textMuted,
                                fontSize = 10.sp
                            )
                        }
                        if (latencyState.isSelfHostedConfigured) {
                            IconButton(
                                onClick = onRefreshMetrics,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("voice_latency_refresh_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Refresh service latency metrics",
                                    tint = Color(0xFF38BDF8),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LatencyMetricChip(label = "STT", value = sttText, bg = pillBg, titleColor = textMuted, valColor = textPrimary, modifier = Modifier.weight(1f))
                        LatencyMetricChip(label = "LLM", value = llmText, bg = pillBg, titleColor = textMuted, valColor = textPrimary, modifier = Modifier.weight(1f))
                        LatencyMetricChip(label = "TTS", value = ttsText, bg = pillBg, titleColor = textMuted, valColor = textPrimary, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun LatencyMetricChip(
    label: String,
    value: String,
    bg: Color,
    titleColor: Color,
    valColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .padding(vertical = 6.dp, horizontal = 4.dp)
    ) {
        Text(text = label, color = titleColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text(text = value, color = valColor, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
    }
}
