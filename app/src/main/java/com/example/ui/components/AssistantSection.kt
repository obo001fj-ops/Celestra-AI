package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import android.content.Intent
import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeMute
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.ChatMessage
import com.example.domain.QuantumConsensusResult
import com.example.domain.Sender
import com.example.ui.theme.CelestraBorder
import com.example.ui.theme.CelestraCyan
import com.example.ui.theme.CelestraCyanDark
import com.example.ui.theme.CelestraEmerald
import com.example.ui.theme.CelestraEmeraldDark
import com.example.ui.theme.CelestraInputBg
import com.example.ui.theme.CelestraSurface
import com.example.ui.theme.CelestraSurfaceElevated
import com.example.ui.theme.CelestraSurfaceVariant
import com.example.ui.theme.CelestraTextMuted
import com.example.ui.theme.CelestraTextPrimary
import com.example.ui.theme.CelestraTextSecondary
import com.example.ui.theme.CelestraViolet

@Composable
fun AssistantSection(
    messages: List<ChatMessage>,
    inputText: String,
    onInputChange: (String) -> Unit,
    onSendMessage: () -> Unit,
    onStartVoice: () -> Unit,
    onSpeakResponse: (String) -> Unit,
    onSelectSuggestion: (String) -> Unit,
    isSpeaking: Boolean,
    isListening: Boolean,
    isGeneratingResponse: Boolean = false,
    loadingStep: String = "",
    speechRate: Float = 1.0f,
    onSpeechRateChange: (Float) -> Unit = {},
    speechOutputEnabled: Boolean = false,
    onToggleSpeechOutput: () -> Unit = {},
    learnedCount: Int = 0,
    onSaveCorrection: (userQuestion: String, correction: String, messageId: String) -> Unit = { _, _, _ -> },
    onUploadCsv: (fileName: String, content: String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()

    var showCsvDialog by remember { mutableStateOf(false) }
    var csvInput by remember { mutableStateOf("Product, Sales\nLaptop, 850000\nPhone, 420000\nHeadphones, 65000\nSmartwatch, 110000\nTablet, 230000") }

    if (showCsvDialog) {
        AlertDialog(
            onDismissRequest = { showCsvDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Description, contentDescription = null, tint = CelestraCyan)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Upload / Paste CSV Data", color = CelestraTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column {
                    Text(
                        text = "Paste your CSV rows below (e.g. Product, Sales):",
                        color = CelestraTextSecondary,
                        fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = csvInput,
                        onValueChange = { csvInput = it },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 220.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = CelestraInputBg,
                            unfocusedContainerColor = CelestraInputBg,
                            focusedBorderColor = CelestraCyan,
                            unfocusedBorderColor = CelestraBorder,
                            focusedTextColor = CelestraTextPrimary,
                            unfocusedTextColor = CelestraTextPrimary
                        ),
                        shape = RoundedCornerShape(8.dp)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (csvInput.isNotBlank()) {
                            onUploadCsv("sales_data.csv", csvInput)
                            showCsvDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CelestraEmerald)
                ) {
                    Text("Load & Analyze CSV", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCsvDialog = false }) {
                    Text("Cancel", color = CelestraTextMuted)
                }
            },
            containerColor = CelestraSurface,
            shape = RoundedCornerShape(12.dp)
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(CelestraSurfaceVariant)
            .border(1.dp, CelestraBorder, RoundedCornerShape(13.dp))
            .padding(16.dp)
            .testTag("assistant_panel")
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "CELESTRA Live Assistant",
                        color = CelestraCyan,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                    Text(
                        text = if (learnedCount > 0) "Learned $learnedCount item(s) from your feedback." else "Direct answers with voice and interactive learning.",
                        color = CelestraEmerald,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                if (isGeneratingResponse) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(CelestraSurface)
                            .border(1.dp, CelestraCyanDark, RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        CircularProgressIndicator(
                            color = CelestraCyan,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (loadingStep.isNotBlank()) loadingStep.take(30) + if (loadingStep.length > 30) "..." else "" else "Processing...",
                            color = CelestraCyan,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Quick suggestion chips (User specification: Today, Maths, Image, CSV)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "📅 Today" to "What is today date?",
                    "🧮 Maths" to "Solve 2x + 6 = 18, show all steps",
                    "🎨 Image" to "Generate an image of a shiny blue robot",
                    "📁 CSV" to "OPEN_CSV_DIALOG",
                    "📖 Definition" to "What is a norm? Explain in simple language with an example",
                    "⚛ Quantum" to "Explain photosynthesis with step-by-step reasoning",
                    "Calculate 250 + 480" to "Calculate 250 + 480"
                ).forEach { (label, action) ->
                    SuggestionChip(
                        onClick = {
                            if (action == "OPEN_CSV_DIALOG") {
                                showCsvDialog = true
                            } else {
                                onSelectSuggestion(action)
                            }
                        },
                        label = { Text(label, fontSize = 11.sp, color = CelestraCyan) },
                        colors = SuggestionChipDefaults.suggestionChipColors(
                            containerColor = CelestraSurface
                        ),
                        border = SuggestionChipDefaults.suggestionChipBorder(
                            enabled = true,
                            borderColor = CelestraBorder
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Chat Transcript Box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 200.dp, max = 340.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(CelestraInputBg)
                    .border(1.dp, CelestraBorder, RoundedCornerShape(9.dp))
                    .padding(12.dp)
                    .verticalScroll(scrollState)
                    .testTag("chat_output_box")
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    messages.forEachIndexed { idx, msg ->
                        val precedingUserMsg = messages.take(idx).filter { it.sender == Sender.USER }.lastOrNull()?.text ?: ""
                        MessageItem(
                            message = msg,
                            precedingUserQuestion = precedingUserMsg,
                            onSpeak = { onSpeakResponse(msg.text) },
                            onSaveCorrection = onSaveCorrection
                        )
                    }

                    if (isGeneratingResponse) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(CelestraSurface)
                                .border(1.dp, CelestraCyan.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                                .padding(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(
                                    color = CelestraCyan,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (loadingStep.isNotBlank()) loadingStep else "✦ Step 1 of 3: Getting a fast answer...",
                                    color = CelestraCyan,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // User Input text field
            OutlinedTextField(
                value = inputText,
                onValueChange = onInputChange,
                placeholder = {
                    Text(
                        text = if (isListening) "Listening..." else "Ask anything...",
                        color = if (isListening) CelestraEmerald else CelestraTextMuted
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("user_input_field"),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = CelestraInputBg,
                    unfocusedContainerColor = CelestraInputBg,
                    focusedBorderColor = CelestraCyan,
                    unfocusedBorderColor = CelestraBorder,
                    focusedTextColor = CelestraTextPrimary,
                    unfocusedTextColor = CelestraTextPrimary
                ),
                shape = RoundedCornerShape(9.dp),
                singleLine = false,
                maxLines = 3
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Buttons: Send, Speak Input, Audio Feed Toggle
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                Button(
                    onClick = onSendMessage,
                    enabled = !isGeneratingResponse,
                    colors = ButtonDefaults.buttonColors(containerColor = CelestraCyanDark),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.testTag("send_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Send", color = Color.White)
                }

                Button(
                    onClick = onStartVoice,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isListening) CelestraEmerald else CelestraCyanDark
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.testTag("voice_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = "Voice",
                        modifier = Modifier.size(16.dp),
                        tint = if (isListening) Color(0xFF003828) else Color.White
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isListening) "Listening..." else "🎙 Speak Input",
                        color = if (isListening) Color(0xFF003828) else Color.White
                    )
                }

                Button(
                    onClick = onToggleSpeechOutput,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (speechOutputEnabled) CelestraEmeraldDark else CelestraSurface
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.testTag("speech_toggle_button")
                ) {
                    Icon(
                        imageVector = if (speechOutputEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeMute,
                        contentDescription = "Toggle speech",
                        modifier = Modifier.size(16.dp),
                        tint = if (speechOutputEnabled) CelestraEmerald else CelestraTextSecondary
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (speechOutputEnabled) "🔊 Audio Feed: ON" else "🔈 Audio Feed: OFF",
                        color = if (speechOutputEnabled) CelestraEmerald else CelestraTextSecondary,
                        fontSize = 12.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Voice Speed & Rate Control Selector (0.8x, 1.0x, 1.25x)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                Icon(
                    imageVector = Icons.Default.Speed,
                    contentDescription = null,
                    tint = CelestraTextMuted,
                    modifier = Modifier.size(16.dp)
                )
                Text("Voice Speed:", color = CelestraTextSecondary, fontSize = 11.sp)
                listOf(0.8f to "0.8x (Slow)", 1.0f to "1.0x (Normal)", 1.25f to "1.25x (Fast)").forEach { (rate, label) ->
                    val isSelected = kotlin.math.abs(speechRate - rate) < 0.05f
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isSelected) CelestraSurfaceElevated else CelestraSurface)
                            .border(1.dp, if (isSelected) CelestraCyan else CelestraBorder, RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        TextButton(
                            onClick = { onSpeechRateChange(rate) },
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                            modifier = Modifier.height(24.dp)
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                color = if (isSelected) CelestraCyan else CelestraTextMuted
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MessageItem(
    message: ChatMessage,
    precedingUserQuestion: String = "",
    onSpeak: () -> Unit,
    onSaveCorrection: (userQuestion: String, correction: String, messageId: String) -> Unit = { _, _, _ -> }
) {
    val isCelestra = message.sender == Sender.CELESTRA
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        if (!isCelestra) {
            // User question bubble
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(CelestraSurfaceElevated)
                    .border(1.dp, CelestraBorder, RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = message.text,
                    color = CelestraTextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(CelestraSurface)
                    .border(1.dp, CelestraBorder, RoundedCornerShape(12.dp))
                    .padding(14.dp)
            ) {
                if (!message.moduleTag.isNullOrBlank()) {
                    Text(
                        text = message.moduleTag,
                        color = CelestraCyan,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }

                if (message.imageUrl != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(CelestraSurfaceVariant)
                            .padding(bottom = 8.dp)
                    ) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(message.imageUrl)
                                .crossfade(true)
                                .build(),
                            contentDescription = message.text,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 180.dp, max = 280.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = {
                                    try {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(message.imageUrl))
                                        context.startActivity(intent)
                                    } catch (_: Exception) {}
                                },
                                modifier = Modifier.height(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = "Open Full Image",
                                    tint = CelestraCyan,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Full Image", fontSize = 11.sp, color = CelestraCyan)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = message.text,
                        color = CelestraTextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 25.sp,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onSpeak,
                        modifier = Modifier
                            .size(36.dp)
                            .padding(start = 6.dp)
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
        }
    }
}

@Composable
fun ConsensusDetailBox(consensus: QuantumConsensusResult) {
    var isExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 4.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(CelestraSurfaceVariant)
            .border(1.dp, CelestraBorder, RoundedCornerShape(8.dp))
            .padding(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "⚛ Frontier AI Consensus Mesh",
                    color = CelestraCyan,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "(${consensus.consensusDurationMs}ms)",
                    color = CelestraTextMuted,
                    fontSize = 10.sp
                )
            }

            TextButton(
                onClick = { isExpanded = !isExpanded },
                modifier = Modifier.height(24.dp)
            ) {
                Text(
                    text = if (isExpanded) "Hide Inputs" else "Inspect AIs",
                    color = CelestraCyan,
                    fontSize = 10.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Probability amplitudes across Gemini, ChatGPT, Meta LLaMA, Claude
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            consensus.candidates.forEach { cand ->
                val isWinner = cand.isWinner
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (isWinner) CelestraSurfaceElevated else CelestraSurface)
                        .border(
                            1.dp,
                            if (isWinner) CelestraCyan else CelestraBorder,
                            RoundedCornerShape(4.dp)
                        )
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "${cand.engineName}: ${cand.probabilityPercent}%",
                        color = if (isWinner) CelestraCyan else CelestraTextSecondary,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        AnimatedVisibility(visible = isExpanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Frontier AI Raw Candidates (Gemini, ChatGPT, Meta, Claude):",
                    color = CelestraEmerald,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )

                consensus.candidates.forEach { cand ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(CelestraSurface)
                            .border(1.dp, CelestraBorder, RoundedCornerShape(6.dp))
                            .padding(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "● ${cand.engineName}",
                                color = CelestraViolet,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = "Weight: ${String.format(java.util.Locale.US, "%.2f", cand.weight)}",
                                color = CelestraTextMuted,
                                fontSize = 10.sp
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = cand.text.take(350) + if (cand.text.length > 350) "..." else "",
                            color = CelestraTextSecondary,
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        )
                    }
                }

                if (consensus.sources.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "🌐 Web Citations & Grounding Sources:",
                        color = CelestraEmerald,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    consensus.sources.take(3).forEach { src ->
                        Text(
                            text = "• ${src.title}: ${src.snippet.take(120)}",
                            color = CelestraTextMuted,
                            fontSize = 10.sp,
                            lineHeight = 13.sp
                        )
                    }
                }
            }
        }
    }
}
