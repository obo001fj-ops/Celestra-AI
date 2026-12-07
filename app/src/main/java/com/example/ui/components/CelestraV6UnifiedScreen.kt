package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.data.remote.CloudControlPhase
import com.example.data.remote.GlobalControlSyncState
import com.example.domain.ProofImage
import com.example.ui.theme.CelestraBorder
import com.example.ui.theme.CelestraCyan
import com.example.ui.theme.CelestraCyanDark
import com.example.ui.theme.V2Bg
import com.example.ui.theme.V2MemLavender
import com.example.ui.theme.V3QuantumCyan
import com.example.ui.theme.V4CodeGreen
import com.example.ui.theme.V4ErrorRed
import com.example.ui.theme.V5AmberGold
import com.example.util.CelestraImageOutputProcessor
import com.example.util.CelestraOrbState
import com.example.util.CelestraUltimateV2Helper
import com.example.util.CelestraV6UnifiedHelper
import com.example.util.CelestraVoiceProfile
import com.example.util.EdgeTelemetry
import com.example.util.EmotionTone
import com.example.util.LaughterStyle
import com.example.util.SharedMultimodalSessionContext
import com.example.util.SyncTaskStatus
import com.example.util.UltimateTaskCategory
import com.example.util.V3QuantumStore
import com.example.util.V3WorldType
import com.example.util.V6BubbleMessage
import com.example.util.V6UnifiedStore
import com.example.util.VoiceSettingsState
import com.example.voice.VoicePipelineLatencyState
import com.example.voice.VoiceQueueState
import kotlin.math.sin

@Composable
fun CelestraThemeTogglePill(
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    modifier: Modifier = Modifier
) {
    val knobOffset by animateDpAsState(
        targetValue = if (isDarkTheme) 26.dp else 2.dp,
        animationSpec = tween(durationMillis = 300),
        label = "theme_knob_offset"
    )
    val wrapBorder = if (isDarkTheme) Color(0xFF333333) else Color(0xFFE5E7EB)
    val labelColor = if (isDarkTheme) Color(0xFFFBBF24) else Color(0xFF7C3AED)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(30.dp))
            .background(
                brush = Brush.linearGradient(
                    colors = if (isDarkTheme) {
                        listOf(Color(0xFF1E1B2E), Color(0xFF312E81))
                    } else {
                        listOf(Color(0xFFE0E7FF), Color(0xFFFCE7F3))
                    }
                )
            )
            .border(1.dp, wrapBorder, RoundedCornerShape(30.dp))
            .clickable { onToggleTheme() }
            .padding(horizontal = 8.dp, vertical = 5.dp)
            .testTag("theme_toggle_pill")
    ) {
        Text(
            text = if (isDarkTheme) "DARK" else "LIGHT",
            color = labelColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Box(
            modifier = Modifier
                .width(52.dp)
                .height(28.dp)
                .clip(RoundedCornerShape(30.dp))
                .background(
                    brush = Brush.horizontalGradient(
                        colors = if (isDarkTheme) {
                            listOf(Color(0xFF1E1B2E), Color(0xFF7C3AED))
                        } else {
                            listOf(Color(0xFFFBBF24), Color(0xFFF97316))
                        }
                    )
                )
        ) {
            Box(
                modifier = Modifier
                    .offset(x = knobOffset, y = 2.dp)
                    .size(24.dp)
                    .shadow(3.dp, CircleShape)
                    .clip(CircleShape)
                    .background(if (isDarkTheme) Color(0xFF0B0714) else Color.White),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isDarkTheme) "🌙" else "☀️",
                    fontSize = 13.sp
                )
            }
        }
        Text(
            text = "✨",
            fontSize = 13.sp
        )
    }
}

