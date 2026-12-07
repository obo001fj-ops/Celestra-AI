package com.example.agent

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.example.service.CelestraAccessibilityService
import com.example.util.DeviceAppLauncher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.net.URLEncoder
import java.util.Locale

enum class AgentConfirmActionType {
    SEND_WHATSAPP_MESSAGE,
    SEND_SMS_MESSAGE,
    PLACE_PHONE_CALL
}

data class PendingAgentConfirmation(
    val id: String,
    val actionType: AgentConfirmActionType,
    val recipientName: String,
    val recipientPhoneOrHandle: String?,
    val messageBody: String,
    val previewSummary: String
)

data class ContactLookupResult(
    val displayName: String,
    val phoneNumber: String?
)

sealed interface DeviceAgentCommand {
    data class MediaControl(val action: String) : DeviceAgentCommand
    data class SetAlarm(val hour: Int, val minute: Int, val label: String) : DeviceAgentCommand
    data class SetTimer(val seconds: Int, val label: String) : DeviceAgentCommand
    data class CreateCalendarReminder(val title: String) : DeviceAgentCommand
    data class PrepareCommunication(
        val channel: AgentConfirmActionType,
        val recipientQuery: String,
        val body: String
    ) : DeviceAgentCommand
    data class SummarizeActiveScreen(val reason: String = "screen") : DeviceAgentCommand
    data class ScrollScreen(val forward: Boolean) : DeviceAgentCommand
    data object NavigateBack : DeviceAgentCommand
    data object NavigateHome : DeviceAgentCommand
}

data class DeviceAgentExecutionReport(
    val handled: Boolean,
    val message: String,
    val pendingConfirmation: PendingAgentConfirmation? = null,
    val intentToLaunch: Intent? = null,
    val requiresContactsPermission: Boolean = false
)

/**
 * CELESTRA UNIVERSAL DEVICE AGENT 1.0
 * Coordinates app discovery, communication drafts (ALWAYS gated by user confirmation),
 * media playback/volume priority (respecting CELESTRA audio), Accessibility screen summarization/navigation,
 * and Android system utilities (alarms, timers, calendar) behind a single concurrency Mutex.
 */
object UniversalDeviceAgent {

    private val screenActionMutex = Mutex()

