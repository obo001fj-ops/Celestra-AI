package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.ui.theme.V2Bg
import com.example.ui.theme.V2MemLavender
import com.example.ui.theme.V2PillBg
import com.example.ui.theme.V2Pink
import com.example.ui.theme.V2Surface
import com.example.ui.theme.V2ToolbarBg
import com.example.ui.theme.V2Violet
import com.example.ui.theme.V4ErrorRed
import com.example.ui.theme.V5AmberGold
import com.example.util.CelestraV5HumanHelper
import com.example.util.V5HumanMessage
import com.example.util.V5HumanStore
import com.example.util.V5Mood
import com.example.util.V5Trait
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CelestraV5HumanScreen(
    store: V5HumanStore,
    isTyping: Boolean,
    isListeningVoice: Boolean,
    userDisplayName: String,
    isCreatorMode: Boolean,
    onSelectMood: (V5Mood) -> Unit,
    onSelectTrait: (V5Trait) -> Unit,
    onToggleVoice: () -> Unit,
    onStartVoiceInput: () -> Unit,
    onSendMessage: (String) -> Unit,
    onForgetAll: () -> Unit,
    onExportJsonString: () -> String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val currentMood = remember(store.mood) { V5Mood.fromId(store.mood) }
    val currentTrait = remember(store.trait) { V5Trait.fromId(store.trait) }

    var inputText by remember { mutableStateOf("") }
    var showHumanSettings by remember { mutableStateOf(false) }
    var showForgetConfirm by remember { mutableStateOf(false) }

    // Typewriter letter-by-letter animation on newest AI message
    val lastMessage = store.chats.lastOrNull()
    var lastAnimatedTimestamp by remember { mutableStateOf(store.chats.lastOrNull()?.time ?: 0L) }
    var revealedChars by remember { mutableIntStateOf(Int.MAX_VALUE) }

    LaunchedEffect(lastMessage?.time, lastMessage?.who) {
        if (lastMessage != null && lastMessage.who == "ai" && lastMessage.time != lastAnimatedTimestamp) {
            lastAnimatedTimestamp = lastMessage.time
            val fullLen = lastMessage.text.length
            revealedChars = 0
            while (revealedChars < fullLen) {
                revealedChars = (revealedChars + 3).coerceAtMost(fullLen)
                delay(16L)
            }
            revealedChars = Int.MAX_VALUE
        } else if (lastMessage != null && lastMessage.who == "me") {
            revealedChars = Int.MAX_VALUE
        }
    }

    val audioPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onStartVoiceInput()
        } else {
            Toast.makeText(context, "Microphone permission is needed for voice talk.", Toast.LENGTH_SHORT).show()
        }
    }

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
                Toast.makeText(context, "Her memory exported cleanly!", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "Export failed.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(store.chats.size, isTyping, revealedChars) {
        if (store.chats.isNotEmpty()) {
            listState.animateScrollToItem(store.chats.size - 1)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(V2Bg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .testTag("celestra_v5_human_screen")
    ) {
        // Gradient Header: #7c3aed -> #ec4899 -> #f59e0b
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(listOf(V2Violet, V2Pink, V5AmberGold)))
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
                        .testTag("v5_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to CELESTRA Home",
                        tint = Color.White
                    )
                }
                Text(
                    text = "✨ CELESTRA • 99% HUMAN",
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
                    text = "● HUMAN: ${store.humanScore}% • ${currentMood.badgeStatus}",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Scrollable Mood, Voice, and Human Settings Pill Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(V2ToolbarBg)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            V5Mood.entries.forEach { mood ->
                V5ToolbarPill(
                    text = mood.chipText,
                    isActive = currentMood == mood,
                    testTag = "v5_mood_${mood.id}",
                    onClick = { onSelectMood(mood) }
                )
            }
            V5ToolbarPill(
                text = if (store.voice) "🔊 Voice: ON" else "🔇 Voice: OFF",
                isActive = store.voice,
                testTag = "v5_voice_toggle_button",
                onClick = onToggleVoice
            )
            V5ToolbarPill(
                text = "🧠 Human Settings",
                isActive = showHumanSettings,
                testTag = "v5_human_settings_button",
                onClick = { showHumanSettings = !showHumanSettings }
            )
        }

        // Mood & Memory Status Strip
        Text(
            text = "💛 " + CelestraV5HumanHelper.buildMemoryStatusLine(
                store = store,
                userDisplayName = userDisplayName,
                isCreatorMode = isCreatorMode
            ),
            color = V5AmberGold,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .background(V2Surface)
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .testTag("v5_mood_status_bar")
        )

        // Expandable 🧬 HUMAN DNA SETTINGS - 99% Panel
        AnimatedVisibility(visible = showHumanSettings) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(V2Surface)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "🧬 HUMAN DNA SETTINGS - ${store.humanScore}%",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    V5Trait.entries.forEach { trait ->
                        V5DnaButton(
                            label = trait.buttonLabel,
                            color = if (currentTrait == trait) V2Pink else V2Violet,
                            testTag = "v5_trait_${trait.id}",
                            onClick = { onSelectTrait(trait) }
                        )
                    }
                    V5DnaButton(
                        label = "🗑️ Forget Everything",
                        color = Color(0xFF9F1239),
                        testTag = "v5_forget_all_button",
                        onClick = { showForgetConfirm = true }
                    )
                    V5DnaButton(
                        label = "⬇️ Export Her Memory",
                        color = Color(0xFF0E7490),
                        testTag = "v5_export_human_button",
                        onClick = { exportJsonLauncher.launch("celestra-human-memory.json") }
                    )
                }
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
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (store.chats.isEmpty()) {
                item(key = "v5_welcome") {
                    V5ChatRow(
                        message = V5HumanMessage(
                            who = "ai",
                            text = CelestraV5HumanHelper.buildWelcomeMessage(
                                userName = userDisplayName,
                                isCreatorMode = isCreatorMode
                            )
                        ),
                        isCreatorMode = isCreatorMode,
                        revealedText = null
                    )
                }
            }

            itemsIndexed(
                items = store.chats,
                key = { index, msg -> "${index}_${msg.who}_${msg.time}" }
            ) { index, msg ->
                val isLastAi = (index == store.chats.lastIndex && msg.who == "ai" && revealedChars < msg.text.length)
                val visibleText = if (isLastAi) msg.text.take(revealedChars) else msg.text
                V5ChatRow(
                    message = msg,
                    isCreatorMode = isCreatorMode,
                    revealedText = visibleText
                )
            }
        }

        // Human Typing / Voice Listening Indicator
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            val statusLine = when {
                isListeningVoice -> "🎤 Listening... Speak naturally"
                isTyping -> "CELESTRA is typing... 💬"
                else -> ""
            }
            if (statusLine.isNotEmpty()) {
                Text(
                    text = statusLine,
                    color = V2MemLavender,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // Bottom Human Input Bar: ❤️ + Input + 🎤 + Send
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(V2ToolbarBg)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Surface(
                onClick = { if (!isTyping) onSendMessage("❤️") },
                color = V2PillBg,
                shape = CircleShape,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("v5_quick_heart_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("❤️", fontSize = 18.sp)
                }
            }

            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = {
                    Text(
                        text = "Talk to her like a real person...",
                        color = Color(0xFFB5AECB),
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = V2PillBg,
                    unfocusedContainerColor = V2PillBg,
                    focusedBorderColor = V2Pink,
                    unfocusedBorderColor = Color.Transparent,
                    cursorColor = V2Pink
                ),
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
                    .weight(1f)
                    .testTag("v5_chat_input")
            )

            Surface(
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
                color = if (isListeningVoice) V2Pink else V2PillBg,
                shape = CircleShape,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("v5_mic_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = "Speak to CELESTRA V5",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Button(
                onClick = {
                    val trimmed = inputText.trim()
                    if (trimmed.isNotEmpty() && !isTyping) {
                        inputText = ""
                        onSendMessage(trimmed)
                    }
                },
                enabled = inputText.isNotBlank() && !isTyping,
                colors = ButtonDefaults.buttonColors(
                    containerColor = V2Pink,
                    disabledContainerColor = V2PillBg
                ),
                shape = RoundedCornerShape(24.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("v5_send_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Send human message",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Send", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
    }

    if (showForgetConfirm) {
        AlertDialog(
            onDismissRequest = { showForgetConfirm = false },
            containerColor = V2Surface,
            title = {
                Text("Forget Everything in V5?", color = Color.White, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    "Do you really want me to reset our V5 conversation & Human DNA preferences?",
                    color = Color(0xFFE5DFF5),
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showForgetConfirm = false
                        onForgetAll()
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Forget Everything", color = V4ErrorRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showForgetConfirm = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Keep Memories", color = V2MemLavender)
                }
            }
        )
    }
}

@Composable
private fun V5ToolbarPill(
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
private fun V5DnaButton(
    label: String,
    color: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = color,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(text = label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun V5ChatRow(
    message: V5HumanMessage,
    isCreatorMode: Boolean,
    revealedText: String?
) {
    val isMe = message.who == "me"
    val timeText = remember(message.time) {
        SimpleDateFormat("h:mm a", Locale.US).format(Date(message.time))
    }
    val displayText = revealedText ?: message.text

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom
    ) {
        if (!isMe) {
            V5AvatarCircle(symbol = "✨")
            Spacer(modifier = Modifier.width(8.dp))
        }

        Column(
            modifier = Modifier
                .widthIn(max = 305.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = 18.dp,
                        topEnd = 18.dp,
                        bottomStart = if (isMe) 18.dp else 4.dp,
                        bottomEnd = if (isMe) 4.dp else 18.dp
                    )
                )
                .background(if (isMe) V2Violet else V2Surface)
                .padding(horizontal = 14.dp, vertical = 11.dp)
        ) {
            Text(
                text = displayText,
                color = Color.White,
                fontSize = 14.5.sp,
                lineHeight = 22.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (isMe) "You • $timeText" else "CELESTRA • 99% Human • $timeText",
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 11.sp
            )
        }

        if (isMe) {
            Spacer(modifier = Modifier.width(8.dp))
            V5AvatarCircle(symbol = if (isCreatorMode) "👑" else "💛")
        }
    }
}

@Composable
private fun V5AvatarCircle(symbol: String) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(V2Violet, V2Pink)))
    ) {
        Text(text = symbol, fontSize = 19.sp)
    }
}
