package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.domain.ChatMessage
import com.example.domain.ProofImage
import com.example.domain.Sender
import com.example.domain.StudioTab
import com.example.service.CelestraNavigationService
import com.example.service.CelestraVoiceInteractionSession
import com.example.service.CelestraWakeService
import com.example.ui.CelestraThemeLook
import com.example.ui.CelestraViewModel
import com.example.ui.components.BubbleFireworksOverlay
import com.example.ui.components.CelestraCrossLogo
import com.example.ui.components.CelestraHomeHero
import com.example.ui.components.CelestraHomeIconButton
import com.example.ui.components.CelestraInlineVideoPlayer
import com.example.ui.components.CelestraSettingsDialog
import com.example.ui.components.CelestraSpinningGlobeIndicator
import com.example.ui.components.CelestraV2WorkspaceScreen
import com.example.ui.components.CelestraV3QuantumScreen
import com.example.ui.components.CelestraV4DevScreen
import com.example.ui.components.CelestraV5HumanScreen
import com.example.ui.components.CelestraV6UnifiedScreen
import com.example.ui.components.CreativeStudioScreen
import com.example.ui.components.CybersecurityResourcesDialog
import com.example.ui.components.FullScreenImageViewerDialog
import com.example.ui.components.GeneratedImageDisplay
import com.example.ui.components.Iphone17AssistantScreen
import com.example.ui.components.MetaAiComposerBar
import com.example.ui.components.MiddleChatFireworksOverlay
import com.example.ui.components.ProofPicturesDisplay
import com.example.ui.theme.CelestraBg
import com.example.ui.theme.CelestraBgBottom
import com.example.ui.theme.CelestraBgTop
import com.example.ui.theme.CelestraBorder
import com.example.ui.theme.CelestraBorderActive
import com.example.ui.theme.CelestraCyan
import com.example.ui.theme.CelestraCyanDark
import com.example.ui.theme.CelestraEmerald
import com.example.ui.theme.CelestraEmeraldDark
import com.example.ui.theme.CelestraRose
import com.example.ui.theme.CelestraSurface
import com.example.ui.theme.CelestraSurfaceVariant
import com.example.ui.theme.CelestraTextMuted
import com.example.ui.theme.CelestraTextPrimary
import com.example.ui.theme.CelestraTextSecondary
import com.example.ui.theme.CelestraTheme
import com.example.util.CelestraImageOutputProcessor
import com.example.util.DeviceAppLauncher
import com.example.util.configureAppCheck
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: CelestraViewModel by viewModels()

    companion object {
        const val CRASH_PREFS = "celestra_crash_dump"
        const val KEY_LAST_ERROR = "last_error"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Global uncaught exception handler prevents sudden crashes and logs exact diagnostics
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            val sw = java.io.StringWriter()
            val pw = java.io.PrintWriter(sw)
            throwable.printStackTrace(pw)
            val stack = sw.toString()
            android.util.Log.e("CelestraCrash", "Uncaught exception in ${thread.name}: $stack")
            try {
                getSharedPreferences(CRASH_PREFS, android.content.Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_LAST_ERROR, "Uncaught Exception in ${thread.name}: ${throwable.localizedMessage ?: throwable.javaClass.simpleName}\n\n$stack")
                    .commit()
            } catch (_: Throwable) {}
            previousHandler?.uncaughtException(thread, throwable)
        }

        try {
            configureAppCheck(this, intent)
        } catch (e: Throwable) {
            android.util.Log.e("MainActivity", "AppCheck configuration caught: ${e.message}")
        }
        enableEdgeToEdge()
        handleAssistantLaunchIntent(intent)
        setContent {
            CelestraTheme {
                CelestraErrorBoundary(
                    onReset = {
                        try {
                            getSharedPreferences(CRASH_PREFS, android.content.Context.MODE_PRIVATE)
                                .edit()
                                .remove(KEY_LAST_ERROR)
                                .apply()
                        } catch (_: Throwable) {}
                        viewModel.refreshDeviceEnvironment()
                    }
                ) {
                    CelestraMainChatApp(viewModel = viewModel)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAssistantLaunchIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshDeviceEnvironment()
    }

    private fun handleAssistantLaunchIntent(incomingIntent: Intent?) {
        val action = incomingIntent?.action
        val isWakeTrigger = incomingIntent?.getBooleanExtra(CelestraWakeService.EXTRA_WAKE_TRIGGER, false) == true ||
            action == "android.intent.action.VOICE_COMMAND"
        val isSystemAssist = action == Intent.ACTION_ASSIST ||
            action == Intent.ACTION_SEARCH_LONG_PRESS ||
            incomingIntent?.getBooleanExtra(CelestraVoiceInteractionSession.EXTRA_ASSISTANT_OVERLAY, false) == true
        if (isSystemAssist && !isWakeTrigger) {
            viewModel.setIphone17DisplayMode(enabled = true, persist = false)
        }
        if (isWakeTrigger) {
            val inlineCmd = incomingIntent?.getStringExtra(CelestraWakeService.EXTRA_WAKE_COMMAND)
            viewModel.triggerPendingWakeVoice(inlineCmd)
        }
        if (incomingIntent?.getBooleanExtra(CelestraNavigationService.EXTRA_OPEN_NAV_DASHBOARD, false) == true) {
            viewModel.openNavigationDashboard()
        }
        viewModel.refreshDeviceEnvironment()
    }
}

@Composable
fun CelestraErrorBoundary(
    onReset: () -> Unit,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val crashPrefs = remember {
        context.getSharedPreferences(MainActivity.CRASH_PREFS, android.content.Context.MODE_PRIVATE)
    }
    var persistedCrash by remember {
        mutableStateOf(crashPrefs.getString(MainActivity.KEY_LAST_ERROR, null))
    }
    var runtimeError by remember { mutableStateOf<Throwable?>(null) }

    if (runtimeError != null) {
        val err = runtimeError!!
        val stackTrace = remember(err) {
            val sw = java.io.StringWriter()
            err.printStackTrace(java.io.PrintWriter(sw))
            sw.toString()
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(CelestraBg)
                .statusBarsPadding()
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(CelestraSurface)
                    .border(BorderStroke(1.dp, CelestraRose), RoundedCornerShape(16.dp))
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.BrokenImage,
                    contentDescription = "Error Boundary",
                    tint = CelestraRose,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "CELESTRA Error Boundary",
                    color = CelestraTextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = err.localizedMessage ?: err.javaClass.simpleName,
                    color = CelestraRose,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 240.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(CelestraBg)
                        .padding(10.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = stackTrace,
                        color = CelestraTextSecondary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = {
                        runtimeError = null
                        onReset()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CelestraCyanDark),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("error_boundary_reload_button")
                ) {
                    Text("Reload CELESTRA App", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    } else {
        Column(modifier = Modifier.fillMaxSize()) {
            if (!persistedCrash.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CelestraSurfaceVariant)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.BrokenImage,
                            contentDescription = null,
                            tint = CelestraRose,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Recovered from prior halt: ${persistedCrash!!.lineSequence().firstOrNull().orEmpty().take(80)}",
                            color = CelestraTextSecondary,
                            fontSize = 11.sp,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        TextButton(
                            onClick = {
                                crashPrefs.edit().remove(MainActivity.KEY_LAST_ERROR).apply()
                                persistedCrash = null
                            }
                        ) {
                            Text("Dismiss", color = CelestraCyan, fontSize = 11.sp)
                        }
                    }
                }
            }
            Box(modifier = Modifier.weight(1f)) {
                content()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CelestraMainChatApp(
    viewModel: CelestraViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val speechOutputEnabled by viewModel.speechOutputEnabled.collectAsStateWithLifecycle()
    val isGeneratingResponse by viewModel.isGeneratingResponse.collectAsStateWithLifecycle()
    val loadingStep by viewModel.loadingStep.collectAsStateWithLifecycle()

    val chatMessages by viewModel.chatMessages.collectAsStateWithLifecycle()
    val currentInput by viewModel.currentInput.collectAsStateWithLifecycle()
    val liveTypingDraft by viewModel.liveTypingDraft.collectAsStateWithLifecycle()

    val isCameraOpen by viewModel.isCameraOpen.collectAsStateWithLifecycle()
    val isListening by viewModel.voiceManager.isListening.collectAsStateWithLifecycle()
    val voiceRmsLevel by viewModel.voiceManager.voiceRmsLevel.collectAsStateWithLifecycle()

    val themeLook by viewModel.themeLook.collectAsStateWithLifecycle()
    val defaultAppEnabled by viewModel.defaultAppEnabled.collectAsStateWithLifecycle()
    val isDefaultAssistant by viewModel.isDefaultAssistant.collectAsStateWithLifecycle()
    val offlineModeEnabled by viewModel.offlineModeEnabled.collectAsStateWithLifecycle()
    val fireworksEnabled by viewModel.fireworksEnabled.collectAsStateWithLifecycle()
    val wakeListeningEnabled by viewModel.wakeListeningEnabled.collectAsStateWithLifecycle()
    val pendingWakeVoiceTrigger by viewModel.pendingWakeVoiceTrigger.collectAsStateWithLifecycle()
    val activeFireworksSessionId by viewModel.activeFireworksSessionId.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val clockTime by viewModel.clockTime.collectAsStateWithLifecycle()
    val userDisplayName by viewModel.userDisplayName.collectAsStateWithLifecycle()
    val googleAccountEmail by viewModel.googleAccountEmail.collectAsStateWithLifecycle()
    val showAskNamePrompt by viewModel.showAskNamePrompt.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
    val securityAuditResult by viewModel.securityAuditResult.collectAsStateWithLifecycle()
    val isSecurityAuditing by viewModel.isSecurityAuditing.collectAsStateWithLifecycle()
    val securityScanStatusStep by viewModel.securityScanStatusStep.collectAsStateWithLifecycle()
    val cyberChatBubbles by viewModel.cyberChatBubbles.collectAsStateWithLifecycle()
    val isAstrelBrainThinking by viewModel.isAstrelBrainThinking.collectAsStateWithLifecycle()
    val astrelVisionLoading by viewModel.astrelVisionLoading.collectAsStateWithLifecycle()
    val astrelVisionStatus by viewModel.astrelVisionStatus.collectAsStateWithLifecycle()
    val isCreatorMode by viewModel.isCreatorMode.collectAsStateWithLifecycle()
    val globalControlState by viewModel.globalControlState.collectAsStateWithLifecycle()
    val astrelMemories by viewModel.astrelMemories.collectAsStateWithLifecycle()
    val astrelSavedCodes by viewModel.astrelSavedCodes.collectAsStateWithLifecycle()
    val v2WorkspaceStore by viewModel.v2WorkspaceStore.collectAsStateWithLifecycle()
    val isV2WorkspaceOpen by viewModel.isV2WorkspaceOpen.collectAsStateWithLifecycle()
    val isV2Thinking by viewModel.isV2Thinking.collectAsStateWithLifecycle()
    val v3QuantumStore by viewModel.v3QuantumStore.collectAsStateWithLifecycle()
    val isV3QuantumOpen by viewModel.isV3QuantumOpen.collectAsStateWithLifecycle()
    val isV3Thinking by viewModel.isV3Thinking.collectAsStateWithLifecycle()
    val v3QuantumProgress by viewModel.v3QuantumProgress.collectAsStateWithLifecycle()
    val v4DevStore by viewModel.v4DevStore.collectAsStateWithLifecycle()
    val isV4DevOpen by viewModel.isV4DevOpen.collectAsStateWithLifecycle()
    val v4LiveDataText by viewModel.v4LiveDataText.collectAsStateWithLifecycle()
    val isV4LiveLoading by viewModel.isV4LiveLoading.collectAsStateWithLifecycle()
    val v4SandboxOutput by viewModel.v4SandboxOutput.collectAsStateWithLifecycle()
    val v4SandboxPassed by viewModel.v4SandboxPassed.collectAsStateWithLifecycle()
    val isV4Thinking by viewModel.isV4Thinking.collectAsStateWithLifecycle()
    val v5HumanStore by viewModel.v5HumanStore.collectAsStateWithLifecycle()
    val isV5HumanOpen by viewModel.isV5HumanOpen.collectAsStateWithLifecycle()
    val isV5Typing by viewModel.isV5Typing.collectAsStateWithLifecycle()
    val isV5ListeningVoice by viewModel.isV5ListeningVoice.collectAsStateWithLifecycle()
    val v6UnifiedStore by viewModel.v6UnifiedStore.collectAsStateWithLifecycle()
    val isV6UnifiedOpen by viewModel.isV6UnifiedOpen.collectAsStateWithLifecycle()
    val isV6Typing by viewModel.isV6Typing.collectAsStateWithLifecycle()
    val isV6ListeningVoice by viewModel.isV6ListeningVoice.collectAsStateWithLifecycle()
    val edgeTelemetry by viewModel.edgeTelemetry.collectAsStateWithLifecycle()
    val v6ActiveTaskCategory by viewModel.v6ActiveTaskCategory.collectAsStateWithLifecycle()
    val v6MediaRenderProgress by viewModel.v6MediaRenderProgress.collectAsStateWithLifecycle()
    val v6MediaRenderLabel by viewModel.v6MediaRenderLabel.collectAsStateWithLifecycle()
    val voiceSettingsState by viewModel.voiceSettingsState.collectAsStateWithLifecycle()
    val voiceGuardStatus by viewModel.voiceGuardStatus.collectAsStateWithLifecycle()
    val voiceQueueState by viewModel.voiceQueueState.collectAsStateWithLifecycle()
    val voiceLatencyState by viewModel.voiceLatencyState.collectAsStateWithLifecycle()
    val orbState by viewModel.orbState.collectAsStateWithLifecycle()
    val orbAudioLevel by viewModel.orbAudioLevel.collectAsStateWithLifecycle()
    val isLiveConversationActive by viewModel.isLiveConversationActive.collectAsStateWithLifecycle()
    val liveUserTranscript by viewModel.liveUserTranscript.collectAsStateWithLifecycle()
    val liveAssistantTranscript by viewModel.liveAssistantTranscript.collectAsStateWithLifecycle()
    val liveVoiceError by viewModel.liveVoiceError.collectAsStateWithLifecycle()
    val activeEmotionTone by viewModel.activeEmotionTone.collectAsStateWithLifecycle()
    val activeLaughterStyle by viewModel.activeLaughterStyle.collectAsStateWithLifecycle()
    val festiveThemeMode by viewModel.festiveThemeMode.collectAsStateWithLifecycle()
    val effectiveFestiveMode by viewModel.effectiveFestiveMode.collectAsStateWithLifecycle()
    val festiveBannerDismissed by viewModel.festiveBannerDismissed.collectAsStateWithLifecycle()
    val lastLanguageDetection by viewModel.lastLanguageDetection.collectAsStateWithLifecycle()
    val speechCapabilityNotice by viewModel.speechCapabilityNotice.collectAsStateWithLifecycle()
    val multimodalSyncFlags by viewModel.multimodalSyncFlags.collectAsStateWithLifecycle()
    val sharedMultimodalContext by viewModel.sharedMultimodalContext.collectAsStateWithLifecycle()
    val syncDependencySnapshot by viewModel.syncDependencySnapshot.collectAsStateWithLifecycle()
    val activeLangBadge = remember(lastLanguageDetection) {
        val lang = lastLanguageDetection.resolvedForResponse
        val dialect = lastLanguageDetection.dialectLabel
        if (!dialect.isNullOrBlank()) "${lang.name} ($dialect)" else lang.name
    }
    val activeLangCapabilitySummary = remember(lastLanguageDetection, voiceSettingsState, isOnline, offlineModeEnabled) {
        com.example.data.api.CelestraErrorRecoveryEngine.buildUnifiedVoiceCapabilitySummary(
            lang = lastLanguageDetection.resolvedForResponse,
            settings = voiceSettingsState,
            isOffline = !isOnline || offlineModeEnabled
        )
    }
    val superReasoningState by viewModel.superReasoningState.collectAsStateWithLifecycle()
    val isSuperReasoningUnlocked by viewModel.isSuperReasoningUnlocked.collectAsStateWithLifecycle()
    val ecosystemState by viewModel.ecosystemState.collectAsStateWithLifecycle()
    val ecosystemStatusBanner by viewModel.ecosystemStatusBanner.collectAsStateWithLifecycle()
    val isEcosystemBusy by viewModel.isEcosystemBusy.collectAsStateWithLifecycle()
    val remoteProfiles by viewModel.remoteProfiles.collectAsStateWithLifecycle()
    val protocolCapabilities by viewModel.protocolCapabilities.collectAsStateWithLifecycle()
    val ambientState by viewModel.ambientState.collectAsStateWithLifecycle()
    val cameraIntelState by viewModel.cameraIntelState.collectAsStateWithLifecycle()
    val pendingAgentConfirmation by viewModel.pendingAgentConfirmation.collectAsStateWithLifecycle()
    val pendingAutoDestination by viewModel.pendingAutoDestination.collectAsStateWithLifecycle()
    val pendingActionUri by viewModel.pendingActionUri.collectAsStateWithLifecycle()

    val navigationState by viewModel.navigationState.collectAsStateWithLifecycle()
    val isGlobalVisionOpen by viewModel.isGlobalVisionOpen.collectAsStateWithLifecycle()
    val globalVisionState by viewModel.globalVisionState.collectAsStateWithLifecycle()
    val globalVisionFocusDeviceId by viewModel.globalVisionFocusDeviceId.collectAsStateWithLifecycle()
    val globalVisionHistoryDeviceId by viewModel.globalVisionHistoryDeviceId.collectAsStateWithLifecycle()
    val globalVisionShowHistoryLine by viewModel.globalVisionShowHistoryLine.collectAsStateWithLifecycle()
    val globalVisionPlaybackIndex by viewModel.globalVisionPlaybackIndex.collectAsStateWithLifecycle()
    val globalVisionPlaying by viewModel.globalVisionPlaying.collectAsStateWithLifecycle()
    val globalVisionLiveTracking by viewModel.globalVisionLiveTracking.collectAsStateWithLifecycle()
    val globalVisionCameraRunning by viewModel.globalVisionCameraRunning.collectAsStateWithLifecycle()
    val globalVisionCamStatus by viewModel.globalVisionCamStatus.collectAsStateWithLifecycle()
    val globalVisionAnalyzing by viewModel.globalVisionAnalyzing.collectAsStateWithLifecycle()
    val globalVisionLogs by viewModel.globalVisionLogs.collectAsStateWithLifecycle()
    val globalVisionLocationDeniedNotice by viewModel.globalVisionLocationDeniedNotice.collectAsStateWithLifecycle()

    val isEvolutionOpen by viewModel.isEvolutionOpen.collectAsStateWithLifecycle()
    val evolutionStore by viewModel.evolutionStore.collectAsStateWithLifecycle()
    val evolutionDiagnostics by viewModel.evolutionDiagnostics.collectAsStateWithLifecycle()
    val evolutionSchedulerActive by viewModel.evolutionSchedulerActive.collectAsStateWithLifecycle()
    val evolutionBusy by viewModel.evolutionBusy.collectAsStateWithLifecycle()
    val evolutionStatusBanner by viewModel.evolutionStatusBanner.collectAsStateWithLifecycle()

    val isStudioOpen by viewModel.isStudioOpen.collectAsStateWithLifecycle()
    val activeStudioTab by viewModel.activeStudioTab.collectAsStateWithLifecycle()
    val studioPrompt by viewModel.studioPrompt.collectAsStateWithLifecycle()
    val studioAspectRatio by viewModel.studioAspectRatio.collectAsStateWithLifecycle()
    val studioFilterPreset by viewModel.studioFilterPreset.collectAsStateWithLifecycle()
    val studioUseProModel by viewModel.studioUseProModel.collectAsStateWithLifecycle()
    val studioImageInputUri by viewModel.studioImageInputUri.collectAsStateWithLifecycle()
    val studioDurationSeconds by viewModel.studioDurationSeconds.collectAsStateWithLifecycle()
    val studioMovieSceneCount by viewModel.studioMovieSceneCount.collectAsStateWithLifecycle()
    val studioIncludeLetterbox by viewModel.studioIncludeLetterbox.collectAsStateWithLifecycle()
    val studioNarrateMovie by viewModel.studioNarrateMovie.collectAsStateWithLifecycle()
    val studioVideoInfo by viewModel.studioVideoInfo.collectAsStateWithLifecycle()
    val studioVideoEditConfig by viewModel.studioVideoEditConfig.collectAsStateWithLifecycle()
    val studioAiEditPrompt by viewModel.studioAiEditPrompt.collectAsStateWithLifecycle()
    val studioEditedVideoUri by viewModel.studioEditedVideoUri.collectAsStateWithLifecycle()
    val studioMovieProject by viewModel.studioMovieProject.collectAsStateWithLifecycle()
    val studioStatusText by viewModel.studioStatusText.collectAsStateWithLifecycle()
    val studioIsGenerating by viewModel.studioIsGenerating.collectAsStateWithLifecycle()
    val studioLatestResult by viewModel.studioLatestResult.collectAsStateWithLifecycle()
    val studioGallery by viewModel.studioGallery.collectAsStateWithLifecycle()
    val caviState by viewModel.caviState.collectAsStateWithLifecycle()

    val launchGoogleSignIn: () -> Unit = {
        viewModel.signInWithGoogle(context) { errorMsg ->
            if (!errorMsg.isNullOrBlank()) {
                scope.launch {
                    snackbarHostState.showSnackbar(errorMsg)
                }
            }
        }
    }

    BackHandler(enabled = isLiveConversationActive || navigationState.isOpen || isEvolutionOpen || isGlobalVisionOpen || isV6UnifiedOpen || isV5HumanOpen || isV4DevOpen || isV3QuantumOpen || isV2WorkspaceOpen || isStudioOpen || isCameraOpen || isListening) {
        when {
            isLiveConversationActive -> viewModel.stopLiveConversation()
            isListening -> viewModel.stopVoiceInput()
            navigationState.isOpen -> viewModel.closeNavigationDashboard()
            isEvolutionOpen -> viewModel.closeEvolutionEngine()
            isGlobalVisionOpen -> viewModel.closeGlobalVision()
            isV6UnifiedOpen -> viewModel.closeV6Unified()
            isV5HumanOpen -> viewModel.closeV5Human()
            isV4DevOpen -> viewModel.closeV4Dev()
            isV3QuantumOpen -> viewModel.closeV3Quantum()
            isV2WorkspaceOpen -> viewModel.closeV2Workspace()
            isStudioOpen -> viewModel.closeStudio()
            else -> viewModel.toggleCamera(false)
        }
    }

    val startVoiceOrNotify: () -> Unit = {
        val started = viewModel.startVoiceInput()
        if (!started) {
            scope.launch {
                snackbarHostState.showSnackbar("Voice typing requires a speech recognition service on this device.")
            }
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            startVoiceOrNotify()
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Microphone permission required for voice input.")
            }
        }
    }

    val wakePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            viewModel.toggleWakeListening(true)
            scope.launch {
                snackbarHostState.showSnackbar("Wake Word \"CELESTRA\" enabled — just say it!")
            }
        } else {
            viewModel.toggleWakeListening(false)
            scope.launch {
                snackbarHostState.showSnackbar("Microphone permission required for wake word \"CELESTRA\".")
            }
        }
    }

    val startVoiceWithPermission: () -> Unit = {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        val hasAudioPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasAudioPerm) {
            startVoiceOrNotify()
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(pendingWakeVoiceTrigger) {
        if (pendingWakeVoiceTrigger) {
            val inlineCmd = viewModel.consumePendingWakeVoice()
            if (!inlineCmd.isNullOrBlank()) {
                viewModel.sendV6Message(inlineCmd)
            } else {
                val hasAudioPerm = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (hasAudioPerm) {
                    if (themeLook == CelestraThemeLook.IPHONE_17 || themeLook == CelestraThemeLook.IPHONE) {
                        startVoiceOrNotify()
                    } else {
                        viewModel.startV6VoiceInput()
                    }
                } else {
                    audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        }
    }

    val defaultAssistantLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshDeviceEnvironment()
        if (DeviceAppLauncher.isDefaultAssistant(context)) {
            viewModel.toggleDefaultAppSetting(true)
            scope.launch {
                snackbarHostState.showSnackbar("CELESTRA is now your Default Assistant App!")
            }
        }
    }

    val launchSetDefaultAssistant: () -> Unit = {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        try {
            defaultAssistantLauncher.launch(DeviceAppLauncher.buildSetDefaultAssistantIntent(context))
        } catch (_: Exception) {
            scope.launch {
                snackbarHostState.showSnackbar("Open Phone Settings > Apps > Default Apps > Digital Assistant App to select CELESTRA.")
            }
        }
    }

    var showSettingsDialog by remember { mutableStateOf(false) }
    var showCybersecurityDialog by remember { mutableStateOf(false) }
    var showSuperReasoningDialog by remember { mutableStateOf(false) }
    var showEcosystemDialog by remember { mutableStateOf(false) }
    var showIdentityDialog by remember { mutableStateOf(false) }
    var showCaviDialog by remember { mutableStateOf(false) }

    LaunchedEffect(pendingAutoDestination) {
        val dest = pendingAutoDestination ?: return@LaunchedEffect
        viewModel.consumeAutoDestination()
        when (dest) {
            com.example.util.AutoUiDestination.CAMERA -> viewModel.toggleCamera(true)
            com.example.util.AutoUiDestination.STUDIO -> viewModel.openStudio()
            com.example.util.AutoUiDestination.ECOSYSTEM -> showEcosystemDialog = true
            com.example.util.AutoUiDestination.GLOBAL_VISION -> viewModel.openGlobalVision()
            com.example.util.AutoUiDestination.NAVIGATION -> viewModel.openNavigationDashboard()
            com.example.util.AutoUiDestination.EVOLUTION_ENGINE -> viewModel.openEvolutionEngine()
            com.example.util.AutoUiDestination.CYBER_DEFENCE -> showCybersecurityDialog = true
            com.example.util.AutoUiDestination.SUPER_REASONING -> showSuperReasoningDialog = true
            com.example.util.AutoUiDestination.IDENTITY_INTELLIGENCE -> showIdentityDialog = true
            com.example.util.AutoUiDestination.CAVI_OMNIVISION -> showCaviDialog = true
            com.example.util.AutoUiDestination.SETTINGS -> showSettingsDialog = true
            com.example.util.AutoUiDestination.REQUEST_WAKE_PERMISSION -> {
                val hasAudioPerm = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (hasAudioPerm) {
                    viewModel.toggleWakeListening(true)
                } else {
                    wakePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
            com.example.util.AutoUiDestination.REQUEST_DEFAULT_ASSISTANT -> launchSetDefaultAssistant()
            com.example.util.AutoUiDestination.SYSTEM_WIFI_SETTINGS -> runCatching {
                context.startActivity(Intent(android.provider.Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            com.example.util.AutoUiDestination.SYSTEM_BLUETOOTH_SETTINGS -> runCatching {
                context.startActivity(Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            com.example.util.AutoUiDestination.SYSTEM_LOCATION_SETTINGS -> runCatching {
                context.startActivity(Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            com.example.util.AutoUiDestination.SYSTEM_BATTERY_SETTINGS -> runCatching {
                context.startActivity(Intent(android.provider.Settings.ACTION_BATTERY_SAVER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            com.example.util.AutoUiDestination.SYSTEM_SOUND_SETTINGS -> runCatching {
                context.startActivity(Intent(android.provider.Settings.ACTION_SOUND_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            com.example.util.AutoUiDestination.SYSTEM_DISPLAY_SETTINGS -> runCatching {
                context.startActivity(Intent(android.provider.Settings.ACTION_DISPLAY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }

    LaunchedEffect(pendingActionUri) {
        val pair = pendingActionUri ?: return@LaunchedEffect
        viewModel.consumePendingActionUri()
        DeviceAppLauncher.launchUriWithFallback(context, pair.first, pair.second)
    }

    if (showEcosystemDialog) {
        com.example.ui.components.UniversalEcosystemDialog(
            state = ecosystemState,
            statusBanner = ecosystemStatusBanner,
            isBusy = isEcosystemBusy,
            onRegisterDevice = { id, plat, endpoint, token ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.registerEcosystemDevice(id, plat, endpoint, token)
            },
            onExecuteCommand = { id, cmd ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.executeEcosystemCommand(id, cmd)
            },
            onDisconnectDevice = { id ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.disconnectEcosystemDevice(id)
            },
            onCheckSmartHome = { url, token ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.testSmartHomeConnection(url, token)
            },
            onPingServerHub = { url, adminKey ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.pingEcosystemHub(url, adminKey)
            },
            remoteProfiles = remoteProfiles,
            protocolCapabilities = protocolCapabilities,
            ambientState = ambientState,
            onExecuteRemoteAction = { profileId, act ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.executeRemoteAction(profileId, act)
            },
            onExecuteNaturalRemoteCommand = { cmdText ->
                viewModel.executeNaturalRemoteCommand(cmdText)
            },
            onLearnCustomIrCode = { profId, act, addrHex, cmdHex ->
                viewModel.learnCustomIrCode(profId, act, addrHex, cmdHex)
            },
            onRefreshProtocols = { viewModel.refreshProtocolCapabilities() },
            onExecuteAmbientMode = { mode ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.executeAmbientMode(mode)
            },
            onToggleAmbientPaused = { paused -> viewModel.toggleAmbientPaused(paused) },
            onToggleAmbientOverride = { overrideActive -> viewModel.toggleAmbientOverride(overrideActive) },
            onApproveAmbientRule = { ruleId -> viewModel.approveAmbientRule(ruleId) },
            onDismissAmbientRule = { ruleId -> viewModel.dismissAmbientRule(ruleId) },
            onEvaluateAmbientSuggestions = { viewModel.evaluateAmbientSuggestions() },
            onDismiss = { showEcosystemDialog = false }
        )
    }

    if (showIdentityDialog) {
        com.example.ui.components.IdentityIntelligencePanel(
            state = cameraIntelState,
            onToggleEnabled = { enabled ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.toggleCameraIntelligence(enabled)
            },
            onToggleConsent = { granted -> viewModel.toggleIdentityConsent(granted) },
            onSelectProvider = { prov -> viewModel.selectIdentityProvider(prov) },
            onSubmitVerification = { answer, preview ->
                val b64 = com.example.ui.components.capturePreviewBase64(preview)
                viewModel.submitIdentityVerification(answer, b64)
            },
            onAnalyzeLivenessFrame = { preview ->
                val bmp = preview?.bitmap ?: com.example.ui.components.createFallbackTestPattern()
                viewModel.analyzeIdentityLivenessBitmap(bmp)
            },
            onWithdrawAndDeleteAll = { viewModel.withdrawIdentityConsentAndDeleteAll() },
            onDismiss = { showIdentityDialog = false }
        )
    }

    if (showCaviDialog) {
        com.example.ui.components.CaviOmnivisionScreen(
            state = caviState,
            onSelectMode = { viewModel.selectCaviMode(it) },
            onSelectPerformance = { viewModel.selectCaviPerformance(it) },
            onRunSceneAnalysis = { viewModel.runCaviSceneAnalysis(it) },
            onGenerateMedia = { prompt, cat -> viewModel.generateCaviMedia(prompt, cat) },
            onRunTeaching = { viewModel.runCaviTeaching(it) },
            onDismiss = { showCaviDialog = false }
        )
    }

    pendingAgentConfirmation?.let { pending ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { viewModel.dismissPendingAgentConfirmation() },
            title = { Text("Confirm Device Agent Action") },
            text = { Text(pending.previewSummary) },
            confirmButton = {
                androidx.compose.material3.Button(
                    onClick = { viewModel.approvePendingAgentConfirmation() },
                    modifier = Modifier.testTag("agent_confirm_approve_button")
                ) {
                    Text("Approve & Open")
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(
                    onClick = { viewModel.dismissPendingAgentConfirmation() },
                    modifier = Modifier.testTag("agent_confirm_cancel_button")
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showSuperReasoningDialog) {
        com.example.ui.components.SuperReasoningDialog(
            state = superReasoningState,
            initialUnlocked = isCreatorMode || isSuperReasoningUnlocked,
            userDisplayName = userDisplayName,
            isCreatorMode = isCreatorMode,
            onUnlockWithCreatorPin = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.unlockSuperReasoning()
            },
            onRunReasoningQuery = { prompt ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.runSuperReasoningQuery(prompt)
            },
            onDismiss = { showSuperReasoningDialog = false }
        )
    }

    if (showCybersecurityDialog) {
        CybersecurityResourcesDialog(
            practiceGuides = viewModel.defensivePracticeGuides,
            onlineResources = viewModel.defensiveResources,
            glossaryTerms = viewModel.hackingGlossary,
            installedApps = installedApps,
            securityAuditResult = securityAuditResult,
            isSecurityAuditing = isSecurityAuditing,
            securityScanStatusStep = securityScanStatusStep,
            isAstrelBrainThinking = isAstrelBrainThinking,
            astrelVisionLoading = astrelVisionLoading,
            astrelVisionStatus = astrelVisionStatus,
            cyberChatBubbles = cyberChatBubbles,
            userDisplayName = userDisplayName,
            isCreatorMode = isCreatorMode,
            astrelMemories = astrelMemories,
            astrelSavedCodes = astrelSavedCodes,
            onSaveAstrelMemory = { k, v ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.saveAstrelMemoryEntry(k, v)
            },
            onDeleteAstrelMemory = { k ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.deleteAstrelMemoryEntry(k)
            },
            onClearAstrelMemory = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.clearAstrelMemoryAll()
            },
            onSaveAstrelSandboxCode = { type, code ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.saveAstrelSandboxCode(type, code)
            },
            onRecordAstrelAutoMemory = { k, v ->
                viewModel.recordAstrelAutoMemory(k, v)
            },
            onPlayAstrelTone = { freq ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.playAstrelTone(freq)
            },
            onSpeakAstrelText = { txt ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.speakAstrelText(txt)
            },
            onAnalyzeVisionPhoto = { uri, q ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.analyzeAstrelVisionPhoto(uri, q)
            },
            onOpenLiveCamera = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                showCybersecurityDialog = false
                viewModel.toggleCamera(true)
            },
            onAskCyberQuestion = { q ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.askCyberDefenceChatQuestion(q)
            },
            onAskGuideInChat = { prompt ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.askDefensiveGuideInChat(prompt)
            },
            onRunHttpsCheck = { target, authorized, mode, scanAllApps ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.runChatDefensiveSiteCheck(
                    urlInput = target,
                    authorized = authorized,
                    mode = mode,
                    scanAllApps = scanAllApps
                )
            },
            onRunInlineScan = { target, authorized, mode, scanAllApps ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.runWebSecurityAudit(
                    customUrl = target,
                    mode = mode,
                    scanAllApps = scanAllApps,
                    authorized = authorized
                )
            },
            onRunCodeScan = { code ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.runCodeSecurityAudit(code)
            },
            onPostLatestToChat = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.postLatestSecurityResultToChat()
            },
            onDismiss = { showCybersecurityDialog = false }
        )
    }

    if (showSettingsDialog) {
        CelestraSettingsDialog(
            themeLook = themeLook,
            defaultAppEnabled = defaultAppEnabled,
            isDefaultAssistantActive = isDefaultAssistant,
            speakerEnabled = speechOutputEnabled,
            offlineModeEnabled = offlineModeEnabled,
            fireworksEnabled = fireworksEnabled,
            wakeListeningEnabled = wakeListeningEnabled,
            userDisplayName = userDisplayName,
            googleAccountEmail = googleAccountEmail,
            onSelectThemeLook = { look ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.setThemeLook(look)
            },
            onToggleDefaultApp = { enabled ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.toggleDefaultAppSetting(enabled)
            },
            onLaunchSetDefaultAssistant = launchSetDefaultAssistant,
            voiceSettingsState = voiceSettingsState,
            onPreviewSignatureVoice = {
                viewModel.previewSignatureVoice()
            },
            onPreviewNaturalLaughter = {
                viewModel.playNaturalLaughterReaction()
            },
            onUpdateVoiceSpeed = { viewModel.updateVoiceSpeed(it) },
            onUpdateVoiceVolume = { viewModel.updateVoiceVolume(it) },
            onUpdateVoiceExpressiveness = { viewModel.updateVoiceExpressiveness(it) },
            onUpdateVoiceAccentLanguage = { viewModel.updateVoiceAccentLanguage(it) },
            onToggleHumour = { viewModel.toggleHumourEnabled(it) },
            onToggleLaughter = { viewModel.toggleLaughterEnabled(it) },
            onToggleMemoryConsent = { viewModel.toggleMemoryConsent(it) },
            onDeletePersonalityMemory = { viewModel.deletePersonalityMemoryNote(it) },
            onClearPersonalityMemory = { viewModel.clearPersonalityMemory() },
            onToggleSpeaker = { enabled ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                if (enabled != speechOutputEnabled) {
                    viewModel.toggleSpeechOutput()
                }
            },
            onToggleOfflineMode = { enabled ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.toggleOfflineMode(enabled)
            },
            onToggleFireworks = { enabled ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.toggleFireworks(enabled)
            },
            onToggleWakeListening = { enabled ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                if (enabled) {
                    val hasAudioPerm = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    if (hasAudioPerm) {
                        viewModel.toggleWakeListening(true)
                    } else {
                        wakePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                } else {
                    viewModel.toggleWakeListening(false)
                }
            },
            onSignInWithGoogle = launchGoogleSignIn,
            onSignOutGoogle = { viewModel.signOutGoogle() },
            onClearChat = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.clearChat()
            },
            onOpenCybersecurity = { showCybersecurityDialog = true },
            onOpenSuperReasoning = { showSuperReasoningDialog = true },
            onOpenUniversalEcosystem = { showEcosystemDialog = true },
            onOpenGlobalVision = { viewModel.openGlobalVision() },
            onOpenNavigation = { viewModel.openNavigationDashboard() },
            onOpenEvolutionEngine = { viewModel.openEvolutionEngine() },
            onOpenIdentityIntelligence = { showIdentityDialog = true },
            onOpenCaviOmnivision = { showCaviDialog = true },
            globalControlState = globalControlState,
            isCreatorMode = isCreatorMode,
            onRefreshCloudControl = { viewModel.refreshCloudControlStatus() },
            festiveThemeMode = festiveThemeMode,
            onSelectFestiveThemeMode = { mode ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.setFestiveThemeMode(mode)
            },
            onPreviewHolidayFireworks = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.triggerFireworksShow()
            },
            useProMediaModel = studioUseProModel,
            onToggleProMediaModel = { enabled ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.setStudioUseProModel(enabled)
            },
            onToggleAutoSwitchLanguage = { enabled ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.toggleAutoSwitchLanguage(enabled)
            },
            onSelectManualLanguageCode = { code ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.selectManualLanguageCode(code)
            },
            activeLanguageSummary = activeLangCapabilitySummary,
            speechCapabilityNotice = speechCapabilityNotice,
            multimodalSyncFlags = multimodalSyncFlags,
            syncDependencySnapshot = syncDependencySnapshot,
            voiceGuardStatus = voiceGuardStatus,
            onToggleSyncEngine = { enabled ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.setMultimodalSyncEnabled(enabled)
            },
            onToggleParallelExecution = { enabled ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.setParallelExecutionEnabled(enabled)
            },
            onRunSyncDiagnostics = {
                viewModel.runSyncDependencyCheck()
            },
            onDismiss = { showSettingsDialog = false }
        )
    }

    if (isV2WorkspaceOpen) {
        CelestraV2WorkspaceScreen(
            store = v2WorkspaceStore,
            isThinking = isV2Thinking,
            userDisplayName = userDisplayName,
            isCreatorMode = isCreatorMode,
            onSelectProject = { name ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.switchV2Project(name)
            },
            onCreateProject = { name ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.createV2Project(name)
            },
            onSendMessage = { msg ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.sendV2Message(msg)
            },
            onSendImage = { uri, caption ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.sendV2Image(uri, caption)
            },
            onUpdateCanvas = { canvas ->
                viewModel.updateV2Canvas(canvas)
            },
            onRunCanvasAction = { action ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.runV2CanvasAction(action)
            },
            onClearMemory = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.clearV2WorkspaceMemory()
            },
            onExportJsonString = { viewModel.exportV2WorkspaceJson() },
            onClose = { viewModel.closeV2Workspace() }
        )
        return
    }

    if (isV3QuantumOpen) {
        CelestraV3QuantumScreen(
            store = v3QuantumStore,
            isThinking = isV3Thinking,
            quantumProgress = v3QuantumProgress,
            userDisplayName = userDisplayName,
            isCreatorMode = isCreatorMode,
            onSelectWorld = { worldType ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.selectV3World(worldType)
            },
            onAddActor = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.addV3Actor()
            },
            onAddEffect = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.addV3Effect()
            },
            onToggleDayNight = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.toggleV3DayNight()
            },
            onStartMovie = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.startV3Movie()
            },
            onStopMovie = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.stopV3Movie()
            },
            onSendMessage = { msg ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.sendV3Message(msg)
            },
            onClearStore = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.clearV3QuantumStore()
            },
            onExportJsonString = { viewModel.exportV3QuantumJson() },
            onClose = { viewModel.closeV3Quantum() }
        )
        return
    }

    if (isV4DevOpen) {
        CelestraV4DevScreen(
            store = v4DevStore,
            liveDataText = v4LiveDataText,
            isLiveLoading = isV4LiveLoading,
            sandboxOutput = v4SandboxOutput,
            sandboxPassed = v4SandboxPassed,
            isThinking = isV4Thinking,
            userDisplayName = userDisplayName,
            isCreatorMode = isCreatorMode,
            onUpdateCode = { viewModel.updateV4Code(it) },
            onRunCode = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.runV4Code()
            },
            onAutoFixCode = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.autoFixV4Code()
            },
            onImproveCode = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.improveV4Code()
            },
            onClearOutput = { viewModel.clearV4Output() },
            onFetchLiveData = { feedType ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.fetchV4LiveData(feedType)
            },
            onSendMessage = { msg ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.sendV4Message(msg)
            },
            onRecordMemorySearch = { q, m -> viewModel.recordV4MemorySearch(q, m) },
            onClearMemory = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.clearV4Memory()
            },
            onExportJsonString = { viewModel.exportV4MemoryJson() },
            onClose = { viewModel.closeV4Dev() }
        )
        return
    }

    if (isV5HumanOpen) {
        CelestraV5HumanScreen(
            store = v5HumanStore,
            isTyping = isV5Typing,
            isListeningVoice = isV5ListeningVoice,
            userDisplayName = userDisplayName,
            isCreatorMode = isCreatorMode,
            onSelectMood = { mood ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.selectV5Mood(mood)
            },
            onSelectTrait = { trait ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.selectV5Trait(trait)
            },
            onToggleVoice = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.toggleV5Voice()
            },
            onStartVoiceInput = { viewModel.startV5VoiceInput() },
            onSendMessage = { msg ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.sendV5Message(msg)
            },
            onForgetAll = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.forgetV5HumanMemory()
            },
            onExportJsonString = { viewModel.exportV5HumanJson() },
            onClose = { viewModel.closeV5Human() }
        )
        return
    }

    if (isV6UnifiedOpen) {
        com.example.ui.components.CelestraV6UnifiedScreen(
            store = v6UnifiedStore,
            isTyping = isV6Typing,
            isListeningVoice = isV6ListeningVoice,
            wakeListeningEnabled = wakeListeningEnabled,
            edgeTelemetry = edgeTelemetry,
            activeTaskCategory = v6ActiveTaskCategory,
            isOffline = !isOnline || offlineModeEnabled,
            mediaRenderProgress = v6MediaRenderProgress,
            mediaRenderLabel = v6MediaRenderLabel,
            googleOrLocalName = userDisplayName,
            isCreatorMode = isCreatorMode,
            isDarkTheme = themeLook != CelestraThemeLook.LIGHT,
            showAskNamePrompt = showAskNamePrompt,
            onSaveLocalUserName = { viewModel.saveLocalUserName(it) },
            onDismissAskNamePrompt = { viewModel.dismissAskNamePrompt() },
            onSignInWithGoogle = launchGoogleSignIn,
            onToggleWakeListening = { enabled ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.toggleWakeListening(enabled)
            },
            onSaveMediaToGallery = { uri, isVideo, title ->
                viewModel.saveV6MediaToGallery(uri, isVideo, title)
            },
            onEditImageInChat = { uri, instruction ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.editImageInV6(uri, instruction)
            },
            onAnimateImageInChat = { uri, prompt ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.animateImageToVideoInV6(uri, prompt)
            },
            onRetryImageGeneration = { bubbleTime, prompt ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.retryImageGenerationV6(bubbleTime, prompt)
            },
            isStandaloneOverlay = true,
            onSendMessage = { msg ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.sendV6Message(msg)
            },
            onSendImage = { uri, caption ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.sendV6Image(uri, caption)
            },
            onSendDocument = { uri, question ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.analyzeUploadedDocumentV6(uri, question)
            },
            onStartVoiceInput = { viewModel.startV6VoiceInput() },
            orbState = orbState,
            orbAudioLevel = orbAudioLevel,
            isLiveConversationActive = isLiveConversationActive,
            liveUserTranscript = liveUserTranscript,
            liveAssistantTranscript = liveAssistantTranscript,
            liveVoiceError = liveVoiceError,
            voiceSettingsState = voiceSettingsState,
            activeEmotionTone = activeEmotionTone,
            activeLaughterStyle = activeLaughterStyle,
            onToggleLiveConversation = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.toggleLiveConversation()
            },
            onInterruptSpeech = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.interruptSpeechNow()
            },
            onEndLiveConversation = { viewModel.stopLiveConversation() },
            onUpdateVoiceVolume = { viewModel.updateVoiceVolume(it) },
            onPreviewNaturalLaughter = { viewModel.playNaturalLaughterReaction() },
            onShareLiveCameraFrame = { bmp -> viewModel.sendLiveCameraFrame(bmp) },
            onOpenVoiceSettings = { showSettingsDialog = true },
            onToggleTheme = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.toggleLightDarkTheme()
            },
            onNewSession = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.startNewV6Session()
            },
            onClearChat = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.clearV6Chat()
            },
            onClose = { viewModel.closeV6Unified() },
            globalControlState = globalControlState,
            onRefreshCloudControl = { viewModel.refreshCloudControlStatus() },
            fireworksEnabled = fireworksEnabled,
            activeFireworksSessionId = activeFireworksSessionId,
            festiveEffectiveMode = effectiveFestiveMode,
            festiveBannerDismissed = festiveBannerDismissed,
            onDismissFestiveBanner = { viewModel.dismissFestiveBanner() },
            onPlayChristmasChime = { viewModel.playChristmasChime() },
            onTriggerNewYearFireworks = { viewModel.triggerFireworksShow() },
            onRetryVideoGeneration = { bubbleTime, prompt ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.retryVideoGenerationV6(bubbleTime, prompt)
            },
            activeLanguageBadge = activeLangBadge,
            speechLimitationNotice = speechCapabilityNotice,
            sharedMultimodalContext = sharedMultimodalContext,
            onCancelSyncWorkflow = { viewModel.cancelActiveMultimodalWorkflow() },
            onOpenSyncedWorld = { worldType ->
                viewModel.selectV3World(worldType)
                viewModel.openV3Quantum()
            },
            voiceLatencyState = voiceLatencyState,
            onRefreshLatencyMetrics = { viewModel.refreshVoiceLatencyMetrics() },
            voiceQueueState = voiceQueueState,
            onPauseSpeech = { viewModel.pauseSpeech() },
            onResumeSpeech = { viewModel.resumeSpeech() },
            onRetrySpeech = { viewModel.retryLastSpeech() },
            onDismissSpeechError = { viewModel.dismissSpeechError() },
            onOpenNavigation = { viewModel.openNavigationDashboard() }
        )
        return
    }

    if (navigationState.isOpen) {
        com.example.ui.components.NavigationDashboardScreen(
            state = navigationState,
            onClose = { viewModel.closeNavigationDashboard() },
            onSetViewMode = { mode ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.setNavViewMode(mode)
            },
            onSubmitQuery = { query ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.submitNavigationQuery(query)
            },
            onAddStop = { query ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.addNavStop(query)
            },
            onRemoveStop = { id ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.removeNavStop(id)
            },
            onMoveStop = { fromIdx, toIdx ->
                viewModel.moveNavStop(fromIdx, toIdx)
            },
            onSelectCandidate = { candidate ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.selectNavDisambiguationCandidate(candidate)
            },
            onStartNavigation = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.startActiveNavigation()
            },
            onPauseNavigation = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.pauseActiveNavigation()
            },
            onResumeNavigation = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.resumeActiveNavigation()
            },
            onStopNavigation = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.stopActiveNavigation()
            },
            onAdvanceNextStop = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.advanceToNextNavStop()
            },
            onSwitchAlternativeRoute = { routeId ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.switchNavAlternativeRoute(routeId)
            },
            onFindNearby = { category ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.findNearbyOnRoute(category)
            },
            onNavigateToNearby = { candidate ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.navigateToNearbyCandidate(candidate)
            },
            onRefreshStreetView = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.refreshStreetViewForTarget()
            },
            onAnalyzeCameraFrame = { bmp ->
                viewModel.analyzeNavCameraFrame(bmp)
            },
            onToggleMuteVoice = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.toggleNavVoiceMute()
            },
            onToggleTraffic = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.toggleNavTrafficOverlay()
            },
            onToggleFollowUser = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.toggleFollowUserCamera()
            },
            onSetRememberPlacesConsent = { granted ->
                viewModel.setRememberPlacesConsent(granted)
            },
            onSetSaveTripHistoryConsent = { granted ->
                viewModel.setSaveTripHistoryConsent(granted)
            },
            onSaveCurrentFavorite = { label ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.saveCurrentPlaceAsFavorite(label)
            },
            onDeleteFavorite = { id ->
                viewModel.deleteFavoritePlace(id)
            },
            onClearFavorites = {
                viewModel.clearAllFavoritePlaces()
            },
            onDeleteTrip = { id ->
                viewModel.deleteTripHistoryEntry(id)
            },
            onClearTrips = {
                viewModel.clearAllTripHistory()
            },
            onStartLocationSharing = { recipient, mins ->
                viewModel.startNavLocationSharing(recipient, mins)
            },
            onStopLocationSharing = {
                viewModel.stopNavLocationSharingImmediately()
            },
            onRunDiagnostics = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.runNavigationSelfDiagnostics()
            },
            onSelectMapLayer = { layer -> viewModel.setNavMapLayer(layer) },
            onToggle3dTilt = { viewModel.toggleNav3dTilt() },
            onRefreshEarthIntelligence = { viewModel.refreshNavEarthIntelligence() }
        )
        return
    }

    if (isGlobalVisionOpen) {
        com.example.ui.components.GlobalVisionScreen(
            state = globalVisionState,
            focusDeviceId = globalVisionFocusDeviceId,
            historyDeviceId = globalVisionHistoryDeviceId,
            showHistoryLine = globalVisionShowHistoryLine,
            playbackIndex = globalVisionPlaybackIndex,
            isPlayingHistory = globalVisionPlaying,
            isLiveTracking = globalVisionLiveTracking,
            isCameraRunning = globalVisionCameraRunning,
            camStatus = globalVisionCamStatus,
            isAnalyzingVision = globalVisionAnalyzing,
            logs = globalVisionLogs,
            locationDeniedNotice = globalVisionLocationDeniedNotice,
            onStartLiveTracking = { devId, token, locEnabled ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.startGlobalVisionLive(devId, token, locEnabled)
            },
            onStopLiveTracking = { devId ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.stopGlobalVisionLive(devId)
            },
            onAddDemoDevices = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.addGlobalVisionDemoDevices()
            },
            onFocusDevice = { devId -> viewModel.focusGlobalVisionDevice(devId) },
            onSelectHistoryDevice = { devId -> viewModel.selectGlobalVisionHistoryDevice(devId) },
            onShowHistoryLine = { show -> viewModel.setGlobalVisionShowHistoryLine(show) },
            onPlayHistory = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.playGlobalVisionHistory()
            },
            onStopPlayback = { viewModel.stopGlobalVisionPlayback() },
            onSeekHistory = { idx -> viewModel.seekGlobalVisionHistory(idx) },
            onClearHistory = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.clearGlobalVisionHistory()
            },
            onRemoveDevice = { devId ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.removeGlobalVisionDevice(devId)
            },
            onStartCamera = { camEnabled ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.startGlobalVisionCamera(camEnabled)
            },
            onStopCamera = { viewModel.stopGlobalVisionCamera() },
            onRunAiAnalysis = { bmp ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.analyzeGlobalVisionFrame(bmp)
            },
            onLogEvent = { msg -> viewModel.appendGlobalVisionLog(msg) },
            onClose = { viewModel.closeGlobalVision() }
        )
        return
    }

    if (isEvolutionOpen) {
        com.example.ui.components.AutonomousEvolutionScreen(
            store = evolutionStore,
            diagnostics = evolutionDiagnostics,
            isSchedulerActive = evolutionSchedulerActive,
            isBusy = evolutionBusy,
            statusBanner = evolutionStatusBanner,
            onStartScheduler = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.startEvolutionScheduler()
            },
            onStopScheduler = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.stopEvolutionScheduler()
            },
            onRunCycleNow = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.runEvolutionCycleNow()
            },
            onRefreshDiagnostics = { viewModel.refreshEvolutionDiagnostics() },
            onResearchAndLearn = { q ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.researchAndLearnEvolution(q)
            },
            onVerifyKnowledge = { id ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.verifyEvolutionKnowledge(id)
            },
            onAskGrounded = { q ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.askEvolutionGrounded(q)
            },
            onRemember = { cat, content, imp ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.rememberEvolution(cat, content, imp)
            },
            onProposeUpgrade = { comp, desc ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.proposeEvolutionUpgrade(comp, desc)
            },
            onApproveProposal = { id ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.setEvolutionProposalApproval(id, true)
            },
            onRejectProposal = { id ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.setEvolutionProposalApproval(id, false)
            },
            onCreateBackup = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.createEvolutionSnapshotBackup()
            },
            onRollbackBackup = { id ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.rollbackEvolutionBackup(id)
            },
            onClose = { viewModel.closeEvolutionEngine() }
        )
        return
    }

    val isDarkBar = themeLook != CelestraThemeLook.LIGHT
    val isPhoneFrameTheme = themeLook == CelestraThemeLook.IPHONE_17 || themeLook == CelestraThemeLook.IPHONE
    val showLegacyScaffoldTopBar = isStudioOpen || isPhoneFrameTheme
    val topBarBg = if (isDarkBar) Color(0xFF0B0714) else Color.White
    val gearTint = if (isDarkBar) Color(0xFF38BDF8) else CelestraCyanDark

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = if (isDarkBar) Color(0xFF0B0714) else Color.White,
        topBar = {
            if (showLegacyScaffoldTopBar) {
                // Top Bar for Studio / iPhone frame modes
                TopAppBar(
                    navigationIcon = {
                        CelestraHomeIconButton(
                            isThinking = isGeneratingResponse || isV6Typing,
                            isDarkBar = isDarkBar,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                showSettingsDialog = false
                                showCybersecurityDialog = false
                                showSuperReasoningDialog = false
                                viewModel.goToCelestraHome()
                            },
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    },
                    title = {},
                    actions = {
                        com.example.ui.components.CelestraThemeTogglePill(
                            isDarkTheme = isDarkBar,
                            onToggleTheme = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.toggleLightDarkTheme()
                            }
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        IconButton(
                            onClick = { showSettingsDialog = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("settings_gear_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "Settings",
                                tint = gearTint,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = topBarBg
                    ),
                    modifier = Modifier.statusBarsPadding()
                )
            }
        },
        modifier = modifier
            .fillMaxSize()
            .testTag("celestra_main_scaffold")
    ) { innerPadding ->
        if (isStudioOpen) {
            CreativeStudioScreen(
                activeTab = activeStudioTab,
                prompt = studioPrompt,
                aspectRatio = studioAspectRatio,
                filterPreset = studioFilterPreset,
                useProModel = studioUseProModel,
                imageInputUri = studioImageInputUri,
                durationSeconds = studioDurationSeconds,
                movieSceneCount = studioMovieSceneCount,
                includeLetterbox = studioIncludeLetterbox,
                narrateMovie = studioNarrateMovie,
                videoInfo = studioVideoInfo,
                videoEditConfig = studioVideoEditConfig,
                aiEditPrompt = studioAiEditPrompt,
                editedVideoUri = studioEditedVideoUri,
                movieProject = studioMovieProject,
                statusText = studioStatusText,
                isGenerating = studioIsGenerating,
                latestResult = studioLatestResult,
                gallery = studioGallery,
                onClose = { viewModel.closeStudio() },
                onSelectTab = { viewModel.setStudioTab(it) },
                onPromptChange = { viewModel.onStudioPromptChange(it) },
                onAspectRatioChange = { viewModel.setStudioAspectRatio(it) },
                onFilterChange = { viewModel.setStudioFilterPreset(it) },
                onToggleProModel = { viewModel.setStudioUseProModel(it) },
                onSetImageInputUri = { viewModel.setStudioImageInputUri(it) },
                onDurationChange = { viewModel.setStudioDurationSeconds(it) },
                onMovieSceneCountChange = { viewModel.setStudioMovieSceneCount(it) },
                onToggleLetterbox = { viewModel.setStudioIncludeLetterbox(it) },
                onToggleNarrateMovie = { viewModel.setStudioNarrateMovie(it) },
                onLoadVideoIntoEditor = { viewModel.loadVideoIntoEditor(it) },
                onAiEditPromptChange = { viewModel.onStudioAiEditPromptChange(it) },
                onApplyAiVideoEdit = { viewModel.applyAiVideoEditInstruction() },
                onUpdateVideoConfig = { viewModel.updateVideoEditConfig(it) },
                onRenderEditedVideo = { viewModel.renderEditedVideo() },
                onWriteMovieScript = { viewModel.generateMovieScriptOnly() },
                onRenderMovie = { viewModel.renderStudioMovie() },
                onUpdateMovieScene = { idx, vp, sub -> viewModel.updateMovieScene(idx, visualPrompt = vp, subtitleText = sub) },
                onRegenerateMovieScene = { idx -> viewModel.regenerateMovieScene(idx) },
                onSpeakMovieNarration = { proj -> viewModel.speakMovieNarration(proj) },
                onGenerateMedia = { viewModel.generateStudioMedia() },
                onSaveMedia = { uri, isVideo, hint ->
                    viewModel.saveMediaToPhoneGallery(uri, isVideo, hint) { resultMsg ->
                        scope.launch { snackbarHostState.showSnackbar(resultMsg) }
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            )
        } else {
            if (isPhoneFrameTheme) {
                Iphone17AssistantScreen(
                    messages = chatMessages,
                    currentInput = currentInput,
                    themeLook = themeLook,
                    clockTime = clockTime,
                    isOnline = isOnline && !offlineModeEnabled,
                    isListening = isListening,
                    voiceRmsLevel = voiceRmsLevel,
                    isGenerating = isGeneratingResponse,
                    loadingStep = loadingStep,
                    fireworksEnabled = fireworksEnabled,
                    activeFireworksSessionId = activeFireworksSessionId,
                    isCameraOpen = isCameraOpen,
                    wakeListeningEnabled = wakeListeningEnabled,
                    userDisplayName = userDisplayName,
                    showAskNamePrompt = showAskNamePrompt,
                    onSaveLocalUserName = { viewModel.saveLocalUserName(it) },
                    onDismissAskNamePrompt = { viewModel.dismissAskNamePrompt() },
                    onSignInWithGoogle = launchGoogleSignIn,
                    onInputChange = { viewModel.onInputChange(it) },
                    onSendMessage = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.sendMessage()
                    },
                    onStartVoice = startVoiceWithPermission,
                    onStopVoice = { viewModel.stopVoiceInput() },
                    onSpeakResponse = { text ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.speakText(text)
                    },
                    onToggleCamera = { open -> viewModel.toggleCamera(open) },
                    onDetectBitmap = { bmp ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.detectCapturedBitmapInChat(bmp, userQuestion = currentInput)
                    },
                    onUploadPhoto = { uri ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.detectUploadedPhotoUriInChat(uri, userQuestion = currentInput)
                    },
                    onSaveMedia = { uri, isVideo, hint ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.saveMediaToPhoneGallery(uri, isVideo, hint) { resultMsg ->
                            scope.launch { snackbarHostState.showSnackbar(resultMsg) }
                        }
                    },
                    onRegenerateMedia = { rawPrompt ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.regenerateMediaPrompt(rawPrompt)
                    },
                    onEditImage = { imgUri, promptText ->
                        viewModel.openStudio(tab = StudioTab.IMAGE, prefillPrompt = promptText, imageUri = imgUri)
                    },
                    onEditVideo = { videoUri ->
                        viewModel.openStudio(tab = StudioTab.EDITOR, videoUri = videoUri)
                    },
                    onOpenMovieDirector = {
                        viewModel.openStudio(tab = StudioTab.MOVIE)
                    },
                    onRetryInvisibleImage = { messageId, rawPrompt ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.retryImageInChat(messageId, rawPrompt)
                    },
                    onSubmitFeedback = { messageId, question, isHelpful, note, regenerateStraight ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.submitAnswerFeedback(
                            messageId = messageId,
                            question = question,
                            isHelpful = isHelpful,
                            feedbackNote = note,
                            regenerateStraight = regenerateStraight
                        )
                    },
                    onCopySuccess = { note ->
                        scope.launch { snackbarHostState.showSnackbar(note) }
                    },
                    liveTypingDraft = liveTypingDraft,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                )
            } else {
                CelestraV6UnifiedScreen(
                    store = v6UnifiedStore,
                    isTyping = isV6Typing,
                    isListeningVoice = isV6ListeningVoice,
                    wakeListeningEnabled = wakeListeningEnabled,
                    edgeTelemetry = edgeTelemetry,
                    activeTaskCategory = v6ActiveTaskCategory,
                    isOffline = !isOnline || offlineModeEnabled,
                    mediaRenderProgress = v6MediaRenderProgress,
                    mediaRenderLabel = v6MediaRenderLabel,
                    googleOrLocalName = userDisplayName,
                    isCreatorMode = isCreatorMode,
                    isDarkTheme = isDarkBar,
                    showAskNamePrompt = showAskNamePrompt,
                    onSaveLocalUserName = { viewModel.saveLocalUserName(it) },
                    onDismissAskNamePrompt = { viewModel.dismissAskNamePrompt() },
                    onSignInWithGoogle = launchGoogleSignIn,
                    onToggleWakeListening = { enabled ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.toggleWakeListening(enabled)
                    },
                    onSaveMediaToGallery = { uri, isVideo, title ->
                        viewModel.saveV6MediaToGallery(uri, isVideo, title)
                    },
                    onEditImageInChat = { uri, instruction ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.editImageInV6(uri, instruction)
                    },
                    onAnimateImageInChat = { uri, prompt ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.animateImageToVideoInV6(uri, prompt)
                    },
                    onRetryImageGeneration = { bubbleTime, prompt ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.retryImageGenerationV6(bubbleTime, prompt)
                    },
                    isStandaloneOverlay = false,
                    onSendMessage = { msg ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.sendV6Message(msg)
                    },
                    onSendImage = { uri, caption ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.sendV6Image(uri, caption)
                    },
                    onSendDocument = { uri, question ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.analyzeUploadedDocumentV6(uri, question)
                    },
                    onStartVoiceInput = { viewModel.startV6VoiceInput() },
                    orbState = orbState,
                    orbAudioLevel = orbAudioLevel,
                    isLiveConversationActive = isLiveConversationActive,
                    liveUserTranscript = liveUserTranscript,
                    liveAssistantTranscript = liveAssistantTranscript,
                    liveVoiceError = liveVoiceError,
                    voiceSettingsState = voiceSettingsState,
                    activeEmotionTone = activeEmotionTone,
                    activeLaughterStyle = activeLaughterStyle,
                    onToggleLiveConversation = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.toggleLiveConversation()
                    },
                    onInterruptSpeech = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.interruptSpeechNow()
                    },
                    onEndLiveConversation = { viewModel.stopLiveConversation() },
                    onUpdateVoiceVolume = { viewModel.updateVoiceVolume(it) },
                    onPreviewNaturalLaughter = { viewModel.playNaturalLaughterReaction() },
                    onShareLiveCameraFrame = { bmp -> viewModel.sendLiveCameraFrame(bmp) },
                    onOpenVoiceSettings = { showSettingsDialog = true },
                    onToggleTheme = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.toggleLightDarkTheme()
                    },
                    onNewSession = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.startNewV6Session()
                    },
                    onClearChat = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.clearV6Chat()
                    },
                    globalControlState = globalControlState,
                    onRefreshCloudControl = { viewModel.refreshCloudControlStatus() },
                    fireworksEnabled = fireworksEnabled,
                    activeFireworksSessionId = activeFireworksSessionId,
                    festiveEffectiveMode = effectiveFestiveMode,
                    festiveBannerDismissed = festiveBannerDismissed,
                    onDismissFestiveBanner = { viewModel.dismissFestiveBanner() },
                    onPlayChristmasChime = { viewModel.playChristmasChime() },
                    onTriggerNewYearFireworks = { viewModel.triggerFireworksShow() },
                    onRetryVideoGeneration = { bubbleTime, prompt ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.retryVideoGenerationV6(bubbleTime, prompt)
                    },
                    activeLanguageBadge = activeLangBadge,
                    speechLimitationNotice = speechCapabilityNotice,
                    sharedMultimodalContext = sharedMultimodalContext,
                    onCancelSyncWorkflow = { viewModel.cancelActiveMultimodalWorkflow() },
                    onOpenSyncedWorld = { worldType ->
                        viewModel.selectV3World(worldType)
                        viewModel.openV3Quantum()
                    },
                    voiceLatencyState = voiceLatencyState,
                    onRefreshLatencyMetrics = { viewModel.refreshVoiceLatencyMetrics() },
                    voiceQueueState = voiceQueueState,
                    onPauseSpeech = { viewModel.pauseSpeech() },
                    onResumeSpeech = { viewModel.resumeSpeech() },
                    onRetrySpeech = { viewModel.retryLastSpeech() },
                    onDismissSpeechError = { viewModel.dismissSpeechError() },
                    onOpenNavigation = { viewModel.openNavigationDashboard() },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
fun GeminiChatScreen(
    messages: List<ChatMessage>,
    currentInput: String,
    isDarkMode: Boolean,
    fireworksEnabled: Boolean,
    activeFireworksSessionId: String?,
    onInputChange: (String) -> Unit,
    onSendMessage: () -> Unit,
    onStartVoice: () -> Unit,
    onStopVoice: () -> Unit = {},
    onSpeakResponse: (String) -> Unit,
    isCameraOpen: Boolean,
    onToggleCamera: (Boolean) -> Unit,
    onDetectBitmap: (Bitmap) -> Unit,
    onUploadPhoto: (Uri) -> Unit,
    onSaveMedia: (String, Boolean, String) -> Unit = { _, _, _ -> },
    onRegenerateMedia: (String) -> Unit = {},
    onEditImage: (String, String) -> Unit = { _, _ -> },
    onEditVideo: (String) -> Unit = {},
    onOpenMovieDirector: () -> Unit = {},
    onRetryInvisibleImage: (String, String) -> Unit = { _, _ -> },
    onSubmitFeedback: (String, String, Boolean, String, Boolean) -> Unit = { _, _, _, _, _ -> },
    onCopySuccess: (String) -> Unit = {},
    isListening: Boolean,
    voiceRmsLevel: Float = 0f,
    isGenerating: Boolean,
    loadingStep: String = "",
    wakeListeningEnabled: Boolean = false,
    userDisplayName: String = "Friend",
    showAskNamePrompt: Boolean = false,
    onSaveLocalUserName: (String) -> Unit = {},
    onDismissAskNamePrompt: () -> Unit = {},
    onSignInWithGoogle: () -> Unit = {},
    liveTypingDraft: com.example.util.LiveTypingDraft? = null,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    var fullScreenProofImage by remember { mutableStateOf<ProofImage?>(null) }

    if (fullScreenProofImage != null) {
        FullScreenImageViewerDialog(
            proofImage = fullScreenProofImage!!,
            onDismiss = { fullScreenProofImage = null },
            onSaveClick = { url ->
                onSaveMedia(url, false, fullScreenProofImage?.caption ?: "celestra_proof")
            }
        )
    }

    LaunchedEffect(messages.size, isGenerating) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    val screenBg = if (isDarkMode) {
        Brush.verticalGradient(listOf(Color(0xFF050814), Color(0xFF0B1326), Color(0xFF070C18)))
    } else {
        Brush.verticalGradient(listOf(CelestraBgTop, CelestraBg, CelestraBgBottom))
    }

    val historyBg = if (isDarkMode) Color(0xFF0E172B) else Color(0xF5F7FCFF)
    val historyBorder = if (isDarkMode) Color(0x4438BDF8) else CelestraBorder

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(screenBg)
            .imePadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("gemini_chat_screen")
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(historyBg)
                .border(1.dp, historyBorder, RoundedCornerShape(18.dp))
        ) {
            if (messages.isEmpty() && !isGenerating) {
                CelestraHomeHero(
                    userName = userDisplayName,
                    isDarkSurface = isDarkMode,
                    showAskNamePrompt = showAskNamePrompt,
                    onSaveName = onSaveLocalUserName,
                    onDismissAskName = onDismissAskNamePrompt,
                    onSignInWithGoogle = onSignInWithGoogle,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp)
                        .testTag("chat_message_history"),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(messages, key = { it.id }) { msg ->
                        val idx = messages.indexOf(msg)
                        val resolvedQuestion = msg.questionForFeedback ?: if (msg.sender == Sender.CELESTRA && idx > 0) {
                            messages.subList(0, idx).lastOrNull { it.sender == Sender.USER }?.text ?: ""
                        } else {
                            ""
                        }
                        ChatBubbleItem(
                            message = msg,
                            questionContext = resolvedQuestion,
                            isGenerating = isGenerating,
                            fireworksEnabled = fireworksEnabled,
                            onSpeak = { onSpeakResponse(msg.text) },
                            onImageClick = { proof -> fullScreenProofImage = proof },
                            onSaveMedia = onSaveMedia,
                            onRegenerateMedia = onRegenerateMedia,
                            onEditImage = onEditImage,
                            onEditVideo = onEditVideo,
                            onOpenMovieDirector = onOpenMovieDirector,
                            onRetryInvisibleImage = onRetryInvisibleImage,
                            onSubmitFeedback = onSubmitFeedback,
                            onCopySuccess = onCopySuccess
                        )
                    }

                    if (isGenerating && loadingStep.isNotBlank()) {
                        item(key = "generating_indicator") {
                            CelestraSpinningGlobeIndicator(
                                loadingStep = loadingStep,
                                isDarkSurface = isDarkMode
                            )
                        }
                    }
                }
            }

            if (fireworksEnabled) {
                MiddleChatFireworksOverlay(
                    fireworksSessionId = activeFireworksSessionId,
                    modifier = Modifier.matchParentSize()
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Single Meta-AI Bottom Bar ([Ask anything...] [Single Camera Icon] [Send >] or Voice Blue Circle)
        MetaAiComposerBar(
            currentInput = currentInput,
            isListening = isListening,
            voiceRmsLevel = voiceRmsLevel,
            isGenerating = isGenerating,
            isCameraOpen = isCameraOpen,
            isDarkSurface = isDarkMode,
            wakeListeningEnabled = wakeListeningEnabled,
            onInputChange = onInputChange,
            onSendMessage = onSendMessage,
            onToggleCamera = onToggleCamera,
            onDetectBitmap = onDetectBitmap,
            onUploadPhoto = onUploadPhoto,
            onStartVoice = onStartVoice,
            onStopVoice = onStopVoice,
            liveTypingDraft = liveTypingDraft
        )
    }
}

@Composable
fun ChatBubbleItem(
    message: ChatMessage,
    questionContext: String = "",
    isGenerating: Boolean = false,
    fireworksEnabled: Boolean = true,
    onSpeak: () -> Unit,
    onImageClick: (ProofImage) -> Unit = {},
    onSaveMedia: (String, Boolean, String) -> Unit = { _, _, _ -> },
    onRegenerateMedia: (String) -> Unit = {},
    onEditImage: (String, String) -> Unit = { _, _ -> },
    onEditVideo: (String) -> Unit = {},
    onOpenMovieDirector: () -> Unit = {},
    onRetryInvisibleImage: (String, String) -> Unit = { _, _ -> },
    onSubmitFeedback: (String, String, Boolean, String, Boolean) -> Unit = { _, _, _, _, _ -> },
    onCopySuccess: (String) -> Unit = {}
) {
    val isCelestra = message.sender == Sender.CELESTRA
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    val showCelebrationFireworks = isCelestra && message.showFireworks && fireworksEnabled

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isCelestra) Alignment.Start else Alignment.End
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (isCelestra) Arrangement.Start else Arrangement.End,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (isCelestra) {
                CelestraCrossLogo(sizeDp = 18, isThinking = false)
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = if (isCelestra) "CELESTRA" else "YOU",
                color = if (isCelestra) CelestraCyan else CelestraEmerald,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                letterSpacing = 1.sp
            )
            if (isCelestra) {
                IconButton(
                    onClick = onSpeak,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = "Listen to answer",
                        tint = CelestraCyan,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        val bubbleShape = RoundedCornerShape(
            topStart = 14.dp,
            topEnd = 14.dp,
            bottomStart = if (isCelestra) 4.dp else 14.dp,
            bottomEnd = if (isCelestra) 14.dp else 4.dp
        )

        val bubbleBg = when {
            showCelebrationFireworks -> Color(0xFF0A1026)
            isCelestra -> Color.White
            else -> CelestraBgBottom
        }
        val bubbleBorder = when {
            showCelebrationFireworks -> Color(0xFFFFD60A)
            isCelestra -> CelestraBorder
            else -> CelestraBorderActive.copy(alpha = 0.5f)
        }
        val primaryTextColor = if (showCelebrationFireworks) Color.White else CelestraTextPrimary
        val secondaryTextColor = if (showCelebrationFireworks) Color(0xFFCBD5E1) else CelestraTextSecondary

        val parsedPayload = remember(message.text) {
            if (isCelestra) CelestraImageOutputProcessor.parseAssistantImagePayload(message.text)
            else com.example.util.ParsedChatImageContent(cleanText = message.text, imageSource = null)
        }
        val safeImageUrl = message.imageUrl?.takeIf { it.isNotBlank() } ?: parsedPayload.imageSource
        val displayBubbleText = parsedPayload.cleanText
        val isImageStateActive = message.imageGenState == CelestraImageOutputProcessor.STATE_PREPARING ||
            message.imageGenState == CelestraImageOutputProcessor.STATE_GENERATING
        val isImageStateFailed = message.imageGenState == CelestraImageOutputProcessor.STATE_FAILED
        val isGeneratedVideo = !message.videoUrl.isNullOrBlank() || message.videoFrameUris.isNotEmpty()
        val isGeneratedImage = (message.moduleTag == "Generated Image" || parsedPayload.imageSource != null) && !safeImageUrl.isNullOrBlank()
        val useWideBubble = isGeneratedImage || isImageStateActive || isImageStateFailed

        Box(
            modifier = Modifier
                .then(
                    if (useWideBubble) {
                        Modifier.fillMaxWidth().widthIn(max = 460.dp)
                    } else {
                        Modifier.widthIn(max = 360.dp)
                    }
                )
                .clip(bubbleShape)
                .background(bubbleBg)
                .border(
                    width = if (showCelebrationFireworks) 1.5.dp else 1.dp,
                    color = bubbleBorder,
                    shape = bubbleShape
                )
        ) {
            // Section 7: Automatic Fireworks & Twinkling Sparks INSIDE happy CELESTRA reply bubble
            if (showCelebrationFireworks) {
                BubbleFireworksOverlay(
                    messageId = message.id,
                    modifier = Modifier
                        .matchParentSize()
                        .testTag("bubble_fireworks_overlay")
                )
            }

            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!message.moduleTag.isNullOrBlank() && !isGeneratedImage && !isImageStateActive && !isImageStateFailed) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (showCelebrationFireworks) Color(0x33FFD60A) else CelestraSurfaceVariant)
                            .border(
                                1.dp,
                                if (showCelebrationFireworks) Color(0x88FFD60A) else CelestraBorder,
                                RoundedCornerShape(6.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = message.moduleTag,
                            color = if (showCelebrationFireworks) Color(0xFFFFD60A) else CelestraCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // User captured or uploaded photo
                if (!message.capturedPhotoUri.isNullOrBlank()) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(Uri.parse(message.capturedPhotoUri))
                            .crossfade(true)
                            .build(),
                        contentDescription = "Uploaded or captured photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 140.dp, max = 240.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, CelestraBorder, RoundedCornerShape(10.dp))
                            .clickable {
                                onImageClick(ProofImage(message.capturedPhotoUri, "Analyzed Photo"))
                            }
                    )
                }

                // Visual media or clear proof pictures directly in chat display (Image FIRST, then short caption below)
                if (isGeneratedVideo) {
                    CelestraInlineVideoPlayer(
                        videoUrl = message.videoUrl,
                        frameUris = message.videoFrameUris,
                        durationSeconds = message.videoDurationSeconds,
                        styleLabel = message.mediaStyleLabel,
                        promptText = displayBubbleText.ifBlank { message.mediaPrompt ?: "Generated video" },
                        onSaveVideoClick = { uri -> onSaveMedia(uri, true, displayBubbleText) },
                        onRegenerateClick = { onRegenerateMedia(message.mediaPrompt ?: displayBubbleText) },
                        onEditVideoClick = { uri -> onEditVideo(uri) },
                        onOpenMovieDirectorClick = if (message.moduleTag == "AI Movie") onOpenMovieDirector else null
                    )
                } else if (isImageStateActive) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(CelestraSurfaceVariant)
                            .border(1.dp, CelestraBorder, RoundedCornerShape(12.dp))
                            .padding(14.dp)
                            .testTag("chat_image_loading_card"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            color = CelestraCyan,
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.5.dp
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = if (message.imageGenState == CelestraImageOutputProcessor.STATE_PREPARING) {
                                    "Preparing image..."
                                } else {
                                    "Generating image..."
                                },
                                color = primaryTextColor,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            val activePrompt = message.mediaPrompt ?: displayBubbleText
                            if (activePrompt.isNotBlank()) {
                                Text(
                                    text = activePrompt,
                                    color = secondaryTextColor,
                                    fontSize = 12.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                } else if (isImageStateFailed) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0x1FEF4444))
                            .border(1.dp, Color(0x66EF4444), RoundedCornerShape(12.dp))
                            .padding(14.dp)
                            .testTag("chat_image_failed_card"),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.BrokenImage,
                                contentDescription = "Image generation failed",
                                tint = Color(0xFFEF4444),
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Image generation failed",
                                color = Color(0xFFEF4444),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = message.imageErrorMessage?.takeIf { it.isNotBlank() }
                                ?: displayBubbleText.ifBlank { "Unable to generate this image right now." },
                            color = primaryTextColor,
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        )
                        OutlinedButton(
                            onClick = {
                                onRetryInvisibleImage(
                                    message.id,
                                    message.mediaPrompt ?: displayBubbleText.ifBlank { message.text }
                                )
                            },
                            border = BorderStroke(1.dp, CelestraCyan),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("chat_image_retry_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Retry image generation",
                                tint = CelestraCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Retry generation",
                                color = CelestraCyan,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                } else if (isGeneratedImage && safeImageUrl != null) {
                    GeneratedImageDisplay(
                        imageUrl = safeImageUrl,
                        promptText = displayBubbleText.ifBlank { message.mediaPrompt ?: "Generated image" },
                        styleLabel = message.mediaStyleLabel,
                        onImageClick = onImageClick,
                        onSaveClick = { onSaveMedia(safeImageUrl, false, displayBubbleText.ifBlank { message.mediaPrompt ?: "celestra_image" }) },
                        onRegenerateClick = { onRegenerateMedia(message.mediaPrompt ?: displayBubbleText) },
                        onEditClick = { onEditImage(safeImageUrl, message.mediaPrompt ?: displayBubbleText) },
                        onImageLoadFailed = { onRetryInvisibleImage(message.id, message.mediaPrompt ?: displayBubbleText) }
                    )
                } else {
                    val inlineProofPics = message.proofImages.ifEmpty {
                        listOfNotNull(safeImageUrl?.let { ProofImage(it, "Visual Proof") })
                    }
                    if (inlineProofPics.isNotEmpty()) {
                        ProofPicturesDisplay(
                            proofImages = inlineProofPics,
                            onImageClick = onImageClick
                        )
                    }
                }

                // Direct Complete Answer (or Short Caption below generated image)
                if (displayBubbleText.isNotBlank() && !isImageStateFailed && !isImageStateActive) {
                    Text(
                        text = displayBubbleText,
                        color = primaryTextColor,
                        fontSize = if (isGeneratedImage) 14.sp else 15.sp,
                        fontWeight = if (isCelestra) FontWeight.Medium else FontWeight.Normal,
                        lineHeight = if (isGeneratedImage) 20.sp else 22.sp
                    )
                }

                // Section 12: Highlighted Copyable Box for WhatsApp Messages, Business Letters, or Code Blocks
                if (isCelestra && !message.draftCopyText.isNullOrBlank()) {
                    val isCodeCopy = message.moduleTag == "Code Assistant"
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isCodeCopy) Color(0xFF0F172A) else Color(0xFFF0F9FF))
                            .border(1.dp, Color(0xFF38BDF8), RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = message.draftCopyText,
                            color = if (isCodeCopy) Color(0xFFE2E8F0) else CelestraTextPrimary,
                            fontFamily = if (isCodeCopy) FontFamily.Monospace else FontFamily.Default,
                            fontSize = 13.sp,
                            lineHeight = 19.sp
                        )
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(message.draftCopyText))
                                onCopySuccess(
                                    if (isCodeCopy) "Code copied to clipboard!"
                                    else "Message copied! Paste in WhatsApp."
                                )
                            },
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, if (isCodeCopy) Color(0xFF38BDF8) else CelestraCyanDark),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("copy_draft_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = if (isCodeCopy) "Copy code" else "Copy drafted message",
                                tint = if (isCodeCopy) Color(0xFF38BDF8) else CelestraCyanDark,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isCodeCopy) "Copy Code" else "Copy Message",
                                color = if (isCodeCopy) Color(0xFF38BDF8) else CelestraCyanDark,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Inline Verified Proof Excerpts & Source Card
                val hasInlineProof = message.proofItems.isNotEmpty() ||
                    !message.proofText.isNullOrBlank() ||
                    !message.sourceUrl.isNullOrBlank()

                if (isCelestra && hasInlineProof) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(CelestraEmeraldDark)
                            .border(1.dp, CelestraEmerald.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Verified,
                                contentDescription = "Verified Proof",
                                tint = CelestraEmerald,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Verified Proof",
                                color = CelestraEmerald,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (message.proofItems.isNotEmpty()) {
                            message.proofItems.forEach { item ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color.White.copy(alpha = 0.72f))
                                        .padding(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = item.sourceTitle,
                                        color = CelestraCyan,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.summary,
                                        color = CelestraTextPrimary,
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp
                                    )
                                }
                            }
                        } else if (!message.proofText.isNullOrBlank() && message.proofText != message.text) {
                            Text(
                                text = message.proofText,
                                color = CelestraTextSecondary,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )
                        }

                        if (!message.sourceUrl.isNullOrBlank()) {
                            TextButton(
                                onClick = {
                                    DeviceAppLauncher.launchUriWithFallback(context, message.sourceUrl, null)
                                },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = "Open external reference",
                                    tint = CelestraCyan,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Open Reference",
                                    color = CelestraCyan,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                // Sections 11-13: Clear Deep-Link Action Button + HTTPS Fallback + Visible Search URL
                if (isCelestra && !message.actionUri.isNullOrBlank()) {
                    Button(
                        onClick = {
                            DeviceAppLauncher.launchUriWithFallback(
                                context = context,
                                primaryUri = message.actionUri,
                                fallbackUri = message.fallbackActionUri
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CelestraCyanDark),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("chat_action_launch_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = message.actionLabel ?: "Open Action",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = message.actionLabel ?: "OPEN NOW",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (!message.displayUrl.isNullOrBlank()) {
                        Text(
                            text = message.displayUrl,
                            color = if (showCelebrationFireworks) Color(0xFF38BDF8) else CelestraCyan,
                            fontSize = 11.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clickable {
                                    DeviceAppLauncher.launchUriWithFallback(context, message.displayUrl, null)
                                }
                                .padding(vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}
