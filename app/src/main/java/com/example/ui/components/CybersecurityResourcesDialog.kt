package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.api.DefensivePracticeGuide
import com.example.data.api.DefensiveResource
import com.example.data.api.HackingGlossaryTerm
import com.example.data.api.WebSecurityAuditClient
import com.example.domain.AstrelSavedCode
import com.example.domain.AstrelUnlimitedTab
import com.example.domain.CyberBubbleKind
import com.example.domain.CyberChatBubble
import com.example.domain.CyberScanMode
import com.example.domain.SecurityReviewResult
import com.example.ui.theme.AstrelAmber
import com.example.ui.theme.AstrelBg
import com.example.ui.theme.AstrelBodyText
import com.example.ui.theme.AstrelCardBg
import com.example.ui.theme.AstrelCardBorder
import com.example.ui.theme.AstrelChipBg
import com.example.ui.theme.AstrelCodeMint
import com.example.ui.theme.AstrelCyanGlow
import com.example.ui.theme.AstrelDeepOrange
import com.example.ui.theme.AstrelEmerald
import com.example.ui.theme.AstrelInputBg
import com.example.ui.theme.AstrelInputBorder
import com.example.ui.theme.AstrelOrange
import com.example.ui.theme.AstrelRose
import com.example.ui.theme.AstrelSubtleText
import com.example.ui.theme.AstrelTextMuted
import com.example.ui.theme.AstrelViolet
import com.example.util.InstalledAppInfo