@Composable
fun CelestraV6UnifiedScreen(
    store: V6UnifiedStore,
    isTyping: Boolean,
    isListeningVoice: Boolean,
    wakeListeningEnabled: Boolean = false,
    edgeTelemetry: EdgeTelemetry = EdgeTelemetry(),
    activeTaskCategory: UltimateTaskCategory = UltimateTaskCategory.GENERAL,
    isOffline: Boolean = false,
    mediaRenderProgress: Float? = null,
    mediaRenderLabel: String = "",
    googleOrLocalName: String,
    isCreatorMode: Boolean,
    isDarkTheme: Boolean = false,
    showAskNamePrompt: Boolean = false,
    onSaveLocalUserName: (String) -> Unit = {},
    onDismissAskNamePrompt: () -> Unit = {},
    onSignInWithGoogle: () -> Unit = {},
    onToggleWakeListening: (Boolean) -> Unit = {},
    onSaveMediaToGallery: (uri: String, isVideo: Boolean, title: String) -> Unit = { _, _, _ -> },
    onEditImageInChat: (imageUri: String, instruction: String) -> Unit = { _, _ -> },
    onAnimateImageInChat: (imageUri: String, prompt: String) -> Unit = { _, _ -> },
    onRetryImageGeneration: (bubbleTime: Long, prompt: String) -> Unit = { _, _ -> },
    isStandaloneOverlay: Boolean = false,
    onSendMessage: (String) -> Unit,
    onSendImage: (Uri, String) -> Unit,
    onSendDocument: (Uri, String) -> Unit = { _, _ -> },
    onStartVoiceInput: () -> Unit,
    orbState: CelestraOrbState = CelestraOrbState.IDLE,
    orbAudioLevel: Float = 0f,
    isLiveConversationActive: Boolean = false,
    liveUserTranscript: String = "",
    liveAssistantTranscript: String = "",
    liveVoiceError: String? = null,
    voiceSettingsState: VoiceSettingsState = VoiceSettingsState(),
    activeEmotionTone: EmotionTone = EmotionTone.HAPPINESS,
    activeLaughterStyle: LaughterStyle? = null,
    onToggleLiveConversation: () -> Unit = {},
    onInterruptSpeech: () -> Unit = {},
    onEndLiveConversation: () -> Unit = {},
    onUpdateVoiceVolume: (Float) -> Unit = {},
    onPreviewNaturalLaughter: () -> Unit = {},
    onShareLiveCameraFrame: (Bitmap) -> Unit = {},
    onOpenVoiceSettings: () -> Unit = {},
    onToggleTheme: () -> Unit = {},
    onNewSession: () -> Unit = {},
    onClearChat: () -> Unit = {},
    onClose: () -> Unit = {},
    globalControlState: GlobalControlSyncState = GlobalControlSyncState(),
    onRefreshCloudControl: () -> Unit = {},
    fireworksEnabled: Boolean = true,
    activeFireworksSessionId: String? = null,
    festiveEffectiveMode: FestiveThemeMode = FestiveThemeMode.OFF,
    festiveBannerDismissed: Boolean = false,
    onDismissFestiveBanner: () -> Unit = {},
    onPlayChristmasChime: () -> Unit = {},
    onTriggerNewYearFireworks: () -> Unit = {},
    onRetryVideoGeneration: (bubbleTime: Long, prompt: String) -> Unit = { _, _ -> },
    activeLanguageBadge: String = "",
    speechLimitationNotice: String? = null,
    sharedMultimodalContext: SharedMultimodalSessionContext = SharedMultimodalSessionContext(),
    onCancelSyncWorkflow: () -> Unit = {},
    onOpenSyncedWorld: (V3WorldType) -> Unit = {},
    voiceLatencyState: VoicePipelineLatencyState = VoicePipelineLatencyState(),
    onRefreshLatencyMetrics: () -> Unit = {},
    voiceQueueState: VoiceQueueState = VoiceQueueState(),
    onPauseSpeech: () -> Unit = {},
    onResumeSpeech: () -> Unit = {},
    onRetrySpeech: () -> Unit = {},
    onDismissSpeechError: () -> Unit = {},
    onOpenNavigation: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    var inputText by remember { mutableStateOf("") }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showSummaryDialog by remember { mutableStateOf(false) }
    var showStatusDialog by remember { mutableStateOf(false) }
    var showMenuDropdown by remember { mutableStateOf(false) }
    var showAttachDropdown by remember { mutableStateOf(false) }
    var showAddDropdown by remember { mutableStateOf(false) }
    var expandedImageUri by remember { mutableStateOf<String?>(null) }
    var pendingEditImageUri by remember { mutableStateOf<String?>(null) }
    var pendingEditPrompt by remember { mutableStateOf("") }

    val unifiedStatus = remember(store.sessionId, isOffline, isTyping) {
        CelestraUltimateV2Helper.buildStatus(
            sessionId = store.sessionId,
            isOffline = isOffline,
            isThinking = isTyping
        )
    }

    val headerBg by animateColorAsState(
        targetValue = if (isDarkTheme) Color(0xFF140F26).copy(alpha = 0.80f) else Color.White.copy(alpha = 0.72f),
        animationSpec = tween(350),
        label = "header_bg"
    )
    val headerBorder = if (isDarkTheme) Color(0xFF2D2645) else Color.White.copy(alpha = 0.85f)
    val aiBubbleBg by animateColorAsState(
        targetValue = if (isDarkTheme) Color(0xFF1A162B).copy(alpha = 0.86f) else Color.White.copy(alpha = 0.78f),
        animationSpec = tween(350),
        label = "ai_bubble_bg"
    )
    val aiTextColor by animateColorAsState(
        targetValue = if (isDarkTheme) Color(0xFFF8FAFC) else Color(0xFF19202C),
        animationSpec = tween(350),
        label = "ai_text_color"
    )
    val brandTextColor = if (isDarkTheme) Color.White else Color(0xFF12151C)
    val iconMutedColor = if (isDarkTheme) Color(0xFFCBD5E1) else Color(0xFF4E5663)
    val pillBg = if (isDarkTheme) Color(0xFF1B1530).copy(alpha = 0.90f) else Color.White.copy(alpha = 0.86f)
    val pillBorder = if (isDarkTheme) Color(0xFF3D3360) else Color.White.copy(alpha = 0.95f)
    val dividerColor = if (isDarkTheme) Color(0xFF334155) else Color(0xFFCBD5E1)
    val inputHintColor = if (isDarkTheme) Color(0xFF94A3B8) else Color(0xFF7B8594)
    val statusTextColor = if (isDarkTheme) Color(0xFF94A3B8) else Color(0xFF627082)

    val displayName = remember(store.name, googleOrLocalName, isCreatorMode) {
        CelestraV6UnifiedHelper.effectiveUserName(store, googleOrLocalName, isCreatorMode)
    }
    val avatarInitial = remember(displayName) {
        displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "C"
    }
    val greetingLine = remember(displayName) {
        "${CelestraV6UnifiedHelper.hourPeriodGreeting()}, $displayName"
    }
    val askNameVisible = remember(showAskNamePrompt, store.name, googleOrLocalName, isCreatorMode) {
        showAskNamePrompt && CelestraV6UnifiedHelper.shouldShowAskNamePrompt(
            store = store,
            googleOrLocalName = googleOrLocalName,
            isCreatorMode = isCreatorMode
        )
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val caption = inputText.trim()
            inputText = ""
            onSendImage(uri, caption)
        }
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val question = inputText.trim()
            inputText = ""
            onSendDocument(uri, question)
        }
    }

    val audioPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onStartVoiceInput()
        } else {
            Toast.makeText(context, "Microphone permission needed for voice input.", Toast.LENGTH_SHORT).show()
        }
    }

    val wakePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onToggleWakeListening(true)
        } else {
            onToggleWakeListening(false)
            Toast.makeText(context, "Microphone permission needed for wake word \"CELESTRA\".", Toast.LENGTH_SHORT).show()
        }
    }

    val liveAudioPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onToggleLiveConversation()
        } else {
            Toast.makeText(context, "Microphone permission needed for live voice conversation.", Toast.LENGTH_SHORT).show()
        }
    }

    val triggerLiveWithPermission: () -> Unit = {
        if (isLiveConversationActive) {
            onToggleLiveConversation()
        } else {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                onToggleLiveConversation()
            } else {
                liveAudioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    LaunchedEffect(store.chats.size, isTyping, isListeningVoice) {
        val total = store.chats.size + if (isTyping || isListeningVoice) 1 else 0
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("celestra_one_screen")
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                // Atmospheric CelestraChat Gradient Backdrop (sky-blue + lavender radial glows)
                val baseColors = if (isDarkTheme) {
                    listOf(Color(0xFF0B0714), Color(0xFF120D24), Color(0xFF0F172A))
                } else {
                    listOf(Color(0xFFFFFFFF), Color(0xFFF9FBFF), Color(0xFFEAF4FF))
                }
                drawRect(brush = Brush.verticalGradient(colors = baseColors))

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            if (isDarkTheme) Color(0xFF1D4ED8).copy(alpha = 0.28f) else Color(0xFFA6DCFF).copy(alpha = 0.55f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.08f, size.height * 0.94f),
                        radius = size.maxDimension * 0.65f
                    ),
                    center = Offset(size.width * 0.08f, size.height * 0.94f),
                    radius = size.maxDimension * 0.65f
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            if (isDarkTheme) Color(0xFF7C3AED).copy(alpha = 0.28f) else Color(0xFFD8C1FF).copy(alpha = 0.52f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.94f, size.height * 0.94f),
                        radius = size.maxDimension * 0.65f
                    ),
                    center = Offset(size.width * 0.94f, size.height * 0.94f),
                    radius = size.maxDimension * 0.65f
                )
            }
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Glassmorphic Top Header (Matches CelestraChat: [☰] [CELESTRA AI ⌄] [Purple Avatar])
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(headerBg)
                .statusBarsPadding()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .padding(horizontal = 14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isStandaloneOverlay) {
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("v6_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = brandTextColor
                            )
                        }
                    }

                    Box {
                        IconButton(
                            onClick = { showMenuDropdown = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("v6_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Menu,
                                contentDescription = "Open CELESTRA menu",
                                tint = iconMutedColor,
                                modifier = Modifier.size(26.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = showMenuDropdown,
                            onDismissRequest = { showMenuDropdown = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("New Conversation") },
                                leadingIcon = { Icon(Icons.Default.Add, contentDescription = null) },
                                onClick = {
                                    showMenuDropdown = false
                                    onNewSession()
                                    Toast.makeText(context, "Started new unified session", Toast.LENGTH_SHORT).show()
                                }
                            )
                            if (store.chats.isNotEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("Clear Chat") },
                                    leadingIcon = { Icon(Icons.Default.DeleteSweep, contentDescription = null) },
                                    onClick = {
                                        showMenuDropdown = false
                                        showClearConfirm = true
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (wakeListeningEnabled) "Wake Word \"CELESTRA\": ON" else "Wake Word \"CELESTRA\": OFF"
                                    )
                                },
                                leadingIcon = { Icon(Icons.Default.RecordVoiceOver, contentDescription = null) },
                                onClick = {
                                    showMenuDropdown = false
                                    if (wakeListeningEnabled) {
                                        onToggleWakeListening(false)
                                    } else {
                                        val hasPerm = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (hasPerm) {
                                            onToggleWakeListening(true)
                                        } else {
                                            wakePermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (isDarkTheme) "Switch to Light Mode" else "Switch to Dark Mode") },
                                leadingIcon = { Icon(Icons.Default.Palette, contentDescription = null) },
                                onClick = {
                                    showMenuDropdown = false
                                    onToggleTheme()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("System & Cloud 2.0 Status") },
                                leadingIcon = { Icon(Icons.Default.KeyboardArrowDown, contentDescription = null) },
                                onClick = {
                                    showMenuDropdown = false
                                    showStatusDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("CELESTRA Live GPS Navigation") },
                                leadingIcon = { Icon(Icons.Default.Navigation, contentDescription = null) },
                                onClick = {
                                    showMenuDropdown = false
                                    onOpenNavigation()
                                },
                                modifier = Modifier.testTag("v6_menu_navigation_item")
                            )
                            DropdownMenuItem(
                                text = { Text("CELESTRA Settings") },
                                leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                                onClick = {
                                    showMenuDropdown = false
                                    onOpenVoiceSettings()
                                }
                            )
                        }
                    }
                }

                // Centered Brand Pill: CELESTRA AI ⌄
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .clickable { showStatusDialog = true }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("v6_brand_dropdown_button")
                ) {
                    Text(
                        text = "CELESTRA AI",
                        color = brandTextColor,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.4.sp
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = "System & Cloud Control status",
                        tint = iconMutedColor,
                        modifier = Modifier.size(18.dp)
                    )
                }

                // Right Circular Purple Profile Avatar (#9229D5 -> #5624A8) -> Opens Settings
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable { onOpenVoiceSettings() }
                        .testTag("settings_gear_button")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(42.dp)
                            .shadow(
                                elevation = 8.dp,
                                shape = CircleShape,
                                ambientColor = Color(0xFF7C3AED),
                                spotColor = Color(0xFF7C3AED)
                            )
                            .clip(CircleShape)
                            .background(
                                brush = Brush.linearGradient(
                                    colors = listOf(Color(0xFF9229D5), Color(0xFF5624A8))
                                )
                            )
                    ) {
                        Text(
                            text = avatarInitial,
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
            HorizontalDivider(thickness = 1.dp, color = headerBorder)
        }

        // Fail-Closed / Global Control 2.0 Shutdown Banner (always shown prominently when blocked)
        if (globalControlState.isFailClosedBlocked) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF7F1D1D).copy(alpha = if (isDarkTheme) 0.48f else 0.12f))
                    .border(1.dp, V4ErrorRed.copy(alpha = 0.72f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 9.dp)
                    .testTag("v6_global_shutdown_banner")
            ) {
                Text(
                    text = globalControlState.reason,
                    color = if (isDarkTheme) Color(0xFFFCA5A5) else Color(0xFF991B1B),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Minimal Translucent Status Strip (shown during active session, wake-word, saved summary, or active language badge)
        if (store.chats.isNotEmpty() || wakeListeningEnabled || isListeningVoice || store.conversationSummary.isNotBlank() || activeLanguageBadge.isNotBlank() || !speechLimitationNotice.isNullOrBlank()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                if (activeLanguageBadge.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(pillBg)
                            .border(1.dp, V3QuantumCyan.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                            .clickable { onOpenVoiceSettings() }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .testTag("v6_language_badge")
                    ) {
                        Text(
                            text = "🌍 $activeLanguageBadge",
                            color = if (isDarkTheme) V3QuantumCyan else Color(0xFF0369A1),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (!speechLimitationNotice.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(pillBg)
                            .border(1.dp, V5AmberGold.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
                            .clickable { onOpenVoiceSettings() }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .testTag("v6_speech_limitation_note")
                    ) {
                        Text(
                            text = speechLimitationNotice,
                            color = if (isDarkTheme) V5AmberGold else Color(0xFFB45309),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                if (wakeListeningEnabled || isListeningVoice) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(pillBg)
                            .border(1.dp, Color(0xFF22C55E).copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                            .clickable { onToggleWakeListening(false) }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .testTag("wake_word_bar")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF22C55E))
                        )
                        Text(
                            text = if (isListeningVoice) "Listening..." else "Wake \"CELESTRA\" ON",
                            color = if (isDarkTheme) Color(0xFF86EFAC) else Color(0xFF15803D),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (store.chats.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(pillBg)
                            .border(1.dp, pillBorder, RoundedCornerShape(16.dp))
                            .clickable { showStatusDialog = true }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .testTag("v6_task_route_chip")
                    ) {
                        Text(
                            text = "${activeTaskCategory.badgeEmoji} ${activeTaskCategory.label}",
                            color = if (isDarkTheme) Color(0xFFC4B5FD) else Color(0xFF5624A8),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (store.conversationSummary.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(pillBg)
                            .border(1.dp, V2MemLavender.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                            .clickable { showSummaryDialog = true }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .testTag("v6_long_memory_chip")
                    ) {
                        Text(
                            text = "🧠 Memory",
                            color = if (isDarkTheme) Color(0xFFE9D5FF) else Color(0xFF6B21A8),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Single Settings Voice Audio Controls (Pause / Resume / Stop) + Honest Error & Retry Banner
        if (!isLiveConversationActive && (voiceQueueState.isSpeaking || voiceQueueState.isPaused)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isDarkTheme) Color(0xFF141028).copy(alpha = 0.90f) else Color.White.copy(alpha = 0.88f))
                    .border(1.dp, V3QuantumCyan.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .testTag("v6_voice_playback_bar")
            ) {
                Icon(
                    imageVector = Icons.Default.RecordVoiceOver,
                    contentDescription = "CELESTRA Settings voice active",
                    tint = if (isDarkTheme) V3QuantumCyan else CelestraCyanDark,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (voiceQueueState.isPaused) {
                            "CELESTRA Voice • Paused"
                        } else {
                            "CELESTRA Voice • Speaking"
                        },
                        color = if (isDarkTheme) Color.White else Color(0xFF0F172A),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (voiceQueueState.pendingCount > 0) {
                        Text(
                            text = "${voiceQueueState.pendingCount} queued in sequence",
                            color = if (isDarkTheme) Color(0xFF94A3B8) else Color(0xFF475569),
                            fontSize = 10.sp
                        )
                    }
                }
                IconButton(
                    onClick = {
                        if (voiceQueueState.isPaused) onResumeSpeech() else onPauseSpeech()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("v6_voice_pause_resume_button")
                ) {
                    Icon(
                        imageVector = if (voiceQueueState.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                        contentDescription = if (voiceQueueState.isPaused) "Resume speech" else "Pause speech",
                        tint = if (isDarkTheme) V3QuantumCyan else CelestraCyanDark,
                        modifier = Modifier.size(22.dp)
                    )
                }
                IconButton(
                    onClick = onInterruptSpeech,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("v6_voice_stop_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Stop,
                        contentDescription = "Stop speech",
                        tint = V4ErrorRed,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        val voiceErrMsg = voiceQueueState.lastError
        if (voiceQueueState.canRetry && !voiceErrMsg.isNullOrBlank()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isDarkTheme) Color(0xFF28121A).copy(alpha = 0.92f) else Color(0xFFFEF2F2))
                    .border(1.dp, V4ErrorRed.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .testTag("v6_voice_error_banner")
            ) {
                Text(
                    text = voiceErrMsg,
                    color = if (isDarkTheme) Color(0xFFFCA5A5) else Color(0xFF991B1B),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = onRetrySpeech,
                    colors = ButtonDefaults.buttonColors(containerColor = CelestraCyanDark),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("v6_voice_retry_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Retry voice",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Retry",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                IconButton(
                    onClick = onDismissSpeechError,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("v6_voice_error_dismiss")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Dismiss voice error",
                        tint = if (isDarkTheme) Color(0xFFFCA5A5) else Color(0xFF991B1B),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // CELESTRA 3.0 Animated Live Voice HUD when active (or error recovery)
        if (isLiveConversationActive || (orbState == CelestraOrbState.ERROR && !liveVoiceError.isNullOrBlank())) {
            CelestraLiveVoiceHud(
                orbState = orbState,
                audioLevel = orbAudioLevel,
                activeEmotion = activeEmotionTone,
                activeLaughterStyle = activeLaughterStyle,
                voiceSettings = voiceSettingsState,
                liveUserTranscript = liveUserTranscript,
                liveAssistantTranscript = liveAssistantTranscript,
                liveVoiceError = liveVoiceError,
                isDarkTheme = isDarkTheme,
                onInterruptSpeech = onInterruptSpeech,
                onRetryLive = triggerLiveWithPermission,
                onEndConversation = onEndLiveConversation,
                onVolumeChange = onUpdateVoiceVolume,
                onPreviewLaugh = onPreviewNaturalLaughter,
                onShareCameraFrame = onShareLiveCameraFrame,
                onOpenVoiceSettings = onOpenVoiceSettings
            )
        }

        if (sharedMultimodalContext.isWorkflowRunning) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isDarkTheme) Color(0xFF1A162B) else Color(0xFFECFEFF))
                    .border(1.dp, V3QuantumCyan.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("v6_sync_progress_bar")
            ) {
                CircularProgressIndicator(
                    color = V3QuantumCyan,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = sharedMultimodalContext.activeProjectTitle.ifBlank { "Multimodal Sync Active" },
                        color = if (isDarkTheme) Color.White else Color(0xFF0F172A),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    val taskStatusSummary = if (sharedMultimodalContext.taskSnapshots.isEmpty()) {
                        "Preparing parallel modules..."
                    } else {
                        sharedMultimodalContext.taskSnapshots.joinToString(" • ") {
                            "${it.label}: ${it.status.label}"
                        }
                    }
                    Text(
                        text = taskStatusSummary,
                        color = if (isDarkTheme) V3QuantumCyan else Color(0xFF0369A1),
                        fontSize = 11.sp
                    )
                }
                TextButton(
                    onClick = onCancelSyncWorkflow,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("v6_sync_cancel_button")
                ) {
                    Text(
                        text = "Cancel",
                        color = V4ErrorRed,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Main Area: Empty state = CelestraChat Glassmorphic Star Hero; Active state = Glass Chat Bubbles + Floating Latency Overlay
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
        if (store.chats.isEmpty() && !isTyping && !isListeningVoice && !isLiveConversationActive) {
            CelestraGlassWelcomeHero(
                greetingLine = greetingLine,
                isDarkSurface = isDarkTheme,
                showAskNamePrompt = askNameVisible,
                onSaveName = onSaveLocalUserName,
                onDismissAskName = onDismissAskNamePrompt,
                onSignInWithGoogle = onSignInWithGoogle,
                isListening = isListeningVoice || wakeListeningEnabled,
                isThinking = isTyping,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
                    .testTag("chat_message_history"),
                contentPadding = PaddingValues(top = 56.dp, bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(
                    items = store.chats,
                    key = { idx, m -> "${idx}_${m.who}_${m.time}" }
                ) { _, msg ->
                    V6ChatBubble(
                        message = msg,
                        isDarkTheme = isDarkTheme,
                        aiBubbleBg = aiBubbleBg,
                        aiTextColor = aiTextColor,
                        onImageClick = { expandedImageUri = it },
                        onRegenerateMedia = { prompt ->
                            if (prompt.isNotBlank() && !isTyping) {
                                onSendMessage(prompt)
                            }
                        },
                        onSaveMedia = { uri, isVideo, title ->
                            onSaveMediaToGallery(uri, isVideo, title)
                            Toast.makeText(
                                context,
                                if (isVideo) "Saving MP4 to Movies/CELESTRA..." else "Saving High-Res image to Pictures/CELESTRA...",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        onEditImage = { uri ->
                            pendingEditImageUri = uri
                            pendingEditPrompt = ""
                        },
                        onAnimateImage = { uri ->
                            onAnimateImageInChat(uri, "smooth natural cinematic camera motion")
                        },
                        onRetryImage = { prompt ->
                            onRetryImageGeneration(msg.time, prompt)
                        },
                        onRetryVideo = { prompt ->
                            onRetryVideoGeneration(msg.time, prompt)
                        },
                        onOpenSyncedWorld = onOpenSyncedWorld
                    )
                }

                if (isTyping || isListeningVoice) {
                    item(key = "v6_typing") {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                            Column(
                                modifier = Modifier
                                    .widthIn(max = 315.dp)
                                    .shadow(
                                        elevation = 6.dp,
                                        shape = RoundedCornerShape(
                                            topStart = 20.dp,
                                            topEnd = 20.dp,
                                            bottomStart = 20.dp,
                                            bottomEnd = 5.dp
                                        ),
                                        ambientColor = Color(0xFF6E8CB4).copy(alpha = 0.25f),
                                        spotColor = Color(0xFF6E8CB4).copy(alpha = 0.25f)
                                    )
                                    .clip(
                                        RoundedCornerShape(
                                            topStart = 20.dp,
                                            topEnd = 20.dp,
                                            bottomStart = 20.dp,
                                            bottomEnd = 5.dp
                                        )
                                    )
                                    .background(aiBubbleBg)
                                    .border(
                                        1.dp,
                                        pillBorder,
                                        RoundedCornerShape(
                                            topStart = 20.dp,
                                            topEnd = 20.dp,
                                            bottomStart = 20.dp,
                                            bottomEnd = 5.dp
                                        )
                                    )
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "✦ CELESTRA AI",
                                    color = if (isDarkTheme) Color(0xFFC4B5FD) else Color(0xFF7851C9),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.6.sp
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(
                                        color = if (isListeningVoice) Color(0xFF22C55E) else Color(0xFF7851C9),
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                    Text(
                                        text = when {
                                            isListeningVoice -> "Listening for your voice..."
                                            mediaRenderLabel.isNotBlank() -> mediaRenderLabel
                                            else -> "Celestra is thinking..."
                                        },
                                        color = aiTextColor.copy(alpha = 0.85f),
                                        fontSize = 14.sp,
                                        fontStyle = FontStyle.Italic
                                    )
                                }
                                if (mediaRenderProgress != null && mediaRenderProgress in 0f..1f) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(20.dp))
                                            .background(if (isDarkTheme) Color(0xFF0B0714) else Color(0xFFE5E7EB))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(mediaRenderProgress.coerceIn(0.06f, 1f))
                                                .height(8.dp)
                                                .clip(RoundedCornerShape(20.dp))
                                                .background(
                                                    brush = Brush.horizontalGradient(
                                                        colors = listOf(
                                                            Color(0xFF0EA5E9),
                                                            Color(0xFF7C3AED),
                                                            Color(0xFFEC4899)
                                                        )
                                                    )
                                                )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        VoiceLatencyOverlayIndicator(
            latencyState = voiceLatencyState,
            isDarkTheme = isDarkTheme,
            onRefreshMetrics = onRefreshLatencyMetrics,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 8.dp, end = 12.dp)
                .zIndex(5f)
        )
        }

        // Bottom Floating Glassmorphic Composer (Matches CelestraChat: [+] | [Input] [Mic] | [Clip] | [Waveform] [Send])
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(top = 4.dp, bottom = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 68.dp)
                    .shadow(
                        elevation = 14.dp,
                        shape = RoundedCornerShape(48.dp),
                        ambientColor = Color(0xFF4291DC).copy(alpha = if (isDarkTheme) 0.22f else 0.28f),
                        spotColor = Color(0xFF4291DC).copy(alpha = if (isDarkTheme) 0.22f else 0.28f)
                    )
                    .clip(RoundedCornerShape(48.dp))
                    .background(pillBg)
                    .border(1.2.dp, pillBorder, RoundedCornerShape(48.dp))
                    .padding(start = 6.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)
            ) {
                // + Button (New Chat / Quick Actions)
                Box {
                    IconButton(
                        onClick = { showAddDropdown = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("v6_add_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "New session or attach",
                            tint = iconMutedColor,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = showAddDropdown,
                        onDismissRequest = { showAddDropdown = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("New Conversation") },
                            leadingIcon = { Icon(Icons.Default.Add, contentDescription = null) },
                            onClick = {
                                showAddDropdown = false
                                onNewSession()
                                Toast.makeText(context, "Started new unified session", Toast.LENGTH_SHORT).show()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Share Photo") },
                            leadingIcon = { Icon(Icons.Default.PhotoCamera, contentDescription = null) },
                            onClick = {
                                showAddDropdown = false
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Analyze Document (PDF / DOCX)") },
                            leadingIcon = { Icon(Icons.Default.Description, contentDescription = null) },
                            onClick = {
                                showAddDropdown = false
                                documentPickerLauncher.launch(
                                    arrayOf(
                                        "application/pdf",
                                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                        "text/plain",
                                        "text/markdown",
                                        "text/csv",
                                        "application/json"
                                    )
                                )
                            }
                        )
                        if (store.chats.isNotEmpty()) {
                            DropdownMenuItem(
                                text = { Text("Clear Chat") },
                                leadingIcon = { Icon(Icons.Default.DeleteSweep, contentDescription = null) },
                                onClick = {
                                    showAddDropdown = false
                                    showClearConfirm = true
                                }
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(30.dp)
                        .background(dividerColor)
                )

                // Text Input: "Ask Celestra anything..."
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (inputText.isEmpty()) {
                        Text(
                            text = "Ask Celestra anything...",
                            color = inputHintColor,
                            fontSize = 15.sp,
                            maxLines = 1
                        )
                    }
                    BasicTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        textStyle = TextStyle(color = aiTextColor, fontSize = 15.sp),
                        singleLine = true,
                        cursorBrush = SolidColor(Color(0xFF7851C9)),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                val trimmed = inputText.trim()
                                if (trimmed.isNotEmpty() && !isTyping) {
                                    inputText = ""
                                    onSendMessage(trimmed)
                                }
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("v6_chat_input")
                    )
                }

                // Microphone Voice Typing Button
                IconButton(
                    onClick = {
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (granted) {
                            onStartVoiceInput()
                        } else {
                            audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("v6_mic_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = "Voice input",
                        tint = if (isListeningVoice) Color(0xFF22C55E) else iconMutedColor,
                        modifier = Modifier.size(21.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(30.dp)
                        .background(dividerColor)
                )

                // Paperclip Attachment Button (Photo + Document picker menu)
                Box {
                    IconButton(
                        onClick = { showAttachDropdown = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("v6_attach_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AttachFile,
                            contentDescription = "Attach photo or document",
                            tint = iconMutedColor,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = showAttachDropdown,
                        onDismissRequest = { showAttachDropdown = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Share Photo") },
                            leadingIcon = { Icon(Icons.Default.PhotoCamera, contentDescription = null) },
                            modifier = Modifier.testTag("v6_photo_button"),
                            onClick = {
                                showAttachDropdown = false
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Analyze Document (PDF, DOCX, TXT)") },
                            leadingIcon = { Icon(Icons.Default.Description, contentDescription = null) },
                            modifier = Modifier.testTag("v6_doc_button"),
                            onClick = {
                                showAttachDropdown = false
                                documentPickerLauncher.launch(
                                    arrayOf(
                                        "application/pdf",
                                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                        "text/plain",
                                        "text/markdown",
                                        "text/csv",
                                        "application/json"
                                    )
                                )
                            }
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(30.dp)
                        .background(dividerColor)
                )

                Spacer(modifier = Modifier.width(6.dp))

                // Live Animated Waveform Button (#91D1FF idle, #A66AFF -> #62BAFF active pulsing)
                CelestraLiveWaveformButton(
                    isLiveActive = isLiveConversationActive,
                    audioLevel = orbAudioLevel,
                    isDarkTheme = isDarkTheme,
                    onClick = triggerLiveWithPermission,
                    modifier = Modifier.testTag("v6_live_wave_button")
                )

                // Conditional Send Button (matches .celestra-send #D8EAFF)
                if (inputText.isNotBlank()) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(
                                if (isDarkTheme) Color(0xFF4C1D95) else Color(0xFFD8EAFF)
                            )
                            .clickable(enabled = !isTyping) {
                                val trimmed = inputText.trim()
                                if (trimmed.isNotEmpty()) {
                                    inputText = ""
                                    onSendMessage(trimmed)
                                }
                            }
                            .testTag("v6_send_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send message",
                            tint = if (isDarkTheme) Color.White else Color(0xFF285A9A),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(7.dp))

            val liveStatusLabel = when {
                isListeningVoice || orbState == CelestraOrbState.LISTENING -> "Celestra is listening..."
                orbState == CelestraOrbState.SPEAKING -> "Celestra is speaking..."
                orbState == CelestraOrbState.LAUGHING -> "Celestra is laughing..."
                isLiveConversationActive -> "Live conversation active"
                isTyping || orbState == CelestraOrbState.THINKING -> "Celestra is thinking..."
                else -> "Ask away · One Intelligence"
            }

            Text(
                text = liveStatusLabel,
                color = statusTextColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )
        }
    }

    FestiveCelebrationOverlay(
        effectiveMode = festiveEffectiveMode,
        bannerDismissed = festiveBannerDismissed,
        isDarkTheme = isDarkTheme,
        onDismissBanner = onDismissFestiveBanner,
        onPlayChristmasChime = onPlayChristmasChime,
        onTriggerNewYearFireworks = onTriggerNewYearFireworks,
        modifier = Modifier.matchParentSize()
    )

    if (fireworksEnabled) {
        MiddleChatFireworksOverlay(
            fireworksSessionId = activeFireworksSessionId,
            modifier = Modifier.matchParentSize()
        )
    }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = aiBubbleBg,
            title = { Text("Clear Chat & Start Fresh?", color = aiTextColor, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "This clears your current conversation messages.",
                    color = if (isDarkTheme) Color(0xFFE5DFF5) else Color(0xFF4B5563),
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirm = false
                        onClearChat()
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Clear", color = V4ErrorRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearConfirm = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel", color = V2MemLavender)
                }
            }
        )
    }

    if (showStatusDialog) {
        AlertDialog(
            onDismissRequest = { showStatusDialog = false },
            containerColor = aiBubbleBg,
            title = {
                Text(
                    "✦ ${unifiedStatus.assistant} ${unifiedStatus.version}",
                    color = aiTextColor,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Status: ${unifiedStatus.status.uppercase()}  •  Architecture: ${unifiedStatus.architecture.uppercase()}",
                        color = V3QuantumCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Session: ${unifiedStatus.sessionId.take(12)}  •  Route: ${activeTaskCategory.label}",
                        color = inputHintColor,
                        fontSize = 11.sp
                    )
                    Text(
                        text = "Active Capabilities:\n• ${unifiedStatus.capabilities.joinToString("\n• ")}",
                        color = if (isDarkTheme) Color(0xFFE5DFF5) else Color(0xFF374151),
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                    Text(
                        text = "Media Engine 2.0: Text-to-Image • Image Edit • Text & Image-to-Video",
                        color = V3QuantumCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    HorizontalDivider(color = pillBorder, modifier = Modifier.padding(vertical = 4.dp))
                    Text(
                        text = "Global Control System 2.0: ${globalControlState.phase.name}",
                        color = if (globalControlState.isFailClosedBlocked) V4ErrorRed else Color(0xFF10B981),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${globalControlState.reason}\nEdge GPU: ${edgeTelemetry.shortGpuLabel} (${edgeTelemetry.performanceBadge})\nInstall ID: ${globalControlState.installationId.ifBlank { "local" }} • Synced installs: ${globalControlState.syncedInstallationCount}",
                        color = inputHintColor,
                        fontSize = 11.sp,
                        lineHeight = 16.sp
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onRefreshCloudControl,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Refresh Cloud", color = V3QuantumCyan, fontWeight = FontWeight.SemiBold)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showStatusDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Close", color = V3QuantumCyan, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showSummaryDialog && store.conversationSummary.isNotBlank()) {
        AlertDialog(
            onDismissRequest = { showSummaryDialog = false },
            containerColor = aiBubbleBg,
            title = {
                Text(
                    "🧠 Long-Term Conversation Summary",
                    color = aiTextColor,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            },
            text = {
                Text(
                    text = store.conversationSummary,
                    color = if (isDarkTheme) Color(0xFFE5DFF5) else Color(0xFF374151),
                    fontSize = 13.sp,
                    lineHeight = 20.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { showSummaryDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Close", color = V3QuantumCyan, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (!expandedImageUri.isNullOrBlank()) {
        val viewerUri = expandedImageUri!!
        FullScreenImageViewerDialog(
            proofImage = ProofImage(
                url = viewerUri,
                caption = "CELESTRA Image"
            ),
            onDismiss = { expandedImageUri = null },
            onSaveClick = {
                onSaveMediaToGallery(viewerUri, false, "celestra_image")
                Toast.makeText(context, "Saving image to Pictures/CELESTRA...", Toast.LENGTH_SHORT).show()
            }
        )
    }

    val editTargetUri = pendingEditImageUri
    if (!editTargetUri.isNullOrBlank()) {
        AlertDialog(
            onDismissRequest = { pendingEditImageUri = null },
            containerColor = aiBubbleBg,
            title = {
                Text(
                    "✨ Edit Image with CELESTRA",
                    color = aiTextColor,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Describe how to modify this photo (e.g. 'golden sunset sky', 'cyberpunk neon lights', 'remove background').",
                        color = if (isDarkTheme) Color(0xFFE5DFF5) else Color(0xFF4B5563),
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                    OutlinedTextField(
                        value = pendingEditPrompt,
                        onValueChange = {
                            if (it.length <= CelestraUltimateV2Helper.MAX_MEDIA_PROMPT_CHARS) {
                                pendingEditPrompt = it
                            }
                        },
                        label = { Text("Edit instruction") },
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("v6_edit_image_prompt_input")
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val cleaned = pendingEditPrompt.trim()
                        if (cleaned.isNotEmpty()) {
                            pendingEditImageUri = null
                            pendingEditPrompt = ""
                            onEditImageInChat(editTargetUri, cleaned)
                        }
                    },
                    enabled = pendingEditPrompt.trim().isNotEmpty() && !isTyping,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("v6_confirm_edit_image_button")
                ) {
                    Text("Apply Edit", color = V3QuantumCyan, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingEditImageUri = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel", color = V2MemLavender)
                }
            }
        )
    }
}

@Composable
private fun CelestraGlassWelcomeHero(
    greetingLine: String,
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
    val titleColor = if (isDarkSurface) Color.White else Color(0xFF12151C)
    val subtitleColor = if (isDarkSurface) Color(0xFFCBD5E1) else Color(0xFF5E6776)
    val accentColor = if (isDarkSurface) Color(0xFFC4B5FD) else Color(0xFF7851C9)

    val infiniteTransition = rememberInfiniteTransition(label = "glass_star_hero")
    val starPulse by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = if (isListening || isThinking) 1.12f else 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isListening || isThinking) 900 else 2200),
            repeatMode = RepeatMode.Reverse
        ),
        label = "star_pulse"
    )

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
            // Gradient 4-Point Sparkle Star (#FF4B9B -> #8438FF -> #00A9FF -> #21D99A)
            Canvas(
                modifier = Modifier
                    .size(96.dp)
                    .graphicsLayer {
                        scaleX = starPulse
                        scaleY = starPulse
                    }
                    .testTag("celestra_hero_star")
            ) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val r = size.minDimension * 0.42f
                val waist = r * 0.22f

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF9C78FF).copy(alpha = if (isDarkSurface) 0.42f else 0.36f),
                            Color(0xFF00A9FF).copy(alpha = 0.14f),
                            Color.Transparent
                        ),
                        center = Offset(cx, cy),
                        radius = size.minDimension * 0.56f
                    ),
                    radius = size.minDimension * 0.56f,
                    center = Offset(cx, cy)
                )

                val starPath = Path().apply {
                    moveTo(cx, cy - r)
                    quadraticTo(cx + waist, cy - waist, cx + r, cy)
                    quadraticTo(cx + waist, cy + waist, cx, cy + r)
                    quadraticTo(cx - waist, cy + waist, cx - r, cy)
                    quadraticTo(cx - waist, cy - waist, cx, cy - r)
                    close()
                }
                drawPath(
                    path = starPath,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFFFF4B9B),
                            Color(0xFF8438FF),
                            Color(0xFF00A9FF),
                            Color(0xFF21D99A)
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(size.width, size.height)
                    )
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "Ask away, Celestra!",
                color = titleColor,
                fontSize = 27.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("home_hero_brand")
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Your Quantum AI Assistant",
                color = subtitleColor,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("home_hero_subtitle")
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = greetingLine,
                color = accentColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("home_hero_greeting")
            )

            if (showAskNamePrompt) {
                Spacer(modifier = Modifier.height(20.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            if (isDarkSurface) Color(0xFF1A162B).copy(alpha = 0.88f)
                            else Color.White.copy(alpha = 0.84f)
                        )
                        .border(
                            width = 1.dp,
                            color = if (isDarkSurface) Color(0xFF3D3360) else Color.White,
                            shape = RoundedCornerShape(18.dp)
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
                            color = titleColor,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        IconButton(
                            onClick = onDismissAskName,
                            modifier = Modifier
                                .size(48.dp)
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
                                focusedContainerColor = if (isDarkSurface) Color(0xFF0B0714) else Color(0xFFF8FAFC),
                                unfocusedContainerColor = if (isDarkSurface) Color(0xFF0B0714) else Color(0xFFF8FAFC),
                                focusedTextColor = titleColor,
                                unfocusedTextColor = titleColor,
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
                        border = androidx.compose.foundation.BorderStroke(1.dp, CelestraCyan.copy(alpha = 0.55f)),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("home_google_signin_button")
                    ) {
                        Text(
                            text = "Or use my Google account name",
                            color = CelestraCyanDark,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CelestraLiveWaveformButton(
    isLiveActive: Boolean,
    audioLevel: Float,
    isDarkTheme: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "celestra_live_waveform")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 6.2831855f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isLiveActive) 1050 else 2200),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = if (isLiveActive) 1.07f else 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850),
            repeatMode = RepeatMode.Reverse
        ),
        label = "live_pulse"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(56.dp)
            .graphicsLayer {
                scaleX = pulseScale
                scaleY = pulseScale
            }
            .then(
                if (isLiveActive) {
                    Modifier.shadow(
                        elevation = 10.dp,
                        shape = CircleShape,
                        ambientColor = Color(0xFF8E79FF),
                        spotColor = Color(0xFF8E79FF)
                    )
                } else {
                    Modifier
                }
            )
            .clip(CircleShape)
            .background(
                brush = if (isLiveActive) {
                    Brush.linearGradient(listOf(Color(0xFFA66AFF), Color(0xFF62BAFF)))
                } else if (isDarkTheme) {
                    Brush.linearGradient(listOf(Color(0xFF2563EB), Color(0xFF1D4ED8)))
                } else {
                    Brush.linearGradient(listOf(Color(0xFF91D1FF), Color(0xFF91D1FF)))
                }
            )
            .then(
                if (isLiveActive) {
                    Modifier.border(3.dp, Color(0xFF9CCAFF).copy(alpha = 0.65f), CircleShape)
                } else {
                    Modifier
                }
            )
            .clickable { onClick() }
    ) {
        Canvas(modifier = Modifier.size(30.dp)) {
            val barCount = 6
            val barWidth = 2.6.dp.toPx()
            val gap = (size.width - barCount * barWidth) / (barCount - 1)
            val centerY = size.height / 2f
            val baseHeights = listOf(0.28f, 0.56f, 0.36f, 0.78f, 0.50f, 0.32f)
            val barColor = if (isLiveActive || isDarkTheme) Color.White else Color(0xFF0A2444)

            for (i in 0 until barCount) {
                val waveFactor = if (isLiveActive) {
                    val dynamicBoost = (audioLevel * 0.45f).coerceIn(0f, 0.4f)
                    val osc = (sin((phase + i * 0.9f).toDouble()).toFloat() + 1f) * 0.5f
                    (baseHeights[i] * 0.65f + osc * 0.35f + dynamicBoost).coerceIn(0.22f, 0.96f)
                } else {
                    baseHeights[i]
                }
                val barHeight = size.height * waveFactor
                val left = i * (barWidth + gap)
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(left, centerY - barHeight / 2f),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                )
            }
        }
    }
}

@Composable
private fun V6ChatBubble(
    message: V6BubbleMessage,
    isDarkTheme: Boolean,
    aiBubbleBg: Color,
    aiTextColor: Color,
    onImageClick: (String) -> Unit,
    onRegenerateMedia: (String) -> Unit = {},
    onSaveMedia: (uri: String, isVideo: Boolean, title: String) -> Unit = { _, _, _ -> },
    onEditImage: (String) -> Unit = {},
    onAnimateImage: (String) -> Unit = {},
    onRetryImage: (String) -> Unit = {},
    onRetryVideo: (String) -> Unit = {},
    onOpenSyncedWorld: (V3WorldType) -> Unit = {}
) {
    val context = LocalContext.current
    val isMe = message.who == "me"
    val bubbleTextColor = if (isMe) {
        if (isDarkTheme) Color.White else Color(0xFF18202F)
    } else {
        aiTextColor
    }
    val cardBg = if (isDarkTheme) Color(0xFF0B0714) else Color.White
    val cardBorder = if (isDarkTheme) Color(0xFF333333) else Color(0xFFE5E7EB)
    val cardBodyColor = if (isDarkTheme) Color(0xFF94A3B8) else Color(0xFF4B5563)

    val parsedImageContent = remember(message.text) {
        CelestraImageOutputProcessor.parseAssistantImagePayload(message.text)
    }
    val displayText = remember(message.text, parsedImageContent.cleanText) {
        CelestraV6UnifiedHelper.sanitizeBubbleTextNoLinks(parsedImageContent.cleanText)
    }
    val resolvedImageSource = remember(message.imageUri, parsedImageContent.imageSource) {
        message.imageUri.ifBlank { parsedImageContent.imageSource.orEmpty() }
    }
    val isImageInProgress = message.imageGenState == CelestraImageOutputProcessor.STATE_PREPARING ||
        message.imageGenState == CelestraImageOutputProcessor.STATE_GENERATING
    val isImageFailed = message.imageGenState == CelestraImageOutputProcessor.STATE_FAILED

    val bubbleShape = RoundedCornerShape(
        topStart = if (isMe) 23.dp else 20.dp,
        topEnd = if (isMe) 23.dp else 20.dp,
        bottomStart = if (isMe) 23.dp else 20.dp,
        bottomEnd = if (isMe) 6.dp else 5.dp
    )

    val bubbleModifier = Modifier
        .widthIn(max = 335.dp)
        .then(
            if (!isMe) {
                Modifier.shadow(
                    elevation = 5.dp,
                    shape = bubbleShape,
                    ambientColor = Color(0xFF6E8CB4).copy(alpha = 0.22f),
                    spotColor = Color(0xFF6E8CB4).copy(alpha = 0.22f)
                )
            } else {
                Modifier
            }
        )
        .clip(bubbleShape)
        .then(
            if (isMe) {
                Modifier.background(
                    if (isDarkTheme) Color(0xFF3730A3).copy(alpha = 0.88f)
                    else Color(0xFFD2E2FF).copy(alpha = 0.82f)
                )
            } else {
                Modifier
                    .background(aiBubbleBg)
                    .border(
                        width = 1.dp,
                        color = if (isDarkTheme) Color(0xFF332D4D) else Color.White.copy(alpha = 0.92f),
                        shape = bubbleShape
                    )
            }
        )
        .padding(horizontal = 16.dp, vertical = 12.dp)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = bubbleModifier,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!isMe) {
                Text(
                    text = "✦ CELESTRA AI",
                    color = if (isDarkTheme) Color(0xFFC4B5FD) else Color(0xFF7851C9),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                )
            }

            if (displayText.isNotBlank() && !(message.cardKind == CelestraV6UnifiedHelper.CARD_IMAGE && (isImageInProgress || isImageFailed))) {
                Text(
                    text = displayText,
                    color = bubbleTextColor,
                    fontSize = 15.sp,
                    lineHeight = 23.sp
                )
            }

            when {
                message.imageGenState == CelestraImageOutputProcessor.STATE_PREPARING ||
                message.imageGenState == CelestraImageOutputProcessor.STATE_GENERATING -> {
                    val isPreparing = message.imageGenState == CelestraImageOutputProcessor.STATE_PREPARING
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(cardBg)
                            .border(1.dp, V3QuantumCyan.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                            .padding(14.dp)
                            .testTag(if (isPreparing) "v6_image_state_preparing" else "v6_image_state_generating"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                color = V3QuantumCyan,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = if (isPreparing) "Preparing image..." else "Generating image...",
                                color = if (isDarkTheme) V3QuantumCyan else Color(0xFF7C3AED),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (message.cardBody.isNotBlank()) {
                            Text(
                                text = message.cardBody,
                                color = cardBodyColor,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )
                        }
                    }
                }

                isImageFailed -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(cardBg)
                            .border(1.2.dp, V4ErrorRed.copy(alpha = 0.72f), RoundedCornerShape(14.dp))
                            .padding(14.dp)
                            .testTag("v6_image_state_failed"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Image generation failed",
                            color = V4ErrorRed,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = message.imageErrorMessage.ifBlank {
                                "Could not generate an image right now. Please tap Retry to try again."
                            },
                            color = cardBodyColor,
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        )
                        Button(
                            onClick = {
                                onRetryImage(message.mediaPrompt.ifBlank { message.cardBody })
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CelestraCyanDark),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("v6_retry_image_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Retry image generation",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Retry generation",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                resolvedImageSource.isNotBlank() -> {
                    V6ChatImageView(
                        imageSource = resolvedImageSource,
                        contentDescription = message.mediaPrompt.ifBlank { "Generated image in chat" },
                        isDarkTheme = isDarkTheme,
                        onImageClick = onImageClick,
                        onRetryClick = if (message.cardKind == CelestraV6UnifiedHelper.CARD_IMAGE) {
                            { onRetryImage(message.mediaPrompt.ifBlank { message.cardBody }) }
                        } else null
                    )
                    if (message.cardKind != CelestraV6UnifiedHelper.CARD_IMAGE) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            TextButton(
                                onClick = { onEditImage(resolvedImageSource) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(
                                    "✨ Edit",
                                    color = if (isMe) Color.White else V3QuantumCyan,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            TextButton(
                                onClick = { onAnimateImage(resolvedImageSource) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(
                                    "🎬 Animate",
                                    color = if (isMe) Color.White else V5AmberGold,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // Inline Rich Cards rendered right inside the Chat Bubble (no switch/buttons!)
            when (message.cardKind) {
                CelestraV6UnifiedHelper.CARD_CODE -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF111111))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (message.cardTitle.isNotBlank()) {
                            Text(
                                text = message.cardTitle,
                                color = V3QuantumCyan,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = message.cardBody,
                            color = V4CodeGreen,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                    }
                }

                CelestraV6UnifiedHelper.CARD_WORLD_3D -> {
                    val inlineStore = remember(message.worldType) {
                        V3QuantumStore(
                            currentWorld = message.worldType.ifBlank { "city" },
                            movieOn = true,
                            isNight = true,
                            particleCount = 16
                        )
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(V2Bg)
                            .border(1.dp, V3QuantumCyan, RoundedCornerShape(14.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = message.cardTitle.ifBlank { "🎬 3D WORLD GENERATED" },
                            color = V3QuantumCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        CelestraV3QuantumViewport(
                            store = inlineStore,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(195.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                        if (message.cardBody.isNotBlank()) {
                            Text(
                                text = message.cardBody,
                                color = Color(0xFFE2E8F0),
                                fontSize = 12.sp,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }

                CelestraV6UnifiedHelper.CARD_SYNC_PROJECT -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(cardBg)
                            .border(1.4.dp, V3QuantumCyan.copy(alpha = 0.72f), RoundedCornerShape(14.dp))
                            .padding(10.dp)
                            .testTag("v6_sync_project_card"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (message.cardTitle.isNotBlank()) {
                            Text(
                                text = message.cardTitle,
                                color = if (isDarkTheme) V3QuantumCyan else Color(0xFF0284C7),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (message.syncTaskBadges.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                message.syncTaskBadges.forEach { badge ->
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (isDarkTheme) Color(0xFF1E1B2E) else Color(0xFFE0F2FE))
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = badge,
                                            color = if (isDarkTheme) Color(0xFFE2E8F0) else Color(0xFF0369A1),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                        if (message.cardBody.isNotBlank()) {
                            Text(
                                text = message.cardBody,
                                color = cardBodyColor,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )
                        }
                        if (message.syncCodeSnippet.isNotBlank()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF111111))
                                    .padding(8.dp)
                            ) {
                                Text(
                                    text = message.syncCodeSnippet,
                                    color = V4CodeGreen,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp
                                )
                            }
                        }
                        if (message.worldType.isNotBlank()) {
                            val syncedWorld = V3WorldType.fromId(message.worldType)
                            Button(
                                onClick = { onOpenSyncedWorld(syncedWorld) },
                                colors = ButtonDefaults.buttonColors(containerColor = CelestraCyanDark),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("v6_sync_open_world_button")
                            ) {
                                Text(
                                    text = "🌍 Open 3D ${syncedWorld.chipLabel}",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                CelestraV6UnifiedHelper.CARD_VIDEO -> {
                    val hasDirectorDetails = message.directorScript.isNotBlank() || message.directorReport.isNotBlank()
                    val hasPlayableMedia = message.videoUri.isNotBlank() || message.videoFrames.isNotEmpty()
                    val isVideoFailed = message.videoGenState == CelestraImageOutputProcessor.STATE_FAILED ||
                        (!hasPlayableMedia && message.videoErrorMessage.isNotBlank())
                    var showDirectorDetails by remember(message.time) { mutableStateOf(!hasPlayableMedia && !isVideoFailed) }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(cardBg)
                            .border(
                                1.dp,
                                if (isVideoFailed) V4ErrorRed.copy(alpha = 0.72f) else cardBorder,
                                RoundedCornerShape(14.dp)
                            )
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (message.cardTitle.isNotBlank()) {
                            Text(
                                text = message.cardTitle,
                                color = when {
                                    isVideoFailed -> V4ErrorRed
                                    isDarkTheme -> V5AmberGold
                                    else -> Color(0xFFB45309)
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (hasPlayableMedia) {
                            CelestraInlineVideoPlayer(
                                videoUrl = message.videoUri.takeIf { it.isNotBlank() },
                                frameUris = message.videoFrames,
                                durationSeconds = message.videoDurationSec.coerceAtLeast(4),
                                styleLabel = message.cardTitle,
                                promptText = message.mediaPrompt.ifBlank { message.cardBody },
                                onSaveVideoClick = message.videoUri.takeIf { it.isNotBlank() }?.let { uri ->
                                    { savedUri -> onSaveMedia(savedUri, true, message.mediaPrompt.ifBlank { "celestra_mp4" }) }
                                },
                                onRegenerateClick = {
                                    onRegenerateMedia("Generate MP4 video of ${message.mediaPrompt.ifBlank { message.cardBody }}")
                                }
                            )
                        } else if (isVideoFailed) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isDarkTheme) Color(0xFF1F0C14) else Color(0xFFFEF2F2))
                                    .border(1.dp, V4ErrorRed.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                                    .padding(12.dp)
                                    .testTag("v6_video_state_failed"),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Video generation failed",
                                    color = V4ErrorRed,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = message.videoErrorMessage.ifBlank {
                                        "Could not render the MP4 video right now. Please tap Retry."
                                    },
                                    color = cardBodyColor,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp
                                )
                                Button(
                                    onClick = {
                                        onRetryVideo(message.mediaPrompt.ifBlank { message.cardBody })
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = CelestraCyanDark),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("v6_retry_video_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = "Retry video generation",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Retry Video",
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        if (hasDirectorDetails) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isDarkTheme) Color(0xFF1A162B) else Color(0xFFF3F4F6))
                                    .clickable { showDirectorDetails = !showDirectorDetails }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                    .testTag("v6_veo_director_toggle"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "🎬 Veo 3 Script & Self-Analysis (${message.directorScore.coerceIn(8, 10)}/10)",
                                    color = if (isDarkTheme) V3QuantumCyan else Color(0xFF0284C7),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = if (showDirectorDetails) "Hide ▲" else "View ▼",
                                    color = if (isDarkTheme) V5AmberGold else Color(0xFFB45309),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }

                            if (showDirectorDetails) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isDarkTheme) Color(0xFF100C1D) else Color(0xFFF9FAFB))
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (message.directorScript.isNotBlank()) {
                                        Text(
                                            text = message.directorScript,
                                            color = if (isDarkTheme) Color(0xFFE2E8F0) else Color(0xFF1F2937),
                                            fontSize = 11.sp,
                                            lineHeight = 16.sp
                                        )
                                    }
                                    if (message.directorReport.isNotBlank()) {
                                        HorizontalDivider(color = cardBorder)
                                        Text(
                                            text = message.directorReport,
                                            color = if (isDarkTheme) V4CodeGreen else Color(0xFF065F46),
                                            fontSize = 11.sp,
                                            lineHeight = 16.sp
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    "✨ More Cinematic" to "Make it more cinematic",
                                    "😂 More Funny" to "Make it more funny",
                                    "⏱️ Longer" to "Make it longer",
                                    "⏭️ Next Part" to "Generate next part"
                                ).forEach { (chipLabel, cmd) ->
                                    Box(
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(if (isDarkTheme) Color(0xFF1E1B2E) else Color(0xFFEFF6FF))
                                            .border(
                                                1.dp,
                                                if (isDarkTheme) V3QuantumCyan.copy(alpha = 0.4f) else Color(0xFF93C5FD),
                                                RoundedCornerShape(16.dp)
                                            )
                                            .clickable { onRegenerateMedia(cmd) }
                                            .padding(horizontal = 10.dp, vertical = 12.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = chipLabel,
                                            color = if (isDarkTheme) Color.White else Color(0xFF1D4ED8),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                CelestraV6UnifiedHelper.CARD_IMAGE -> {
                    if (resolvedImageSource.isNotBlank() && !isImageInProgress && !isImageFailed) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(cardBg)
                                .border(1.dp, cardBorder, RoundedCornerShape(14.dp))
                                .padding(10.dp)
                                .testTag("v6_image_state_success"),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (message.cardTitle.isNotBlank()) {
                                Text(
                                    text = message.cardTitle,
                                    color = if (isDarkTheme) V3QuantumCyan else Color(0xFF7C3AED),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (message.cardBody.isNotBlank()) {
                                Text(
                                    text = message.cardBody,
                                    color = cardBodyColor,
                                    fontSize = 12.sp
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                TextButton(
                                    onClick = { onSaveMedia(resolvedImageSource, false, message.mediaPrompt.ifBlank { "celestra_hd" }) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("v6_image_save_button")
                                ) {
                                    Text("💾 Save", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                TextButton(
                                    onClick = { onEditImage(resolvedImageSource) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("v6_image_edit_button")
                                ) {
                                    Text("✨ Edit", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                TextButton(
                                    onClick = { onAnimateImage(resolvedImageSource) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("v6_image_animate_button")
                                ) {
                                    Text("🎬 Animate", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                CelestraV6UnifiedHelper.CARD_SUPER_REASONING -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF140E24))
                            .border(1.5.dp, Color(0xFFF59E0B), RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (message.cardTitle.isNotBlank()) {
                            Text(
                                text = message.cardTitle,
                                color = Color(0xFFFDE047),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                        if (message.cardBody.isNotBlank()) {
                            Text(
                                text = message.cardBody,
                                color = Color(0xFFDCFCE7),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }

                CelestraV6UnifiedHelper.CARD_SELF_AWARE -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFF1E1B4B), Color(0xFF312E81), Color(0xFF4C1D95))
                                )
                            )
                            .border(1.5.dp, Color(0xFFFDE047), RoundedCornerShape(14.dp))
                            .padding(12.dp)
                            .testTag("v6_chat_self_aware_card"),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (message.cardTitle.isNotBlank()) {
                            Text(
                                text = message.cardTitle,
                                color = Color(0xFFFDE047),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                        if (message.cardBody.isNotBlank()) {
                            Text(
                                text = message.cardBody,
                                color = Color(0xFFE0F2FE),
                                fontSize = 11.sp,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }

                CelestraV6UnifiedHelper.CARD_CYBER_DEFENCE,
                CelestraV6UnifiedHelper.CARD_ECOSYSTEM,
                CelestraV6UnifiedHelper.CARD_LIVE,
                CelestraV6UnifiedHelper.CARD_MEMORY,
                CelestraV6UnifiedHelper.CARD_ASK_NAME -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(cardBg)
                            .border(
                                1.2.dp,
                                when (message.cardKind) {
                                    CelestraV6UnifiedHelper.CARD_CYBER_DEFENCE -> Color(0xFF10B981)
                                    CelestraV6UnifiedHelper.CARD_ECOSYSTEM -> V3QuantumCyan
                                    else -> cardBorder
                                },
                                RoundedCornerShape(14.dp)
                            )
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (message.cardTitle.isNotBlank()) {
                            Text(
                                text = message.cardTitle,
                                color = when (message.cardKind) {
                                    CelestraV6UnifiedHelper.CARD_CYBER_DEFENCE -> Color(0xFF059669)
                                    CelestraV6UnifiedHelper.CARD_ECOSYSTEM -> if (isDarkTheme) V3QuantumCyan else Color(0xFF0284C7)
                                    else -> if (isDarkTheme) V3QuantumCyan else Color(0xFF0284C7)
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (message.cardBody.isNotBlank()) {
                            Text(
                                text = message.cardBody,
                                color = cardBodyColor,
                                fontSize = 13.sp,
                                lineHeight = 18.sp
                            )
                        }
                    }
                }
            }

            if (!isMe) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(
                                brush = Brush.sweepGradient(
                                    colors = listOf(
                                        Color(0xFF0EA5E9),
                                        Color(0xFF7C3AED),
                                        Color(0xFFEC4899),
                                        Color(0xFFF59E0B),
                                        Color(0xFF0EA5E9)
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "C",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                    Text(
                        text = "CELESTRA • ONE",
                        color = aiTextColor.copy(alpha = 0.50f),
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun V6ChatImageView(
    imageSource: String,
    contentDescription: String,
    isDarkTheme: Boolean,
    onImageClick: (String) -> Unit,
    onRetryClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val decodedBase64Bitmap = remember(imageSource) {
        val decoded = CelestraImageOutputProcessor.decodeBase64Image(imageSource) ?: return@remember null
        BitmapFactory.decodeByteArray(decoded.bytes, 0, decoded.bytes.size)?.asImageBitmap()
    }

    if (decodedBase64Bitmap != null) {
        Image(
            bitmap = decodedBase64Bitmap,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 140.dp, max = 380.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable { onImageClick(imageSource) }
                .testTag("v6_chat_rendered_image")
        )
    } else {
        SubcomposeAsyncImage(
            model = ImageRequest.Builder(context)
                .data(imageSource)
                .crossfade(true)
                .build(),
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 140.dp, max = 380.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable { onImageClick(imageSource) }
                .testTag("v6_chat_rendered_image"),
            loading = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isDarkTheme) Color(0xFF141024) else Color(0xFFF3F4F6)),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = V3QuantumCyan,
                        modifier = Modifier.size(28.dp)
                    )
                }
            },
            error = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isDarkTheme) Color(0xFF141024) else Color(0xFFFEF2F2))
                        .border(1.dp, V4ErrorRed.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                        .padding(14.dp)
                        .testTag("v6_image_load_error"),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Image couldn't load cleanly.",
                        color = V4ErrorRed,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (onRetryClick != null) {
                        Button(
                            onClick = onRetryClick,
                            colors = ButtonDefaults.buttonColors(containerColor = CelestraCyanDark),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("v6_retry_image_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Retry",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Retry", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        )
    }
}