    fun parseAgentCommand(rawInput: String): DeviceAgentCommand? {
        val low = rawInput.trim().lowercase(Locale.US)
            .replace(Regex("""^(?:(?:hey|hi|ok|okay)\s+)?celestra[,\s]+"""), "")
            .trimEnd('.', '!', '?')
            .trim()
        if (low.isBlank()) return null

        // Media controls
        when {
            low in setOf("pause media", "pause music", "pause audio", "pause playback") ->
                return DeviceAgentCommand.MediaControl("pause")
            low in setOf("play media", "resume music", "resume playback", "resume audio") ->
                return DeviceAgentCommand.MediaControl("play")
            low in setOf("next track", "next song", "skip song", "skip track") ->
                return DeviceAgentCommand.MediaControl("next")
            low in setOf("previous track", "previous song", "back track") ->
                return DeviceAgentCommand.MediaControl("previous")
            low in setOf("volume up", "turn up volume", "increase media volume") ->
                return DeviceAgentCommand.MediaControl("volume_up")
            low in setOf("volume down", "turn down volume", "lower media volume") ->
                return DeviceAgentCommand.MediaControl("volume_down")
            low in setOf("summarize screen", "read screen", "what is on my screen", "read active window") ->
                return DeviceAgentCommand.SummarizeActiveScreen()
            low in setOf("scroll down", "scroll forward", "next screen") ->
                return DeviceAgentCommand.ScrollScreen(true)
            low in setOf("scroll up", "scroll back", "scroll backward") ->
                return DeviceAgentCommand.ScrollScreen(false)
            low in setOf("go back", "press back", "navigate back") ->
                return DeviceAgentCommand.NavigateBack
            low in setOf("go home", "press home", "home screen") ->
                return DeviceAgentCommand.NavigateHome
        }

        // Alarm ("set alarm for 7:30 am" / "set alarm for 7 am")
        Regex("""^set\s+(?:an\s+)?alarm\s+(?:for|at)\s+(\d{1,2})(?::(\d{2}))?\s*(am|pm)?(?:\s+(.+))?$""")
            .find(low)?.let { m ->
                var hour = m.groupValues[1].toIntOrNull() ?: return@let
                val min = m.groupValues[2].toIntOrNull()?.coerceIn(0, 59) ?: 0
                val ampm = m.groupValues[3]
                if (ampm == "pm" && hour in 1..11) hour += 12
                if (ampm == "am" && hour == 12) hour = 0
                hour = hour.coerceIn(0, 23)
                val label = m.groupValues[4].trim().ifBlank { "CELESTRA Alarm" }
                return DeviceAgentCommand.SetAlarm(hour, min, label)
            }

        // Timer ("set timer for 5 minutes" / "set 30 seconds timer")
        Regex("""^set\s+(?:a\s+)?timer\s+(?:for\s+)?(\d+)\s*(seconds?|secs?|minutes?|mins?)$""")
            .find(low)?.let { m ->
                val count = m.groupValues[1].toIntOrNull()?.coerceIn(1, 3600) ?: 60
                val unit = m.groupValues[2]
                val seconds = if (unit.startsWith("min")) count * 60 else count
                return DeviceAgentCommand.SetTimer(seconds, "CELESTRA Timer")
            }

        // Calendar reminder
        Regex("""^(?:add|create|set)\s+(?:a\s+)?(?:calendar\s+)?(?:event|reminder)\s+(?:for\s+|called\s+|titled\s+)?(.+)$""")
            .find(low)?.let { m ->
                val title = m.groupValues[1].trim()
                if (title.isNotBlank()) return DeviceAgentCommand.CreateCalendarReminder(title)
            }

        // Communication draft (ALWAYS confirmation-gated)
        val cleanedForComm = rawInput.trim()
            .replace(Regex("""^(?i)(?:(?:hey|hi|ok|okay)\s+)?celestra[,\s]+"""), "")
            .trim()
        Regex("""^(?i)(?:prepare|draft|send)\s+(?:a\s+)?(?:whatsapp\s+)?message\s+(?:to|for)\s+([a-zA-Z0-9 ._-]{2,32}?)\s+(?:saying|that|:)\s*(.+)$""")
            .find(cleanedForComm)?.let { m ->
                val channel = if (low.contains("sms") || low.contains("text message")) {
                    AgentConfirmActionType.SEND_SMS_MESSAGE
                } else {
                    AgentConfirmActionType.SEND_WHATSAPP_MESSAGE
                }
                return DeviceAgentCommand.PrepareCommunication(
                    channel = channel,
                    recipientQuery = m.groupValues[1].trim(),
                    body = m.groupValues[2].trim()
                )
            }

        Regex("""^(?:call|dial)\s+([a-zA-Z0-9 ._+ -]{2,32})$""")
            .find(low)?.let { m ->
                val target = m.groupValues[1].trim()
                if (target.isNotBlank() && !target.contains("911") && !target.contains("help")) {
                    return DeviceAgentCommand.PrepareCommunication(
                        channel = AgentConfirmActionType.PLACE_PHONE_CALL,
                        recipientQuery = target,
                        body = "Voice Call"
                    )
                }
            }

        return null
    }

