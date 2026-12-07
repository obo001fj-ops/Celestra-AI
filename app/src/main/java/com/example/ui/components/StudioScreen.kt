package com.example.ui.components

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.GeneratedMediaItem
import com.example.domain.MediaQuality
import com.example.domain.MediaType
import com.example.ui.shareText
import com.example.ui.theme.CelestraBorder
import com.example.ui.theme.CelestraCyan
import com.example.ui.theme.CelestraCyanDark
import com.example.ui.theme.CelestraEmerald
import com.example.ui.theme.CelestraInputBg
import com.example.ui.theme.CelestraSurface
import com.example.ui.theme.CelestraSurfaceElevated
import com.example.ui.theme.CelestraSurfaceVariant
import com.example.ui.theme.CelestraTextMuted
import com.example.ui.theme.CelestraTextPrimary
import com.example.ui.theme.CelestraTextSecondary
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun StudioScreen(
    prompt: String,
    onPromptChange: (String) -> Unit,
    mediaType: MediaType,
    onMediaTypeChange: (MediaType) -> Unit,
    quality: MediaQuality,
    onQualityChange: (MediaQuality) -> Unit,
    apiUrl: String,
    onApiUrlChange: (String) -> Unit,
    statusText: String,
    isGenerating: Boolean,
    progress: Int,
    latestResult: GeneratedMediaItem?,
    gallery: List<GeneratedMediaItem>,
    onGenerate: () -> Unit,
    onClearResult: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showApiSettings by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 700.dp)
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
            .testTag("celestra_studio_screen"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header matching user's HTML: CELESTRA AI STUDIO • Advanced creative intelligence
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(CelestraSurface)
                .border(1.dp, CelestraBorder, RoundedCornerShape(14.dp))
                .padding(18.dp)
        ) {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = "Creative AI",
                            tint = CelestraCyan,
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "CELESTRA AI STUDIO",
                                color = CelestraCyan,
                                fontWeight = FontWeight.Bold,
                                fontSize = 20.sp,
                                letterSpacing = 2.sp
                            )
                            Text(
                                text = "Advanced creative intelligence",
                                color = CelestraTextSecondary,
                                fontSize = 12.sp
                            )
                        }
                    }

                    IconButton(onClick = { showApiSettings = !showApiSettings }) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "API Settings",
                            tint = if (showApiSettings) CelestraCyan else CelestraTextMuted
                        )
                    }
                }

                // Collapsible Backend API Configuration
                AnimatedVisibility(visible = showApiSettings) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(CelestraSurfaceVariant)
                            .border(1.dp, CelestraBorder, RoundedCornerShape(8.dp))
                            .padding(10.dp)
                    ) {
                        Text(
                            text = "Backend Media API Endpoint (Default: http://localhost:3000)",
                            color = CelestraTextSecondary,
                            fontSize = 11.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedTextField(
                            value = apiUrl,
                            onValueChange = onApiUrlChange,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("studio_api_url_input"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = CelestraInputBg,
                                unfocusedContainerColor = CelestraInputBg,
                                focusedBorderColor = CelestraCyan,
                                unfocusedBorderColor = CelestraBorder,
                                focusedTextColor = CelestraTextPrimary,
                                unfocusedTextColor = CelestraTextPrimary
                            ),
                            shape = RoundedCornerShape(8.dp)
                        )
                    }
                }
            }
        }

        // Section: Describe your creation
        Text(
            text = "Describe your creation",
            color = CelestraTextPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp
        )

        OutlinedTextField(
            value = prompt,
            onValueChange = onPromptChange,
            placeholder = {
                Text(
                    text = "Describe the image or video you want CELESTRA to create...",
                    color = CelestraTextMuted,
                    fontSize = 14.sp
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(130.dp)
                .testTag("studio_prompt_input"),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = CelestraInputBg,
                unfocusedContainerColor = CelestraInputBg,
                focusedBorderColor = CelestraCyan,
                unfocusedBorderColor = CelestraBorder,
                focusedTextColor = CelestraTextPrimary,
                unfocusedTextColor = CelestraTextPrimary
            ),
            shape = RoundedCornerShape(10.dp),
            maxLines = 6
        )

        // Inspiration Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "Quantum processor in cryogenic mist",
                "Cyberpunk metropolis in neon rain",
                "Deep space nebula with tachyon pulses",
                "Bioluminescent cybernetic organism"
            ).forEach { suggestion ->
                SuggestionChip(
                    onClick = { onPromptChange(suggestion) },
                    label = { Text(suggestion, fontSize = 11.sp, color = CelestraCyan) },
                    colors = SuggestionChipDefaults.suggestionChipColors(containerColor = CelestraSurface),
                    border = SuggestionChipDefaults.suggestionChipBorder(enabled = true, borderColor = CelestraBorder)
                )
            }
        }

        // Select: Generation Type (Image vs Video)
        Text(
            text = "Media Type",
            color = CelestraTextSecondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MediaType.values().forEach { type ->
                FilterChip(
                    selected = mediaType == type,
                    onClick = { onMediaTypeChange(type) },
                    label = {
                        Text(
                            text = type.label,
                            fontWeight = if (mediaType == type) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 13.sp
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (type == MediaType.IMAGE) Icons.Default.AutoAwesome else Icons.Default.Movie,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CelestraCyanDark,
                        selectedLabelColor = Color.White,
                        selectedLeadingIconColor = Color.White,
                        containerColor = CelestraSurface,
                        labelColor = CelestraTextSecondary,
                        iconColor = CelestraTextSecondary
                    ),
                    modifier = Modifier.weight(1f).testTag("type_chip_${type.name.lowercase()}")
                )
            }
        }

        // Select: Quality (Low / Medium / High)
        Text(
            text = "Quality Level",
            color = CelestraTextSecondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MediaQuality.values().forEach { q ->
                FilterChip(
                    selected = quality == q,
                    onClick = { onQualityChange(q) },
                    label = { Text(q.label, fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CelestraSurfaceElevated,
                        selectedLabelColor = CelestraCyan,
                        containerColor = CelestraSurface,
                        labelColor = CelestraTextSecondary
                    ),
                    modifier = Modifier.weight(1f).testTag("quality_chip_${q.name.lowercase()}")
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Main Action Button matching HTML: GENERATE WITH CELESTRA
        Button(
            onClick = onGenerate,
            enabled = !isGenerating,
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF167EEA),
                disabledContainerColor = Color(0xFF167EEA).copy(alpha = 0.5f)
            ),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("generate_media_button")
        ) {
            if (isGenerating) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "CELESTRA IS CREATING...",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            } else {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "GENERATE WITH CELESTRA",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    letterSpacing = 1.sp
                )
            }
        }

        // Status Readout
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(CelestraSurface)
                .border(1.dp, CelestraBorder, RoundedCornerShape(8.dp))
                .padding(12.dp)
                .testTag("studio_status_banner")
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isGenerating) {
                        CircularProgressIndicator(
                            color = CelestraEmerald,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    } else {
                        Text(
                            text = "● ",
                            color = CelestraEmerald,
                            fontSize = 14.sp
                        )
                    }
                    Text(
                        text = statusText,
                        color = CelestraEmerald,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (isGenerating && mediaType == MediaType.VIDEO && progress > 0) {
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { progress / 100f },
                        color = CelestraEmerald,
                        trackColor = CelestraSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                }
            }
        }

        // Result Container matching HTML
        if (latestResult != null) {
            MediaResultCard(
                item = latestResult,
                onDismiss = onClearResult,
                onShare = {
                    shareText(
                        context,
                        "CELESTRA AI Creation:\nPrompt: ${latestResult.prompt}\nRevised: ${latestResult.revisedPrompt}",
                        "Share CELESTRA Creation"
                    )
                }
            )
        }

        // Gallery of Past Studio Creations
        if (gallery.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Studio Creations Vault (${gallery.size})",
                color = CelestraCyan,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )

            gallery.forEach { item ->
                GalleryMediaRow(
                    item = item,
                    onShare = {
                        shareText(
                            context,
                            "CELESTRA AI Creation [${item.type.name}]:\n${item.prompt}",
                            "Share Creation"
                        )
                    }
                )
            }
        }

        CelestraFooter()
    }
}