@Composable
fun CybersecurityResourcesDialog(
    practiceGuides: List<DefensivePracticeGuide>,
    onlineResources: List<DefensiveResource>,
    glossaryTerms: List<HackingGlossaryTerm> = emptyList(),
    installedApps: List<InstalledAppInfo> = emptyList(),
    securityAuditResult: SecurityReviewResult? = null,
    isSecurityAuditing: Boolean = false,
    securityScanStatusStep: String = "",
    isAstrelBrainThinking: Boolean = false,
    astrelVisionLoading: Boolean = false,
    astrelVisionStatus: String? = null,
    cyberChatBubbles: List<CyberChatBubble> = emptyList(),
    userDisplayName: String = "Friend",
    isCreatorMode: Boolean = false,
    astrelMemories: Map<String, String> = emptyMap(),
    astrelSavedCodes: List<AstrelSavedCode> = emptyList(),
    onSaveAstrelMemory: (String, String) -> Unit = { _, _ -> },
    onDeleteAstrelMemory: (String) -> Unit = {},
    onClearAstrelMemory: () -> Unit = {},
    onSaveAstrelSandboxCode: (String, String) -> Unit = { _, _ -> },
    onRecordAstrelAutoMemory: (String, String) -> Unit = { _, _ -> },
    onPlayAstrelTone: (Double) -> Unit = {},
    onSpeakAstrelText: (String) -> Unit = {},
    onAnalyzeVisionPhoto: (Uri, String) -> Unit = { _, _ -> },
    onOpenLiveCamera: () -> Unit = {},
    onAskCyberQuestion: (String) -> Unit = {},
    onAskGuideInChat: (String) -> Unit,
    onRunHttpsCheck: (String, Boolean, CyberScanMode, Boolean) -> Unit,
    onRunInlineScan: ((String, Boolean, CyberScanMode, Boolean) -> Unit)? = null,
    onRunCodeScan: ((String) -> Unit)? = null,
    onPostLatestToChat: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var activeTab by remember { mutableStateOf(AstrelUnlimitedTab.SCAN) }
    var siteUrlInput by remember { mutableStateOf("Access Bank") }
    var questionInput by remember { mutableStateOf("") }
    var codeInput by remember { mutableStateOf("") }
    var sandboxCodeInput by remember { mutableStateOf("<h2 style='color:#7c5cff'>Hello Sandbox!</h2>\n<p>Running inside CELESTRA v11</p>") }
    var scanMode by remember { mutableStateOf(CyberScanMode.AUTO) }
    var showCodeDrawer by remember { mutableStateOf(false) }
    var showLibraryDrawer by remember { mutableStateOf(false) }
    var showFullDetailsOverlay by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val greetTarget = if (isCreatorMode) "Boss" else userDisplayName.trim().ifBlank { "Friend" }

    val triggerScan: (String, CyberScanMode, Boolean) -> Unit = { target, mode, scanAll ->
        showCodeDrawer = false
        showLibraryDrawer = false
        if (onRunInlineScan != null) {
            onRunInlineScan(target, true, mode, scanAll)
        } else {
            onRunHttpsCheck(target, true, mode, scanAll)
            onDismiss()
        }
    }

    val sendQuestion: () -> Unit = {
        val q = questionInput.trim()
        if (q.isNotBlank()) {
            questionInput = ""
            onAskCyberQuestion(q)
        }
    }

    LaunchedEffect(cyberChatBubbles.size, isSecurityAuditing, isAstrelBrainThinking) {
        val showTyping = isSecurityAuditing || isAstrelBrainThinking
        val totalItems = cyberChatBubbles.size + if (showTyping) 1 else 0
        if (totalItems > 0) {
            listState.animateScrollToItem(totalItems - 1)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(AstrelBg)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 900.dp)
                    .align(Alignment.TopCenter)
            ) {
                // Sticky Top Section: Logo + Short Sub + Input + SCAN NOW + Utility Icons
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(AstrelBg)
                        .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = buildAnnotatedString {
                                    withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.Black)) {
                                        append("CELESTRA ")
                                    }
                                    withStyle(SpanStyle(color = AstrelViolet, fontWeight = FontWeight.Black)) {
                                        append("✦ ASTREL v11")
                                    }
                                },
                                fontSize = 23.sp,
                                letterSpacing = 0.4.sp
                            )
                            Text(
                                text = "Hi $greetTarget 👋 Big Memory • Safe Sandbox • Vision • Sharp Brain.",
                                color = AstrelTextMuted,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            IconButton(
                                onClick = {
                                    showCodeDrawer = !showCodeDrawer
                                    showLibraryDrawer = false
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (showCodeDrawer) AstrelViolet else AstrelCardBg)
                                    .border(1.dp, AstrelCardBorder, RoundedCornerShape(12.dp))
                                    .testTag("astrel_tab_code")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Code,
                                    contentDescription = "Paste Code Security Audit",
                                    tint = Color.White
                                )
                            }
                            IconButton(
                                onClick = { triggerScan("All Installed Apps", CyberScanMode.APP, true) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(AstrelCardBg)
                                    .border(1.dp, AstrelCardBorder, RoundedCornerShape(12.dp))
                                    .testTag("scan_all_apps_offline_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Apps,
                                    contentDescription = "Scan Phone Apps Offline",
                                    tint = AstrelEmerald
                                )
                            }
                            IconButton(
                                onClick = {
                                    showLibraryDrawer = !showLibraryDrawer
                                    showCodeDrawer = false
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (showLibraryDrawer) AstrelViolet else AstrelCardBg)
                                    .border(1.dp, AstrelCardBorder, RoundedCornerShape(12.dp))
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.MenuBook,
                                    contentDescription = "Guides and Glossary",
                                    tint = Color.White
                                )
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(AstrelCardBg)
                                    .border(1.dp, AstrelCardBorder, RoundedCornerShape(12.dp))
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close Cyber Defence",
                                    tint = Color.White
                                )
                            }
                        }
                    }

                    // v9.0 Mode Tabs
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AstrelUnlimitedTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    activeTab = tab
                                    showCodeDrawer = false
                                    showLibraryDrawer = false
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AstrelViolet,
                                    selectedLabelColor = Color.White,
                                    containerColor = AstrelChipBg,
                                    labelColor = AstrelTextMuted
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = AstrelInputBorder,
                                    selectedBorderColor = AstrelViolet
                                ),
                                modifier = Modifier.testTag("astrel_v9_tab_${tab.name.lowercase()}")
                            )
                        }
                    }

                    // Active Tool Panel based on v9.0 Tab
                    when (activeTab) {
                        AstrelUnlimitedTab.CHAT -> Unit

                        AstrelUnlimitedTab.SCAN -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(AstrelCardBg)
                                    .border(1.dp, AstrelCardBorder, RoundedCornerShape(16.dp))
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = siteUrlInput,
                                    onValueChange = { siteUrlInput = it },
                                    placeholder = {
                                        Text(
                                            "Type ANY site or app... e.g. Access Bank",
                                            color = AstrelSubtleText,
                                            fontSize = 15.sp
                                        )
                                    },
                                    textStyle = TextStyle(
                                        color = Color.White,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(
                                        onSearch = {
                                            if (siteUrlInput.isNotBlank() && !isSecurityAuditing) {
                                                triggerScan(siteUrlInput, scanMode, false)
                                            }
                                        }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("defensive_url_input"),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = AstrelInputBg,
                                        unfocusedContainerColor = AstrelInputBg,
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                        focusedBorderColor = AstrelViolet,
                                        unfocusedBorderColor = AstrelInputBorder,
                                        cursorColor = AstrelViolet
                                    ),
                                    shape = RoundedCornerShape(14.dp)
                                )

                                Button(
                                    onClick = { triggerScan(siteUrlInput, scanMode, false) },
                                    enabled = siteUrlInput.isNotBlank() && !isSecurityAuditing,
                                    colors = ButtonDefaults.buttonColors(containerColor = AstrelViolet),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 50.dp)
                                        .testTag("run_defensive_check_button")
                                ) {
                                    Text(
                                        text = "🛡️ SCAN NOW",
                                        color = Color.White,
                                        fontWeight = FontWeight.Black,
                                        fontSize = 17.sp
                                    )
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    CyberScanMode.entries.forEach { mode ->
                                        val selected = scanMode == mode
                                        FilterChip(
                                            selected = selected,
                                            onClick = { scanMode = mode },
                                            label = { Text(mode.label, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = AstrelViolet,
                                                selectedLabelColor = Color.White,
                                                containerColor = AstrelChipBg,
                                                labelColor = AstrelTextMuted
                                            ),
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = true,
                                                selected = selected,
                                                borderColor = AstrelInputBorder,
                                                selectedBorderColor = AstrelViolet
                                            ),
                                            modifier = Modifier.testTag("scan_mode_${mode.name.lowercase()}")
                                        )
                                    }
                                    installedApps.take(3).forEach { app ->
                                        FilterChip(
                                            selected = false,
                                            onClick = {
                                                siteUrlInput = app.appName
                                                scanMode = CyberScanMode.APP
                                                triggerScan(app.appName, CyberScanMode.APP, false)
                                            },
                                            label = { Text("App: ${app.appName}", fontSize = 11.sp) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                containerColor = AstrelChipBg,
                                                labelColor = AstrelEmerald
                                            ),
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = true,
                                                selected = false,
                                                borderColor = AstrelInputBorder
                                            )
                                        )
                                    }
                                }
                            }
                        }

                        AstrelUnlimitedTab.MEMORY -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 330.dp)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                AstrelMemoryPanel(
                                    memories = astrelMemories,
                                    chatCount = cyberChatBubbles.size,
                                    onSaveMemory = onSaveAstrelMemory,
                                    onDeleteMemory = onDeleteAstrelMemory,
                                    onClearAll = onClearAstrelMemory
                                )
                            }
                        }

                        AstrelUnlimitedTab.SANDBOX -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 370.dp)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                AstrelSandboxPanel(
                                    codeInput = sandboxCodeInput,
                                    onCodeInputChange = { sandboxCodeInput = it },
                                    savedCodes = astrelSavedCodes,
                                    onSaveCode = onSaveAstrelSandboxCode,
                                    onRecordAutoMemory = onRecordAstrelAutoMemory,
                                    onAskSharpBrainAboutCode = { code ->
                                        onAskCyberQuestion("Explain and fix or improve this code clearly:\n\n$code")
                                        activeTab = AstrelUnlimitedTab.CHAT
                                    }
                                )
                            }
                        }

                        AstrelUnlimitedTab.VISION -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 370.dp)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                AstrelVisionPanel(
                                    isLoading = astrelVisionLoading,
                                    visionStatus = astrelVisionStatus,
                                    onAnalyzePhoto = { uri, q ->
                                        onAnalyzeVisionPhoto(uri, q)
                                    },
                                    onOpenLiveCamera = onOpenLiveCamera
                                )
                            }
                        }

                        AstrelUnlimitedTab.MAKE -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 350.dp)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                AstrelMakePanel(
                                    userDisplayName = greetTarget,
                                    onPlayTone = onPlayAstrelTone,
                                    onSpeakText = onSpeakAstrelText,
                                    onRecordAutoMemory = onRecordAstrelAutoMemory,
                                    onLoadCodeToSandbox = { loaded ->
                                        sandboxCodeInput = loaded
                                        activeTab = AstrelUnlimitedTab.SANDBOX
                                    }
                                )
                            }
                        }
                    }

                    // Optional expandable Paste Code panel
                    AnimatedVisibility(visible = showCodeDrawer) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(AstrelCardBg)
                                .border(1.dp, AstrelViolet, RoundedCornerShape(14.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = codeInput,
                                onValueChange = { codeInput = it },
                                placeholder = {
                                    Text(
                                        "Optional: Paste HTML / JS / Python code here...",
                                        color = AstrelSubtleText,
                                        fontSize = 13.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                },
                                textStyle = TextStyle(
                                    color = AstrelCodeMint,
                                    fontSize = 13.sp,
                                    fontFamily = FontFamily.Monospace
                                ),
                                minLines = 4,
                                maxLines = 6,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("astrel_code_input"),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = AstrelInputBg,
                                    unfocusedContainerColor = AstrelInputBg,
                                    focusedTextColor = AstrelCodeMint,
                                    unfocusedTextColor = AstrelCodeMint,
                                    focusedBorderColor = AstrelViolet,
                                    unfocusedBorderColor = AstrelInputBorder
                                ),
                                shape = RoundedCornerShape(10.dp)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { codeInput = WebSecurityAuditClient.SAMPLE_VULNERABLE_CODE },
                                    border = BorderStroke(1.dp, AstrelInputBorder),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Sample", color = AstrelTextMuted, fontSize = 12.sp)
                                }
                                Button(
                                    onClick = {
                                        if (onRunCodeScan != null && codeInput.isNotBlank()) {
                                            showCodeDrawer = false
                                            onRunCodeScan(codeInput)
                                        }
                                    },
                                    enabled = codeInput.isNotBlank() && !isSecurityAuditing,
                                    colors = ButtonDefaults.buttonColors(containerColor = AstrelViolet),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("analyze_my_code_button")
                                ) {
                                    Text("Analyze Code", color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // Optional expandable Guides & Glossary drawer
                    AnimatedVisibility(visible = showLibraryDrawer) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 260.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(AstrelCardBg)
                                .border(1.dp, AstrelCardBorder, RoundedCornerShape(14.dp))
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Defensive Guides & Glossary",
                                color = AstrelViolet,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            practiceGuides.forEach { guide ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(AstrelInputBg)
                                        .clickable {
                                            onAskGuideInChat(guide.chatPrompt)
                                            onDismiss()
                                        }
                                        .padding(10.dp)
                                        .testTag("defensive_guide_${guide.id}")
                                ) {
                                    Text(guide.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Text(guide.summary, color = AstrelTextMuted, fontSize = 12.sp)
                                }
                            }
                            glossaryTerms.forEach { entry ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(AstrelInputBg)
                                        .clickable {
                                            showLibraryDrawer = false
                                            onAskCyberQuestion("What is ${entry.term}?")
                                        }
                                        .padding(10.dp)
                                ) {
                                    Text("${entry.term} — ${entry.definition}", color = Color.White, fontSize = 12.sp)
                                }
                            }
                            onlineResources.forEach { res ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(AstrelInputBg)
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        res.title,
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = {
                                        try {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(res.url)))
                                        } catch (_: Exception) {}
                                    }) {
                                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open resource", tint = AstrelEmerald, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                // Middle Scrollable WhatsApp-style Chat Bubble Stream
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .testTag("cyber_chat_bubble_list"),
                    contentPadding = PaddingValues(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(cyberChatBubbles, key = { it.id }) { bubble ->
                        when (bubble.kind) {
                            CyberBubbleKind.USER -> CyberUserBubble(bubble.text)
                            CyberBubbleKind.BOT_TEXT -> CyberBotTextBubble(bubble)
                            CyberBubbleKind.BOT_SCORE_CARD -> CyberBotScoreBubble(bubble)
                            CyberBubbleKind.BOT_SHORT_TABLE -> CyberBotShortTableBubble(
                                bubble = bubble,
                                onCopyCode = { code ->
                                    copyToClipboard(context, code, "Copied security fix")
                                },
                                onOpenFullDetails = if (securityAuditResult != null) {
                                    { showFullDetailsOverlay = true }
                                } else null,
                                onSendToMainChat = if (onPostLatestToChat != null && securityAuditResult != null) {
                                    {
                                        onPostLatestToChat()
                                        onDismiss()
                                    }
                                } else null
                            )
                        }
                    }

                    if (isSecurityAuditing || isAstrelBrainThinking) {
                        item(key = "cyber_typing_bubble") {
                            val thinkingText = when {
                                isSecurityAuditing -> securityScanStatusStep.ifBlank {
                                    "Finding site and checking security headers..."
                                }
                                else -> "Sharp Brain is thinking..."
                            }
                            CyberTypingBubble(statusText = thinkingText)
                        }
                    }
                }

                // Fixed Bottom Free-Form Question Composer
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(AstrelCardBg)
                        .border(1.dp, AstrelCardBorder)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = questionInput,
                            onValueChange = { questionInput = it },
                            placeholder = {
                                Text(
                                    "Type anything... I will answer & remember.",
                                    color = AstrelSubtleText,
                                    fontSize = 14.sp
                                )
                            },
                            textStyle = TextStyle(
                                color = Color.White,
                                fontSize = 15.sp
                            ),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { sendQuestion() }),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("cyber_chat_question_input"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = AstrelInputBg,
                                unfocusedContainerColor = AstrelInputBg,
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = AstrelViolet,
                                unfocusedBorderColor = AstrelInputBorder,
                                cursorColor = AstrelViolet
                            ),
                            shape = RoundedCornerShape(14.dp)
                        )
                        Button(
                            onClick = sendQuestion,
                            enabled = questionInput.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = AstrelViolet),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier
                                .size(54.dp)
                                .testTag("cyber_chat_send_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Ask CELESTRA",
                                tint = Color.White
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Big Memory • Safe Sandbox • Vision • Sharp Brain • Always here for $greetTarget.",
                        color = AstrelSubtleText,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Optional Full Technical Report Modal Overlay (if user taps View Full Report inside score table bubble)
            if (showFullDetailsOverlay && securityAuditResult != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(AstrelBg.copy(alpha = 0.96f))
                        .padding(14.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 900.dp)
                            .align(Alignment.TopCenter)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Full Astrel Technical Report",
                                color = Color.White,
                                fontWeight = FontWeight.Black,
                                fontSize = 20.sp
                            )
                            IconButton(
                                onClick = { showFullDetailsOverlay = false },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Close report", tint = Color.White)
                            }
                        }
                        AstrelV31ResultCard(
                            result = securityAuditResult,
                            onSendToChat = if (onPostLatestToChat != null) {
                                {
                                    onPostLatestToChat()
                                    showFullDetailsOverlay = false
                                    onDismiss()
                                }
                            } else null
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CyberUserBubble(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 6.dp))
                .background(AstrelViolet)
                .padding(horizontal = 15.dp, vertical = 12.dp)
        ) {
            Text(
                text = text,
                color = Color.White,
                fontSize = 16.sp,
                lineHeight = 23.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun CyberBotTextBubble(bubble: CyberChatBubble) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 6.dp, bottomEnd = 18.dp))
                .background(AstrelChipBg)
                .border(1.dp, AstrelInputBorder, RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 6.dp, bottomEnd = 18.dp))
                .padding(horizontal = 15.dp, vertical = 13.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (bubble.title.isNotBlank()) {
                Text(
                    text = bubble.title,
                    color = Color.White,
                    fontWeight = FontWeight.Black,
                    fontSize = 16.sp
                )
            }
            if (bubble.text.isNotBlank()) {
                Text(
                    text = bubble.text,
                    color = AstrelBodyText,
                    fontSize = 15.sp,
                    lineHeight = 23.sp
                )
            }
            if (bubble.hint.isNotBlank()) {
                Text(
                    text = bubble.hint,
                    color = AstrelSubtleText,
                    fontSize = 13.sp,
                    fontStyle = FontStyle.Italic
                )
            }
        }
    }
}

