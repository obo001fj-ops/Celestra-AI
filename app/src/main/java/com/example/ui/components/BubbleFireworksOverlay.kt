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
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.util.FireworkShellStyle
import com.example.util.FireworksSoundEngine
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

private data class FireworkBurstSeed(
    val cxFraction: Float,
    val cyFraction: Float,
    val launchDelay: Float,
    val primaryColor: Color,
    val secondaryColor: Color,
    val spokeCount: Int
)

private data class AmbientSparkSeed(
    val xFraction: Float,
    val yFraction: Float,
    val speedY: Float,
    val phase: Float,
    val radiusDp: Float,
    val color: Color
)

private data class NightStar(
    val xFraction: Float,
    val yFraction: Float,
    val radiusDp: Float,
    val phase: Float
)

private data class SkySparkParticle(
    val dirX: Float,
    val dirY: Float,
    val depthZ: Float,
    val speedFactor: Float,
    val color: Color,
    val coolColor: Color,
    val sizeDp: Float,
    val twinklePhase: Float,
    val hasStrobeCrackle: Boolean,
    val gravityMultiplier: Float,
    val dragRate: Float
)

private data class AscentEmberSeed(
    val phaseOffset: Float,
    val driftX: Float,
    val sizeDp: Float,
    val color: Color
)

private data class SkyFireworkRocket(
    val startXFraction: Float,
    val controlXFraction: Float,
    val controlYFraction: Float,
    val burstXFraction: Float,
    val burstYFraction: Float,
    val launchStartSec: Float,
    val ascentDurationSec: Float,
    val burstDurationSec: Float,
    val style: FireworkShellStyle,
    val rocketColor: Color,
    val secondaryColor: Color,
    val sparks: List<SkySparkParticle>,
    val ascentEmbers: List<AscentEmberSeed>
)

private fun quadBezierPoint(
    p0x: Float,
    p0y: Float,
    cpx: Float,
    cpy: Float,
    p1x: Float,
    p1y: Float,
    t: Float
): Offset {
    val inv = 1f - t
    val x = inv * inv * p0x + 2f * inv * t * cpx + t * t * p1x
    val y = inv * inv * p0y + 2f * inv * t * cpy + t * t * p1y
    return Offset(x, y)
}

/**
 * Full-height Middle-Chat NATURAL NIGHT-SKY FIREWORKS display:
 * - Synchronized directly with FireworksSoundEngine.SHOW_CUES
 * - Shells shoot up along natural curved trajectories spraying sizzling ember tails
 * - 3D-projected spherical bursts (Chrysanthemum, Peony, Golden Willow Rain, Crackling Palm)
 *   with air drag deceleration, gravity droop, incandescent-to-ember cooling, and sky glow
 */
