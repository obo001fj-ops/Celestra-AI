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
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Optional Foreground Microphone Service for hands-free "Hey CELESTRA" wake-word triggering.
 * Gated behind explicit RECORD_AUDIO permission and user toggle in Settings.
 */
class CelestraWakeService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var shouldKeepListening = false
    private var isPausedForActiveVoice = false
    private var lastTriggerTimeMs = 0L

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopWakeServiceCleanly()
                return START_NOT_STICKY
            }
            ACTION_PAUSE -> {
                isPausedForActiveVoice = true
                destroyRecognizerOnMain()
                return START_STICKY
            }
            ACTION_RESUME -> {
                isPausedForActiveVoice = false
                if (shouldKeepListening) {
                    scheduleRestart(delayMs = 500L)
                }
                return START_STICKY
            }
        }

        val hasAudio = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasAudio || !SpeechRecognizer.isRecognitionAvailable(this)) {
            stopWakeServiceCleanly()
            return START_NOT_STICKY
        }

        val notification = buildForegroundNotification()
        try {
            val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgType)
        } catch (_: Exception) {
            stopWakeServiceCleanly()
            return START_NOT_STICKY
        }

        shouldKeepListening = true
        isPausedForActiveVoice = false
        _isWakeServiceRunning.value = true
        scheduleRestart(delayMs = 250L)

        return START_STICKY
    }

    private fun stopWakeServiceCleanly() {
        shouldKeepListening = false
        isPausedForActiveVoice = false
        _isWakeServiceRunning.value = false
        mainHandler.removeCallbacksAndMessages(null)
        destroyRecognizerOnMain()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun destroyRecognizerOnMain() {
        mainHandler.post {
            try {
                speechRecognizer?.cancel()
                speechRecognizer?.destroy()
            } catch (_: Exception) {
            }
            speechRecognizer = null
        }
    }

    private fun scheduleRestart(delayMs: Long) {
        mainHandler.removeCallbacksAndMessages(null)
        if (!shouldKeepListening || isPausedForActiveVoice) return
        mainHandler.postDelayed({ startWakeListeningCycle() }, delayMs)
    }

    private fun startWakeListeningCycle() {
        if (!shouldKeepListening || isPausedForActiveVoice) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            stopWakeServiceCleanly()
            return
        }

        try {
            speechRecognizer?.destroy()
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {}
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {}

                    override fun onError(error: Int) {
                        if (!shouldKeepListening || isPausedForActiveVoice) return
                        when (error) {
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> stopWakeServiceCleanly()
                            SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                            SpeechRecognizer.ERROR_AUDIO -> scheduleRestart(2000L)
                            else -> scheduleRestart(700L)
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                        if (containsWakePhrase(matches)) {
                            val inlineCmd = matches.firstNotNullOfOrNull { extractCommandAfterWakeWord(it) }
                            onWakePhraseDetected(inlineCmd)
                        } else {
                            scheduleRestart(500L)
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                        // Only trigger immediately on partial if it is a standalone wake word ("celestra"),
                        // otherwise let final results capture the complete spoken command ("celestra what is live crypto price").
                        val standaloneWake = matches.any { raw ->
                            containsWakePhrase(listOf(raw)) && extractCommandAfterWakeWord(raw) == null
                        }
                        if (standaloneWake) {
                            onWakePhraseDetected(null)
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
            }

            val recIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-NG")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            }
            speechRecognizer?.startListening(recIntent)
        } catch (_: Exception) {
            scheduleRestart(2200L)
        }
    }

    private fun onWakePhraseDetected(inlineCommand: String? = null) {
        val now = System.currentTimeMillis()
        if (now - lastTriggerTimeMs < 2500L) return
        lastTriggerTimeMs = now

        isPausedForActiveVoice = true
        mainHandler.removeCallbacksAndMessages(null)
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            )
            putExtra(EXTRA_WAKE_TRIGGER, true)
            if (!inlineCommand.isNullOrBlank()) {
                putExtra(EXTRA_WAKE_COMMAND, inlineCommand)
            }
        }
        try {
            startActivity(launchIntent)
        } catch (_: Exception) {
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "CELESTRA Voice Wake",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps hands-free 'CELESTRA' wake detection ready when enabled."
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildForegroundNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val openPending = PendingIntent.getActivity(
            this,
            101,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, CelestraWakeService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            102,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("CELESTRA Voice Wake Active")
            .setContentText("Say \"CELESTRA\" anytime — no touch needed")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPending)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopPending)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        shouldKeepListening = false
        _isWakeServiceRunning.value = false
        mainHandler.removeCallbacksAndMessages(null)
        try {
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "celestra_wake_channel"
        const val NOTIFICATION_ID = 4201
        const val ACTION_STOP = "com.example.service.ACTION_STOP_WAKE"
        const val ACTION_PAUSE = "com.example.service.ACTION_PAUSE_WAKE"
        const val ACTION_RESUME = "com.example.service.ACTION_RESUME_WAKE"
        const val EXTRA_WAKE_TRIGGER = "celestra_wake_trigger"
        const val EXTRA_WAKE_COMMAND = "celestra_wake_command"

        private val WAKE_WORD_REGEX = Regex(
            """\b(?:(?:hey|hi|ok|yo)\s+)?(?:celestra|celestia|selestra|celeste)\b[,:.\s-]*""",
            RegexOption.IGNORE_CASE
        )

        private val _isWakeServiceRunning = MutableStateFlow(false)
        val isWakeServiceRunning: StateFlow<Boolean> = _isWakeServiceRunning.asStateFlow()

        fun containsWakePhrase(candidates: List<String>): Boolean {
            return candidates.any { raw ->
                WAKE_WORD_REGEX.containsMatchIn(raw.trim())
            }
        }

        fun extractCommandAfterWakeWord(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.isBlank()) return null
            val match = WAKE_WORD_REGEX.find(trimmed) ?: return null
            val after = trimmed.substring(match.range.last + 1).trim()
            return after.takeIf { it.isNotBlank() }
        }

        fun start(context: Context) {
            val intent = Intent(context, CelestraWakeService::class.java)
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Exception) {
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, CelestraWakeService::class.java).apply {
                action = ACTION_STOP
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
                context.stopService(Intent(context, CelestraWakeService::class.java))
            }
        }

        fun pauseListening(context: Context) {
            if (!_isWakeServiceRunning.value) return
            try {
                context.startService(
                    Intent(context, CelestraWakeService::class.java).apply { action = ACTION_PAUSE }
                )
            } catch (_: Exception) {
            }
        }

        fun resumeListening(context: Context) {
            if (!_isWakeServiceRunning.value) return
            try {
                context.startService(
                    Intent(context, CelestraWakeService::class.java).apply { action = ACTION_RESUME }
                )
            } catch (_: Exception) {
            }
        }
    }
}
