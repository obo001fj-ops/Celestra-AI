package com.example.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.AssistantSection
import com.example.ui.components.CelestraFooter
import com.example.ui.components.CelestraHeader
import com.example.ui.components.CelestraStatusBanner
import com.example.ui.components.StudioScreen
import com.example.ui.components.SatelliteScreen
import com.example.ui.components.CommandCenterGrid
import com.example.ui.components.GlobalIntelligenceLinkSection
import com.example.ui.components.MemorySection
import com.example.ui.components.SystemModuleSection
import com.example.ui.components.VisionSection
import com.example.ui.theme.CelestraBg
import com.example.ui.theme.CelestraBorder
import com.example.ui.theme.CelestraCyan
import com.example.ui.theme.CelestraCyanDark
import com.example.ui.theme.CelestraEmerald
import com.example.ui.theme.CelestraEmeraldDark
import com.example.ui.theme.CelestraSurface
import com.example.ui.theme.CelestraSurfaceElevated
import com.example.ui.theme.CelestraSurfaceVariant
import com.example.ui.theme.CelestraTextMuted
import kotlinx.coroutines.launch

@Composable
fun CelestraScreen(
    viewModel: CelestraViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val currentTab by viewModel.currentNavTab.collectAsStateWithLifecycle()
    val clockTime by viewModel.clockTime.collectAsStateWithLifecycle()
    val systemStatus by viewModel.systemStatus.collectAsStateWithLifecycle()
    val selectedModule by viewModel.selectedModule.collectAsStateWithLifecycle()

    val apiKeyInput by viewModel.apiKeyInput.collectAsStateWithLifecycle()
    val openAiKeyInput by viewModel.openAiKeyInput.collectAsStateWithLifecycle()
    val openAiModel by viewModel.openAiModel.collectAsStateWithLifecycle()
    val metaKeyInput by viewModel.metaKeyInput.collectAsStateWithLifecycle()
    val anthropicKeyInput by viewModel.anthropicKeyInput.collectAsStateWithLifecycle()
    val tavilyKeyInput by viewModel.tavilyKeyInput.collectAsStateWithLifecycle()
    val searchKeyInput by viewModel.searchKeyInput.collectAsStateWithLifecycle()
    val isConsensusMode by viewModel.isConsensusModeEnabled.collectAsStateWithLifecycle()
    val lagosTime by viewModel.lagosTime.collectAsStateWithLifecycle()
    val learnedCount by viewModel.learnedCount.collectAsStateWithLifecycle()
    val activeKeySource by viewModel.activeKeySource.collectAsStateWithLifecycle()
    val speechOutputEnabled by viewModel.speechOutputEnabled.collectAsStateWithLifecycle()
    val isGeneratingResponse by viewModel.isGeneratingResponse.collectAsStateWithLifecycle()
    val loadingStep by viewModel.loadingStep.collectAsStateWithLifecycle()
    val speechRate by viewModel.speechRate.collectAsStateWithLifecycle()

    val chatMessages by viewModel.chatMessages.collectAsStateWithLifecycle()
    val currentInput by viewModel.currentInput.collectAsStateWithLifecycle()

    val memoryInput by viewModel.memoryInput.collectAsStateWithLifecycle()
    val memorySearchQuery by viewModel.memorySearchQuery.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val memoryFeedback by viewModel.memoryFeedback.collectAsStateWithLifecycle()

    val passwordInput by viewModel.securityPasswordInput.collectAsStateWithLifecycle()
    val passwordAudit by viewModel.passwordAudit.collectAsStateWithLifecycle()
    val hashInput by viewModel.hashInput.collectAsStateWithLifecycle()
    val calculatedHash by viewModel.calculatedHash.collectAsStateWithLifecycle()
    val selectedPort by viewModel.selectedPort.collectAsStateWithLifecycle()

    val isCameraOpen by viewModel.isCameraOpen.collectAsStateWithLifecycle()
    val visionTelemetry by viewModel.visionScanTelemetry.collectAsStateWithLifecycle()
    val visionAnalysisResult by viewModel.visionAnalysisResult.collectAsStateWithLifecycle()
    val isAnalyzingVision by viewModel.isAnalyzingVision.collectAsStateWithLifecycle()

    val isSpeaking by viewModel.voiceManager.isSpeaking.collectAsStateWithLifecycle()
    val isListening by viewModel.voiceManager.isListening.collectAsStateWithLifecycle()

    val securityAuditUrl by viewModel.securityAuditUrl.collectAsStateWithLifecycle()
    val securityAuditMode by viewModel.securityAuditMode.collectAsStateWithLifecycle()
    val securityAuditResult by viewModel.securityAuditResult.collectAsStateWithLifecycle()
    val isSecurityAuditing by viewModel.isSecurityAuditing.collectAsStateWithLifecycle()
    val securityScanStatusStep by viewModel.securityScanStatusStep.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()

    // Back button returns to Command Hub
    BackHandler(enabled = currentTab != CelestraNavTab.COMMAND_HUB) {
        viewModel.navigateToTab(CelestraNavTab.COMMAND_HUB)
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            viewModel.startVoiceInput()
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Audio permission required for speech recognition.")
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = CelestraBg,
        bottomBar = {
            NavigationBar(
                containerColor = CelestraSurface,
                tonalElevation = 8.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .testTag("celestra_bottom_nav")
            ) {
                NavigationBarItem(
                    selected = currentTab == CelestraNavTab.COMMAND_HUB,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.navigateToTab(CelestraNavTab.COMMAND_HUB)
                    },
                    icon = { Icon(Icons.Default.Dashboard, contentDescription = "Command Hub") },
                    label = { Text("Hub", fontSize = 11.sp) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = CelestraCyan,
                        selectedTextColor = CelestraCyan,
                        unselectedIconColor = CelestraTextMuted,
                        unselectedTextColor = CelestraTextMuted,
                        indicatorColor = CelestraSurfaceVariant
                    ),
                    modifier = Modifier.testTag("nav_tab_hub")
                )
                NavigationBarItem(
                    selected = currentTab == CelestraNavTab.ASSISTANT,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.navigateToTab(CelestraNavTab.ASSISTANT)
                    },
                    icon = { Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = "AI Assistant") },
                    label = { Text("Assistant", fontSize = 11.sp) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = CelestraCyan,
                        selectedTextColor = CelestraCyan,
                        unselectedIconColor = CelestraTextMuted,
                        unselectedTextColor = CelestraTextMuted,
                        indicatorColor = CelestraSurfaceVariant
                    ),
                    modifier = Modifier.testTag("nav_tab_assistant")
                )
                NavigationBarItem(
                    selected = currentTab == CelestraNavTab.MODULES,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.navigateToTab(CelestraNavTab.MODULES)
                    },
                    icon = { Icon(Icons.Default.Science, contentDescription = "Modules") },
                    label = { Text("Modules", fontSize = 11.sp) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = CelestraCyan,
                        selectedTextColor = CelestraCyan,
                        unselectedIconColor = CelestraTextMuted,
                        unselectedTextColor = CelestraTextMuted,
                        indicatorColor = CelestraSurfaceVariant
                    ),
                    modifier = Modifier.testTag("nav_tab_modules")
                )
                NavigationBarItem(
                    selected = currentTab == CelestraNavTab.VISION_SCANNER,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.navigateToTab(CelestraNavTab.VISION_SCANNER)
                    },
                    icon = { Icon(Icons.Default.CameraAlt, contentDescription = "Vision") },
                    label = { Text("Vision", fontSize = 11.sp) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = CelestraCyan,
                        selectedTextColor = CelestraCyan,
                        unselectedIconColor = CelestraTextMuted,
                        unselectedTextColor = CelestraTextMuted,
                        indicatorColor = CelestraSurfaceVariant
                    ),
                    modifier = Modifier.testTag("nav_tab_vision")
                )
                NavigationBarItem(
                    selected = currentTab == CelestraNavTab.MEMORY_VAULT,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.navigateToTab(CelestraNavTab.MEMORY_VAULT)
                    },
                    icon = { Icon(Icons.Default.Storage, contentDescription = "Memory") },
                    label = { Text("Memory", fontSize = 11.sp) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = CelestraCyan,
                        selectedTextColor = CelestraCyan,
                        unselectedIconColor = CelestraTextMuted,
                        unselectedTextColor = CelestraTextMuted,
                        indicatorColor = CelestraSurfaceVariant
                    ),
                    modifier = Modifier.testTag("nav_tab_memory")
                )
            }
        },
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .testTag("celestra_main_scaffold")
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Persistent Brand Header
            CelestraHeader()

            AnimatedContent(
                targetState = currentTab,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "tab_transition",
                modifier = Modifier.weight(1f)
            ) { tab ->
                when (tab) {
                    CelestraNavTab.COMMAND_HUB -> {
                        CommandHubContent(
                            clockTime = clockTime,
                            systemStatus = systemStatus,
                            selectedModule = selectedModule,
                            apiKeyInput = apiKeyInput,
                            openAiKeyInput = openAiKeyInput,
                            openAiModel = openAiModel,
                            anthropicKeyInput = anthropicKeyInput,
                            tavilyKeyInput = tavilyKeyInput,
                            searchKeyInput = searchKeyInput,
                            isConsensusMode = isConsensusMode,
                            activeKeySource = activeKeySource,
                            onApiKeyChange = { viewModel.onApiKeyInputChange(it) },
                            onOpenAiKeyChange = { viewModel.onOpenAiKeyChange(it) },
                            onOpenAiModelChange = { viewModel.onOpenAiModelChange(it) },
                            onAnthropicKeyChange = { viewModel.onAnthropicKeyChange(it) },
                            onTavilyKeyChange = { viewModel.onTavilyKeyChange(it) },
                            onSearchKeyChange = { viewModel.onSearchKeyChange(it) },
                            onToggleConsensusMode = { viewModel.toggleConsensusMode() },
                            onSaveApiKey = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.saveApiKey()
                                scope.launch {
                                    snackbarHostState.showSnackbar("All Intelligence API keys saved.")
                                }
                            },
                            onClearApiKey = {
                                viewModel.clearApiKey()
                                scope.launch {
                                    snackbarHostState.showSnackbar("Intelligence API keys removed.")
                                }
                            },
                            onModuleCardClick = { mod ->
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.selectModuleAndNavigate(mod)
                            },
                            onOpenAssistant = {
                                viewModel.navigateToTab(CelestraNavTab.ASSISTANT)
                            },
                            onOpenVision = {
                                viewModel.navigateToTab(CelestraNavTab.VISION_SCANNER)
                            },
                            onOpenMemory = {
                                viewModel.navigateToTab(CelestraNavTab.MEMORY_VAULT)
                            },
                            memoryCount = memories.size
                        )
                    }

                    CelestraNavTab.ASSISTANT -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 900.dp)
                                .padding(16.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            GlobalIntelligenceLinkSection(
                                apiKeyInput = apiKeyInput,
                                onApiKeyChange = { viewModel.onApiKeyInputChange(it) },
                                onSaveApiKey = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.saveApiKey()
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Intelligence keys saved.")
                                    }
                                },
                                onClearApiKey = { viewModel.clearApiKey() },
                                activeKeySource = activeKeySource,
                                openAiKeyInput = openAiKeyInput,
                                onOpenAiKeyChange = { viewModel.onOpenAiKeyChange(it) },
                                openAiModel = openAiModel,
                                onOpenAiModelChange = { viewModel.onOpenAiModelChange(it) },
                                metaKeyInput = metaKeyInput,
                                onMetaKeyChange = { viewModel.onMetaKeyChange(it) },
                                anthropicKeyInput = anthropicKeyInput,
                                onAnthropicKeyChange = { viewModel.onAnthropicKeyChange(it) },
                                tavilyKeyInput = tavilyKeyInput,
                                onTavilyKeyChange = { viewModel.onTavilyKeyChange(it) },
                                searchKeyInput = searchKeyInput,
                                onSearchKeyChange = { viewModel.onSearchKeyChange(it) },
                                isConsensusMode = isConsensusMode,
                                onToggleConsensusMode = { viewModel.toggleConsensusMode() }
                            )

                            AssistantSection(
                                messages = chatMessages,
                                inputText = currentInput,
                                onInputChange = { viewModel.onInputChange(it) },
                                onSendMessage = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.sendMessage()
                                },
                                onStartVoice = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    val hasAudioPerm = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (hasAudioPerm) {
                                        viewModel.startVoiceInput()
                                    } else {
                                        audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                },
                                onSpeakResponse = { text ->
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.speakText(text)
                                },
                                onSelectSuggestion = { prompt ->
                                    viewModel.sendPrompt(prompt)
                                },
                                isSpeaking = isSpeaking,
                                isListening = isListening,
                                isGeneratingResponse = isGeneratingResponse,
                                loadingStep = loadingStep,
                                speechRate = speechRate,
                                onSpeechRateChange = { viewModel.setSpeechRate(it) },
                                speechOutputEnabled = speechOutputEnabled,
                                onToggleSpeechOutput = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.toggleSpeechOutput()
                                },
                                learnedCount = learnedCount,
                                onSaveCorrection = { userQuestion, correction, messageId ->
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.saveLearnedCorrection(userQuestion, correction, messageId)
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Correction saved. I will remember this answer.")
                                    }
                                },
                                onUploadCsv = { fileName, content ->
                                    viewModel.setCsvData(fileName, content)
                                    scope.launch {
                                        snackbarHostState.showSnackbar("CSV loaded: $fileName")
                                    }
                                }
                            )
                            CelestraFooter()
                        }
                    }

                    CelestraNavTab.MODULES -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 900.dp)
                                .padding(16.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            // Sub-module Tab Selector
                            val moduleKeys = listOf("reasoning", "security", "voice")
                            val moduleLabels = listOf("🧠 Intelligence", "🛡 Security", "🎙 Voice")

                            ScrollableTabRow(
                                selectedTabIndex = moduleKeys.indexOf(selectedModule).coerceAtLeast(0),
                                containerColor = CelestraSurfaceVariant,
                                contentColor = CelestraCyan,
                                edgePadding = 8.dp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(1.dp, CelestraBorder, RoundedCornerShape(10.dp))
                            ) {
                                moduleKeys.forEachIndexed { idx, key ->
                                    Tab(
                                        selected = selectedModule == key,
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            viewModel.selectModule(key)
                                        },
                                        text = { Text(moduleLabels[idx], fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                                    )
                                }
                            }

                            SystemModuleSection(
                                selectedModule = selectedModule,
                                passwordInput = passwordInput,
                                passwordAudit = passwordAudit,
                                onPasswordChange = { viewModel.onSecurityPasswordChange(it) },
                                hashInput = hashInput,
                                calculatedHash = calculatedHash,
                                onHashChange = { viewModel.onHashInputChange(it) },
                                selectedPort = selectedPort,
                                onSelectPort = { viewModel.selectPort(it) },
                                securityAuditUrl = securityAuditUrl,
                                onSecurityAuditUrlChange = { viewModel.onSecurityAuditUrlChange(it) },
                                securityAuditMode = securityAuditMode,
                                onSecurityAuditModeChange = { viewModel.onSecurityAuditModeChange(it) },
                                installedApps = installedApps,
                                securityAuditResult = securityAuditResult,
                                isSecurityAuditing = isSecurityAuditing,
                                securityScanStatusStep = securityScanStatusStep,
                                onRunSecurityAudit = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.runWebSecurityAudit()
                                },
                                onRunAllAppsAudit = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.runWebSecurityAudit(scanAllApps = true)
                                },
                                onRunCodeScan = { code ->
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.runCodeSecurityAudit(code)
                                },
                                onClearSecurityAudit = { viewModel.clearSecurityAuditResult() },
                                onTestVoiceSpeak = { viewModel.speakText(it) }
                            )
                            CelestraFooter()
                        }
                    }

                    CelestraNavTab.VISION_SCANNER -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 900.dp)
                                .padding(16.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            VisionSection(
                                isCameraOpen = isCameraOpen,
                                telemetryReadout = visionTelemetry,
                                visionAnalysisResult = visionAnalysisResult,
                                isAnalyzing = isAnalyzingVision,
                                onToggleCamera = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.toggleCamera(it)
                                },
                                onCaptureAndAnalyze = { base64 ->
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.analyzeCameraSnapshot(base64)
                                }
                            )
                            CelestraFooter()
                        }
                    }

                    CelestraNavTab.MEMORY_VAULT -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 900.dp)
                                .padding(16.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            // Header with Android Export / Share button
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                if (memories.isNotEmpty()) {
                                    IconButton(
                                        onClick = {
                                            val exportText = memories.joinToString("\n\n") { m ->
                                                "• ${m.content} (${m.formattedDate()})"
                                            }
                                            shareText(context, exportText, "Export CELESTRA Memories")
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Share,
                                            contentDescription = "Export Memories",
                                            tint = CelestraCyan
                                        )
                                    }
                                }
                            }

                            MemorySection(
                                memoryInput = memoryInput,
                                onMemoryInputChange = { viewModel.onMemoryInputChange(it) },
                                searchQuery = memorySearchQuery,
                                onSearchQueryChange = { viewModel.onMemorySearchQueryChange(it) },
                                memories = memories,
                                feedbackMessage = memoryFeedback,
                                onSaveMemory = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.saveMemory()
                                },
                                onDeleteMemory = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.deleteMemory(it)
                                },
                                onClearAllMemories = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.clearAllMemories()
                                }
                            )
                            CelestraFooter()
                        }
                    }

                    CelestraNavTab.AI_STUDIO -> {
                        val studioPrompt by viewModel.studioPrompt.collectAsStateWithLifecycle()
                        val studioMediaType by viewModel.studioMediaType.collectAsStateWithLifecycle()
                        val studioQuality by viewModel.studioQuality.collectAsStateWithLifecycle()
                        val studioApiUrl by viewModel.studioApiUrl.collectAsStateWithLifecycle()
                        val studioStatusText by viewModel.studioStatusText.collectAsStateWithLifecycle()
                        val studioIsGenerating by viewModel.studioIsGenerating.collectAsStateWithLifecycle()
                        val studioProgress by viewModel.studioProgress.collectAsStateWithLifecycle()
                        val studioLatestResult by viewModel.studioLatestResult.collectAsStateWithLifecycle()
                        val studioGallery by viewModel.studioGallery.collectAsStateWithLifecycle()

                        StudioScreen(
                            prompt = studioPrompt,
                            onPromptChange = { viewModel.onStudioPromptChange(it) },
                            mediaType = studioMediaType,
                            onMediaTypeChange = { viewModel.onStudioMediaTypeChange(it) },
                            quality = studioQuality,
                            onQualityChange = { viewModel.onStudioQualityChange(it) },
                            apiUrl = studioApiUrl,
                            onApiUrlChange = { viewModel.onStudioApiUrlChange(it) },
                            statusText = studioStatusText,
                            isGenerating = studioIsGenerating,
                            progress = studioProgress,
                            latestResult = studioLatestResult,
                            gallery = studioGallery,
                            onGenerate = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.generateStudioMedia()
                            },
                            onClearResult = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.clearStudioResult()
                            }
                        )
                    }

                    CelestraNavTab.SATELLITE -> {
                        SatelliteScreen()
                    }
                }
            }
        }
    }
}

