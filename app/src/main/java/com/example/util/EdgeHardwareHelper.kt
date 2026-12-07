package com.example.util

import android.content.Context
import android.hardware.display.DisplayManager
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20
import android.os.Build
import android.view.Display
import kotlin.math.roundToInt

data class EdgeTelemetry(
    val gpuName: String = "Hardware GPU",
    val cpuCores: Int = 8,
    val refreshRateHz: Int = 60,
    val edgeActive: Boolean = true
) {
    val shortGpuLabel: String
        get() = gpuName.trim().take(24).ifBlank { "Hardware GPU" }

    val performanceBadge: String
        get() = "$cpuCores Cores • $refreshRateHz FPS"
}

object EdgeHardwareHelper {

    fun collectTelemetry(context: Context): EdgeTelemetry {
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val fps = queryDisplayRefreshRateHz(context)
        val gpu = queryEglRendererName() ?: queryChipFallback()
        return EdgeTelemetry(
            gpuName = gpu,
            cpuCores = cores,
            refreshRateHz = fps,
            edgeActive = true
        )
    }

    private fun queryDisplayRefreshRateHz(context: Context): Int {
        return try {
            val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
            val display = dm?.getDisplay(Display.DEFAULT_DISPLAY)
            val rate = display?.refreshRate ?: 60f
            rate.roundToInt().coerceIn(30, 240)
        } catch (_: Exception) {
            60
        }
    }

    private fun queryChipFallback(): String {
        val soc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Build.SOC_MODEL.takeIf { it.isNotBlank() && !it.equals("unknown", ignoreCase = true) }
        } else {
            null
        }
        val hw = Build.HARDWARE.takeIf { it.isNotBlank() && !it.equals("unknown", ignoreCase = true) }
        val board = Build.BOARD.takeIf { it.isNotBlank() && !it.equals("unknown", ignoreCase = true) }
        return listOfNotNull(soc, hw, board).firstOrNull()?.uppercase() ?: "Edge GPU"
    }

    private fun queryEglRendererName(): String? {
        var display = EGL14.EGL_NO_DISPLAY
        var context = EGL14.EGL_NO_CONTEXT
        var surface = EGL14.EGL_NO_SURFACE
        return try {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (display == EGL14.EGL_NO_DISPLAY) return null
            val version = IntArray(2)
            if (!EGL14.eglInitialize(display, version, 0, version, 1)) return null

            val configAttribs = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            if (!EGL14.eglChooseConfig(display, configAttribs, 0, configs, 0, 1, numConfigs, 0) ||
                numConfigs[0] <= 0 || configs[0] == null
            ) {
                return null
            }

            val contextAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
            context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, contextAttribs, 0)
            if (context == EGL14.EGL_NO_CONTEXT) return null

            val surfaceAttribs = intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE)
            surface = EGL14.eglCreatePbufferSurface(display, configs[0], surfaceAttribs, 0)
            if (surface == EGL14.EGL_NO_SURFACE) return null

            if (!EGL14.eglMakeCurrent(display, surface, surface, context)) return null

            val renderer = GLES20.glGetString(GLES20.GL_RENDERER)?.trim()
            renderer?.takeIf { it.isNotBlank() }
        } catch (_: Throwable) {
            null
        } finally {
            try {
                if (display != EGL14.EGL_NO_DISPLAY) {
                    EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                    if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
                    if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
                    EGL14.eglTerminate(display)
                }
            } catch (_: Throwable) {
            }
        }
    }
}
