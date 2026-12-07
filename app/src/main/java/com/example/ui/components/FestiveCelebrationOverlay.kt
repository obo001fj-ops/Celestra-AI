package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Calendar
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

enum class FestiveThemeMode(val id: String, val label: String) {
    AUTO_SEASONAL("auto", "Auto Seasonal"),
    CHRISTMAS("christmas", "Christmas Snow & Lights"),
    NEW_YEAR("new_year", "New Year Fireworks & Countdown"),
    OFF("off", "Off");

    companion object {
        fun fromId(id: String?): FestiveThemeMode {
            return entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) }
                ?: AUTO_SEASONAL
        }
    }
}

data class NewYearCountdownSnapshot(
    val targetYear: Int,
    val isNewYearDayPeriod: Boolean,
    val days: Long,
    val hours: Long,
    val minutes: Long,
    val seconds: Long
) {
    val formattedLabel: String
        get() = if (isNewYearDayPeriod) {
            "Happy New Year $targetYear!"
        } else {
            String.format(
                Locale.US,
                "%02dd %02dh %02dm %02ds to %d",
                days,
                hours,
                minutes,
                seconds,
                targetYear
            )
        }
}

object SeasonalCelebrationDetector {

    fun detectSeasonalModeFromCalendar(nowMs: Long = System.currentTimeMillis()): FestiveThemeMode {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val month = cal.get(Calendar.MONTH) // 0-indexed: Dec = 11, Jan = 0
        val day = cal.get(Calendar.DAY_OF_MONTH)
        return when {
            month == Calendar.DECEMBER && day in 15..27 -> FestiveThemeMode.CHRISTMAS
            (month == Calendar.DECEMBER && day >= 28) || (month == Calendar.JANUARY && day <= 5) -> FestiveThemeMode.NEW_YEAR
            else -> FestiveThemeMode.OFF
        }
    }

    fun resolveEffectiveMode(
        configuredMode: FestiveThemeMode,
        chatTriggeredMode: FestiveThemeMode? = null,
        nowMs: Long = System.currentTimeMillis()
    ): FestiveThemeMode {
        if (configuredMode == FestiveThemeMode.OFF) return FestiveThemeMode.OFF
        if (chatTriggeredMode != null && chatTriggeredMode != FestiveThemeMode.OFF && chatTriggeredMode != FestiveThemeMode.AUTO_SEASONAL) {
            return chatTriggeredMode
        }
        if (configuredMode == FestiveThemeMode.CHRISTMAS || configuredMode == FestiveThemeMode.NEW_YEAR) {
            return configuredMode
        }
        return detectSeasonalModeFromCalendar(nowMs)
    }

    fun detectFestiveIntentFromMessage(rawInput: String): FestiveThemeMode? {
        val low = rawInput.trim().lowercase(Locale.US)
        if (low.isBlank()) return null
        val christmasTerms = listOf(
            "merry christmas", "happy christmas", "xmas", "christmas snow",
            "christmas lights", "jingle bells", "santa", "feliz navidad"
        )
        if (christmasTerms.any { low.contains(it) }) {
            return FestiveThemeMode.CHRISTMAS
        }
        val newYearTerms = listOf(
            "happy new year", "new year countdown", "new year eve", "midnight countdown",
            "new year fireworks", "launch fireworks", "let it snow"
        )
        if (newYearTerms.any { low.contains(it) }) {
            return if (low.contains("let it snow")) FestiveThemeMode.CHRISTMAS else FestiveThemeMode.NEW_YEAR
        }
        return null
    }

    fun computeNewYearCountdown(nowMs: Long = System.currentTimeMillis()): NewYearCountdownSnapshot {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val month = cal.get(Calendar.MONTH)
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val year = cal.get(Calendar.YEAR)

        if (month == Calendar.JANUARY && day <= 5) {
            return NewYearCountdownSnapshot(
                targetYear = year,
                isNewYearDayPeriod = true,
                days = 0,
                hours = 0,
                minutes = 0,
                seconds = 0
            )
        }

        val targetCal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year + 1)
            set(Calendar.MONTH, Calendar.JANUARY)
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val diffSec = ((targetCal.timeInMillis - nowMs).coerceAtLeast(0L)) / 1000L
        val days = diffSec / 86400L
        val hours = (diffSec % 86400L) / 3600L
        val minutes = (diffSec % 3600L) / 60L
        val seconds = diffSec % 60L

        return NewYearCountdownSnapshot(
            targetYear = year + 1,
            isNewYearDayPeriod = diffSec == 0L,
            days = days,
            hours = hours,
            minutes = minutes,
            seconds = seconds
        )
    }
}

private data class SnowflakeParticle(
    val xFraction: Float,
    val yOffset: Float,
    val speedFactor: Float,
    val radiusDp: Float,
    val swayAmplitude: Float,
    val phase: Float,
    val alpha: Float
)

