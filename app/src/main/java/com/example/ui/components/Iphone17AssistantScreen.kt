package com.example.ui.components

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ChatBubbleItem
import com.example.domain.ChatMessage
import com.example.domain.ProofImage
import com.example.domain.Sender
import com.example.ui.CelestraThemeLook

@Composable
fun Iphone17AssistantScreen(
    messages: List<ChatMessage>,
    currentInput: String,
    themeLook: CelestraThemeLook,
    clockTime: String,
    isOnline: Boolean,
    isListening: Boolean,
    voiceRmsLevel: Float = 0f,
    isGenerating: Boolean,
    loadingStep: String,
    fireworksEnabled: Boolean,
    activeFireworksSessionId: String?,
    isCameraOpen: Boolean,
    wakeListeningEnabled: Boolean = false,
    userDisplayName: String = "Friend",
    showAskNamePrompt: Boolean = false,
    onSaveLocalUserName: (String) -> Unit = {},
    onDismissAskNamePrompt: () -> Unit = {},
    onSignInWithGoogle: () -> Unit = {},
    onInputChange: (String) -> Unit,
    onSendMessage: () -> Unit,
    onStartVoice: () -> Unit,
    onStopVoice: () -> Unit = {},
    onSpeakResponse: (String) -> Unit,
    onToggleCamera: (Boolean) -> Unit,
    onDetectBitmap: (Bitmap) -> Unit,
    onUploadPhoto: (Uri) -> Unit,
    onSaveMedia: (String, Boolean, String) -> Unit,
    onRegenerateMedia: (String) -> Unit,
    onEditImage: (String, String) -> Unit = { _, _ -> },
    onEditVideo: (String) -> Unit = {},
    onOpenMovieDirector: () -> Unit = {},
    onRetryInvisibleImage: (String, String) -> Unit = { _, _ -> },
    onSubmitFeedback: (String, String, Boolean, String, Boolean) -> Unit,
    onCopySuccess: (String) -> Unit,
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

    val isIphone17 = themeLook == CelestraThemeLook.IPHONE_17
    val infiniteTransition = rememberInfiniteTransition(label = "iphone17_glow")
    val haloShift by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isListening || isGenerating) 1800 else 5000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "halo_shift"
    )

    val bezelBrush = if (isIphone17) {
        Brush.linearGradient(
            colors = listOf(
                Color(0xFF00D2FF).copy(alpha = 0.65f + 0.25f * haloShift),
                Color(0xFF8B5CF6).copy(alpha = 0.72f),
                Color(0xFFEC4899).copy(alpha = 0.62f + 0.25f * (1f - haloShift)),
                Color(0xFFF97316).copy(alpha = 0.58f)
            ),
            start = Offset(0f, 0f),
            end = Offset(1000f * (0.4f + haloShift), 1600f)
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color(0xFF334155),
                Color(0xFF64748B),
                Color(0xFF334155)
            )
        )
    }

    val displayTimeShort = remember(clockTime) {
        clockTime.substringAfter(" ", "09:41").take(5)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF03050C))
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF050814),
                        Color(0xFF0C1428),
                        Color(0xFF060A17)
                    )
                )
            )
            .border(width = if (isListening || isGenerating) 2.5.dp else 1.8.dp, brush = bezelBrush, shape = RoundedCornerShape(28.dp))
            .imePadding()
            .testTag("iphone17_assistant_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // iOS Status Strip (Time, Dynamic Island / Notch, Signal, Battery)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = displayTimeShort,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )

                // Dynamic Island Pill (iPhone 17) / Classic Speaker Notch (iPhone)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black)
                        .border(
                            width = 1.dp,
                            color = if (isIphone17) Color(0xFF38BDF8).copy(alpha = 0.55f) else Color(0xFF334155),
                            shape = RoundedCornerShape(50)
                        )
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (isOnline) Color(0xFF34D399) else Color(0xFFFBBF24))
                        )
                        Text(
                            text = if (isOnline) "Online" else "Offline",
                            color = Color(0xFFE2E8F0),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.SignalCellularAlt,
                        contentDescription = "Cellular Signal",
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                    Icon(
                        imageVector = if (isOnline) Icons.Default.Wifi else Icons.Default.WifiOff,
                        contentDescription = if (isOnline) "Wi-Fi Connected" else "Offline",
                        tint = if (isOnline) Color(0xFF34D399) else Color(0xFFFBBF24),
                        modifier = Modifier.size(14.dp)
                    )
                    Icon(
                        imageVector = Icons.Default.BatteryFull,
                        contentDescription = "Battery",
                        tint = Color(0xFF34D399),
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            // Clean Middle Chat Area ONLY (no app icons row, no iPhone 17 Home box)
            // Real 5-second shooting-up & exploding fireworks overlay renders right inside this chat area.
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFFF3F8FF))
                    .border(1.dp, Color(0x6638BDF8), RoundedCornerShape(20.dp))
            ) {
                if (messages.isEmpty() && !isGenerating) {
                    CelestraHomeHero(
                        userName = userDisplayName,
                        isDarkSurface = false,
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
                            .testTag("iphone17_chat_history"),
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

                        if (isGenerating) {
                            item(key = "iphone17_loading") {
                                CelestraSpinningGlobeIndicator(
                                    loadingStep = loadingStep.ifBlank { "Thinking straight..." },
                                    isDarkSurface = false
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

            // Single Meta-AI Bottom Bar ([Ask anything...] [Single Camera Icon] [Send >] or Voice Blue Circle)
            MetaAiComposerBar(
                currentInput = currentInput,
                isListening = isListening,
                voiceRmsLevel = voiceRmsLevel,
                isGenerating = isGenerating,
                isCameraOpen = isCameraOpen,
                isDarkSurface = true,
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

            // iPhone Home Bar Indicator
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(108.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color(0x88FFFFFF))
                )
            }
        }
    }
}
