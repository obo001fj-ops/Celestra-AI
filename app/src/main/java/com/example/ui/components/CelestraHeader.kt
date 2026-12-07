package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.SystemStatus
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import com.example.ui.theme.CelestraBorder
import com.example.ui.theme.CelestraBorderActive
import com.example.ui.theme.CelestraCyan
import com.example.ui.theme.CelestraCyanDark
import com.example.ui.theme.CelestraEmerald
import com.example.ui.theme.CelestraEmeraldDark
import com.example.ui.theme.CelestraSurface
import com.example.ui.theme.CelestraTextPrimary
import com.example.ui.theme.CelestraTextSecondary
import java.util.Calendar

fun celestraGreeting(userName: String = "Friend"): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val period = when (hour) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        in 17..20 -> "Good evening"
        else -> "Good night"
    }
    val safeName = userName.trim().ifBlank { "Friend" }
    return "$period, $safeName"
}

/**
 * Clean Meta AI style centered Home Hero:
 * Big colorful CELESTRA logo in the center -> "Good morning, [User's Name]" -> "Ask me anything...".
 * Only asks "What should I call you?" once if no Google/local name is available.
 */
@Composable
fun CelestraHomeHero(
    userName: String,
    isDarkSurface: Boolean,
    showAskNamePrompt: Boolean,
    onSaveName: (String) -> Unit,
    onDismissAskName: () -> Unit,
    onSignInWithGoogle: () -> Unit = {},
    isListening: Boolean = false,
    isThinking: Boolean = false,
    modifier: Modifier = Modifier
) {
    var nameInput by remember { mutableStateOf("") }
    val headingColor = if (isDarkSurface) Color.White else CelestraTextPrimary
    val subtitleColor = if (isDarkSurface) Color(0xFF94A3B8) else CelestraTextSecondary

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 14.dp)
            .testTag("celestra_home_hero"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.widthIn(max = 420.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            CelestraRoyalWakeLogo(
                sizeDp = 108,
                isListening = isListening,
                isThinking = isThinking
            )

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "CELESTRA",
                style = TextStyle(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF0EA5E9),
                            Color(0xFF7C3AED),
                            Color(0xFFEC4899),
                            Color(0xFFF59E0B)
                        )
                    ),
                    fontSize = 27.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 8.sp
                ),
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("home_hero_brand")
            )

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = celestraGreeting(userName),
                color = headingColor,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("home_hero_greeting")
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Ask me anything...",
                color = subtitleColor,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("home_hero_subtitle")
            )

            if (showAskNamePrompt) {
                Spacer(modifier = Modifier.height(22.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isDarkSurface) Color(0xFF111C34) else Color.White)
                        .border(
                            width = 1.dp,
                            color = if (isDarkSurface) Color(0x4438BDF8) else CelestraBorder,
                            shape = RoundedCornerShape(16.dp)
                        )
                        .padding(14.dp)
                        .testTag("ask_name_prompt_container"),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "What should I call you?",
                            color = headingColor,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        IconButton(
                            onClick = onDismissAskName,
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("dismiss_ask_name_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Dismiss name prompt",
                                tint = subtitleColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = nameInput,
                            onValueChange = { nameInput = it },
                            placeholder = {
                                Text(
                                    text = "Enter your first name",
                                    color = subtitleColor,
                                    fontSize = 13.sp
                                )
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    if (nameInput.trim().isNotEmpty()) {
                                        onSaveName(nameInput.trim())
                                    }
                                }
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = if (isDarkSurface) Color(0xFF0A1224) else Color(0xFFF8FAFC),
                                unfocusedContainerColor = if (isDarkSurface) Color(0xFF0A1224) else Color(0xFFF8FAFC),
                                focusedTextColor = headingColor,
                                unfocusedTextColor = headingColor,
                                focusedBorderColor = CelestraCyan,
                                unfocusedBorderColor = if (isDarkSurface) Color(0xFF334155) else CelestraBorder
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ask_name_input")
                        )

                        Button(
                            onClick = {
                                if (nameInput.trim().isNotEmpty()) {
                                    onSaveName(nameInput.trim())
                                }
                            },
                            enabled = nameInput.trim().isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(containerColor = CelestraCyanDark),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("save_name_button")
                        ) {
                            Text("Save", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }

                    OutlinedButton(
                        onClick = onSignInWithGoogle,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, CelestraCyan.copy(alpha = 0.55f)),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
                            .testTag("home_google_signin_button")
                    ) {
                        Text(
                            text = "Or use my Google account name",
                            color = CelestraCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

/**
 * Royal animated CELESTRA emblem with dual spinning orbital rings, golden star satellite,
 * crown, diagonal sheen sweep, 4-point star + pink/gold heart core, and vivid green
 * listening aura when wake-listening / mic capture is active.
 */
@Composable
fun CelestraRoyalWakeLogo(
    sizeDp: Int = 108,
    isListening: Boolean = false,
    isThinking: Boolean = false,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "celestra_royal_wake")
    val ring1Angle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isListening || isThinking) 5000 else 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring1_spin"
    )
    val ring2Angle by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isListening || isThinking) 8000 else 18000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring2_spin"
    )
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = if (isListening) 1.10f else 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isListening) 950 else 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "halo_pulse"
    )
    val shineProgress by infiniteTransition.animateFloat(
        initialValue = -0.6f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shine_sweep"
    )

    val outerContainerDp = (sizeDp * 1.44f).dp

    Box(
        modifier = modifier
            .size(outerContainerDp)
            .testTag("celestra_royal_wake_logo"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val sphereRadius = (sizeDp.dp.toPx() / 2f)
            val ring1Radius = sphereRadius * 1.19f
            val ring2Radius = sphereRadius * 1.36f

            // Ambient radial glow (turns electric green when actively listening)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = if (isListening) {
                        listOf(
                            Color(0xFF22C55E).copy(alpha = 0.55f * pulseScale),
                            Color(0xFF10B981).copy(alpha = 0.25f),
                            Color.Transparent
                        )
                    } else {
                        listOf(
                            Color(0xFFA78BFA).copy(alpha = 0.42f),
                            Color(0xFFEC4899).copy(alpha = 0.30f),
                            Color(0xFFF59E0B).copy(alpha = 0.18f),
                            Color.Transparent
                        )
                    },
                    center = Offset(cx, cy),
                    radius = sphereRadius * 1.38f * pulseScale
                ),
                radius = sphereRadius * 1.38f * pulseScale,
                center = Offset(cx, cy)
            )

            // Outer dashed violet ring
            rotate(degrees = ring1Angle, pivot = Offset(cx, cy)) {
                drawCircle(
                    color = Color(0xFFA78BFA).copy(alpha = 0.65f),
                    radius = ring1Radius,
                    center = Offset(cx, cy),
                    style = Stroke(
                        width = 1.8.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                    )
                )
            }

            // Outer gold orbital ring + orbiting golden 4-point spark
            rotate(degrees = ring2Angle, pivot = Offset(cx, cy)) {
                drawCircle(
                    color = Color(0xFFF9AB00).copy(alpha = 0.36f),
                    radius = ring2Radius,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.2.dp.toPx())
                )
                val sx = cx
                val sy = cy - ring2Radius
                val sr = 5.5.dp.toPx()
                val satStar = Path().apply {
                    moveTo(sx, sy - sr)
                    lineTo(sx + sr * 0.3f, sy - sr * 0.3f)
                    lineTo(sx + sr, sy)
                    lineTo(sx + sr * 0.3f, sy + sr * 0.3f)
                    lineTo(sx, sy + sr)
                    lineTo(sx - sr * 0.3f, sy + sr * 0.3f)
                    lineTo(sx - sr, sy)
                    lineTo(sx - sr * 0.3f, sy - sr * 0.3f)
                    close()
                }
                drawPath(satStar, color = Color(0xFFF59E0B))
            }

            // Active Green Listening Ring
            if (isListening) {
                drawCircle(
                    color = Color(0xFF22C55E),
                    radius = sphereRadius + 4.dp.toPx(),
                    center = Offset(cx, cy),
                    style = Stroke(width = 4.5.dp.toPx())
                )
            }

            // Main Royal Gradient Sphere (#0ea5e9 -> #7c3aed -> #ec4899 -> #f59e0b)
            val spherePath = Path().apply {
                addOval(
                    androidx.compose.ui.geometry.Rect(
                        left = cx - sphereRadius,
                        top = cy - sphereRadius,
                        right = cx + sphereRadius,
                        bottom = cy + sphereRadius
                    )
                )
            }
            clipPath(spherePath) {
                drawCircle(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF0EA5E9),
                            Color(0xFF7C3AED),
                            Color(0xFFEC4899),
                            Color(0xFFF59E0B)
                        ),
                        start = Offset(cx - sphereRadius, cy - sphereRadius),
                        end = Offset(cx + sphereRadius, cy + sphereRadius)
                    ),
                    radius = sphereRadius,
                    center = Offset(cx, cy)
                )

                // Diagonal light sheen sweep
                val sheenX = cx - sphereRadius + (sphereRadius * 2f) * shineProgress
                drawLine(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.42f),
                            Color.Transparent
                        ),
                        startX = sheenX - sphereRadius * 0.45f,
                        endX = sheenX + sphereRadius * 0.45f
                    ),
                    start = Offset(sheenX - sphereRadius * 0.4f, cy - sphereRadius * 1.3f),
                    end = Offset(sheenX + sphereRadius * 0.4f, cy + sphereRadius * 1.3f),
                    strokeWidth = sphereRadius * 0.55f
                )
            }

            // Crisp White 4-Point Spark inside sphere
            val starR = sphereRadius * 0.68f
            val waist = starR * 0.28f
            val starPath = Path().apply {
                moveTo(cx, cy - starR)
                lineTo(cx + waist, cy - waist)
                lineTo(cx + starR, cy)
                lineTo(cx + waist, cy + waist)
                lineTo(cx, cy + starR)
                lineTo(cx - waist, cy + waist)
                lineTo(cx - starR, cy)
                lineTo(cx - waist, cy - waist)
                close()
            }
            drawPath(starPath, color = Color.White)

            // Center Pink Accent Circle + Amber Heart Core
            drawCircle(
                color = Color(0xFFEC4899),
                radius = sphereRadius * 0.14f,
                center = Offset(cx, cy)
            )
            val hr = sphereRadius * 0.11f
            val heartPath = Path().apply {
                moveTo(cx, cy - hr * 0.35f)
                cubicTo(cx - hr * 0.65f, cy - hr * 1.0f, cx - hr * 1.35f, cy - hr * 0.15f, cx, cy + hr * 0.95f)
                cubicTo(cx + hr * 1.35f, cy - hr * 0.15f, cx + hr * 0.65f, cy - hr * 1.0f, cx, cy - hr * 0.35f)
                close()
            }
            drawPath(heartPath, color = Color(0xFFF59E0B))
        }

        // Royal Crown sitting gently above the sphere
        Text(
            text = "👑",
            fontSize = 18.sp,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = (sizeDp * 0.08f).dp)
        )
    }
}