@Composable
fun MiddleChatFireworksOverlay(
    fireworksSessionId: String?,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = fireworksSessionId != null,
        enter = fadeIn(tween(140)),
        exit = fadeOut(tween(420)),
        modifier = modifier
    ) {
        val sessionKey = fireworksSessionId ?: return@AnimatedVisibility
        val palette = remember {
            listOf(
                Color(0xFFFF3B30), // Ruby Red
                Color(0xFFFFD60A), // Imperial Gold
                Color(0xFF38BDF8), // Electric Sky Blue
                Color(0xFF30D158), // Emerald Green
                Color(0xFFBF5AF2), // Amethyst Purple
                Color(0xFFFF9F0A)  // Amber Orange
            )
        }

        val nightStars = remember(sessionKey) {
            val rng = Random(sessionKey.hashCode() xor 0x1357)
            List(34) {
                NightStar(
                    xFraction = rng.nextFloat(),
                    yFraction = rng.nextFloat() * 0.65f,
                    radiusDp = 0.6f + rng.nextFloat() * 1.1f,
                    phase = rng.nextFloat() * 6.28f
                )
            }
        }

        val rockets = remember(sessionKey) {
            val rng = Random(sessionKey.hashCode())
            FireworksSoundEngine.SHOW_CUES.mapIndexed { idx, cue ->
                val startX = (0.16f + rng.nextFloat() * 0.68f)
                val drift = (rng.nextFloat() - 0.5f) * 0.16f
                val burstX = (startX + drift).coerceIn(0.14f, 0.86f)
                val burstY = (0.14f + rng.nextFloat() * 0.27f)
                val controlX = ((startX + burstX) * 0.5f + (rng.nextFloat() - 0.5f) * 0.08f).coerceIn(0.08f, 0.92f)
                val controlY = (burstY + (0.98f - burstY) * 0.38f)

                val primary = if (cue.style == FireworkShellStyle.WILLOW) Color(0xFFFFD60A) else palette[idx % palette.size]
                val secondary = if (cue.style == FireworkShellStyle.WILLOW) Color(0xFFFF9F0A) else palette[(idx + 2) % palette.size]
                val sparkCount = when (cue.style) {
                    FireworkShellStyle.CHRYSANTHEMUM -> 56
                    FireworkShellStyle.WILLOW -> 48
                    FireworkShellStyle.PALM_CRACKLE -> 42
                    FireworkShellStyle.PEONY -> 50
                }

                val sparks = List(sparkCount) { sIdx ->
                    // 3D spherical distribution projected onto 2D sky for natural depth
                    val goldenAngle = 2.3999632 * sIdx + (rng.nextDouble() - 0.5) * 0.18
                    val yUnit = 1.0 - (2.0 * (sIdx + 0.5) / sparkCount)
                    val radiusSlice = kotlin.math.sqrt((1.0 - yUnit * yUnit).coerceAtLeast(0.0))
                    val dirX = (cos(goldenAngle) * radiusSlice).toFloat()
                    val depthZ = (sin(goldenAngle) * radiusSlice).toFloat()
                    val dirY = yUnit.toFloat()

                    val isInnerCoreRing = cue.style == FireworkShellStyle.PEONY && sIdx % 4 == 0
                    val ringScale = when {
                        isInnerCoreRing -> 0.52f + rng.nextFloat() * 0.12f
                        cue.style == FireworkShellStyle.WILLOW -> 0.72f + rng.nextFloat() * 0.42f
                        cue.style == FireworkShellStyle.PALM_CRACKLE -> 0.78f + rng.nextFloat() * 0.45f
                        else -> 0.76f + rng.nextFloat() * 0.34f
                    }
                    val sparkColor = when {
                        isInnerCoreRing -> secondary
                        cue.style == FireworkShellStyle.WILLOW -> if (sIdx % 3 == 0) Color(0xFFFFEE99) else Color(0xFFFFC300)
                        sIdx % 3 == 0 -> secondary
                        else -> primary
                    }
                    val coolColor = when (cue.style) {
                        FireworkShellStyle.WILLOW -> Color(0xFFFF6B00)
                        else -> lerp(sparkColor, Color(0xFFFF7A2F), 0.45f)
                    }

                    SkySparkParticle(
                        dirX = dirX,
                        dirY = dirY,
                        depthZ = depthZ,
                        speedFactor = ringScale,
                        color = sparkColor,
                        coolColor = coolColor,
                        sizeDp = when (cue.style) {
                            FireworkShellStyle.PALM_CRACKLE -> 2.3f + rng.nextFloat() * 1.4f
                            FireworkShellStyle.WILLOW -> 1.7f + rng.nextFloat() * 1.3f
                            else -> 1.9f + rng.nextFloat() * 1.4f
                        },
                        twinklePhase = rng.nextFloat() * 6.28f,
                        hasStrobeCrackle = (cue.style == FireworkShellStyle.PALM_CRACKLE || cue.style == FireworkShellStyle.WILLOW) && sIdx % 2 == 0,
                        gravityMultiplier = if (cue.style == FireworkShellStyle.WILLOW) 1.55f else 1.0f,
                        dragRate = if (cue.style == FireworkShellStyle.WILLOW) 2.7f else 3.6f
                    )
                }

                val ascentEmbers = List(14) { eIdx ->
                    AscentEmberSeed(
                        phaseOffset = (eIdx + 1) / 14f,
                        driftX = (rng.nextFloat() - 0.5f) * 14f,
                        sizeDp = 1.2f + rng.nextFloat() * 1.6f,
                        color = if (eIdx % 3 == 0) Color(0xFFFFF1B8) else Color(0xFFFF9F1C)
                    )
                }

                SkyFireworkRocket(
                    startXFraction = startX,
                    controlXFraction = controlX,
                    controlYFraction = controlY,
                    burstXFraction = burstX,
                    burstYFraction = burstY,
                    launchStartSec = cue.launchStartSec,
                    ascentDurationSec = cue.ascentDurationSec,
                    burstDurationSec = cue.burstDurationSec,
                    style = cue.style,
                    rocketColor = primary,
                    secondaryColor = secondary,
                    sparks = sparks,
                    ascentEmbers = ascentEmbers
                )
            }
        }

        var elapsedSec by remember(sessionKey) { mutableFloatStateOf(0f) }
        LaunchedEffect(sessionKey) {
            val startNanos = withFrameNanos { it }
            while (true) {
                val nowNanos = withFrameNanos { it }
                val sec = (nowNanos - startNanos) / 1_000_000_000f
                elapsedSec = sec
                if (sec >= 5.75f) break
            }
        }

        Box(
            modifier = Modifier
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xCA01030D),
                            Color(0xB8050D24),
                            Color(0x9E0B1836)
                        )
                    )
                )
                .testTag("middle_chat_fireworks_overlay")
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val w = size.width
                val h = size.height
                if (w <= 0f || h <= 0f) return@Canvas

                val maxSpread = minOf(w, h) * 0.36f
                val gravityPx = h * 0.25f

                // Subtle twinkling stars in the night sky backdrop
                nightStars.forEach { star ->
                    val twinkle = 0.28f + 0.52f * ((sin(elapsedSec * 3.8f + star.phase) + 1f) * 0.5f)
                    drawCircle(
                        color = Color(0xFFE2E8F0).copy(alpha = twinkle),
                        radius = star.radiusDp.dp.toPx(),
                        center = Offset(w * star.xFraction, h * star.yFraction)
                    )
                }

                rockets.forEach { rocket ->
                    val localSec = elapsedSec - rocket.launchStartSec
                    if (localSec < 0f) return@forEach

                    val startX = w * rocket.startXFraction
                    val startY = h * 0.99f
                    val cpX = w * rocket.controlXFraction
                    val cpY = h * rocket.controlYFraction
                    val burstX = w * rocket.burstXFraction
                    val burstY = h * rocket.burstYFraction

                    if (localSec < rocket.ascentDurationSec) {
                        val u = (localSec / rocket.ascentDurationSec).coerceIn(0f, 1f)
                        // Decelerating vertical ascent (fast mortar launch, slows toward apex)
                        val easedU = 1f - (1f - u).pow(2.2f)
                        val head = quadBezierPoint(startX, startY, cpX, cpY, burstX, burstY, easedU)

                        // Warm golden-orange sizzling ember tail trailing behind the rising rocket
                        rocket.ascentEmbers.forEach { ember ->
                            val trailT = (easedU - ember.phaseOffset * 0.20f).coerceAtLeast(0f)
                            if (trailT > 0f) {
                                val emberPt = quadBezierPoint(startX, startY, cpX, cpY, burstX, burstY, trailT)
                                val fadeTail = (1f - ember.phaseOffset).coerceIn(0.05f, 1f) * (0.65f + 0.35f * sin(elapsedSec * 40f + ember.phaseOffset * 18f))
                                val jitterX = ember.driftX * ember.phaseOffset
                                val dropY = ember.phaseOffset * ember.phaseOffset * 18f
                                drawCircle(
                                    color = ember.color.copy(alpha = (fadeTail * 0.85f).coerceIn(0f, 1f)),
                                    radius = (ember.sizeDp * (1f - ember.phaseOffset * 0.5f)).dp.toPx(),
                                    center = Offset(emberPt.x + jitterX, emberPt.y + dropY)
                                )
                            }
                        }

                        val tailStartU = (easedU - 0.14f).coerceAtLeast(0f)
                        val tailStart = quadBezierPoint(startX, startY, cpX, cpY, burstX, burstY, tailStartU)
                        drawLine(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color(0xFFFF9F1C).copy(alpha = 0.72f),
                                    Color(0xFFFFF8DC)
                                ),
                                start = tailStart,
                                end = head
                            ),
                            start = tailStart,
                            end = head,
                            strokeWidth = 2.8.dp.toPx(),
                            cap = StrokeCap.Round
                        )

                        // Hot shell head glow
                        drawCircle(
                            color = Color(0xFFFFC300).copy(alpha = 0.42f),
                            radius = 7.dp.toPx(),
                            center = head
                        )
                        drawCircle(
                            color = Color.White,
                            radius = 2.6.dp.toPx(),
                            center = head
                        )
                    } else {
                        val expSec = localSec - rocket.ascentDurationSec
                        if (expSec <= rocket.burstDurationSec) {
                            val p = (expSec / rocket.burstDurationSec).coerceIn(0f, 1f)

                            // Atmospheric sky illumination halo when shell detonates
                            if (p < 0.40f) {
                                val skyGlowAlpha = (1f - p / 0.40f).pow(1.6f) * 0.42f
                                val skyGlowR = maxSpread * (0.65f + p * 1.15f)
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            Color.White.copy(alpha = skyGlowAlpha * 1.15f),
                                            rocket.rocketColor.copy(alpha = skyGlowAlpha * 0.75f),
                                            Color.Transparent
                                        ),
                                        center = Offset(burstX, burstY),
                                        radius = skyGlowR
                                    ),
                                    radius = skyGlowR,
                                    center = Offset(burstX, burstY)
                                )
                            }

                            val fade = (1f - p.pow(1.75f)).coerceIn(0f, 1f)

                            rocket.sparks.forEach { spark ->
                                val depthScale = (0.72f + 0.36f * ((spark.depthZ + 1f) * 0.5f))
                                val dragNow = (1f - exp(-spark.dragRate * p))
                                val distNow = maxSpread * spark.speedFactor * dragNow * depthScale
                                val fallNow = 0.5f * gravityPx * spark.gravityMultiplier * p * p

                                val sx = burstX + spark.dirX * distNow
                                val sy = burstY + spark.dirY * distNow + fallNow

                                // Smooth multi-segment trailing comet tail matching curved trajectory
                                val trailSpan = if (rocket.style == FireworkShellStyle.WILLOW) 0.14f else 0.095f
                                val prevP = (p - trailSpan).coerceAtLeast(0f)
                                val dragPrev = (1f - exp(-spark.dragRate * prevP))
                                val distPrev = maxSpread * spark.speedFactor * dragPrev * depthScale
                                val fallPrev = 0.5f * gravityPx * spark.gravityMultiplier * prevP * prevP
                                val tx = burstX + spark.dirX * distPrev
                                val ty = burstY + spark.dirY * distPrev + fallPrev

                                // Cooling color temperature: white-hot core -> vivid hue -> warm amber ember
                                val baseColor = if (p < 0.12f) {
                                    lerp(Color.White, spark.color, p / 0.12f)
                                } else {
                                    lerp(spark.color, spark.coolColor, ((p - 0.12f) / 0.88f).coerceIn(0f, 1f))
                                }

                                val strobeBoost = if (spark.hasStrobeCrackle && p in 0.38f..0.95f) {
                                    val pulse = sin(elapsedSec * 46f + spark.twinklePhase)
                                    if (pulse > 0.65f) 1.45f else 0.55f
                                } else {
                                    0.80f + 0.20f * sin(elapsedSec * 24f + spark.twinklePhase)
                                }

                                val alpha = (fade * depthScale * strobeBoost).coerceIn(0f, 1f)

                                // Tapered glowing pyrotechnic tail
                                drawLine(
                                    brush = Brush.linearGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            baseColor.copy(alpha = alpha * 0.68f),
                                            Color.White.copy(alpha = alpha * 0.85f)
                                        ),
                                        start = Offset(tx, ty),
                                        end = Offset(sx, sy)
                                    ),
                                    start = Offset(tx, ty),
                                    end = Offset(sx, sy),
                                    strokeWidth = (spark.sizeDp * (0.95f - 0.35f * p)).dp.toPx(),
                                    cap = StrokeCap.Round
                                )

                                // Outer soft bloom
                                drawCircle(
                                    color = baseColor.copy(alpha = alpha * 0.34f),
                                    radius = (spark.sizeDp * 2.1f * depthScale).dp.toPx(),
                                    center = Offset(sx, sy)
                                )

                                // Bright star head
                                drawCircle(
                                    color = if (spark.hasStrobeCrackle && strobeBoost > 1.2f) Color.White.copy(alpha = alpha) else baseColor.copy(alpha = alpha),
                                    radius = (spark.sizeDp * 0.85f * depthScale).dp.toPx(),
                                    center = Offset(sx, sy)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Subtle twinkling sparks rendered inside CELESTRA's happy/celebration reply bubble.
 */
@Composable
fun BubbleFireworksOverlay(
    messageId: String,
    modifier: Modifier = Modifier
) {
    val palette = remember {
        listOf(
            Color(0xFFFF3B30), // Red
            Color(0xFFFFD60A), // Gold
            Color(0xFF38BDF8), // Blue
            Color(0xFF30D158), // Green
            Color(0xFFBF5AF2)  // Purple
        )
    }

    val burstSeeds = remember(messageId) {
        val rng = Random(messageId.hashCode())
        listOf(
            FireworkBurstSeed(0.24f, 0.34f, 0.00f, palette[0], palette[1], 16),
            FireworkBurstSeed(0.76f, 0.28f, 0.16f, palette[2], palette[4], 18),
            FireworkBurstSeed(0.50f, 0.44f, 0.32f, palette[1], palette[3], 20)
        ).map { seed ->
            seed.copy(
                cxFraction = (seed.cxFraction + (rng.nextFloat() - 0.5f) * 0.08f).coerceIn(0.15f, 0.85f),
                cyFraction = (seed.cyFraction + (rng.nextFloat() - 0.5f) * 0.08f).coerceIn(0.18f, 0.78f)
            )
        }
    }

    val ambientSparks = remember(messageId) {
        val rng = Random(messageId.hashCode() xor 0x5A5A)
        List(18) { idx ->
            AmbientSparkSeed(
                xFraction = rng.nextFloat(),
                yFraction = rng.nextFloat(),
                speedY = 0.08f + rng.nextFloat() * 0.16f,
                phase = rng.nextFloat() * 6.28f,
                radiusDp = 1.6f + rng.nextFloat() * 2.2f,
                color = palette[idx % palette.size]
            )
        }
    }

    var burstProgress by remember(messageId) { mutableFloatStateOf(0f) }
    LaunchedEffect(messageId) {
        val start = System.currentTimeMillis()
        val durationMs = 3200L
        while (true) {
            val elapsed = System.currentTimeMillis() - start
            val p = (elapsed.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            burstProgress = p
            if (p >= 1f) break
            delay(16L)
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "ambient_sparkle_drift")
    val driftPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "drift_phase"
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val maxBurstRadius = minOf(w, h) * 0.34f

        if (burstProgress < 1f) {
            burstSeeds.forEach { seed ->
                val localT = ((burstProgress - seed.launchDelay) / (1f - seed.launchDelay)).coerceIn(0f, 1f)
                if (localT > 0f) {
                    val cx = w * seed.cxFraction
                    val cy = h * seed.cyFraction

                    if (localT < 0.22f) {
                        val riseRatio = localT / 0.22f
                        val startY = h * 0.96f
                        val rocketY = startY + (cy - startY) * riseRatio
                        drawCircle(
                            color = seed.primaryColor.copy(alpha = 0.85f),
                            radius = 3.dp.toPx(),
                            center = Offset(cx, rocketY)
                        )
                    } else {
                        val expT = (localT - 0.22f) / 0.78f
                        val easeOut = 1f - (1f - expT) * (1f - expT)
                        val gravityDrop = expT * expT * h * 0.14f
                        val fadeAlpha = (1f - expT).coerceIn(0f, 1f) * 0.82f

                        for (i in 0 until seed.spokeCount) {
                            val angle = (2.0 * PI * i) / seed.spokeCount
                            val dist = maxBurstRadius * easeOut
                            val px = cx + (cos(angle) * dist).toFloat()
                            val py = cy + (sin(angle) * dist).toFloat() + gravityDrop
                            val particleColor = if (i % 2 == 0) seed.primaryColor else seed.secondaryColor
                            drawCircle(
                                color = particleColor.copy(alpha = fadeAlpha),
                                radius = (2.5f - 1.0f * expT).dp.toPx(),
                                center = Offset(px, py)
                            )
                        }
                    }
                }
            }
        }

        ambientSparks.forEach { spark ->
            val yCycle = (spark.yFraction - driftPhase * spark.speedY + 1f) % 1f
            val xWobble = sin(driftPhase * 2f * PI.toFloat() + spark.phase) * 0.025f
            val twinkle = 0.35f + 0.55f * ((sin(driftPhase * 4f * PI.toFloat() + spark.phase) + 1f) * 0.5f)
            val baseAlpha = if (burstProgress < 1f) 0.52f else 0.32f
            val px = ((spark.xFraction + xWobble).coerceIn(0.03f, 0.97f)) * w
            val py = yCycle * h

            drawCircle(
                color = spark.color.copy(alpha = (baseAlpha * twinkle).coerceIn(0.08f, 0.72f)),
                radius = spark.radiusDp.dp.toPx(),
                center = Offset(px, py)
            )
        }
    }
}
