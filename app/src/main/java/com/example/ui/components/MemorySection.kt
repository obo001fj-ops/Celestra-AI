package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.example.data.model.MemoryEntity
import com.example.ui.theme.CelestraBorder
import com.example.ui.theme.CelestraCyan
import com.example.ui.theme.CelestraCyanDark
import com.example.ui.theme.CelestraEmerald
import com.example.ui.theme.CelestraInputBg
import com.example.ui.theme.CelestraRose
import com.example.ui.theme.CelestraSurface
import com.example.ui.theme.CelestraSurfaceElevated
import com.example.ui.theme.CelestraSurfaceVariant
import com.example.ui.theme.CelestraTextMuted
import com.example.ui.theme.CelestraTextPrimary
import com.example.ui.theme.CelestraTextSecondary

@Composable
fun MemorySection(
    memoryInput: String,
    onMemoryInputChange: (String) -> Unit,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    memories: List<MemoryEntity>,
    feedbackMessage: String?,
    onSaveMemory: () -> Unit,
    onDeleteMemory: (MemoryEntity) -> Unit,
    onClearAllMemories: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showClearConfirmDialog by remember { mutableStateOf(false) }
    var isSearchExpanded by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(CelestraSurface)
            .border(1.dp, CelestraBorder, RoundedCornerShape(13.dp))
            .padding(16.dp)
            .testTag("memory_storage_panel")
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Memory Storage",
                    color = CelestraCyan,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
                Text(
                    text = "${memories.size} RECORDS",
                    color = CelestraEmerald,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Textarea
            OutlinedTextField(
                value = memoryInput,
                onValueChange = onMemoryInputChange,
                placeholder = {
                    Text("Enter information to save...", color = CelestraTextMuted)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 90.dp)
                    .testTag("memory_input_field"),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.White,
                    unfocusedContainerColor = CelestraInputBg,
                    focusedTextColor = CelestraTextPrimary,
                    unfocusedTextColor = CelestraTextPrimary,
                    focusedBorderColor = CelestraCyan,
                    unfocusedBorderColor = CelestraBorder
                ),
                shape = RoundedCornerShape(9.dp),
                maxLines = 4
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Buttons matching the HTML prototype
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = onSaveMemory,
                    colors = ButtonDefaults.buttonColors(containerColor = CelestraCyanDark),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.testTag("save_memory_button")
                ) {
                    Text("Save Memory", color = Color.White)
                }

                Button(
                    onClick = { isSearchExpanded = !isSearchExpanded },
                    colors = ButtonDefaults.buttonColors(containerColor = CelestraSurfaceElevated),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.testTag("view_memory_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Search",
                        modifier = Modifier.size(16.dp),
                        tint = CelestraTextPrimary
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (isSearchExpanded) "Hide Filter" else "View Memory", color = CelestraTextPrimary)
                }

                Button(
                    onClick = { showClearConfirmDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFEE4E2)),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.testTag("clear_memory_button")
                ) {
                    Text("Clear Memory", color = CelestraRose)
                }
            }

            AnimatedVisibility(visible = isSearchExpanded) {
                Column {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = { Text("Filter memory records...", color = CelestraTextMuted, fontSize = 12.sp) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = CelestraInputBg,
                            focusedTextColor = CelestraTextPrimary,
                            unfocusedTextColor = CelestraTextPrimary,
                            focusedBorderColor = CelestraCyan,
                            unfocusedBorderColor = CelestraBorder
                        ),
                        shape = RoundedCornerShape(8.dp),
                        singleLine = true
                    )
                }
            }

            feedbackMessage?.let { msg ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = msg,
                    color = CelestraEmerald,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Memory Output container
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 80.dp, max = 220.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(CelestraSurfaceVariant)
                    .border(1.dp, CelestraBorder, RoundedCornerShape(9.dp))
                    .padding(12.dp)
                    .verticalScroll(rememberScrollState())
                    .testTag("memory_output_area")
            ) {
                if (memories.isEmpty()) {
                    Text(
                        text = "No saved memories.",
                        color = CelestraTextMuted,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        memories.forEachIndexed { index, memory ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${index + 1}. ${memory.content}",
                                        color = CelestraTextPrimary,
                                        fontSize = 13.sp,
                                        lineHeight = 18.sp
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "(${memory.formattedDate()})",
                                        color = CelestraTextSecondary,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteMemory(memory) },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Delete Memory",
                                        tint = CelestraRose.copy(alpha = 0.7f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            title = { Text("Confirm Memory Purge", color = CelestraCyan) },
            text = { Text("Delete all locally saved memories from on-device storage?", color = CelestraTextPrimary) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearAllMemories()
                        showClearConfirmDialog = false
                    }
                ) {
                    Text("Purge All", color = CelestraRose)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmDialog = false }) {
                    Text("Cancel", color = CelestraTextSecondary)
                }
            },
            containerColor = CelestraSurface
        )
    }
}