/**
 * Advanced 4-point sharp glowing AI Cross / Spark logo (Blue, Purple, Pink, Orange).
 * Animates slow rotation + radiant glow pulse whenever CELESTRA is thinking/replying.
 */
@Composable
fun CelestraCrossLogo(
    sizeDp: Int = 40,
    isThinking: Boolean = false,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "celestra_cross_transition")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = if (isThinking) 1.15f else 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isThinking) 750 else 1600,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "cross_pulse"
    )
    val rotationDeg by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = if (isThinking) 360f else 12f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isThinking) 3600 else 5000,
                easing = if (isThinking) LinearEasing else FastOutSlowInEasing
            ),
            repeatMode = if (isThinking) RepeatMode.Restart else RepeatMode.Reverse
        ),
        label = "cross_rotate"
    )
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = if (isThinking) 0.45f else 0.22f,
        targetValue = if (isThinking) 0.85f else 0.42f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isThinking) 700 else 1800),
            repeatMode = RepeatMode.Reverse
        ),
        label = "cross_glow"
    )

    val crossGradient = Brush.linearGradient(
        colors = listOf(
            Color(0xFF2563EB), // Electric Blue
            Color(0xFF8B5CF6), // Neon Purple
            Color(0xFFEC4899), // Hot Pink
            Color(0xFFF97316)  // Glowing Orange
        )
    )

    Canvas(
        modifier = modifier
            .size(sizeDp.dp)
            .graphicsLayer {
                scaleX = pulseScale
                scaleY = pulseScale
            }
            .testTag("celestra_cross_logo")
    ) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = size.minDimension * 0.46f
        val waist = r * 0.17f

        // Ambient radiant halo glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF38BDF8).copy(alpha = glowAlpha),
                    Color(0xFF8B5CF6).copy(alpha = glowAlpha * 0.7f),
                    Color(0xFFEC4899).copy(alpha = glowAlpha * 0.4f),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = size.minDimension * 0.56f
            ),
            radius = size.minDimension * 0.56f,
            center = Offset(cx, cy)
        )

        val outerSparkPath = Path().apply {
            moveTo(cx, cy - r) // Top sharp point
            quadraticTo(cx + waist, cy - waist, cx + r, cy) // Right sharp point
            quadraticTo(cx + waist, cy + waist, cx, cy + r) // Bottom sharp point
            quadraticTo(cx - waist, cy + waist, cx - r, cy) // Left sharp point
            quadraticTo(cx - waist, cy - waist, cx, cy - r) // Close top
            close()
        }

        val innerR = r * 0.50f
        val innerWaist = innerR * 0.22f
        val innerCorePath = Path().apply {
            moveTo(cx, cy - innerR)
            quadraticTo(cx + innerWaist, cy - innerWaist, cx + innerR, cy)
            quadraticTo(cx + innerWaist, cy + innerWaist, cx, cy + innerR)
            quadraticTo(cx - innerWaist, cy + innerWaist, cx - innerR, cy)
            quadraticTo(cx - innerWaist, cy - innerWaist, cx, cy - innerR)
            close()
        }

        rotate(degrees = if (isThinking) rotationDeg else rotationDeg - 6f, pivot = Offset(cx, cy)) {
            drawPath(path = outerSparkPath, brush = crossGradient)
            drawPath(
                path = innerCorePath,
                color = Color.White.copy(alpha = if (isThinking) 0.92f else 0.78f)
            )
        }
    }
}