@Composable
private fun CyberBotScoreBubble(bubble: CyberChatBubble) {
    val result = bubble.scanResult ?: return
    val score = result.postureScore
    val grade = result.gradeInfo
    val (gradeBg, gradeFg) = when {
        score >= 85 -> AstrelEmerald to Color.White
        score >= 70 -> AstrelAmber to Color.Black
        score >= 50 -> AstrelOrange to Color.White
        score >= 30 -> AstrelDeepOrange to Color.White
        else -> AstrelRose to Color.White
    }
    val fillFraction by animateFloatAsState(
        targetValue = (score / 100f).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 700),
        label = "v8_score_bar"
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 6.dp, bottomEnd = 18.dp))
                .background(AstrelChipBg)
                .border(1.dp, AstrelInputBorder, RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 6.dp, bottomEnd = 18.dp))
                .padding(horizontal = 15.dp, vertical = 13.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = bubble.title.ifBlank { "Done ✅" },
                color = Color.White,
                fontWeight = FontWeight.Black,
                fontSize = 17.sp
            )
            Text(
                text = bubble.text,
                color = AstrelBodyText,
                fontSize = 15.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = Color.White, fontSize = 54.sp, fontWeight = FontWeight.Black)) {
                        append("$score")
                    }
                    withStyle(SpanStyle(color = AstrelSubtleText, fontSize = 20.sp, fontWeight = FontWeight.Bold)) {
                        append("/100")
                    }
                }
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(gradeBg)
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "${grade.grade} - ${grade.label}",
                    color = gradeFg,
                    fontWeight = FontWeight.Black,
                    fontSize = 15.sp
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF222A55))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fillFraction)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Brush.horizontalGradient(listOf(AstrelViolet, AstrelCyanGlow)))
                )
            }
            if (bubble.hint.isNotBlank()) {
                Text(
                    text = bubble.hint,
                    color = AstrelSubtleText,
                    fontSize = 13.sp,
                    fontStyle = FontStyle.Italic
                )
            }
        }
    }
}

