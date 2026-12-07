package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhoneIphone
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.remote.CloudControlPhase
import com.example.data.remote.GlobalControlSyncState
import com.example.ui.CelestraThemeLook
import com.example.ui.theme.CelestraBorder
import com.example.ui.theme.CelestraCyan
import com.example.ui.theme.CelestraCyanDark
import java.util.Locale
import com.example.ui.theme.CelestraEmerald
import com.example.ui.theme.CelestraInputBg
import com.example.ui.theme.CelestraSurface
import com.example.ui.theme.CelestraSurfaceVariant
import com.example.ui.theme.CelestraTextPrimary
import com.example.ui.theme.CelestraTextSecondary
import com.example.util.CelestraVoiceProfile
import com.example.util.MultimodalSyncFlags
import com.example.util.SyncDependencySnapshot
import com.example.util.VoiceAccentLanguage
import com.example.util.VoiceSettingsState

/**
 * Single All-in-One CELESTRA Settings Modal opened by the top-right action:
 * 1. Theme / Look: iPhone 17, iPhone, Dark, Light
 * 2. Default App: Default ON / OFF + Set as Default App button
 * 3. Unified Human Voice (v4.0): Single CELESTRA Voice Identity + Humour, Laughter, Memory
 * 4. Speaker ON / OFF
 * 5. Offline Mode ON / OFF
 * 6. Fireworks ON / OFF
 * 7. Wake Word, Account, Global Control System 2.0 & Utilities
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CelestraSettingsDialog(
    themeLook: CelestraThemeLook,
    defaultAppEnabled: Boolean,
    isDefaultAssistantActive: Boolean,
    speakerEnabled: Boolean,
    offlineModeEnabled: Boolean,
    fireworksEnabled: Boolean,
    wakeListeningEnabled: Boolean = false,
    userDisplayName: String = "Friend",
    googleAccountEmail: String? = null,
    onSelectThemeLook: (CelestraThemeLook) -> Unit,
    onToggleDefaultApp: (Boolean) -> Unit,
    onLaunchSetDefaultAssistant: () -> Unit,
    voiceSettingsState: VoiceSettingsState = VoiceSettingsState(),
    onPreviewSignatureVoice: () -> Unit = {},
    onPreviewNaturalLaughter: () -> Unit = {},
    onUpdateVoiceSpeed: (Float) -> Unit = {},
    onUpdateVoiceVolume: (Float) -> Unit = {},
    onUpdateVoiceExpressiveness: (Float) -> Unit = {},
    onUpdateVoiceAccentLanguage: (VoiceAccentLanguage) -> Unit = {},
    onToggleHumour: (Boolean) -> Unit = {},
    onToggleLaughter: (Boolean) -> Unit = {},
    onToggleMemoryConsent: (Boolean) -> Unit = {},
    onDeletePersonalityMemory: (Int) -> Unit = {},
    onClearPersonalityMemory: () -> Unit = {},
    onToggleSpeaker: (Boolean) -> Unit,
    onToggleOfflineMode: (Boolean) -> Unit,
    onToggleFireworks: (Boolean) -> Unit,
    onToggleWakeListening: (Boolean) -> Unit = {},
    onSignInWithGoogle: () -> Unit = {},
    onSignOutGoogle: () -> Unit = {},
    onClearChat: () -> Unit,
    onOpenCybersecurity: () -> Unit,
    onOpenSuperReasoning: () -> Unit = {},
    onOpenUniversalEcosystem: () -> Unit = {},
    onOpenGlobalVision: () -> Unit = {},
    onOpenNavigation: () -> Unit = {},
    onOpenEvolutionEngine: () -> Unit = {},
    onOpenIdentityIntelligence: () -> Unit = {},
    onOpenCaviOmnivision: () -> Unit = {},
    globalControlState: GlobalControlSyncState = GlobalControlSyncState(),
    isCreatorMode: Boolean = false,
    onRefreshCloudControl: () -> Unit = {},
    festiveThemeMode: FestiveThemeMode = FestiveThemeMode.AUTO_SEASONAL,
    onSelectFestiveThemeMode: (FestiveThemeMode) -> Unit = {},
    onPreviewHolidayFireworks: () -> Unit = {},
    useProMediaModel: Boolean = false,
    onToggleProMediaModel: (Boolean) -> Unit = {},
    onToggleAutoSwitchLanguage: (Boolean) -> Unit = {},
    onSelectManualLanguageCode: (String?) -> Unit = {},
    activeLanguageSummary: String = "Auto (All Languages)",
    speechCapabilityNotice: String? = null,
    multimodalSyncFlags: MultimodalSyncFlags = MultimodalSyncFlags(),
    syncDependencySnapshot: SyncDependencySnapshot = SyncDependencySnapshot(
        networkOnline = true,
        personalityEngineReady = true,
        singleUnifiedVoiceIntact = true,
        languageRegistryReady = true,
        worldModelReady = true,
        softwareSandboxReady = true,
        cloudMediaAvailable = true,
        liveVoiceAvailable = true,
        overallSummary = "Online • Voices: 1/1 (Unified) • World/Sandbox: Ready"
    ),
    onToggleSyncEngine: (Boolean) -> Unit = {},
    onToggleParallelExecution: (Boolean) -> Unit = {},
    onRunSyncDiagnostics: () -> Unit = {},
    voiceGuardStatus: String? = null,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = null,
                    tint = CelestraCyan
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "CELESTRA Settings",
                    color = CelestraTextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. Theme / Look
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Palette, contentDescription = null, tint = CelestraCyan, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "1. Theme / Look",
                            color = CelestraTextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CelestraThemeLook.entries.forEach { look ->
                            val selected = themeLook == look
                            OutlinedButton(
                                onClick = { onSelectThemeLook(look) },
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) CelestraCyanDark else CelestraBorder
                                ),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (selected) CelestraSurfaceVariant else Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_theme_${look.id}")
                            ) {
                                Text(
                                    text = look.label,
                                    color = if (selected) CelestraCyanDark else CelestraTextPrimary,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = CelestraBorder.copy(alpha = 0.5f))

                // 2. Default App
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.PhoneIphone, contentDescription = null, tint = CelestraCyan, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Column {
                                Text(
                                    text = "2. Default App",
                                    color = CelestraTextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = if (isDefaultAssistantActive) "System Default Active" else "Default Assistant Preference",
                                    color = if (isDefaultAssistantActive) CelestraEmerald else CelestraTextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        Switch(
                            checked = defaultAppEnabled || isDefaultAssistantActive,
                            onCheckedChange = { onToggleDefaultApp(it) },
                            colors = SwitchDefaults.colors(checkedTrackColor = CelestraEmerald),
                            modifier = Modifier.testTag("settings_default_app_switch")
                        )
                    }
                    Button(
                        onClick = onLaunchSetDefaultAssistant,
                        colors = ButtonDefaults.buttonColors(containerColor = CelestraCyanDark),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("settings_set_default_app_button")
                    ) {
                        Text(
                            text = if (isDefaultAssistantActive) "Default App Active ✓" else "Set as Default App",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }

                HorizontalDivider(color = CelestraBorder.copy(alpha = 0.5f))

                // 3. CELESTRA UNIFIED VOICE (v4.0 — Single Human Voice Identity)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.RecordVoiceOver, contentDescription = null, tint = CelestraCyan, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "3. CELESTRA UNIFIED VOICE (v4.0)",
                                color = CelestraTextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = onPreviewSignatureVoice,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_preview_signature_voice")
                            ) {
                                Text("Preview", color = CelestraCyanDark, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                            TextButton(
                                onClick = onPreviewNaturalLaughter,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_preview_laugh")
                            ) {
                                Icon(Icons.Default.Mood, contentDescription = null, tint = Color(0xFFEC4899), modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("Laugh", color = Color(0xFFEC4899), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }

                    // Single Permanent Voice Identity Status Banner
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(CelestraSurfaceVariant)
                            .border(1.dp, CelestraCyanDark.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .testTag("settings_voice_studio_lock_banner")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = "Unified voice identity active",
                            tint = CelestraCyanDark,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = voiceGuardStatus?.takeIf { it.isNotBlank() }
                                    ?: "Unified Voice: ${voiceSettingsState.profile.displayName} (${CelestraVoiceProfile.VOICE_IDENTITY})",
                                color = CelestraTextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            )
                            Text(
                                text = if (voiceSettingsState.autoSwitchLanguage) {
                                    "Auto-Language Detection ON • Single voice identity across all languages"
                                } else {
                                    "Manual language lock • Unified CELESTRA voice"
                                },
                                color = CelestraTextSecondary,
                                fontSize = 10.sp
                            )
                        }
                    }

                    // Single Unified Human Voice Card (No competing voice options)
                    val unifiedProfile = voiceSettingsState.profile
                    val blueprint = unifiedProfile.personalityBlueprint
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(CelestraSurfaceVariant)
                            .border(
                                width = 1.5.dp,
                                color = CelestraCyanDark,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("voice_identity_unified_card")
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "${unifiedProfile.displayName} — Unified Human Voice",
                                    color = CelestraTextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                                Text(
                                    text = "Active",
                                    color = CelestraEmerald,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp
                                )
                            }
                            Text(
                                text = "${CelestraVoiceProfile.VOICE_IDENTITY} • Single Pipeline • CPU v4.0",
                                color = CelestraCyanDark,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp
                            )
                            Text(
                                text = blueprint.studioSummary,
                                color = CelestraTextSecondary,
                                fontSize = 11.sp,
                                lineHeight = 14.sp
                            )
                        }
                        IconButton(
                            onClick = onPreviewSignatureVoice,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("voice_preview_unified")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = "Preview CELESTRA voice",
                                tint = CelestraCyanDark,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    // Speed, Volume & Expressiveness Sliders
                    Text(
                        text = "Voice Speed: ${String.format("%.2fx", voiceSettingsState.speed)}",
                        color = CelestraTextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Slider(
                        value = voiceSettingsState.speed,
                        onValueChange = onUpdateVoiceSpeed,
                        valueRange = 0.70f..1.50f,
                        colors = SliderDefaults.colors(thumbColor = CelestraCyanDark, activeTrackColor = CelestraCyanDark),
                        modifier = Modifier.testTag("settings_voice_speed_slider")
                    )

                    Text(
                        text = "Voice Volume: ${(voiceSettingsState.volume * 100).toInt()}%",
                        color = CelestraTextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Slider(
                        value = voiceSettingsState.volume,
                        onValueChange = onUpdateVoiceVolume,
                        valueRange = 0.10f..1.00f,
                        colors = SliderDefaults.colors(thumbColor = CelestraCyanDark, activeTrackColor = CelestraCyanDark),
                        modifier = Modifier.testTag("settings_voice_volume_slider")
                    )

                    Text(
                        text = "Expressiveness: ${(voiceSettingsState.expressiveness * 100).toInt()}%",
                        color = CelestraTextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Slider(
                        value = voiceSettingsState.expressiveness,
                        onValueChange = onUpdateVoiceExpressiveness,
                        valueRange = 0.20f..1.00f,
                        colors = SliderDefaults.colors(thumbColor = Color(0xFFEC4899), activeTrackColor = Color(0xFFEC4899)),
                        modifier = Modifier.testTag("settings_voice_expressiveness_slider")
                    )

                    // Accent & Multilingual Mode
                    Text(
                        text = "Accent & Language Continuity",
                        color = CelestraTextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        VoiceAccentLanguage.entries.forEach { lang ->
                            val selected = voiceSettingsState.accentLanguage == lang
                            OutlinedButton(
                                onClick = { onUpdateVoiceAccentLanguage(lang) },
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) CelestraCyanDark else CelestraBorder),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (selected) CelestraSurfaceVariant else Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_accent_${lang.id}")
                            ) {
                                Text(
                                    text = lang.displayName,
                                    color = if (selected) CelestraCyanDark else CelestraTextPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }

                    SettingsToggleRow(
                        icon = { Icon(Icons.Default.RecordVoiceOver, contentDescription = null, tint = CelestraCyan, modifier = Modifier.size(16.dp)) },
                        title = "Auto-Switch Language Every Turn",
                        subtitle = "Detect Urhobo, Nigerian & global languages turn by turn",
                        checked = voiceSettingsState.autoSwitchLanguage,
                        onCheckedChange = onToggleAutoSwitchLanguage,
                        tag = "settings_auto_switch_language_switch"
                    )

                    Text(
                        text = "Language & Dialect Override (Nigeria + Global)",
                        color = CelestraTextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    val quickLanguageChoices = listOf(
                        null to "Auto",
                        "urh" to "Urhobo",
                        "yo" to "Yorùbá",
                        "ig" to "Igbo",
                        "ha" to "Hausa",
                        "pcm" to "Pidgin",
                        "en-NG" to "Nigerian EN",
                        "iso" to "Isoko",
                        "bin" to "Edo (Bini)",
                        "ibb" to "Ibibio",
                        "efi" to "Efik",
                        "tiv" to "Tiv",
                        "en" to "English",
                        "fr" to "Français",
                        "es" to "Español",
                        "ar" to "العربية",
                        "ja" to "日本語",
                        "hi" to "हिन्दी",
                        "sw" to "Kiswahili",
                        "la" to "Latin (Text)"
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        quickLanguageChoices.forEach { (code, label) ->
                            val selected = (code == null && voiceSettingsState.manualLanguageOverrideCode.isNullOrBlank()) ||
                                (code != null && voiceSettingsState.manualLanguageOverrideCode.equals(code, ignoreCase = true))
                            OutlinedButton(
                                onClick = { onSelectManualLanguageCode(code) },
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) CelestraCyanDark else CelestraBorder),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (selected) CelestraSurfaceVariant else Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_lang_${code ?: "auto"}")
                            ) {
                                Text(
                                    text = label,
                                    color = if (selected) CelestraCyanDark else CelestraTextPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(CelestraInputBg)
                            .border(1.dp, CelestraBorder, RoundedCornerShape(10.dp))
                            .padding(8.dp)
                            .testTag("settings_language_capability_status")
                    ) {
                        Text(
                            text = "Active Language: $activeLanguageSummary",
                            color = CelestraTextPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (!speechCapabilityNotice.isNullOrBlank()) {
                            Text(
                                text = speechCapabilityNotice,
                                color = CelestraTextSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }

                    SettingsToggleRow(
                        icon = { Icon(Icons.Default.Mood, contentDescription = null, tint = Color(0xFFEC4899), modifier = Modifier.size(16.dp)) },
                        title = "Playful Humour & Banter",
                        subtitle = "Auto-suppressed in serious, sad, or painful situations",
                        checked = voiceSettingsState.humourEnabled,
                        onCheckedChange = onToggleHumour,
                        tag = "settings_humour_switch"
                    )

                    SettingsToggleRow(
                        icon = { Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(16.dp)) },
                        title = "Natural Human Laughter",
                        subtitle = "Genuine audible chuckles & giggles synced with Orb",
                        checked = voiceSettingsState.laughterEnabled,
                        onCheckedChange = onToggleLaughter,
                        tag = "settings_laughter_switch"
                    )

                    SettingsToggleRow(
                        icon = { Icon(Icons.Default.Psychology, contentDescription = null, tint = CelestraCyan, modifier = Modifier.size(16.dp)) },
                        title = "Preference Memory Consent",
                        subtitle = "Remember voice, style & conversational preferences",
                        checked = voiceSettingsState.memoryConsentGranted,
                        onCheckedChange = onToggleMemoryConsent,
                        tag = "settings_memory_consent_switch"
                    )

                    if (voiceSettingsState.userPreferenceNotes.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(CelestraInputBg)
                                .border(1.dp, CelestraBorder, RoundedCornerShape(10.dp))
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Saved Preferences (${voiceSettingsState.userPreferenceNotes.size})",
                                    color = CelestraTextPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                TextButton(
                                    onClick = onClearPersonalityMemory,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("settings_clear_personality_memory")
                                ) {
                                    Text("Clear All", color = Color(0xFFD92D20), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            voiceSettingsState.userPreferenceNotes.forEachIndexed { idx, note ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "• $note",
                                        color = CelestraTextSecondary,
                                        fontSize = 11.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = { onDeletePersonalityMemory(idx) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "Delete preference",
                                            tint = Color(0xFFD92D20),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = CelestraBorder.copy(alpha = 0.5f))

                // 4. Speaker ON / OFF
                SettingsToggleRow(
                    icon = { Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = CelestraCyan, modifier = Modifier.size(16.dp)) },
                    title = "4. Speaker",
                    subtitle = if (speakerEnabled) "Speaker ON — reads answers aloud" else "Speaker OFF — silent text replies",
                    checked = speakerEnabled,
                    onCheckedChange = onToggleSpeaker,
                    tag = "settings_speaker_switch"
                )

                // 5. Offline Mode ON / OFF
                SettingsToggleRow(
                    icon = { Icon(Icons.Default.WifiOff, contentDescription = null, tint = CelestraCyan, modifier = Modifier.size(16.dp)) },
                    title = "5. Offline Mode",
                    subtitle = if (offlineModeEnabled) "Offline Mode ON — maths, greetings & writing only" else "Auto Network — online search & app launch ready",
                    checked = offlineModeEnabled,
                    onCheckedChange = onToggleOfflineMode,
                    tag = "settings_offline_mode_switch"
                )

                // 6. Fireworks ON / OFF & Holiday Celebrations
                SettingsToggleRow(
                    icon = { Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = CelestraCyan, modifier = Modifier.size(16.dp)) },
                    title = "6. Fireworks & Celebrations",
                    subtitle = if (fireworksEnabled) "Automatic fireworks on happy/celebration & New Year replies" else "Fireworks disabled",
                    checked = fireworksEnabled,
                    onCheckedChange = onToggleFireworks,
                    tag = "settings_fireworks_switch"
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Christmas & New Year Mode",
                        color = CelestraTextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FestiveThemeMode.entries.forEach { mode ->
                            val selected = festiveThemeMode == mode
                            OutlinedButton(
                                onClick = { onSelectFestiveThemeMode(mode) },
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) CelestraCyanDark else CelestraBorder),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (selected) CelestraSurfaceVariant else Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_festive_${mode.id}")
                            ) {
                                Text(
                                    text = mode.label,
                                    color = if (selected) CelestraCyanDark else CelestraTextPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            onPreviewHolidayFireworks()
                            onDismiss()
                        },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, CelestraCyanDark),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("settings_preview_fireworks_button")
                    ) {
                        Text(
                            text = "🎆 Launch Holiday Fireworks & Celebration Show",
                            color = CelestraCyanDark,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                SettingsToggleRow(
                    icon = { Icon(Icons.Default.Palette, contentDescription = null, tint = Color(0xFF7C3AED), modifier = Modifier.size(16.dp)) },
                    title = "Studio Pro Media Model",
                    subtitle = if (useProMediaModel) "High-detail Pro image & video synthesis enabled" else "Standard fast HD image & video synthesis",
                    checked = useProMediaModel,
                    onCheckedChange = onToggleProMediaModel,
                    tag = "settings_pro_media_switch"
                )

                // 7. Hey CELESTRA Hands-Free Wake Service ON / OFF
                SettingsToggleRow(
                    icon = { Icon(Icons.Default.RecordVoiceOver, contentDescription = null, tint = CelestraCyan, modifier = Modifier.size(16.dp)) },
                    title = "7. \"Hey CELESTRA\" Wake",
                    subtitle = if (wakeListeningEnabled) "Listening in background for 'Hey CELESTRA'" else "Off — tap mic button when needed",
                    checked = wakeListeningEnabled,
                    onCheckedChange = onToggleWakeListening,
                    tag = "settings_wake_listening_switch"
                )

                HorizontalDivider(color = CelestraBorder.copy(alpha = 0.5f))

                // 8. Google Account & Dynamic Greeting Name
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.AccountCircle, contentDescription = null, tint = CelestraCyan, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Column {
                                Text(
                                    text = "8. Account Name: $userDisplayName",
                                    color = CelestraTextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = if (!googleAccountEmail.isNullOrBlank()) {
                                        "Signed in: $googleAccountEmail"
                                    } else {
                                        "Sign in with Google to use your Gmail name"
                                    },
                                    color = CelestraTextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }

                    if (googleAccountEmail.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onSignInWithGoogle()
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, CelestraCyanDark),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("settings_google_signin_button")
                        ) {
                            Text(
                                text = "Use Google Account Name",
                                color = CelestraCyanDark,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        OutlinedButton(
                            onClick = onSignOutGoogle,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, CelestraBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("settings_google_signout_button")
                        ) {
                            Text(
                                text = "Sign Out Google Account",
                                color = CelestraTextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                HorizontalDivider(color = CelestraBorder.copy(alpha = 0.5f))

                // 8B. Global Control System 2.0 Status
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(CelestraInputBg)
                        .border(1.dp, CelestraBorder, RoundedCornerShape(10.dp))
                        .padding(10.dp)
                        .testTag("settings_global_control_card")
                ) {
                    Text(
                        text = "Global Control System 2.0",
                        color = CelestraTextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    val stateLabel = when (globalControlState.phase) {
                        CloudControlPhase.ONLINE -> "ONLINE (Cloud Synced)"
                        CloudControlPhase.LOCAL_UNAUTHENTICATED -> "LOCAL MODE (Sign in for Cloud Sync)"
                        CloudControlPhase.GLOBAL_SHUTDOWN -> "GLOBAL SHUTDOWN ACTIVE"
                        CloudControlPhase.FAIL_CLOSED_MISSING_DOC -> "FAIL-CLOSED (Awaiting Owner Init)"
                        CloudControlPhase.FAIL_CLOSED_ERROR -> "FAIL-CLOSED (Cloud Check Error)"
                    }
                    Text(
                        text = "Switch: $stateLabel • Mode: ${if (isCreatorMode) "Creator" else "Guest"}",
                        color = if (globalControlState.isFailClosedBlocked) Color(0xFFD92D20) else CelestraEmerald,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp
                    )
                    Text(
                        text = "Install: ${globalControlState.installationId.ifBlank { "local" }} • Synced devices: ${globalControlState.syncedInstallationCount} • Backend Hub: ${if (globalControlState.backendHubConnected) "Connected" else "Direct Firestore"}",
                        color = CelestraTextSecondary,
                        fontSize = 11.sp
                    )
                    OutlinedButton(
                        onClick = onRefreshCloudControl,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, CelestraCyanDark),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("settings_refresh_cloud_control")
                    ) {
                        Text(
                            text = "Refresh Global Control Status",
                            color = CelestraCyanDark,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                HorizontalDivider(color = CelestraBorder.copy(alpha = 0.5f))

                // 8C. Multimodal Synchronization Engine & Feature Flags
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(CelestraInputBg)
                        .border(1.dp, CelestraBorder, RoundedCornerShape(10.dp))
                        .padding(10.dp)
                        .testTag("settings_sync_diagnostics_card")
                ) {
                    Text(
                        text = "Multimodal Synchronization 1.0",
                        color = CelestraTextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    SettingsToggleRow(
                        icon = { Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = CelestraCyan, modifier = Modifier.size(16.dp)) },
                        title = "Multimodal Sync Engine",
                        subtitle = "Coordinate text, voice, 3D worlds & code together",
                        checked = multimodalSyncFlags.syncEngineEnabled,
                        onCheckedChange = onToggleSyncEngine,
                        tag = "settings_sync_engine_switch"
                    )
                    SettingsToggleRow(
                        icon = { Icon(Icons.Default.Psychology, contentDescription = null, tint = CelestraCyan, modifier = Modifier.size(16.dp)) },
                        title = "Parallel Task Execution",
                        subtitle = "Run independent tasks concurrently with safe fallbacks",
                        checked = multimodalSyncFlags.parallelExecutionEnabled,
                        onCheckedChange = onToggleParallelExecution,
                        tag = "settings_sync_parallel_switch"
                    )
                    Text(
                        text = syncDependencySnapshot.overallSummary,
                        color = if (syncDependencySnapshot.allCoreLocalModulesReady) CelestraEmerald else Color(0xFFD92D20),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp
                    )
                    OutlinedButton(
                        onClick = onRunSyncDiagnostics,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, CelestraCyanDark),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("settings_sync_verify_button")
                    ) {
                        Text(
                            text = "Verify Multimodal Modules",
                            color = CelestraCyanDark,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                HorizontalDivider(color = CelestraBorder.copy(alpha = 0.5f))

                // 9. Tools & Chat Management (kept cleanly inside Settings so Top Bar stays clutter-free)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onOpenCybersecurity()
                        },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, CelestraCyanDark),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("settings_cybersecurity_button")
                    ) {
                        Icon(Icons.Default.Shield, contentDescription = null, tint = CelestraCyanDark, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Cyber Defence", color = CelestraCyanDark, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            onClearChat()
                            onDismiss()
                        },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Color(0xFFD92D20)),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("settings_clear_chat_button")
                    ) {
                        Icon(Icons.Default.ClearAll, contentDescription = null, tint = Color(0xFFD92D20), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Clear Chat", color = Color(0xFFD92D20), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenSuperReasoning()
                    },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, Color(0xFFF59E0B)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("settings_super_reasoning_button")
                ) {
                    Text("🧠 Super Reasoning Studio (New Era)", color = Color(0xFFD97706), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenUniversalEcosystem()
                    },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, CelestraCyanDark),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("settings_ecosystem_button")
                ) {
                    Text("🌐 Universal Ecosystem v4.0 (Remote & Ambient)", color = CelestraCyanDark, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenNavigation()
                    },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, CelestraCyanDark),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("settings_navigation_button")
                ) {
                    Text("🧭 CELESTRA Live GPS Navigation (3.0)", color = CelestraCyanDark, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenGlobalVision()
                    },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, CelestraEmerald),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("settings_global_vision_button")
                ) {
                    Text("🌍 CELESTRA Global Vision (GPS + Camera)", color = CelestraEmerald, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenEvolutionEngine()
                    },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, CelestraCyanDark),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("settings_evolution_engine_button")
                ) {
                    Text("🧬 Autonomous Evolution Engine (v2.0)", color = CelestraCyanDark, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenIdentityIntelligence()
                    },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, CelestraEmerald),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("settings_identity_intel_button")
                ) {
                    Text("🔐 Identity & Camera Intelligence (2.0)", color = CelestraEmerald, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenCaviOmnivision()
                    },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, CelestraCyanDark),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("settings_cavi_button")
                ) {
                    Text("👁️ CAVI 3.0 Omnivision & Visual Twin", color = CelestraCyanDark, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = CelestraCyanDark),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Done", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        containerColor = CelestraSurface
    )
}

@Composable
private fun SettingsToggleRow(
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        ) {
            icon()
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = title,
                    color = CelestraTextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Text(
                    text = subtitle,
                    color = CelestraTextSecondary,
                    fontSize = 11.sp
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = CelestraEmerald),
            modifier = Modifier.testTag(tag)
        )
    }
}