/**
 * Small round CELESTRA Home button for the top-left bar:
 * crisp circular badge containing the glowing CELESTRA cross logo (no text, no flower).
 */
@Composable
fun CelestraHomeIconButton(
    isThinking: Boolean = false,
    isDarkBar: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    androidx.compose.material3.IconButton(
        onClick = onClick,
        modifier = modifier
            .size(48.dp)
            .testTag("celestra_home_button")
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(
                    if (isDarkBar) Color(0xFF0E172E) else Color(0xFFEAF4FF)
                )
                .border(
                    width = 1.4.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF38BDF8),
                            Color(0xFF8B5CF6),
                            Color(0xFFEC4899)
                        )
                    ),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            CelestraCrossLogo(
                sizeDp = 24,
                isThinking = isThinking
            )
        }
    }
}

@Composable
fun CelestraHeader(
    userName: String = "Friend",
    isThinking: Boolean = false,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(CelestraSurface)
            .border(width = 1.dp, color = CelestraBorderActive)
            .padding(vertical = 16.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            CelestraCrossLogo(sizeDp = 42, isThinking = isThinking)
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = "CELESTRA",
                color = CelestraCyan,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 4.sp,
                modifier = Modifier.testTag("celestra_header_title")
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = celestraGreeting(userName),
            color = CelestraTextSecondary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
fun CelestraStatusBanner(
    clockTime: String,
    systemStatus: SystemStatus,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse_transition")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(CelestraEmeraldDark)
            .border(1.dp, CelestraEmerald.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .padding(14.dp)
            .testTag("status_banner")
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Start
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(CelestraEmerald)
                        .alpha(pulseAlpha)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "CELESTRA PRO CORE ONLINE",
                    color = CelestraEmerald,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = clockTime,
                color = CelestraEmerald.copy(alpha = 0.85f),
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.testTag("status_clock")
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "CORES: ${systemStatus.activeThreads} • RAM: ${systemStatus.memoryUsageMb} MB / ${systemStatus.maxMemoryMb} MB",
                color = CelestraEmerald.copy(alpha = 0.65f),
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

/**
 * Animated spinning Earth / orbital globe thinking indicator used while CELESTRA thinks or searches.
 */
@Composable
fun CelestraSpinningGlobeIndicator(
    loadingStep: String,
    isDarkSurface: Boolean = false,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "celestra_globe_spin")
    val spinPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "globe_phase"
    )
    val orbitAngleDeg by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbit_angle"
    )

    val containerBg = if (isDarkSurface) Color(0xFF0E1A33) else Color.White
    val containerBorder = if (isDarkSurface) Color(0x5538BDF8) else Color(0x440284C7)
    val labelColor = if (isDarkSurface) Color(0xFF38BDF8) else Color(0xFF0284C7)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(containerBg)
            .border(1.dp, containerBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("celestra_spinning_globe_indicator")
    ) {
        Canvas(modifier = Modifier.size(26.dp)) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val r = size.minDimension * 0.38f

            // Earth ocean sphere gradient
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF38BDF8),
                        Color(0xFF0284C7),
                        Color(0xFF1E3A8A)
                    ),
                    center = Offset(cx - r * 0.28f, cy - r * 0.28f),
                    radius = r * 1.45f
                ),
                radius = r,
                center = Offset(cx, cy)
            )

            // Rotating longitudinal meridian ellipses for 3D spinning globe effect
            val meridianCount = 3
            for (i in 0 until meridianCount) {
                val angleRad = ((spinPhase + i.toFloat() / meridianCount) * PI).toFloat()
                val rx = abs(cos(angleRad)) * r
                if (rx > 0.8f) {
                    drawOval(
                        color = Color(0xFF7DD3FC).copy(alpha = 0.65f),
                        topLeft = Offset(cx - rx, cy - r),
                        size = Size(rx * 2f, r * 2f),
                        style = Stroke(width = 1.dp.toPx())
                    )
                }
            }

            // Equator line
            drawLine(
                color = Color(0xFFBAE6FD).copy(alpha = 0.72f),
                start = Offset(cx - r, cy),
                end = Offset(cx + r, cy),
                strokeWidth = 1.dp.toPx()
            )

            // Globe outline highlight
            drawCircle(
                color = Color(0xFF34D399).copy(alpha = 0.75f),
                radius = r,
                center = Offset(cx, cy),
                style = Stroke(width = 1.1.dp.toPx())
            )

            // Tilted orbital ring & orbiting star spark
            rotate(degrees = -22f, pivot = Offset(cx, cy)) {
                val orbitRx = r * 1.24f
                val orbitRy = r * 0.44f
                drawOval(
                    color = Color(0xFF8B5CF6).copy(alpha = 0.62f),
                    topLeft = Offset(cx - orbitRx, cy - orbitRy),
                    size = Size(orbitRx * 2f, orbitRy * 2f),
                    style = Stroke(width = 1.1.dp.toPx())
                )
                val satRad = Math.toRadians(orbitAngleDeg.toDouble())
                val satX = cx + (orbitRx * cos(satRad)).toFloat()
                val satY = cy + (orbitRy * sin(satRad)).toFloat()
                drawCircle(
                    color = Color(0xFFFACC15),
                    radius = 2.2.dp.toPx(),
                    center = Offset(satX, satY)
                )
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        Text(
            text = loadingStep.ifBlank { "Thinking straight..." },
            color = labelColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