    suspend fun executeCommand(
        context: Context,
        cmd: DeviceAgentCommand,
        celestraSpeechActive: Boolean
    ): DeviceAgentExecutionReport = screenActionMutex.withLock {
        when (cmd) {
            is DeviceAgentCommand.MediaControl -> {
                if (celestraSpeechActive && cmd.action == "play") {
                    return@withLock DeviceAgentExecutionReport(
                        handled = true,
                        message = "Held background music resume while CELESTRA is speaking to keep voice output clear."
                    )
                }
                executeMediaControl(context, cmd.action)
            }

            is DeviceAgentCommand.SetAlarm -> {
                val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                    putExtra(AlarmClock.EXTRA_HOUR, cmd.hour)
                    putExtra(AlarmClock.EXTRA_MINUTES, cmd.minute)
                    putExtra(AlarmClock.EXTRA_MESSAGE, cmd.label)
                    putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val launched = runCatching { context.startActivity(intent); true }.getOrDefault(false)
                DeviceAgentExecutionReport(
                    handled = true,
                    message = if (launched) {
                        "Prepared alarm for %02d:%02d (%s).".format(Locale.US, cmd.hour, cmd.minute, cmd.label)
                    } else {
                        "Alarm Clock app unavailable on this device."
                    }
                )
            }

            is DeviceAgentCommand.SetTimer -> {
                val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                    putExtra(AlarmClock.EXTRA_LENGTH, cmd.seconds)
                    putExtra(AlarmClock.EXTRA_MESSAGE, cmd.label)
                    putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val launched = runCatching { context.startActivity(intent); true }.getOrDefault(false)
                DeviceAgentExecutionReport(
                    handled = true,
                    message = if (launched) "Started ${cmd.seconds}s timer." else "Timer app unavailable on this device."
                )
            }

            is DeviceAgentCommand.CreateCalendarReminder -> {
                val intent = Intent(Intent.ACTION_INSERT).apply {
                    data = CalendarContract.Events.CONTENT_URI
                    putExtra(CalendarContract.Events.TITLE, cmd.title)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val launched = runCatching { context.startActivity(intent); true }.getOrDefault(false)
                DeviceAgentExecutionReport(
                    handled = true,
                    message = if (launched) "Opened Calendar draft for \"${cmd.title}\"." else "Calendar app unavailable."
                )
            }

            is DeviceAgentCommand.PrepareCommunication -> {
                prepareCommunicationDraft(context, cmd)
            }

            is DeviceAgentCommand.SummarizeActiveScreen -> {
                summarizeScreen()
            }

            is DeviceAgentCommand.ScrollScreen -> {
                val (ok, msg) = CelestraAccessibilityService.performScroll(cmd.forward)
                DeviceAgentExecutionReport(handled = true, message = msg)
            }

            DeviceAgentCommand.NavigateBack -> {
                val ok = CelestraAccessibilityService.performGlobalBack()
                DeviceAgentExecutionReport(
                    handled = true,
                    message = if (ok) "Navigated back." else "Enable CELESTRA Accessibility Service to perform Back navigation."
                )
            }

            DeviceAgentCommand.NavigateHome -> {
                val ok = CelestraAccessibilityService.performGlobalHome()
                DeviceAgentExecutionReport(
                    handled = true,
                    message = if (ok) "Returned to Home screen." else "Enable CELESTRA Accessibility Service to perform Home navigation."
                )
            }
        }
    }

    private fun executeMediaControl(context: Context, action: String): DeviceAgentExecutionReport {
        val am = runCatching { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }.getOrNull()
            ?: return DeviceAgentExecutionReport(true, "AudioManager unavailable on this device.")

        return when (action) {
            "volume_up" -> {
                runCatching { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI) }
                DeviceAgentExecutionReport(true, "Increased media volume.")
            }
            "volume_down" -> {
                runCatching { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI) }
                DeviceAgentExecutionReport(true, "Decreased media volume.")
            }
            "play", "pause" -> {
                dispatchMediaKey(am, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                DeviceAgentExecutionReport(true, "Sent media play/pause signal.")
            }
            "next" -> {
                dispatchMediaKey(am, KeyEvent.KEYCODE_MEDIA_NEXT)
                DeviceAgentExecutionReport(true, "Skipped to next media track.")
            }
            "previous" -> {
                dispatchMediaKey(am, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
                DeviceAgentExecutionReport(true, "Returned to previous media track.")
            }
            else -> DeviceAgentExecutionReport(false, "Unknown media action.")
        }
    }

    private fun dispatchMediaKey(am: AudioManager, keyCode: Int) {
        val now = System.currentTimeMillis()
        am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
        am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
    }

    fun lookupContact(context: Context, query: String): Pair<List<ContactLookupResult>, Boolean> {
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasPerm) return emptyList<ContactLookupResult>() to false

        val matches = mutableListOf<ContactLookupResult>()
        runCatching {
            val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )
            context.contentResolver.query(
                uri,
                projection,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
                arrayOf("%$query%"),
                null
            )?.use { cursor ->
                while (cursor.moveToNext() && matches.size < 5) {
                    val name = cursor.getString(0) ?: query
                    val phone = cursor.getString(1)
                    matches.add(ContactLookupResult(displayName = name, phoneNumber = phone))
                }
            }
        }
        return matches to true
    }

    private fun prepareCommunicationDraft(
        context: Context,
        cmd: DeviceAgentCommand.PrepareCommunication
    ): DeviceAgentExecutionReport {
        val (contacts, hasPerm) = lookupContact(context, cmd.recipientQuery)
        val best = contacts.firstOrNull()
        val resolvedName = best?.displayName ?: cmd.recipientQuery
        val resolvedPhone = best?.phoneNumber
            ?: cmd.recipientQuery.takeIf { it.count(Char::isDigit) >= 7 }

        val preview = when (cmd.channel) {
            AgentConfirmActionType.SEND_WHATSAPP_MESSAGE ->
                "WhatsApp message to $resolvedName${resolvedPhone?.let { " ($it)" } ?: ""}: \"${cmd.body}\""
            AgentConfirmActionType.SEND_SMS_MESSAGE ->
                "SMS to $resolvedName${resolvedPhone?.let { " ($it)" } ?: ""}: \"${cmd.body}\""
            AgentConfirmActionType.PLACE_PHONE_CALL ->
                "Dial $resolvedName${resolvedPhone?.let { " ($it)" } ?: ""}"
        }
        val permHint = if (!hasPerm && resolvedPhone == null) {
            " (Contacts permission not granted yet — tap Allow Contacts or approve to open chooser)"
        } else ""

        return DeviceAgentExecutionReport(
            handled = true,
            message = "Prepared confirmation draft — review before sending: $preview$permHint",
            pendingConfirmation = PendingAgentConfirmation(
                id = "confirm_${System.currentTimeMillis()}",
                actionType = cmd.channel,
                recipientName = resolvedName,
                recipientPhoneOrHandle = resolvedPhone,
                messageBody = cmd.body,
                previewSummary = preview
            ),
            requiresContactsPermission = !hasPerm && resolvedPhone == null
        )
    }

    fun executeConfirmedCommunication(context: Context, pending: PendingAgentConfirmation): String {
        return when (pending.actionType) {
            AgentConfirmActionType.SEND_WHATSAPP_MESSAGE -> {
                val encoded = URLEncoder.encode(pending.messageBody, "UTF-8")
                val digits = pending.recipientPhoneOrHandle?.filter { it.isDigit() }
                val uri = if (!digits.isNullOrBlank()) {
                    "https://wa.me/$digits?text=$encoded"
                } else {
                    "https://wa.me/?text=$encoded"
                }
                val launched = DeviceAppLauncher.launchUriWithFallback(context, uri, null)
                if (launched) "Opened WhatsApp draft for ${pending.recipientName}." else "WhatsApp unavailable on this device."
            }

            AgentConfirmActionType.SEND_SMS_MESSAGE -> {
                val uri = Uri.parse("smsto:${pending.recipientPhoneOrHandle.orEmpty()}")
                val intent = Intent(Intent.ACTION_SENDTO, uri).apply {
                    putExtra("sms_body", pending.messageBody)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val ok = runCatching { context.startActivity(intent); true }.getOrDefault(false)
                if (ok) "Opened Messages draft for ${pending.recipientName}." else "SMS app unavailable."
            }

            AgentConfirmActionType.PLACE_PHONE_CALL -> {
                // Uses ACTION_DIAL (requires no CALL_PHONE dangerous permission and lets user confirm in dialer)
                val uri = Uri.parse("tel:${pending.recipientPhoneOrHandle.orEmpty()}")
                val intent = Intent(Intent.ACTION_DIAL, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val ok = runCatching { context.startActivity(intent); true }.getOrDefault(false)
                if (ok) "Opened Dialer for ${pending.recipientName}." else "Phone dialer unavailable."
            }
        }
    }

    private fun summarizeScreen(): DeviceAgentExecutionReport {
        val snap = CelestraAccessibilityService.currentSnapshot()
        if (!snap.isServiceConnected) {
            return DeviceAgentExecutionReport(
                handled = true,
                message = "Screen assistant requires Android Accessibility Service to be enabled by you in Settings -> Accessibility -> CELESTRA Device Assistant."
            )
        }
        if (snap.isSensitiveProtectedScreen) {
            return DeviceAgentExecutionReport(
                handled = true,
                message = "Protected Screen Guard Active (${snap.sensitiveReason}): CELESTRA intentionally hides and never reads content on banking, password, or OTP screens."
            )
        }
        val preview = snap.visibleTexts.take(8).joinToString(" | ").ifBlank { "No readable labels exposed." }
        return DeviceAgentExecutionReport(
            handled = true,
            message = "Active App: ${snap.activePackageName.ifBlank { "unknown" }}\nVisible Summary: $preview"
        )
    }
}