@Composable
private fun CyberBotShortTableBubble(
    bubble: CyberChatBubble,
    onCopyCode: (String) -> Unit,
    onOpenFullDetails: (() -> Unit)?,
    onSendToMainChat: (() -> Unit)?
) {
    val result = bubble.scanResult ?: return
    val rows = remember(result) { WebSecurityAuditClient.buildShortScoreTableLines(result) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 6.dp, bottomEnd = 18.dp))
                .background(AstrelChipBg)
                .border(1.dp, AstrelInputBorder, RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 6.dp, bottomEnd = 18.dp))
                .padding(horizontal = 15.dp, vertical = 13.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = bubble.title.ifBlank { "Full score:" },
                color = Color.White,
                fontWeight = FontWeight.Black,
                fontSize = 16.sp
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                rows.forEach { (label, valText) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(label, color = AstrelBodyText, fontSize = 14.sp)
                        Text(valText, color = AstrelCodeMint, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, fontSize = 14.sp)
                    }
                }
            }
            if (bubble.codeSnippet.isNotBlank()) {
                Text(
                    text = "Fix for owner:",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black)
                        .padding(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.Top) {
                        Text(
                            text = bubble.codeSnippet,
                            color = AstrelCodeMint,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState())
                        )
                        IconButton(
                            onClick = { onCopyCode(bubble.codeSnippet) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Copy fix code",
                                tint = AstrelCodeMint,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (onOpenFullDetails != null) {
                    OutlinedButton(
                        onClick = onOpenFullDetails,
                        border = BorderStroke(1.dp, AstrelInputBorder),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Text("Full Report", color = AstrelCyanGlow, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (onSendToMainChat != null) {
                    OutlinedButton(
                        onClick = onSendToMainChat,
                        border = BorderStroke(1.dp, AstrelViolet),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Text("Send to Chat", color = AstrelViolet, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            if (bubble.hint.isNotBlank()) {
                Text(
                    text = bubble.hint,
                    color = AstrelSubtleText,
                    fontSize = 13.sp,
                    fontStyle = FontStyle.Italic
                )
            }
        }
    }
}

@Composable
private fun CyberTypingBubble(statusText: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth(0.86f)
                .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 6.dp, bottomEnd = 18.dp))
                .background(AstrelChipBg)
                .border(1.dp, AstrelInputBorder, RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 6.dp, bottomEnd = 18.dp))
                .padding(horizontal = 15.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CircularProgressIndicator(
                color = AstrelCyanGlow,
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp
            )
            Text(
                text = statusText,
                color = AstrelSubtleText,
                fontSize = 14.sp,
                fontStyle = FontStyle.Italic,
                lineHeight = 20.sp
            )
        }
    }
}

private fun copyToClipboard(context: Context, text: String, toastMessage: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText("CELESTRA Fix", text))
    Toast.makeText(context, toastMessage, Toast.LENGTH_SHORT).show()
}
