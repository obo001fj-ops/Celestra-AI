package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.PhotoCamera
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
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.domain.ProofImage
import com.example.ui.theme.V2Bg
import com.example.ui.theme.V2MemLavender
import com.example.ui.theme.V2PanelBg
import com.example.ui.theme.V2PillBg
import com.example.ui.theme.V2Pink
import com.example.ui.theme.V2Surface
import com.example.ui.theme.V2ToolbarBg
import com.example.ui.theme.V2Violet
import com.example.util.CelestraV2WorkspaceHelper
import com.example.util.V2ProjectMessage
import com.example.util.V2WorkspaceStore

@Composable
fun CelestraV2WorkspaceScreen(
    store: V2WorkspaceStore,
    isThinking: Boolean,
    userDisplayName: String,
    isCreatorMode: Boolean,
    onSelectProject: (String) -> Unit,
    onCreateProject: (String) -> Unit,
    onSendMessage: (String) -> Unit,
    onSendImage: (Uri, String) -> Unit,
    onUpdateCanvas: (String) -> Unit,
    onRunCanvasAction: (String) -> Unit,
    onClearMemory: () -> Unit,
    onExportJsonString: () -> String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var chatInput by remember { mutableStateOf("") }
    var isCanvasOpenMobile by remember { mutableStateOf(false) }
    var showProjectDropdown by remember { mutableStateOf(false) }
    var showNewProjectDialog by remember { mutableStateOf(false) }
    var newProjectName by remember { mutableStateOf("") }
    var showClearConfirm by remember { mutableStateOf(false) }
    var expandedImageUri by remember { mutableStateOf<String?>(null) }

    val currentData = remember(store) { CelestraV2WorkspaceHelper.currentProjectData(store) }
    val totalSaved = remember(store) { CelestraV2WorkspaceHelper.totalSavedMessages(store) }
    val listState = rememberLazyListState()

    val pickImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            onSendImage(uri, chatInput.trim())
            if (chatInput.isNotBlank()) chatInput = ""
        }
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val payload = onExportJsonString()
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(payload.toByteArray(Charsets.UTF_8))
                out.flush()
            }
            Toast.makeText(context, "All V2 memory exported!", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(
                context,
                "Export failed: ${e.localizedMessage ?: "unknown error"}",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    LaunchedEffect(currentData.chats.size, isThinking, store.current) {
        val totalItems = (if (currentData.chats.isEmpty()) 1 else currentData.chats.size) + if (isThinking) 1 else 0
        if (totalItems > 0) {
            listState.animateScrollToItem(totalItems - 1)
        }
    }

    val submitChat: () -> Unit = {
        val text = chatInput.trim()
        if (text.isNotBlank()) {
            chatInput = ""
            onSendMessage(text)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(V2Bg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .testTag("celestra_v2_workspace_root")
    ) {
        // Gradient Header matching ✨ CELESTRA V2
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(listOf(V2Violet, V2Pink)))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.25f))
                        .testTag("v2_close_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to Assistant",
                        tint = Color.White
                    )
                }
                Text(
                    text = "✨ CELESTRA V2",
                    color = Color.White,
                    fontWeight = FontWeight.Black,
                    fontSize = 18.sp,
                    letterSpacing = 2.sp
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.Black.copy(alpha = 0.30f))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "● MEMORY: ON • $totalSaved SAVED",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Top Toolbar: Project Selector + New Project + Canvas + Clear Memory + Export All
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(V2ToolbarBg)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                V2ToolbarPill(
                    text = "📁 ${store.current}",
                    trailingArrow = true,
                    onClick = { showProjectDropdown = true },
                    testTag = "v2_project_selector"
                )
                DropdownMenu(
                    expanded = showProjectDropdown,
                    onDismissRequest = { showProjectDropdown = false },
                    modifier = Modifier.background(V2Surface)
                ) {
                    store.projects.keys.forEach { projName ->
                        val msgCount = store.projects[projName]?.chats?.size ?: 0
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "📁 $projName ($msgCount)",
                                    color = if (projName == store.current) V2Pink else Color.White,
                                    fontWeight = if (projName == store.current) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            onClick = {
                                showProjectDropdown = false
                                onSelectProject(projName)
                            }
                        )
                    }
                }
            }

            V2ToolbarPill(
                text = "+ New Project",
                onClick = {
                    newProjectName = ""
                    showNewProjectDialog = true
                },
                testTag = "v2_new_project_button"
            )

            V2ToolbarPill(
                text = "🎨 Canvas",
                isActive = isCanvasOpenMobile,
                onClick = { isCanvasOpenMobile = !isCanvasOpenMobile },
                testTag = "v2_toggle_canvas_button"
            )

            V2ToolbarPill(
                text = "🗑️ Clear Memory",
                onClick = { showClearConfirm = true },
                testTag = "v2_clear_memory_button"
            )

            V2ToolbarPill(
                text = "⬇️ Export All",
                onClick = { exportJsonLauncher.launch("celestra-memory.json") },
                testTag = "v2_export_all_button"
            )
        }

        // Responsive Split Main Workspace: Side-by-side on wide >= 700dp, Slide-in Drawer on mobile
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val isWideScreen = maxWidth >= 700.dp

            Row(modifier = Modifier.fillMaxSize()) {
                // Left Pane: Memory strip + Chat Stream + Composer
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    Text(
                        text = "Memory: $totalSaved messages remembered • Project: ${store.current} • ${store.projects.size} Projects • Unlimited",
                        color = V2MemLavender,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(V2ToolbarBg)
                            .padding(horizontal = 14.dp, vertical = 5.dp)
                    )

                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .testTag("v2_chat_list"),
                        contentPadding = PaddingValues(vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (currentData.chats.isEmpty()) {
                            item(key = "v2_empty_greeting") {
                                V2ChatBubble(
                                    message = V2ProjectMessage(
                                        who = "ai",
                                        text = CelestraV2WorkspaceHelper.buildEmptyGreeting(
                                            userName = userDisplayName,
                                            isCreatorMode = isCreatorMode
                                        )
                                    ),
                                    onImageClick = {}
                                )
                            }
                        } else {
                            items(currentData.chats, key = { it.id }) { msg ->
                                V2ChatBubble(
                                    message = msg,
                                    onImageClick = { uri -> expandedImageUri = uri }
                                )
                            }
                        }

                        if (isThinking) {
                            item(key = "v2_thinking_bubble") {
                                V2ThinkingBubble()
                            }
                        }
                    }

                    // Bottom Composer
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(V2ToolbarBg)
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = {
                                pickImageLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(V2PillBg)
                                .testTag("v2_pick_image_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.PhotoCamera,
                                contentDescription = "Pick photo for project memory",
                                tint = Color.White
                            )
                        }

                        OutlinedTextField(
                            value = chatInput,
                            onValueChange = { chatInput = it },
                            placeholder = {
                                Text(
                                    "Talk to CELESTRA... Everything is remembered",
                                    color = Color(0xFFB5AECB),
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { submitChat() }),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = V2PillBg,
                                unfocusedContainerColor = V2PillBg,
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = V2Pink,
                                unfocusedBorderColor = Color.Transparent,
                                cursorColor = V2Pink
                            ),
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("v2_chat_input")
                        )

                        Button(
                            onClick = submitChat,
                            enabled = chatInput.isNotBlank() && !isThinking,
                            colors = ButtonDefaults.buttonColors(containerColor = V2Pink),
                            shape = RoundedCornerShape(20.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("v2_send_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Send", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                    }
                }

                // Wide-screen side-by-side Live Canvas (matches desktop > 700px CSS)
                if (isWideScreen) {
                    V2LiveCanvasPane(
                        projectName = store.current,
                        canvasText = currentData.canvas,
                        isThinking = isThinking,
                        showCloseButton = false,
                        onCanvasChange = onUpdateCanvas,
                        onRunCanvasAction = onRunCanvasAction,
                        onCopyCanvas = {
                            copyV2CanvasToClipboard(context, currentData.canvas)
                        },
                        onClosePane = {},
                        modifier = Modifier
                            .fillMaxHeight()
                            .widthIn(min = 280.dp)
                            .weight(0.72f)
                    )
                }
            }

            // Mobile slide-in Live Canvas overlay (matches @media(max-width:700px) drawer)
            if (!isWideScreen) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = isCanvasOpenMobile,
                    enter = slideInHorizontally(initialOffsetX = { it }),
                    exit = slideOutHorizontally(targetOffsetX = { it }),
                    modifier = Modifier.align(Alignment.CenterEnd)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.45f))
                    ) {
                        V2LiveCanvasPane(
                            projectName = store.current,
                            canvasText = currentData.canvas,
                            isThinking = isThinking,
                            showCloseButton = true,
                            onCanvasChange = onUpdateCanvas,
                            onRunCanvasAction = onRunCanvasAction,
                            onCopyCanvas = {
                                copyV2CanvasToClipboard(context, currentData.canvas)
                            },
                            onClosePane = { isCanvasOpenMobile = false },
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(0.90f)
                                .align(Alignment.CenterEnd)
                        )
                    }
                }
            }
        }
    }

    if (showNewProjectDialog) {
        AlertDialog(
            onDismissRequest = { showNewProjectDialog = false },
            containerColor = V2Surface,
            title = {
                Text("New Project Workspace", color = Color.White, fontWeight = FontWeight.Bold)
            },
            text = {
                OutlinedTextField(
                    value = newProjectName,
                    onValueChange = { newProjectName = it },
                    placeholder = {
                        Text("e.g. Movie Script, Coding, Research", color = Color(0xFFB5AECB))
                    },
                    textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = V2PillBg,
                        unfocusedContainerColor = V2PillBg,
                        focusedBorderColor = V2Pink,
                        unfocusedBorderColor = V2Violet
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("v2_new_project_name_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val name = newProjectName.trim()
                        if (name.isNotBlank()) {
                            showNewProjectDialog = false
                            onCreateProject(name)
                        }
                    },
                    enabled = newProjectName.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = V2Pink),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Create", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showNewProjectDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel", color = V2MemLavender)
                }
            }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = V2Surface,
            title = { Text("Clear V2 Workspace Memory?", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "This deletes all V2 project chats and canvases on this device. This cannot be undone.",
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
                    Text("Delete All", color = Color(0xFFFF4D6D), fontWeight = FontWeight.Bold)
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

    if (!expandedImageUri.isNullOrBlank()) {
        FullScreenImageViewerDialog(
            proofImage = ProofImage(
                url = expandedImageUri!!,
                caption = "${store.current} Attachment"
            ),
            onDismiss = { expandedImageUri = null },
            onSaveClick = {
                Toast.makeText(context, "Image saved in ${store.current} workspace", Toast.LENGTH_SHORT).show()
            }
        )
    }
}

@Composable
private fun V2ToolbarPill(
    text: String,
    isActive: Boolean = false,
    trailingArrow: Boolean = false,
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
            Text(
                text = text,
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
            if (trailingArrow) {
                Spacer(modifier = Modifier.width(2.dp))
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = "Select project",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun V2ChatBubble(
    message: V2ProjectMessage,
    onImageClick: (String) -> Unit
) {
    val isMe = message.who == "me"
    val context = LocalContext.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start
    ) {
        Column(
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
                .padding(horizontal = 13.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (message.text.isNotBlank()) {
                Text(
                    text = message.text,
                    color = Color.White,
                    fontSize = 14.sp,
                    lineHeight = 21.sp
                )
            }
            if (message.imageUri.isNotBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(message.imageUri)
                        .crossfade(true)
                        .build(),
                    contentDescription = "Saved project image",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onImageClick(message.imageUri) }
                )
            }
        }
    }
}

@Composable
private fun V2ThinkingBubble() {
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
                color = V2Pink,
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp
            )
            Text(
                text = "CELESTRA V2 is thinking...",
                color = V2MemLavender,
                fontSize = 13.sp,
                fontStyle = FontStyle.Italic
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun V2LiveCanvasPane(
    projectName: String,
    canvasText: String,
    isThinking: Boolean,
    showCloseButton: Boolean,
    onCanvasChange: (String) -> Unit,
    onRunCanvasAction: (String) -> Unit,
    onCopyCanvas: () -> Unit,
    onClosePane: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(V2PanelBg)
            .border(BorderStroke(2.dp, V2Violet))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(V2Surface)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "🎨 LIVE CANVAS - $projectName",
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (showCloseButton) {
                IconButton(
                    onClick = onClosePane,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("v2_canvas_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close Canvas",
                        tint = Color.White
                    )
                }
            }
        }

        TextField(
            value = canvasText,
            onValueChange = onCanvasChange,
            placeholder = {
                Text(
                    "Write your script, code, or notes here... Everything autosaves.",
                    color = Color(0xFF6B7280),
                    fontSize = 14.sp
                )
            },
            textStyle = TextStyle(
                color = Color.Black,
                fontSize = 15.sp,
                lineHeight = 23.sp
            ),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.White,
                unfocusedContainerColor = Color.White,
                focusedTextColor = Color.Black,
                unfocusedTextColor = Color.Black,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                cursorColor = V2Violet
            ),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("v2_canvas_editor")
        )

        val actions = listOf(
            "✨ Improve" to "Improve this",
            "➡️ Continue" to "Continue this",
            "🛠️ Fix" to "Fix errors in this",
            "✂️ Shorter" to "Make it shorter",
            "📈 Longer" to "Make it longer and better"
        )
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .background(V2Surface)
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            actions.forEach { (label, promptAction) ->
                Button(
                    onClick = { onRunCanvasAction(promptAction) },
                    enabled = !isThinking,
                    colors = ButtonDefaults.buttonColors(containerColor = V2Violet),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            Button(
                onClick = onCopyCanvas,
                colors = ButtonDefaults.buttonColors(containerColor = V2Pink),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("v2_copy_canvas_button")
            ) {
                Text("📋 Copy", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

private fun copyV2CanvasToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText("CELESTRA V2 Canvas", text))
    Toast.makeText(context, "Canvas copied!", Toast.LENGTH_SHORT).show()
}
