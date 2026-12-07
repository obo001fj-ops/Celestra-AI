package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.V2Bg
import com.example.ui.theme.V2Pink
import com.example.ui.theme.V2Violet
import com.example.ui.theme.V3ForestGreen
import com.example.ui.theme.V3OceanBlue
import com.example.ui.theme.V3QuantumCyan
import com.example.util.CelestraV3QuantumHelper
import com.example.util.V3QuantumStore
import com.example.util.V3WorldType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class Vec3(val x: Float, val y: Float, val z: Float)

private data class ProjectedPoint(val x: Float, val y: Float, val depth: Float)

private data class RenderItem3D(
    val depth: Float,
    val draw: DrawScope.() -> Unit
)

@Composable
fun CelestraV3QuantumViewport(
    store: V3QuantumStore,
    modifier: Modifier = Modifier
) {
    val worldType = remember(store.currentWorld) { V3WorldType.fromId(store.currentWorld) }
    val worldProps = remember(worldType, store.worlds.size) {
        CelestraV3QuantumHelper.generateWorldProps(worldType, store.worlds.size)
    }
    val particles = remember(store.particleCount) {
        CelestraV3QuantumHelper.buildParticles(store.particleCount)
    }

    var yaw by remember { mutableFloatStateOf(0.55f) }
    var pitch by remember { mutableFloatStateOf(0.36f) }
    var cameraDistance by remember { mutableFloatStateOf(21f) }
    var elapsedSec by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        var lastMs = withFrameMillis { it }
        while (true) {
            val nowMs = withFrameMillis { it }
            val dt = ((nowMs - lastMs).coerceIn(0L, 64L)) / 1000f
            lastMs = nowMs
            elapsedSec += dt
            if (store.movieOn) {
                yaw += dt * 0.45f
            }
        }
    }

    val skyBrush = remember(worldType, store.isNight) {
        val topColor = when {
            store.isNight -> Color(0xFF000000)
            worldType == V3WorldType.SPACE -> Color(0xFF000000)
            worldType == V3WorldType.OCEAN -> Color(0xFF001E3A)
            worldType == V3WorldType.FOREST -> Color(0xFF071A12)
            worldType == V3WorldType.MOVIE -> Color(0xFF1A0724)
            else -> V2Bg
        }
        val horizonColor = when {
            store.isNight -> Color(0xFF080512)
            worldType == V3WorldType.SPACE -> Color(0xFF090616)
            worldType == V3WorldType.OCEAN -> Color(0xFF063252)
            worldType == V3WorldType.FOREST -> Color(0xFF103A24)
            worldType == V3WorldType.MOVIE -> Color(0xFF280D36)
            else -> Color(0xFF1B1234)
        }
        Brush.verticalGradient(listOf(topColor, horizonColor))
    }

    Box(
        modifier = modifier
            .background(skyBrush)
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    yaw -= pan.x * 0.008f
                    pitch = (pitch + pan.y * 0.006f).coerceIn(0.10f, 1.15f)
                    if (zoom != 1f) {
                        cameraDistance = (cameraDistance / zoom).coerceIn(8f, 38f)
                    }
                }
            }
            .testTag("v3_quantum_canvas_viewport")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height * 0.56f
            val fov = minOf(size.width, size.height) * 0.92f
            val activePitch = if (store.movieOn) {
                (pitch + sin(elapsedSec * 0.7f) * 0.08f).coerceIn(0.12f, 1.1f)
            } else {
                pitch
            }
            val cosY = cos(yaw)
            val sinY = sin(yaw)
            val cosP = cos(activePitch)
            val sinP = sin(activePitch)

            fun project(p: Vec3): ProjectedPoint? {
                val tx = p.x
                val ty = p.y - 2.0f
                val tz = p.z

                val rx = tx * cosY - tz * sinY
                val rz = tx * sinY + tz * cosY

                val ry = ty * cosP - rz * sinP
                val fz = ty * sinP + rz * cosP + cameraDistance

                if (fz <= 1.0f) return null
                val scale = fov / fz
                return ProjectedPoint(
                    x = cx + rx * scale,
                    y = cy - ry * scale,
                    depth = fz
                )
            }

            // 1. Background starfield / ocean bubbles glow
            if (worldType == V3WorldType.SPACE || store.isNight || worldType == V3WorldType.MOVIE) {
                for (s in 0 until 45) {
                    val sx = ((s * 173 + 37) % 1000) / 1000f * size.width
                    val sy = ((s * 313 + 71) % 700) / 1000f * size.height
                    val twinkle = 0.35f + 0.55f * (0.5f + 0.5f * sin(elapsedSec * 2.2f + s))
                    drawCircle(
                        color = Color.White.copy(alpha = twinkle),
                        radius = if (s % 5 == 0) 2.2f else 1.3f,
                        center = Offset(sx, sy)
                    )
                }
            }

            // 2. Ground plane wireframe grid (-20..20)
            val gridColor = when (worldType) {
                V3WorldType.FOREST -> V3ForestGreen.copy(alpha = if (store.isNight) 0.30f else 0.45f)
                V3WorldType.OCEAN -> V3OceanBlue.copy(alpha = 0.42f)
                V3WorldType.MOVIE -> V2Pink.copy(alpha = 0.38f)
                V3WorldType.SPACE -> V3QuantumCyan.copy(alpha = 0.28f)
                V3WorldType.CITY -> V2Violet.copy(alpha = 0.42f)
            }
            for (g in -18..18 step 3) {
                val p1 = project(Vec3(g.toFloat(), 0f, -18f))
                val p2 = project(Vec3(g.toFloat(), 0f, 18f))
                if (p1 != null && p2 != null) {
                    drawLine(gridColor, Offset(p1.x, p1.y), Offset(p2.x, p2.y), strokeWidth = 1.2f)
                }
                val p3 = project(Vec3(-18f, 0f, g.toFloat()))
                val p4 = project(Vec3(18f, 0f, g.toFloat()))
                if (p3 != null && p4 != null) {
                    drawLine(gridColor, Offset(p3.x, p3.y), Offset(p4.x, p4.y), strokeWidth = 1.2f)
                }
            }

            // Collect 3D render items for Painter's-algorithm depth sorting
            val renderQueue = ArrayList<RenderItem3D>(128)

            // 3. Procedural 28 World Objects
            worldProps.forEachIndexed { idx, prop ->
                val bob = sin(elapsedSec * 1.4f + idx * 0.5f) * if (worldType == V3WorldType.SPACE || worldType == V3WorldType.OCEAN) 0.25f else 0.04f
                val baseCenter = Vec3(prop.x, bob.coerceAtLeast(0f), prop.z)
                val projCenter = project(baseCenter) ?: return@forEachIndexed

                when (worldType) {
                    V3WorldType.SPACE -> {
                        val planetBase = if (idx % 3 == 0) V3QuantumCyan else if (idx % 3 == 1) V2Pink else Color.White
                        val rad = (fov / projCenter.depth) * prop.width
                        renderQueue.add(
                            RenderItem3D(projCenter.depth) {
                                val pt = project(Vec3(prop.x, 1.5f + prop.height + bob, prop.z)) ?: return@RenderItem3D
                                drawCircle(
                                    color = planetBase.copy(alpha = 0.22f),
                                    radius = rad * 1.8f,
                                    center = Offset(pt.x, pt.y)
                                )
                                drawCircle(
                                    color = planetBase,
                                    radius = rad.coerceAtLeast(3f),
                                    center = Offset(pt.x, pt.y)
                                )
                            }
                        )
                    }

                    V3WorldType.FOREST -> {
                        val half = prop.width * 0.55f
                        val c0 = project(Vec3(prop.x - half, 0f, prop.z - half))
                        val c1 = project(Vec3(prop.x + half, 0f, prop.z - half))
                        val c2 = project(Vec3(prop.x + half, 0f, prop.z + half))
                        val apex = project(Vec3(prop.x, prop.height + bob, prop.z))
                        if (c0 != null && c1 != null && c2 != null && apex != null) {
                            renderQueue.add(
                                RenderItem3D(projCenter.depth) {
                                    val shade = if (store.isNight) 0.72f else 1f
                                    val treePath = Path().apply {
                                        moveTo(apex.x, apex.y)
                                        lineTo(c0.x, c0.y)
                                        lineTo(c1.x, c1.y)
                                        lineTo(c2.x, c2.y)
                                        close()
                                    }
                                    drawPath(treePath, color = Color(0xFF15803D).copy(alpha = shade))
                                    drawPath(
                                        treePath,
                                        color = V3ForestGreen.copy(alpha = 0.85f),
                                        style = Stroke(width = 1.6f)
                                    )
                                }
                            )
                        }
                    }

                    else -> {
                        // Cuboid building / coral spire / movie monolith
                        val hw = prop.width * 0.5f
                        val yTop = prop.height + bob
                        val b0 = project(Vec3(prop.x - hw, 0f, prop.z - hw))
                        val b1 = project(Vec3(prop.x + hw, 0f, prop.z - hw))
                        val b2 = project(Vec3(prop.x + hw, 0f, prop.z + hw))
                        val b3 = project(Vec3(prop.x - hw, 0f, prop.z + hw))
                        val t0 = project(Vec3(prop.x - hw, yTop, prop.z - hw))
                        val t1 = project(Vec3(prop.x + hw, yTop, prop.z - hw))
                        val t2 = project(Vec3(prop.x + hw, yTop, prop.z + hw))
                        val t3 = project(Vec3(prop.x - hw, yTop, prop.z + hw))
                        if (b0 != null && b1 != null && b2 != null && b3 != null &&
                            t0 != null && t1 != null && t2 != null && t3 != null
                        ) {
                            val faceFill = when (worldType) {
                                V3WorldType.OCEAN -> if (idx % 2 == 0) Color(0xFF0369A1) else V3OceanBlue
                                V3WorldType.MOVIE -> if (idx % 2 == 0) Color(0xFF831843) else V2Violet
                                else -> if (idx % 2 == 0) Color(0xFF4C1D95) else Color(0xFF2E1065)
                            }
                            val edgeNeon = when (worldType) {
                                V3WorldType.OCEAN -> V3QuantumCyan
                                V3WorldType.MOVIE -> V2Pink
                                else -> if (idx % 3 == 0) V3QuantumCyan else V2Violet
                            }
                            renderQueue.add(
                                RenderItem3D(projCenter.depth) {
                                    // Draw silhouette polygon from outer vertices + roof cap
                                    val frontA = Path().apply {
                                        moveTo(b0.x, b0.y); lineTo(b1.x, b1.y)
                                        lineTo(t1.x, t1.y); lineTo(t0.x, t0.y); close()
                                    }
                                    val frontB = Path().apply {
                                        moveTo(b1.x, b1.y); lineTo(b2.x, b2.y)
                                        lineTo(t2.x, t2.y); lineTo(t1.x, t1.y); close()
                                    }
                                    val frontC = Path().apply {
                                        moveTo(b2.x, b2.y); lineTo(b3.x, b3.y)
                                        lineTo(t3.x, t3.y); lineTo(t2.x, t2.y); close()
                                    }
                                    val roof = Path().apply {
                                        moveTo(t0.x, t0.y); lineTo(t1.x, t1.y)
                                        lineTo(t2.x, t2.y); lineTo(t3.x, t3.y); close()
                                    }
                                    val alpha = if (store.isNight) 0.78f else 0.90f
                                    drawPath(frontA, color = faceFill.copy(alpha = alpha))
                                    drawPath(frontB, color = faceFill.copy(alpha = alpha * 0.82f))
                                    drawPath(frontC, color = faceFill.copy(alpha = alpha * 0.72f))
                                    drawPath(roof, color = edgeNeon.copy(alpha = 0.45f))
                                    drawPath(roof, color = edgeNeon, style = Stroke(width = 1.6f))
                                }
                            )
                        }
                    }
                }
            }

            // 4. Center Hero Quantum Core (Spinning Wireframe Sphere at (0, 3.2, 0))
            val coreCenter = Vec3(0f, 3.2f + sin(elapsedSec * 2f) * 0.35f, 0f)
            project(coreCenter)?.let { coreProj ->
                renderQueue.add(
                    RenderItem3D(coreProj.depth) {
                        val coreR = ((fov / coreProj.depth) * 1.55f).coerceIn(14f, 110f)
                        val spin = elapsedSec * 1.3f
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    V2Pink.copy(alpha = 0.55f),
                                    V3QuantumCyan.copy(alpha = 0.25f),
                                    Color.Transparent
                                ),
                                center = Offset(coreProj.x, coreProj.y),
                                radius = coreR * 1.6f
                            ),
                            radius = coreR * 1.6f,
                            center = Offset(coreProj.x, coreProj.y)
                        )
                        // Lat/Lon wireframe rings
                        for (ring in 0 until 4) {
                            val angle = spin + ring * (PI.toFloat() / 4f)
                            val rx = (coreR * kotlin.math.abs(cos(angle))).coerceAtLeast(coreR * 0.18f)
                            drawOval(
                                color = if (ring % 2 == 0) V2Pink else V3QuantumCyan,
                                topLeft = Offset(coreProj.x - rx, coreProj.y - coreR),
                                size = androidx.compose.ui.geometry.Size(rx * 2f, coreR * 2f),
                                style = Stroke(width = 2.0f)
                            )
                        }
                        drawOval(
                            color = V2Pink.copy(alpha = 0.85f),
                            topLeft = Offset(coreProj.x - coreR, coreProj.y - coreR * 0.35f),
                            size = androidx.compose.ui.geometry.Size(coreR * 2f, coreR * 0.7f),
                            style = Stroke(width = 1.8f)
                        )
                    }
                )
            }

            // 5. Added 3D Actors (Cyan Glowing Humanoids)
            store.actors.forEach { actor ->
                val walkX = actor.x + sin(elapsedSec * 1.6f + actor.phase) * 0.7f
                val walkZ = actor.z + cos(elapsedSec * 1.4f + actor.phase) * 0.7f
                val bob = kotlin.math.abs(sin(elapsedSec * 3.5f + actor.phase)) * 0.32f
                val foot = project(Vec3(walkX, 0f, walkZ))
                val torso = project(Vec3(walkX, 1.35f + bob, walkZ))
                val head = project(Vec3(walkX, 2.35f + bob, walkZ))
                if (foot != null && torso != null && head != null) {
                    renderQueue.add(
                        RenderItem3D(torso.depth) {
                            val unit = (fov / torso.depth).coerceIn(6f, 60f)
                            drawCircle(
                                color = V3QuantumCyan.copy(alpha = 0.30f),
                                radius = unit * 0.75f,
                                center = Offset(foot.x, foot.y)
                            )
                            drawLine(
                                color = V3QuantumCyan,
                                start = Offset(foot.x, foot.y),
                                end = Offset(torso.x, torso.y),
                                strokeWidth = (unit * 0.55f).coerceIn(4f, 18f),
                                cap = StrokeCap.Round
                            )
                            drawCircle(
                                color = Color.White,
                                radius = (unit * 0.35f).coerceIn(3f, 14f),
                                center = Offset(head.x, head.y)
                            )
                            drawCircle(
                                color = V3QuantumCyan,
                                radius = (unit * 0.42f).coerceIn(3.5f, 16f),
                                center = Offset(head.x, head.y),
                                style = Stroke(width = 2f)
                            )
                        }
                    )
                }
            }

            // 6. Added VFX Particles (Swirling Pink / Cyan Sparkles)
            particles.forEach { pt ->
                val px = pt.x + sin(elapsedSec * 1.9f + pt.phase) * 0.8f
                val py = pt.y + cos(elapsedSec * 2.2f + pt.phase) * 0.6f
                val pz = pt.z + cos(elapsedSec * 1.7f + pt.phase) * 0.8f
                project(Vec3(px, py, pz))?.let { pProj ->
                    renderQueue.add(
                        RenderItem3D(pProj.depth) {
                            val r = ((fov / pProj.depth) * 0.22f).coerceIn(2.5f, 11f)
                            val c = if (pt.isPink) V2Pink else V3QuantumCyan
                            drawCircle(
                                color = c.copy(alpha = 0.32f),
                                radius = r * 2.1f,
                                center = Offset(pProj.x, pProj.y)
                            )
                            drawCircle(
                                color = c,
                                radius = r,
                                center = Offset(pProj.x, pProj.y)
                            )
                        }
                    )
                }
            }

            // Sort far-to-near and render cleanly
            renderQueue.sortByDescending { it.depth }
            renderQueue.forEach { item -> item.draw(this) }
        }

        // Top-left live HUD badge inside 3D viewport
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (store.movieOn) V2Pink else V3QuantumCyan)
            )
            Text(
                text = if (store.movieOn) {
                    "🎬 MOVIE CAM • ${worldType.id.uppercase()}"
                } else {
                    "⚛️ ${worldType.id.uppercase()} • ${if (store.isNight) "NIGHT" else "DAY"}"
                },
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
