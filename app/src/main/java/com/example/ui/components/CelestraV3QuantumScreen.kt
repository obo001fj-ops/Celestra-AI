package com.example.ui.components

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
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
import com.example.util.CelestraV3QuantumHelper
import com.example.util.V3ChatMessage
import com.example.util.V3QuantumStore
import com.example.util.V3WorldType

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CelestraV3QuantumScreen(
    store: V3QuantumStore,
    isThinking: Boolean,
    quantumProgress: Float,
    userDisplayName: String,
    isCreatorMode: Boolean,
    onSelectWorld: (V3WorldType) -> Unit,
    onAddActor: () -> Unit,
    onAddEffect: () -> Unit,
    onToggleDayNight: () -> Unit,
    onStartMovie: () -> Unit,
    onStopMovie: () -> Unit,
    onSendMessage: (String) -> Unit,
    onClearStore: () -> Unit,
    onExportJsonString: () -> String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val currentWorld = remember(store.currentWorld) { V3WorldType.fromId(store.currentWorld) }
    val objCount = remember(store) { CelestraV3QuantumHelper.totalObjectCount(store) }

    var inputText by remember { mutableStateOf("") }
    var is3DPanelOpenMobile by remember { mutableStateOf(false) }
    var showWorldDropdown by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }

    val animatedQuantumProgress by animateFloatAsState(
        targetValue = quantumProgress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 350),
        label = "v3_quantum_progress"
    )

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
                Toast.makeText(
                    context,
                    "Exported ${store.worlds.size} saved world(s)!",
                    Toast.LENGTH_SHORT
                ).show()
            }.onFailure {
                Toast.makeText(context, "Export failed.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(store.chats.size, isThinking) {
        val totalItems = store.chats.size + if (isThinking) 1 else 0
        if (totalItems > 0) {
            listState.animateScrollToItem(totalItems - 1)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(V2Bg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .testTag("celestra_v3_quantum_screen")
    ) {
        // Gradient Header: #7c3aed -> #00e5ff -> #ec4899
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(listOf(V2Violet, V3QuantumCyan, V2Pink))
                )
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
                        .testTag("v3_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to CELESTRA Home",
                        tint = Color.White
                    )
                }
                Text(
                    text = "✨ CELESTRA V3 • QUANTUM 3D",
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp,
                    letterSpacing = 1.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.Black.copy(alpha = 0.4f))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "● QUANTUM RENDER: ON",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Scrollable Top Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(V2ToolbarBg)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            V3WorldType.entries.forEach { world ->
                V3ToolbarPill(
                    text = world.chipLabel,
                    isActive = currentWorld == world,
                    testTag = "v3_chip_${world.id}",
                    onClick = { onSelectWorld(world) }
                )
            }

            V3ToolbarPill(
                text = "🎥 3D World",
                isActive = is3DPanelOpenMobile,
                testTag = "v3_toggle_3d_button",
                onClick = { is3DPanelOpenMobile = !is3DPanelOpenMobile }
            )

            V3ToolbarPill(
                text = "⬇️ Export",
                testTag = "v3_export_world_button",
                onClick = { exportJsonLauncher.launch("celestra-v3-worlds.json") }
            )

            V3ToolbarPill(
                text = "🗑️ Reset",
                testTag = "v3_reset_memory_button",
                onClick = { showClearConfirm = true }
            )
        }

        // Responsive Split Workspace: >= 750.dp side-by-side, < 750.dp mobile slide-in 3D drawer
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val isWideScreen = maxWidth >= 750.dp

            Row(modifier = Modifier.fillMaxSize()) {
                // Left Pane: Quantum status + progress + Chat + Composer
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    Text(
                        text = "QUANTUM CORE: RENDERING ${currentWorld.id.uppercase()} WORLD • $objCount Objects • Worlds Saved: ${store.worlds.size}",
                        color = V3QuantumCyan,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(V2PanelBg)
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                            .testTag("v3_quantum_status_bar")
                    )

                    // 6dp Quantum Progress Bar
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .background(Color(0xFF222222))
                    ) {
                        if (animatedQuantumProgress > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(animatedQuantumProgress)
                                    .background(
                                        Brush.horizontalGradient(listOf(V2Violet, V3QuantumCyan, V2Pink))
                                    )
                            )
                        }
                    }

                    // Chat Stream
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
                            item(key = "v3_welcome") {
                                V3ChatBubble(
                                    message = V3ChatMessage(
                                        who = "ai",
                                        text = CelestraV3QuantumHelper.buildWelcomeMessage(
                                            userName = userDisplayName,
                                            isCreatorMode = isCreatorMode
                                        )
                                    )
                                )
                            }
                        }

                        items(
                            items = store.chats,
                            key = { "${it.who}_${it.timestamp}_${it.text.hashCode()}" }
                        ) { msg ->
                            V3ChatBubble(message = msg)
                        }

                        if (isThinking) {
                            item(key = "v3_thinking") {
                                V3ThinkingBubble()
                            }
                        }
                    }

                    // Bottom Chat Input Bar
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
                                    text = "Tell CELESTRA: 'Create a futuristic city movie world'...",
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
                                .testTag("v3_chat_input")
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
                                .testTag("v3_send_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send 3D prompt",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Send", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                    }
                }

                // Wide-screen Side-by-Side 3D Panel
                if (isWideScreen) {
                    V3WorldPanelContent(
                        store = store,
                        currentWorld = currentWorld,
                        showWorldDropdown = showWorldDropdown,
                        onToggleWorldDropdown = { showWorldDropdown = !showWorldDropdown },
                        onDismissWorldDropdown = { showWorldDropdown = false },
                        showCloseButton = false,
                        onClosePanel = {},
                        onSelectWorld = onSelectWorld,
                        onAddActor = onAddActor,
                        onAddEffect = onAddEffect,
                        onToggleDayNight = onToggleDayNight,
                        onStartMovie = onStartMovie,
                        onStopMovie = onStopMovie,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }

            // Phone Slide-In 3D Panel Drawer
            if (!isWideScreen) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = is3DPanelOpenMobile,
                    enter = slideInHorizontally(initialOffsetX = { it }),
                    exit = slideOutHorizontally(targetOffsetX = { it }),
                    modifier = Modifier.align(Alignment.CenterEnd)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.45f))
                    ) {
                        V3WorldPanelContent(
                            store = store,
                            currentWorld = currentWorld,
                            showWorldDropdown = showWorldDropdown,
                            onToggleWorldDropdown = { showWorldDropdown = !showWorldDropdown },
                            onDismissWorldDropdown = { showWorldDropdown = false },
                            showCloseButton = true,
                            onClosePanel = { is3DPanelOpenMobile = false },
                            onSelectWorld = onSelectWorld,
                            onAddActor = onAddActor,
                            onAddEffect = onAddEffect,
                            onToggleDayNight = onToggleDayNight,
                            onStartMovie = onStartMovie,
                            onStopMovie = onStopMovie,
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

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = V2Surface,
            title = {
                Text("Reset V3 Quantum Worlds?", color = Color.White, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    "This clears saved V3 chats, spawned actors, effects, and world history on this device.",
                    color = Color(0xFFE5DFF5),
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirm = false
                        onClearStore()
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Reset All", color = Color(0xFFFF4D6D), fontWeight = FontWeight.Bold)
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
private fun V3WorldPanelContent(
    store: V3QuantumStore,
    currentWorld: V3WorldType,
    showWorldDropdown: Boolean,
    onToggleWorldDropdown: () -> Unit,
    onDismissWorldDropdown: () -> Unit,
    showCloseButton: Boolean,
    onClosePanel: () -> Unit,
    onSelectWorld: (V3WorldType) -> Unit,
    onAddActor: () -> Unit,
    onAddEffect: () -> Unit,
    onToggleDayNight: () -> Unit,
    onStartMovie: () -> Unit,
    onStopMovie: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(Color.Black)
            .border(width = 2.dp, color = V3QuantumCyan)
    ) {
        // 3D Interactive Real-Time Canvas Viewport
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            CelestraV3QuantumViewport(
                store = store,
                modifier = Modifier.fillMaxSize()
            )
            if (showCloseButton) {
                IconButton(
                    onClick = onClosePanel,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.6f))
                        .testTag("v3_close_3d_drawer_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close 3D World view",
                        tint = Color.White
                    )
                }
            }
        }

        // World Controls Bar
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .background(V2PanelBg)
                .padding(horizontal = 9.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box {
                Surface(
                    onClick = onToggleWorldDropdown,
                    color = V2PillBg,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("v3_world_type_dropdown")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = currentWorld.dropdownLabel,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = "Select world biome",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                DropdownMenu(
                    expanded = showWorldDropdown,
                    onDismissRequest = onDismissWorldDropdown,
                    modifier = Modifier.background(V2Surface)
                ) {
                    V3WorldType.entries.forEach { w ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = w.dropdownLabel,
                                    color = if (w == currentWorld) V3QuantumCyan else Color.White,
                                    fontWeight = if (w == currentWorld) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            onClick = {
                                onDismissWorldDropdown()
                                onSelectWorld(w)
                            }
                        )
                    }
                }
            }

            V3WorldBarButton(
                label = "🧍 Add Actor",
                testTag = "v3_add_actor_button",
                onClick = onAddActor
            )
            V3WorldBarButton(
                label = "✨ Add Effect",
                testTag = "v3_add_effect_button",
                onClick = onAddEffect
            )
            V3WorldBarButton(
                label = if (store.isNight) "🌞 Day Mode" else "🌙 Night Mode",
                testTag = "v3_day_night_button",
                onClick = onToggleDayNight
            )
            V3WorldBarButton(
                label = "▶️ Play Movie",
                isActive = store.movieOn,
                testTag = "v3_play_movie_button",
                onClick = onStartMovie
            )
            V3WorldBarButton(
                label = "⏹️ Stop",
                testTag = "v3_stop_movie_button",
                onClick = onStopMovie
            )
        }

        Text(
            text = "Drag to rotate • Pinch to zoom • CELESTRA is rendering in real-time",
            color = V3QuantumCyan,
            fontSize = 11.sp,
            modifier = Modifier
                .fillMaxWidth()
                .background(V2PanelBg)
                .padding(start = 10.dp, end = 10.dp, bottom = 8.dp)
        )
    }
}

@Composable
private fun V3ToolbarPill(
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
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = text,
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun V3WorldBarButton(
    label: String,
    isActive: Boolean = false,
    testTag: String = "",
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = if (isActive) V2Pink else V2Violet,
        shape = RoundedCornerShape(12.dp),
        border = if (isActive) BorderStroke(1.dp, Color.White.copy(alpha = 0.7f)) else null,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .then(if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 10.dp)
        ) {
            Text(
                text = label,
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun V3ChatBubble(message: V3ChatMessage) {
    val isMe = message.who == "me"
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 320.dp)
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
            Text(
                text = message.text,
                color = Color.White,
                fontSize = 14.sp,
                lineHeight = 21.sp
            )
        }
    }
}

@Composable
private fun V3ThinkingBubble() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(V2Surface)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CircularProgressIndicator(
                color = V3QuantumCyan,
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp
            )
            Text(
                text = "Quantum Core rendering scene...",
                color = V3QuantumCyan,
                fontSize = 13.sp,
                fontStyle = FontStyle.Italic
            )
        }
    }
}