@Composable
fun CommandHubContent(
    clockTime: String,
    systemStatus: com.example.domain.SystemStatus,
    selectedModule: String,
    apiKeyInput: String,
    openAiKeyInput: String = "",
    openAiModel: String = "gpt-5.4",
    anthropicKeyInput: String = "",
    tavilyKeyInput: String = "",
    searchKeyInput: String = "",
    isConsensusMode: Boolean = true,
    activeKeySource: String,
    onApiKeyChange: (String) -> Unit,
    onOpenAiKeyChange: (String) -> Unit = {},
    onOpenAiModelChange: (String) -> Unit = {},
    onAnthropicKeyChange: (String) -> Unit = {},
    onTavilyKeyChange: (String) -> Unit = {},
    onSearchKeyChange: (String) -> Unit = {},
    onToggleConsensusMode: () -> Unit = {},
    onSaveApiKey: () -> Unit,
    onClearApiKey: () -> Unit,
    onModuleCardClick: (String) -> Unit,
    onOpenAssistant: () -> Unit,
    onOpenVision: () -> Unit,
    onOpenMemory: () -> Unit,
    memoryCount: Int
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 900.dp)
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Status Banner
        CelestraStatusBanner(
            clockTime = clockTime,
            systemStatus = systemStatus
        )

        // API Key Manager Panel (Pro System HTML)
        GlobalIntelligenceLinkSection(
            apiKeyInput = apiKeyInput,
            onApiKeyChange = onApiKeyChange,
            onSaveApiKey = onSaveApiKey,
            onClearApiKey = onClearApiKey,
            activeKeySource = activeKeySource,
            openAiKeyInput = openAiKeyInput,
            onOpenAiKeyChange = onOpenAiKeyChange,
            openAiModel = openAiModel,
            onOpenAiModelChange = onOpenAiModelChange,
            anthropicKeyInput = anthropicKeyInput,
            onAnthropicKeyChange = onAnthropicKeyChange,
            tavilyKeyInput = tavilyKeyInput,
            onTavilyKeyChange = onTavilyKeyChange,
            searchKeyInput = searchKeyInput,
            onSearchKeyChange = onSearchKeyChange,
            isConsensusMode = isConsensusMode,
            onToggleConsensusMode = onToggleConsensusMode
        )

        // Section Title
        Text(
            text = "AI Command Center",
            color = CelestraCyan,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
        )

        // 6 Module Cards Grid (Clicking navigates to dedicated native screens)
        CommandCenterGrid(
            selectedModule = selectedModule,
            onModuleSelect = onModuleCardClick
        )

        // Quick Launch Panels
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(13.dp))
                .background(CelestraSurfaceVariant)
                .border(1.dp, CelestraBorder, RoundedCornerShape(13.dp))
                .padding(16.dp)
        ) {
            Column {
                Text(
                    text = "Quick Subsystem Links",
                    color = CelestraCyan,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onOpenAssistant,
                        colors = ButtonDefaults.buttonColors(containerColor = CelestraCyanDark),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Assistant", fontSize = 12.sp, color = Color.White)
                    }

                    Button(
                        onClick = onOpenVision,
                        colors = ButtonDefaults.buttonColors(containerColor = CelestraSurfaceElevated),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp), tint = CelestraCyan)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Vision", fontSize = 12.sp, color = CelestraCyan)
                    }

                    Button(
                        onClick = onOpenMemory,
                        colors = ButtonDefaults.buttonColors(containerColor = CelestraEmeraldDark),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Storage, contentDescription = null, modifier = Modifier.size(16.dp), tint = CelestraEmerald)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Vault ($memoryCount)", fontSize = 12.sp, color = CelestraEmerald)
                    }
                }
            }
        }

        CelestraFooter()
    }
}

fun shareText(context: Context, text: String, title: String) {
    val sendIntent = Intent().apply {
        action = Intent.ACTION_SEND
        putExtra(Intent.EXTRA_TEXT, text)
        type = "text/plain"
    }
    val shareIntent = Intent.createChooser(sendIntent, title)
    context.startActivity(shareIntent)
}
