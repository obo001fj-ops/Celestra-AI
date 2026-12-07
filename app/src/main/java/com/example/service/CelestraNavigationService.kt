package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Foreground Location Service for active multi-stop CELESTRA turn-by-turn navigation.
 * Keeps live GPS guidance resilient when the user switches apps or locks the screen briefly.
 */
class CelestraNavigationService : Service() {

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                _pendingActionFromNotification.value = ACTION_STOP
                stopNavServiceCleanly()
                return START_NOT_STICKY
            }
            ACTION_PAUSE -> {
                _pendingActionFromNotification.value = ACTION_PAUSE
            }
        }

        val hasFine = ContextCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasFine && !hasCoarse) {
            stopNavServiceCleanly()
            return START_NOT_STICKY
        }

        val title = intent?.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() }
            ?: "CELESTRA Live Navigation"
        val detail = intent?.getStringExtra(EXTRA_DETAIL)?.takeIf { it.isNotBlank() }
            ?: "Tracking live GPS route..."

        val notification = buildNotification(title, detail)
        try {
            val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgType)
            _isNavServiceRunning.value = true
        } catch (_: Exception) {
            stopNavServiceCleanly()
            return START_NOT_STICKY
        }

        return START_STICKY
    }

    private fun stopNavServiceCleanly() {
        _isNavServiceRunning.value = false
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "CELESTRA Live GPS Navigation",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Active turn-by-turn guidance and live route distance updates."
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(title: String, detail: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(EXTRA_OPEN_NAV_DASHBOARD, true)
        }
        val openPending = PendingIntent.getActivity(
            this,
            201,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pausePending = PendingIntent.getService(
            this,
            202,
            Intent(this, CelestraNavigationService::class.java).apply { action = ACTION_PAUSE },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopPending = PendingIntent.getService(
            this,
            203,
            Intent(this, CelestraNavigationService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle(title)
            .setContentText(detail)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPending)
            .addAction(android.R.drawable.ic_media_pause, "Pause", pausePending)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "End", stopPending)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        _isNavServiceRunning.value = false
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "celestra_nav_channel"
        const val NOTIFICATION_ID = 4301
        const val ACTION_STOP = "com.example.service.ACTION_STOP_NAV"
        const val ACTION_PAUSE = "com.example.service.ACTION_PAUSE_NAV"
        const val EXTRA_TITLE = "nav_title"
        const val EXTRA_DETAIL = "nav_detail"
        const val EXTRA_OPEN_NAV_DASHBOARD = "open_nav_dashboard"

        private val _isNavServiceRunning = MutableStateFlow(false)
        val isNavServiceRunning: StateFlow<Boolean> = _isNavServiceRunning.asStateFlow()

        private val _pendingActionFromNotification = MutableStateFlow<String?>(null)
        val pendingActionFromNotification: StateFlow<String?> = _pendingActionFromNotification.asStateFlow()

        fun consumeNotificationAction() {
            _pendingActionFromNotification.value = null
        }

        fun startOrUpdate(context: Context, title: String, detail: String) {
            val intent = Intent(context, CelestraNavigationService::class.java).apply {
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_DETAIL, detail)
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Exception) {
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, CelestraNavigationService::class.java).apply {
                action = ACTION_STOP
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
                context.stopService(Intent(context, CelestraNavigationService::class.java))
            }
        }
    }
}
