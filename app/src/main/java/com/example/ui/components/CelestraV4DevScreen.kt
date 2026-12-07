package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.V2Bg
import com.example.ui.theme.V2MemLavender
import com.example.ui.theme.V2PanelBg
import com.example.ui.theme.V2PillBg
import com.example.ui.theme.V2Pink
import com.example.ui.theme.V2Surface
import com.example.ui.theme.V2ToolbarBg
import com.example.ui.theme.V2Violet
import com.example.ui.theme.V3QuantumCyan
import com.example.ui.theme.V4CodeGreen
import com.example.ui.theme.V4ErrorRed
import com.example.ui.theme.V4SuccessGreen
import com.example.util.CelestraV4DevHelper
import com.example.util.V4ChatMessage
import com.example.util.V4DevStore
import com.example.util.V4MemoryEntry
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CelestraV4DevScreen(
    store: V4DevStore,
    liveDataText: String,
    isLiveLoading: Boolean,
    sandboxOutput: String,
    sandboxPassed: Boolean,
    isThinking: Boolean,
    userDisplayName: String,
    isCreatorMode: Boolean,
    onUpdateCode: (String) -> Unit,
    onRunCode: () -> Unit,
    onAutoFixCode: () -> Unit,
    onImproveCode: () -> Unit,
    onClearOutput: () -> Unit,
    onFetchLiveData: (String) -> Unit,
    onSendMessage: (String) -> Unit,
    onRecordMemorySearch: (String, List<V4MemoryEntry>) -> Unit,
    onClearMemory: () -> Unit,
    onExportJsonString: () -> String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()

    var inputText by remember { mutableStateOf("") }
    var isPanelOpenMobile by remember { mutableStateOf(false) }
    var showSearchDialog by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showClearConfirm by remember { mutableStateOf(false) }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val payload = onExportJsonString()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(payload.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                Toast.makeText(context, "Encrypted V4 memory exported!", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "Export failed.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(store.chats.size, isThinking) {
        val count = store.chats.size + if (isThinking) 1 else 0
        if (count > 0) {
            listState.animateScrollToItem(count - 1)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(V2Bg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .testTag("celestra_v4_dev_screen")
    ) {
        // Gradient Header: #7c3aed -> #00e5ff -> #ec4899
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(listOf(V2Violet, V3QuantumCyan, V2Pink)))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("v4_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to CELESTRA Home",
                        tint = Color.White
                    )
                }
                Text(
                    text = "✨ CELESTRA V4 • CO-DEVELOPER",
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp,
                    letterSpacing = 1.4.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.Black.copy(alpha = 0.4f))
                    .padding(horizontal = 9.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "● AUTO-DEBUG • LIVE • MEM:${store.memories.size}",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Scrollable Top Action Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(V2ToolbarBg)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            V4ToolbarPill(
                text = "💻 Code Lab",
                isActive = isPanelOpenMobile,
                testTag = "v4_toggle_panel_button",
                onClick = { isPanelOpenMobile = !isPanelOpenMobile }
            )
            V4ToolbarPill(
                text = "▶️ Run & Self-Correct",
                isActive = true,
                testTag = "v4_top_run_button",
                onClick = {
                    onRunCode()
                    isPanelOpenMobile = true
                }
            )
            V4ToolbarPill(
                text = "🌐 Live Tech News",
                testTag = "v4_live_tech_button",
                onClick = { onFetchLiveData("tech") }
            )
            V4ToolbarPill(
                text = "💰 Live Crypto",
                testTag = "v4_live_crypto_button",
                onClick = { onFetchLiveData("crypto") }
            )
            V4ToolbarPill(
                text = "🔬 Live Science",
                testTag = "v4_live_science_button",
                onClick = { onFetchLiveData("science") }
            )
            V4ToolbarPill(
                text = "🧠 Search Memory",
                testTag = "v4_search_memory_button",
                onClick = {
                    searchQuery = ""
                    showSearchDialog = true
                }
            )
            V4ToolbarPill(
                text = "⬇️ Export Memory",
                testTag = "v4_export_memory_button",
                onClick = { exportJsonLauncher.launch("celestra-v4-memory.json") }
            )
            V4ToolbarPill(
                text = "🗑️ Reset",
                testTag = "v4_reset_memory_button",
                onClick = { showClearConfirm = true }
            )
        }

        // Responsive Split Workspace
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val isWideScreen = maxWidth >= 750.dp

            Row(modifier = Modifier.fillMaxSize()) {
                // Left Pane: Live Data Banner + Chat Stream + Input
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    // Live Internet Data Strip
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(V2ToolbarBg)
                            .border(width = 1.dp, color = V2PillBg)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .heightIn(max = 126.dp)
                            .verticalScroll(rememberScrollState())
                            .testTag("v4_live_data_banner")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (isLiveLoading) "⏳ FETCHING LIVE DATA..." else "🔴 LIVE DATA:",
                                color = V3QuantumCyan,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (isLiveLoading) {
                                CircularProgressIndicator(
                                    color = V3QuantumCyan,
                                    modifier = Modifier.size(12.dp),
                                    strokeWidth = 2.dp
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = liveDataText,
                            color = Color(0xFFE9E4F5),
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                    }

                    // Chat Messages
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        contentPadding = PaddingValues(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (store.chats.isEmpty()) {
                            item(key = "v4_welcome") {
                                V4ChatBubble(
                                    message = V4ChatMessage(
                                        who = "ai",
                                        text = CelestraV4DevHelper.buildWelcomeMessage(
                                            userName = userDisplayName,
                                            isCreatorMode = isCreatorMode
                                        )
                                    )
                                )
                            }
                        }

                        items(
                            items = store.chats,
                            key = { "${it.who}_${it.time}_${it.text.hashCode()}" }
                        ) { msg ->
                            V4ChatBubble(message = msg)
                        }

                        if (isThinking) {
                            item(key = "v4_thinking") {
                                V4ThinkingBubble()
                            }
                        }
                    }

                    // Bottom Chat Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(V2ToolbarBg)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = inputText,
                            onValueChange = { inputText = it },
                            placeholder = {
                                Text(
                                    text = "Ask CELESTRA: 'Write code for calculator' or 'Search memory'...",
                                    color = Color(0xFFB5AECB),
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                            singleLine = true,
                            shape = RoundedCornerShape(22.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = V2PillBg,
                                unfocusedContainerColor = V2PillBg,
                                focusedBorderColor = V3QuantumCyan,
                                unfocusedBorderColor = Color.Transparent,
                                cursorColor = V3QuantumCyan
                            ),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                    val trimmed = inputText.trim()
                                    if (trimmed.isNotEmpty() && !isThinking) {
                                        inputText = ""
                                        onSendMessage(trimmed)
                                    }
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("v4_chat_input")
                        )

                        Button(
                            onClick = {
                                val trimmed = inputText.trim()
                                if (trimmed.isNotEmpty() && !isThinking) {
                                    inputText = ""
                                    onSendMessage(trimmed)
                                }
                            },
                            enabled = inputText.isNotBlank() && !isThinking,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = V2Pink,
                                disabledContainerColor = V2PillBg
                            ),
                            shape = RoundedCornerShape(22.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("v4_send_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send Co-Developer prompt",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Send", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                    }
                }

                // Wide-screen Side-by-Side Code Lab
                if (isWideScreen) {
                    V4CodeLabPane(
                        codeText = store.code,
                        outputText = sandboxOutput,
                        outputPassed = sandboxPassed,
                        isThinking = isThinking,
                        showCloseButton = false,
                        onCodeChange = onUpdateCode,
                        onRunCode = onRunCode,
                        onAutoFix = onAutoFixCode,
                        onImproveCode = onImproveCode,
                        onCopyCode = { copyV4CodeToClipboard(context, store.code) },
                        onClearOutput = onClearOutput,
                        onClosePane = {},
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }

            // Phone Slide-In Code Lab Drawer
            if (!isWideScreen) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = isPanelOpenMobile,
                    enter = slideInHorizontally(initialOffsetX = { it }),
                    exit = slideOutHorizontally(targetOffsetX = { it }),
                    modifier = Modifier.align(Alignment.CenterEnd)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.45f))
                    ) {
                        V4CodeLabPane(
                            codeText = store.code,
                            outputText = sandboxOutput,
                            outputPassed = sandboxPassed,
                            isThinking = isThinking,
                            showCloseButton = true,
                            onCodeChange = onUpdateCode,
                            onRunCode = onRunCode,
                            onAutoFix = onAutoFixCode,
                            onImproveCode = onImproveCode,
                            onCopyCode = { copyV4CodeToClipboard(context, store.code) },
                            onClearOutput = onClearOutput,
                            onClosePane = { isPanelOpenMobile = false },
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(0.92f)
                                .align(Alignment.CenterEnd)
                        )
                    }
                }
            }
        }
    }

    if (showSearchDialog) {
        val matches = remember(searchQuery, store.memories) {
            CelestraV4DevHelper.searchMemories(store, searchQuery)
        }
        AlertDialog(
            onDismissRequest = { showSearchDialog = false },
            containerColor = V2Surface,
            title = {
                Text("🧠 Search Encrypted Long-Term Memory", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("e.g. movie script, calculator, Lagos", color = Color(0xFFB5AECB)) },
                        textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = V2PillBg,
                            unfocusedContainerColor = V2PillBg,
                            focusedBorderColor = V3QuantumCyan,
                            unfocusedBorderColor = V2Violet
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("v4_search_memory_input")
                    )
                    Text(
                        text = "Total Memories Locked: ${store.memories.size} • Matches: ${matches.size}",
                        color = V3QuantumCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (matches.isEmpty()) {
                            Text(
                                text = "No matching memory yet. Everything you send is saved encrypted on device.",
                                color = Color(0xFFD6CEE8),
                                fontSize = 12.sp
                            )
                        } else {
                            matches.forEach { entry ->
                                val dStr = SimpleDateFormat("MMM d", Locale.US).format(Date(entry.time))
                                Text(
                                    text = "• [$dStr] ${entry.text}",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(V2PillBg)
                                        .padding(8.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRecordMemorySearch(searchQuery.ifBlank { "recent" }, matches)
                        showSearchDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = V2Pink),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Recall to Chat", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showSearchDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Close", color = V2MemLavender)
                }
            }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = V2Surface,
            title = { Text("Reset V4 Co-Developer Memory?", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "This clears encrypted V4 chats, memories, and resets the Code Lab editor.",
                    color = Color(0xFFE5DFF5),
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirm = false
                        onClearMemory()
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Reset All", color = V4ErrorRed, fontWeight = FontWeight.Bold)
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun V4CodeLabPane(
    codeText: String,
    outputText: String,
    outputPassed: Boolean,
    isThinking: Boolean,
    showCloseButton: Boolean,
    onCodeChange: (String) -> Unit,
    onRunCode: () -> Unit,
    onAutoFix: () -> Unit,
    onImproveCode: () -> Unit,
    onCopyCode: () -> Unit,
    onClearOutput: () -> Unit,
    onClosePane: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(V2PanelBg)
            .border(width = 2.dp, color = V3QuantumCyan)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(V2Surface)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "💻 AUTONOMOUS CODE LAB - Self-Correcting Sandbox",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (showCloseButton) {
                IconButton(
                    onClick = onClosePane,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("v4_close_panel_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close Code Lab",
                        tint = Color.White
                    )
                }
            }
        }

        TextField(
            value = codeText,
            onValueChange = onCodeChange,
            textStyle = TextStyle(
                color = V4CodeGreen,
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                lineHeight = 19.sp
            ),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = V2Bg,
                unfocusedContainerColor = V2Bg,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                cursorColor = V4CodeGreen
            ),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("v4_code_editor")
        )

        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .background(V2Surface)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            V4ToolButton("▶️ Run Code", V4SuccessGreen, !isThinking, "v4_run_code_button", onRunCode)
            V4ToolButton("🤖 Auto-Fix My Code", V2Violet, !isThinking, "v4_autofix_code_button", onAutoFix)
            V4ToolButton("✨ Improve Code", V2Violet, !isThinking, "v4_improve_code_button", onImproveCode)
            V4ToolButton("📋 Copy Code", V2Pink, true, "v4_copy_code_button", onCopyCode)
            V4ToolButton("🗑️ Clear Output", V2PillBg, true, "v4_clear_output_button", onClearOutput)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 100.dp, max = 165.dp)
                .background(Color.Black)
                .border(width = 2.dp, color = V2Violet)
                .padding(10.dp)
                .verticalScroll(rememberScrollState())
                .testTag("v4_sandbox_output")
        ) {
            Text(
                text = outputText,
                color = if (outputPassed) V4SuccessGreen else V4ErrorRed,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
        }
    }
}

@Composable
private fun V4ToolbarPill(
    text: String,
    isActive: Boolean = false,
    testTag: String = "",
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = if (isActive) V2Pink else V2PillBg,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .then(if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = text, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
private fun V4ToolButton(
    label: String,
    color: Color,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = { if (enabled) onClick() },
        color = if (enabled) color else V2PillBg.copy(alpha = 0.5f),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 11.dp, vertical = 10.dp)) {
            Text(text = label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
private fun V4ChatBubble(message: V4ChatMessage) {
    val isMe = message.who == "me"
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 325.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = 14.dp,
                        topEnd = 14.dp,
                        bottomStart = if (isMe) 14.dp else 4.dp,
                        bottomEnd = if (isMe) 4.dp else 14.dp
                    )
                )
                .background(if (isMe) V2Violet else V2Surface)
                .padding(horizontal = 13.dp, vertical = 11.dp)
        ) {
            Text(text = message.text, color = Color.White, fontSize = 14.sp, lineHeight = 20.sp)
        }
    }
}

@Composable
private fun V4ThinkingBubble() {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(V2Surface)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CircularProgressIndicator(color = V4CodeGreen, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            Text(
                text = "CELESTRA V4 is analyzing & verifying...",
                color = V4CodeGreen,
                fontSize = 13.sp,
                fontStyle = FontStyle.Italic
            )
        }
    }
}

private fun copyV4CodeToClipboard(context: Context, text: String) {
    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cb?.setPrimaryClip(ClipData.newPlainText("CELESTRA V4 Code", text))
    Toast.makeText(context, "Code copied to clipboard!", Toast.LENGTH_SHORT).show()
}