@Composable
fun MediaResultCard(
    item: GeneratedMediaItem,
    onDismiss: () -> Unit,
    onShare: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(CelestraSurface)
            .border(1.dp, CelestraCyan, RoundedCornerShape(13.dp))
            .padding(14.dp)
            .testTag("media_result_card")
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (item.type == MediaType.IMAGE) Icons.Default.AutoAwesome else Icons.Default.VideoLibrary,
                        contentDescription = null,
                        tint = CelestraCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (item.type == MediaType.IMAGE) "Generated Image" else "Generated Video (8s)",
                        color = CelestraCyan,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }

                Row {
                    IconButton(onClick = onShare, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Share, contentDescription = "Share", tint = CelestraCyan, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Clear, contentDescription = "Clear", tint = CelestraTextMuted, modifier = Modifier.size(18.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Visual Canvas / Player
            if (item.type == MediaType.IMAGE) {
                ProceduralImageCanvas(
                    prompt = item.prompt,
                    seed = item.seed,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, CelestraBorder, RoundedCornerShape(10.dp))
                )
            } else {
                VideoPlayerMockView(
                    prompt = item.prompt,
                    durationSeconds = item.durationSeconds,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, CelestraBorder, RoundedCornerShape(10.dp))
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "Prompt: ${item.prompt}",
                color = CelestraTextPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp
            )

            Text(
                text = "Technical Synthesis: ${item.revisedPrompt}",
                color = CelestraTextSecondary,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

@Composable
fun ProceduralImageCanvas(
    prompt: String,
    seed: Long,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "image_glow")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 6.283f,
        animationSpec = infiniteRepeatable(
            animation = tween(6000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    Canvas(modifier = modifier.background(Color(0xFF070E1C))) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f

        // Background Radial Gradient
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF14305A),
                    Color(0xFF0C1930),
                    Color(0xFF050B16)
                ),
                center = Offset(cx, cy),
                radius = w * 0.7f
            )
        )

        // Geometric Sci-Fi Quantum Rings
        val numRings = 6
        for (i in 1..numRings) {
            val r = (w / 2.4f) * (i.toFloat() / numRings)
            val ringColor = if (i % 2 == 0) Color(0xFF53CAFF).copy(alpha = 0.5f) else Color(0xFF53E5B5).copy(alpha = 0.4f)
            drawCircle(
                color = ringColor,
                radius = r,
                center = Offset(cx, cy),
                style = Stroke(width = 1.5.dp.toPx())
            )
        }

        // Orbiting Quantum Particle Lattice
        val numNodes = 12
        for (k in 0 until numNodes) {
            val angle = (k.toDouble() / numNodes) * 2.0 * Math.PI + phase
            val dist = w * 0.32f + (sin(phase + k) * 20f)
            val px = (cx + cos(angle) * dist).toFloat()
            val py = (cy + sin(angle) * dist).toFloat()

            drawLine(
                color = Color(0xFF65C7FF).copy(alpha = 0.35f),
                start = Offset(cx, cy),
                end = Offset(px, py),
                strokeWidth = 1.dp.toPx()
            )

            drawCircle(
                color = if (k % 2 == 0) Color(0xFF65C7FF) else Color(0xFF53E5B5),
                radius = 5.dp.toPx(),
                center = Offset(px, py)
            )
        }

        // Center Pulsing Core
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFFFFFF), Color(0xFF65C7FF), Color(0x00000000)),
                center = Offset(cx, cy),
                radius = 40.dp.toPx()
            ),
            radius = 35.dp.toPx(),
            center = Offset(cx, cy)
        )
    }
}

