package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.util.Base64
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.CelestraBorder
import com.example.ui.theme.CelestraCyan
import com.example.ui.theme.CelestraEmerald
import java.io.ByteArrayOutputStream

import com.example.camera.CameraResourceCoordinator

@Composable
fun CameraScannerView(
    modifier: Modifier = Modifier,
    isScanningActive: Boolean = true,
    ownerTag: String = CameraResourceCoordinator.OWNER_MAIN_CAMERA,
    onPreviewViewCreated: (PreviewView) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    DisposableEffect(lifecycleOwner, ownerTag) {
        CameraResourceCoordinator.tryAcquire(ownerTag)
        onPreviewViewCreated(previewView)
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            try {
                val cameraProvider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(lifecycleOwner, cameraSelector, preview)
            } catch (_: Exception) {
                // Graceful fallback if camera is simulated or unavailable
            }
        }, ContextCompat.getMainExecutor(context))

        onDispose {
            try {
                val cameraProvider = cameraProviderFuture.get()
                cameraProvider.unbindAll()
            } catch (_: Exception) {}
            CameraResourceCoordinator.release(ownerTag)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(280.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF071326))
            .border(1.dp, CelestraBorder, RoundedCornerShape(12.dp))
    ) {
        // Live camera feed
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize()
        )

        // Futuristic Sci-Fi HUD Overlay
        if (isScanningActive) {
            HudScannerOverlay(modifier = Modifier.fillMaxSize())
        }

        // Live Telemetry badges
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
                .background(Color(0xCC070B19), RoundedCornerShape(4.dp))
                .border(1.dp, CelestraCyan.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Text(
                text = "OPTICAL MATRIX: 1080P • 60FPS",
                color = CelestraCyan,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp)
                .background(Color(0xCC070B19), RoundedCornerShape(4.dp))
                .border(1.dp, CelestraEmerald.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Text(
                text = "AI VISION CORE: READY",
                color = CelestraEmerald,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

fun capturePreviewBase64(previewView: PreviewView?): String {
    val bitmap = previewView?.bitmap ?: createFallbackTestPattern()
    val stream = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.JPEG, 85, stream)
    return Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
}

fun createFallbackTestPattern(): Bitmap {
    val bmp = Bitmap.createBitmap(480, 480, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val paint = Paint()
    canvas.drawColor(AndroidColor.rgb(7, 19, 38))
    paint.color = AndroidColor.rgb(83, 202, 255)
    paint.strokeWidth = 3f
    paint.style = Paint.Style.STROKE
    canvas.drawCircle(240f, 240f, 160f, paint)
    canvas.drawRect(80f, 80f, 400f, 400f, paint)
    paint.style = Paint.Style.FILL
    paint.textSize = 28f
    paint.color = AndroidColor.rgb(83, 229, 181)
    canvas.drawText("CELESTRA OPTICAL TARGET", 60f, 245f, paint)
    return bmp
}

@Composable
fun HudScannerOverlay(modifier: Modifier = Modifier) {
    val infiniteTransition = rememberInfiniteTransition(label = "scan_transition")
    val scanLineY by infiniteTransition.animateFloat(
        initialValue = 0.05f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scan_laser"
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Corner brackets
        val cornerLen = 24.dp.toPx()
        val cornerStroke = 2.5.dp.toPx()
        val cornerColor = CelestraCyan

        // Top Left
        drawLine(cornerColor, Offset(16f, 16f), Offset(16f + cornerLen, 16f), strokeWidth = cornerStroke)
        drawLine(cornerColor, Offset(16f, 16f), Offset(16f, 16f + cornerLen), strokeWidth = cornerStroke)

        // Top Right
        drawLine(cornerColor, Offset(w - 16f, 16f), Offset(w - 16f - cornerLen, 16f), strokeWidth = cornerStroke)
        drawLine(cornerColor, Offset(w - 16f, 16f), Offset(w - 16f, 16f + cornerLen), strokeWidth = cornerStroke)

        // Bottom Left
        drawLine(cornerColor, Offset(16f, h - 16f), Offset(16f + cornerLen, h - 16f), strokeWidth = cornerStroke)
        drawLine(cornerColor, Offset(16f, h - 16f), Offset(16f, h - 16f - cornerLen), strokeWidth = cornerStroke)

        // Bottom Right
        drawLine(cornerColor, Offset(w - 16f, h - 16f), Offset(w - 16f - cornerLen, h - 16f), strokeWidth = cornerStroke)
        drawLine(cornerColor, Offset(w - 16f, h - 16f), Offset(w - 16f, h - 16f - cornerLen), strokeWidth = cornerStroke)

        // Center reticle
        val cx = w / 2f
        val cy = h / 2f
        val reticleRadius = 36.dp.toPx()
        drawCircle(
            color = CelestraCyan.copy(alpha = 0.4f),
            radius = reticleRadius,
            center = Offset(cx, cy),
            style = Stroke(width = 1.5.dp.toPx())
        )
        drawLine(
            color = CelestraCyan.copy(alpha = 0.6f),
            start = Offset(cx - reticleRadius - 8.dp.toPx(), cy),
            end = Offset(cx + reticleRadius + 8.dp.toPx(), cy),
            strokeWidth = 1.dp.toPx()
        )
        drawLine(
            color = CelestraCyan.copy(alpha = 0.6f),
            start = Offset(cx, cy - reticleRadius - 8.dp.toPx()),
            end = Offset(cx, cy + reticleRadius + 8.dp.toPx()),
            strokeWidth = 1.dp.toPx()
        )

        // Animated horizontal laser scan line
        val currentScanY = h * scanLineY
        drawLine(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    CelestraCyan.copy(alpha = 0.8f),
                    CelestraEmerald,
                    CelestraCyan.copy(alpha = 0.8f),
                    Color.Transparent
                )
            ),
            start = Offset(0f, currentScanY),
            end = Offset(w, currentScanY),
            strokeWidth = 3.dp.toPx()
        )
    }
}