@Composable
fun FestiveCelebrationOverlay(
    effectiveMode: FestiveThemeMode,
    bannerDismissed: Boolean,
    isDarkTheme: Boolean,
    onDismissBanner: () -> Unit,
    onPlayChristmasChime: () -> Unit,
    onTriggerNewYearFireworks: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (effectiveMode == FestiveThemeMode.OFF || effectiveMode == FestiveThemeMode.AUTO_SEASONAL) {
        return
    }

    val infiniteTransition = rememberInfiniteTransition(label = "festive_loop")
    val animPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "festive_phase"
    )
    val twinklePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "lights_twinkle"
    )

    val snowflakes = remember {
        val rng = Random(20261225)
        List(38) {
            SnowflakeParticle(
                xFraction = rng.nextFloat(),
                yOffset = rng.nextFloat(),
                speedFactor = 0.7f + rng.nextFloat() * 0.9f,
                radiusDp = 1.6f + rng.nextFloat() * 2.6f,
                swayAmplitude = 0.015f + rng.nextFloat() * 0.02f,
                phase = rng.nextFloat() * 6.28f,
                alpha = 0.42f + rng.nextFloat() * 0.48f
            )
        }
    }

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(effectiveMode) {
        if (effectiveMode == FestiveThemeMode.NEW_YEAR) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(1000L)
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (effectiveMode == FestiveThemeMode.CHRISTMAS) {
            // 1. Twinkling Christmas Lights Garland along top edge
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .align(Alignment.TopCenter)
                    .testTag("christmas_lights_garland")
            ) {
                val w = size.width
                val h = size.height
                val wirePath = Path()
                val bulbCount = 13
                val sag = h * 0.42f
                wirePath.moveTo(0f, h * 0.18f)
                for (i in 1..bulbCount) {
                    val x = w * (i.toFloat() / bulbCount)
                    val prevX = w * ((i - 1).toFloat() / bulbCount)
                    val midX = (x + prevX) * 0.5f
                    wirePath.quadraticTo(midX, sag, x, h * 0.18f)
                }
                drawPath(
                    path = wirePath,
                    color = if (isDarkTheme) Color(0xFF475569) else Color(0xFF334155),
                    style = Stroke(width = 1.8.dp.toPx())
                )

                val bulbColors = listOf(
                    Color(0xFFEF4444), // Red
                    Color(0xFF22C55E), // Emerald
                    Color(0xFFFACC15), // Gold
                    Color(0xFF38BDF8)  // Ice Blue
                )
                for (i in 0 until bulbCount) {
                    val cx = w * ((i + 0.5f) / bulbCount)
                    val cy = h * 0.34f
                    val color = bulbColors[i % bulbColors.size]
                    val glow = 0.45f + 0.55f * ((sin(twinklePhase + i * 0.9f) + 1f) * 0.5f)
                    drawCircle(
                        color = color.copy(alpha = glow * 0.32f),
                        radius = 10.dp.toPx(),
                        center = Offset(cx, cy)
                    )
                    drawCircle(
                        color = color.copy(alpha = (0.55f + glow * 0.45f).coerceIn(0f, 1f)),
                        radius = 4.dp.toPx(),
                        center = Offset(cx, cy)
                    )
                }
            }

            // 2. Non-blocking falling snow particles
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("christmas_snow_overlay")
            ) {
                val w = size.width
                val h = size.height
                val snowTint = if (isDarkTheme) Color(0xFFF8FAFC) else Color(0xFFBAE6FD)
                snowflakes.forEach { flake ->
                    val yCycle = (flake.yOffset + animPhase * flake.speedFactor) % 1f
                    val sway = sin(animPhase * 2f * PI.toFloat() + flake.phase) * flake.swayAmplitude
                    val px = ((flake.xFraction + sway).coerceIn(0.01f, 0.99f)) * w
                    val py = yCycle * h
                    drawCircle(
                        color = snowTint.copy(alpha = flake.alpha),
                        radius = flake.radiusDp.dp.toPx(),
                        center = Offset(px, py)
                    )
                }
            }
        }

        // 3. Seasonal Greeting / New Year Countdown Banner (compact, dismissible, non-intrusive)
        AnimatedVisibility(
            visible = !bannerDismissed,
            enter = fadeIn(tween(240)),
            exit = fadeOut(tween(240)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 68.dp, start = 16.dp, end = 16.dp)
        ) {
            if (effectiveMode == FestiveThemeMode.CHRISTMAS) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(Color(0xE67F1D1D), Color(0xE614532D))
                            )
                        )
                        .border(1.dp, Color(0xFFFACC15).copy(alpha = 0.7f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("christmas_greeting_banner")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(text = "🎄", fontSize = 18.sp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Merry Christmas from CELESTRA!",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                            Text(
                                text = "Snowfall & holiday lights active",
                                color = Color(0xFFFEF08A),
                                fontSize = 11.sp
                            )
                        }
                    }
                    IconButton(
                        onClick = onPlayChristmasChime,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("christmas_chime_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = "Play Christmas chime",
                            tint = Color(0xFFFEF08A)
                        )
                    }
                    IconButton(
                        onClick = onDismissBanner,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("festive_banner_dismiss")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Dismiss Christmas banner",
                            tint = Color.White
                        )
                    }
                }
            } else {
                val snapshot = SeasonalCelebrationDetector.computeNewYearCountdown(nowMs)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(Color(0xE61E1B4B), Color(0xE64C1D95))
                            )
                        )
                        .border(1.dp, Color(0xFFFBBF24).copy(alpha = 0.8f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("new_year_banner")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text(text = "🎆", fontSize = 18.sp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = if (snapshot.isNewYearDayPeriod) "Happy New Year ${snapshot.targetYear}!" else "New Year Countdown",
                                color = Color(0xFFFDE68A),
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                            Text(
                                text = snapshot.formattedLabel,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp,
                                modifier = Modifier.testTag("new_year_countdown_text")
                            )
                        }
                    }
                    IconButton(
                        onClick = onTriggerNewYearFireworks,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("new_year_fireworks_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = "Launch New Year fireworks",
                            tint = Color(0xFFFACC15)
                        )
                    }
                    IconButton(
                        onClick = onDismissBanner,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("festive_banner_dismiss")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Dismiss New Year banner",
                            tint = Color.White
                        )
                    }
                }
            }
        }
    }
}