@Composable
fun VideoPlayerMockView(
    prompt: String,
    durationSeconds: Int = 8,
    modifier: Modifier = Modifier
) {
    var isPlaying by remember { mutableStateOf(true) }
    var currentSeconds by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            delay(100)
            currentSeconds = (currentSeconds + 0.1f) % durationSeconds
        }
    }

    Box(
        modifier = modifier
            .background(Color(0xFF060B16))
            .testTag("video_player_view")
    ) {
        ProceduralImageCanvas(
            prompt = prompt,
            seed = 42L,
            modifier = Modifier.fillMaxSize()
        )

        // Video Controls Overlay
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.25f))
                .padding(10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "▶ 1280x720 • 60 FPS • CELESTRA VIDEO",
                    color = Color(0xFF53E5B5),
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = String.format("00:0%d / 00:0%d", currentSeconds.toInt(), durationSeconds),
                    color = Color.White,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { isPlaying = !isPlaying },
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF167EEA))
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = "Play/Pause",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                LinearProgressIndicator(
                    progress = { (currentSeconds / durationSeconds).coerceIn(0f, 1f) },
                    color = Color(0xFF65C7FF),
                    trackColor = Color(0xFF203550),
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
            }
        }
    }
}

@Composable
fun GalleryMediaRow(
    item: GeneratedMediaItem,
    onShare: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(CelestraSurface)
            .border(1.dp, CelestraBorder, RoundedCornerShape(10.dp))
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(CelestraSurfaceVariant)
                    .border(1.dp, CelestraBorder, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (item.type == MediaType.IMAGE) Icons.Default.AutoAwesome else Icons.Default.Movie,
                    contentDescription = null,
                    tint = CelestraCyan,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column {
                Text(
                    text = item.prompt,
                    color = CelestraTextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    maxLines = 1
                )
                Text(
                    text = "${item.type.name} • ${item.quality.name} Quality",
                    color = CelestraTextSecondary,
                    fontSize = 10.sp
                )
            }
        }

        IconButton(onClick = onShare, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.Share, contentDescription = "Share", tint = CelestraCyan, modifier = Modifier.size(16.dp))
        }
    }
}
