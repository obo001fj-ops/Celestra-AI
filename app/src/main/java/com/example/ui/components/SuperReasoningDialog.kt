package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.util.SuperReasoningHelper
import com.example.util.SuperReasoningResult
import com.example.util.SuperReasoningState

private sealed interface SuperReasoningEntry {
    val keyId: String

    data class TextBubble(
        override val keyId: String,
        val isUser: Boolean,
        val text: String
    ) : SuperReasoningEntry

    data class ReasoningCard(
        override val keyId: String,
        val result: SuperReasoningResult
    ) : SuperReasoningEntry
}

@Composable
fun SuperReasoningDialog(
    state: SuperReasoningState,
    initialUnlocked: Boolean,
    userDisplayName: String,
    isCreatorMode: Boolean,
    onUnlockWithCreatorPin: () -> Unit,
    onRunReasoningQuery: (String) -> SuperReasoningResult,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()

    var isUnlocked by remember(initialUnlocked) { mutableStateOf(initialUnlocked) }
    var showPinDialog by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }
    var queryInput by remember { mutableStateOf("") }
    var pendingQuery by remember { mutableStateOf<String?>(null) }

    val safeName = if (isCreatorMode) "Creator" else userDisplayName.ifBlank { "Friend" }

    val entries = remember {
        mutableStateListOf<SuperReasoningEntry>(
            SuperReasoningEntry.TextBubble(
                keyId = "sr_welcome",
                isUser = false,
                text = buildString {
                    appendLine("👑 CELESTRA V2 — KNOWLEDGE OF ALL AI + 7 TRILLION X BETTER")
                    appendLine()
                    appendLine("Hello $safeName! I combine strengths from all ${SuperReasoningHelper.ALL_INFUSED_AI.size} AI systems:")
                    appendLine("• 🧠 Knowledge Of All AI: Meta AI, OpenAI, Google, Microsoft, Anthropic, xAI, DeepSeek, Tesla, NVIDIA, NASA & more.")
                    appendLine("• 🔥 7T Super Reasoning (${state.powerLabel}): Evaluates Normal, Smart & Genius paths across 6 structured steps.")
                    appendLine("• 📚 Self-Learning: Level ${state.level} • IQ ${state.iq} • Learned ${state.learned} — grows every time we talk.")
                    appendLine("• 💡 Idea Machine & Future Vision: 10 Business Ideas, Coding Academy & 1/5/10-Year Plans.")
                    appendLine()
                    if (initialUnlocked) {
                        append("✅ CREATOR VERIFIED — Tap any chip below (try WHAT AI DO YOU KNOW) or ask me anything!")
                    } else {
                        append("🔐 Tap Unlock (PIN 7777) or type \"creator\" to unlock full V2 7T power.")
                    }
                }
            )
        )
    }

    val spinTransition = rememberInfiniteTransition(label = "new_era_spin")
    val spinDegrees by spinTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "new_era_spin_deg"
    )

    LaunchedEffect(entries.size) {
        if (entries.isNotEmpty()) {
            listState.animateScrollToItem(entries.lastIndex)
        }
    }

    fun executeReasoning(prompt: String) {
        val result = onRunReasoningQuery(prompt)
        entries.add(
            SuperReasoningEntry.ReasoningCard(
                keyId = "sr_res_${System.currentTimeMillis()}_${entries.size}",
                result = result
            )
        )
    }

    fun handleSubmit(rawText: String) {
        val text = rawText.trim()
        if (text.isBlank()) return
        entries.add(
            SuperReasoningEntry.TextBubble(
                keyId = "sr_u_${System.currentTimeMillis()}_${entries.size}",
                isUser = true,
                text = text
            )
        )
        val low = text.lowercase()
        if ((low == "creator" || low.contains("unlock")) && !isUnlocked) {
            showPinDialog = true
            return
        }
        if (!isUnlocked) {
            pendingQuery = text
            entries.add(
                SuperReasoningEntry.TextBubble(
                    keyId = "sr_needpin_${System.currentTimeMillis()}",
                    isUser = false,
                    text = "🔐 Enter Creator PIN (7777) to unlock CELESTRA Super Reasoning & Self-Learning!"
                )
            )
            showPinDialog = true
            return
        }
        executeReasoning(text)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF02010A))
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .testTag("super_reasoning_dialog")
        ) {
            // Top Gradient Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF7F1D1D), Color(0xFF312E81), Color(0xFF14532D), Color(0xFF1A0A2E))
                        )
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(48.dp)
                        .testTag("close_super_reasoning_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close Super Reasoning",
                        tint = Color.White
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 44.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .rotate(spinDegrees)
                            .clip(CircleShape)
                            .background(
                                Brush.sweepGradient(
                                    listOf(
                                        Color(0xFFEF4444),
                                        Color(0xFFF59E0B),
                                        Color(0xFF22C55E),
                                        Color(0xFF0EA5E9),
                                        Color(0xFFA855F7),
                                        Color(0xFFEF4444)
                                    )
                                )
                            )
                            .padding(3.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF0B0714)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "🧠👑",
                            fontSize = 20.sp,
                            modifier = Modifier.rotate(-spinDegrees)
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "CELESTRA V2 • ALL AI + 7T",
                        style = TextStyle(
                            brush = Brush.horizontalGradient(
                                listOf(
                                    Color(0xFFFDE047),
                                    Color(0xFF22C55E),
                                    Color(0xFF0EA5E9),
                                    Color(0xFFA855F7)
                                )
                            ),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.5.sp
                        ),
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Knowledge Of All ${SuperReasoningHelper.ALL_INFUSED_AI.size} AI • 7 Trillion X Better • Future Vision",
                        color = Color(0xFFE2E8F0),
                        fontSize = 10.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // Live AI Known / 7T Power / Level / Learned Telemetry Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xFF7F1D1D), Color(0xFF312E81), Color(0xFF14532D), Color(0xFF7C3AED))
                        )
                    )
                    .border(1.dp, Color(0xFFF59E0B), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp)
                    .testTag("super_reasoning_stats_bar"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("🧠 AI: ${SuperReasoningHelper.ALL_INFUSED_AI.size}", color = Color(0xFFFDE047), fontSize = 10.sp, fontWeight = FontWeight.Black)
                Text("🔥 ${state.powerLabel}", color = Color(0xFF7DD3FC), fontSize = 10.sp, fontWeight = FontWeight.Black)
                Text("⚡ LVL: ${state.level}", color = Color(0xFF86EFAC), fontSize = 10.sp, fontWeight = FontWeight.Black)
                Text("📚 ${state.learned} • IQ ${state.iq}", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black)
            }

            // Creator Unlock Status Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF1E1B2E))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isUnlocked) {
                        "👑 CREATOR: UNLOCKED • LEVEL ${state.level} • IQ ${state.iq}"
                    } else {
                        "🔐 CREATOR: LOCKED • PIN 7777"
                    },
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        if (isUnlocked) {
                            handleSubmit("GIVE ME BUSINESS IDEA")
                        } else {
                            showPinDialog = true
                        }
                    },
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color.Black
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("super_reasoning_unlock_button")
                ) {
                    Text(
                        text = if (isUnlocked) "💡 GENIUS IDEA" else "🔐 UNLOCK",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }

            // One-Tap Quick Prompt Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val quickPrompts = listOf(
                    "🧠 WHAT AI DO YOU KNOW" to "WHAT AI DO YOU KNOW",
                    "💡 GIVE ME BUSINESS IDEA" to "GIVE ME BUSINESS IDEA",
                    "💻 TEACH ME CODING" to "TEACH ME CODING",
                    "🌍 PLAN MY FUTURE" to "PLAN MY FUTURE",
                    "👑 WHO ARE YOU" to "WHO ARE YOU",
                    "🚀 Scale Startup With Zero Capital" to "Scale startup with zero capital"
                )
                quickPrompts.forEach { (label, prompt) ->
                    Box(
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF1E1B2E))
                            .border(1.dp, Color(0xFFF59E0B), RoundedCornerShape(18.dp))
                            .clickable { handleSubmit(prompt) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = Color(0xFFFDE68A),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Scrollable Stream
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .testTag("super_reasoning_chat_list"),
                contentPadding = PaddingValues(vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(entries, key = { it.keyId }) { item ->
                    when (item) {
                        is SuperReasoningEntry.TextBubble -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = if (item.isUser) Arrangement.End else Arrangement.Start
                            ) {
                                Box(
                                    modifier = Modifier
                                        .widthIn(max = 350.dp)
                                        .clip(
                                            RoundedCornerShape(
                                                topStart = 20.dp,
                                                topEnd = 20.dp,
                                                bottomStart = if (item.isUser) 20.dp else 6.dp,
                                                bottomEnd = if (item.isUser) 6.dp else 20.dp
                                            )
                                        )
                                        .background(
                                            if (item.isUser) {
                                                Brush.linearGradient(listOf(Color(0xFF0EA5E9), Color(0xFF7C3AED)))
                                            } else {
                                                SolidColor(Color(0xFF1E1B2E))
                                            }
                                        )
                                        .padding(14.dp)
                                ) {
                                    Text(
                                        text = item.text,
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        lineHeight = 20.sp
                                    )
                                }
                            }
                        }

                        is SuperReasoningEntry.ReasoningCard -> {
                            SuperReasoningResultCard(
                                result = item.result,
                                onCopy = {
                                    val fullText = buildString {
                                        appendLine(item.result.title)
                                        appendLine()
                                        appendLine(item.result.steps.joinToString("\n"))
                                        appendLine()
                                        appendLine(item.result.solutionBody)
                                        appendLine()
                                        appendLine(item.result.goldSummary)
                                    }
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    clipboard?.setPrimaryClip(ClipData.newPlainText("CELESTRA Super Reasoning", fullText))
                                    Toast.makeText(context, "Copied Super Reasoning Plan", Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = Color(0xFF222222))

            // Composer Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0B0714))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .background(Color(0xFF1E1B2E))
                        .border(1.dp, Color(0xFF333333), RoundedCornerShape(28.dp))
                        .padding(horizontal = 16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (queryInput.isEmpty()) {
                            Text(
                                text = "Ask anything: code, business, school, idea, future...",
                                color = Color(0xFF94A3B8),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = queryInput,
                            onValueChange = { queryInput = it },
                            textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                            singleLine = true,
                            cursorBrush = SolidColor(Color(0xFFF59E0B)),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                    val q = queryInput.trim()
                                    if (q.isNotBlank()) {
                                        queryInput = ""
                                        handleSubmit(q)
                                    }
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("super_reasoning_input")
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFFEF4444), Color(0xFF22C55E))
                            )
                        )
                        .clickable(enabled = queryInput.isNotBlank()) {
                            val q = queryInput.trim()
                            if (q.isNotBlank()) {
                                queryInput = ""
                                handleSubmit(q)
                            }
                        }
                        .testTag("super_reasoning_send_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Run Super Reasoning",
                        tint = Color.Black,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }

    if (showPinDialog) {
        AlertDialog(
            onDismissRequest = {
                showPinDialog = false
                pinError = null
                pendingQuery = null
            },
            containerColor = Color(0xFF1E1B2E),
            title = {
                Text(
                    text = "🔐 Unlock New Era Super Reasoning",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Enter Creator PIN (7777) to unlock full self-learning & Super Reasoning power.",
                        color = Color(0xFFCBD5E1),
                        fontSize = 13.sp
                    )
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = {
                            pinInput = it
                            pinError = null
                        },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.NumberPassword,
                            imeAction = ImeAction.Done
                        ),
                        placeholder = { Text("Creator PIN", color = Color(0xFF94A3B8)) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFFF59E0B),
                            unfocusedBorderColor = Color(0xFF475569)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("super_reasoning_pin_input")
                    )
                    if (!pinError.isNullOrBlank()) {
                        Text(
                            text = pinError!!,
                            color = Color(0xFFEF4444),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (pinInput.trim() == SuperReasoningHelper.CREATOR_PIN) {
                            isUnlocked = true
                            showPinDialog = false
                            pinInput = ""
                            pinError = null
                            onUnlockWithCreatorPin()
                            entries.add(
                                SuperReasoningEntry.TextBubble(
                                    keyId = "sr_unlocked_${System.currentTimeMillis()}",
                                    isUser = false,
                                    text = "👑🧠 UNLOCKED! Level ${state.level + 1} • IQ ${900 + (state.level + 1) * 10} — Ask me anything!"
                                )
                            )
                            val resume = pendingQuery
                            pendingQuery = null
                            if (!resume.isNullOrBlank()) {
                                executeReasoning(resume)
                            }
                        } else {
                            pinError = "❌ Wrong PIN. PIN is 7777."
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED)),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("super_reasoning_pin_confirm")
                ) {
                    Text("Unlock", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showPinDialog = false
                        pinError = null
                        pendingQuery = null
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel", color = Color(0xFF94A3B8))
                }
            }
        )
    }
}

@Composable
private fun SuperReasoningResultCard(
    result: SuperReasoningResult,
    onCopy: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF1E1B2E))
            .border(1.5.dp, Color(0xFFF59E0B), RoundedCornerShape(18.dp))
            .padding(14.dp)
            .testTag("super_reasoning_result_card"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = result.title,
                color = Color(0xFFFDE047),
                fontSize = 13.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = onCopy,
                border = BorderStroke(1.dp, Color(0xFF00E5FF)),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = "Copy Plan",
                    tint = Color(0xFF00E5FF),
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Copy", color = Color(0xFF00E5FF), fontSize = 11.sp)
            }
        }

        // Terminal Super-Reasoning Steps Box (.box)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color.Black)
                .border(1.dp, Color(0xFF00E5FF), RoundedCornerShape(12.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "🧠 6-STEP SUPER REASONING ENGINE • ${result.categoryTag}",
                color = Color(0xFF00E5FF),
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
            result.steps.forEach { step ->
                Text(
                    text = step,
                    color = Color(0xFF00FF00),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
            }
        }

        // Domain Knowledge Output
        Text(
            text = result.solutionBody,
            color = Color.White,
            fontSize = 13.sp,
            lineHeight = 19.sp
        )

        // Gold Actionable Summary Box (.goldBox)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(
                    Brush.linearGradient(
                        listOf(
                            Color(0xFFFEF08A),
                            Color(0xFFF59E0B),
                            Color(0xFF86EFAC),
                            Color(0xFF7DD3FC)
                        )
                    )
                )
                .border(1.5.dp, Color.White, RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = result.goldSummary,
                color = Color.Black,
                fontSize = 12.sp,
                fontWeight = FontWeight.Black,
                lineHeight = 17.sp
            )
            Text(
                text = "⚡ Self-Learned! Level ${result.newLevel} • IQ ${result.newIq} • ${result.newLearned} Learned",
                color = Color(0xFF1E1B2E),
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}
