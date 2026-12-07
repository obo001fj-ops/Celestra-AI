package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.cavi.CaviPerformanceMode
import com.example.cavi.CaviState
import com.example.cavi.CaviVisualMode
import com.example.ui.theme.CelestraBorder
import com.example.ui.theme.CelestraCyan
import com.example.ui.theme.CelestraCyanDark
import com.example.ui.theme.CelestraEmerald
import com.example.ui.theme.CelestraSurface
import com.example.ui.theme.CelestraSurfaceVariant
import com.example.ui.theme.CelestraTextPrimary
import com.example.ui.theme.CelestraTextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CaviOmnivisionScreen(
    state: CaviState,
    onSelectMode: (CaviVisualMode) -> Unit,
    onSelectPerformance: (CaviPerformanceMode) -> Unit,
    onRunSceneAnalysis: (String) -> Unit,
    onGenerateMedia: (String, String) -> Unit,
    onRunTeaching: (String) -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }

    var promptInput by remember { mutableStateOf("") }
    var generationPrompt by remember { mutableStateOf("") }
    var teachingTopic by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Visibility, contentDescription = null, tint = CelestraCyan)
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "CAVI 3.0 Omnivision Engine",
                        color = CelestraTextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        text = "Mode: ${state.activeMode.label} • ${state.performanceMode.label}",
                        color = CelestraCyanDark,
                        fontSize = 11.sp
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 500.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(text = state.statusBanner, color = CelestraCyanDark, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)

                // Visual Modes
                Text("Visual Intelligence Modes", color = CelestraTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CaviVisualMode.entries.forEach { mode ->
                        FilterChip(
                            selected = state.activeMode == mode,
                            onClick = { onSelectMode(mode) },
                            label = { Text(mode.label, fontSize = 11.sp) },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("cavi_mode_${mode.name}")
                        )
                    }
                }

                HorizontalDivider(color = CelestraBorder.copy(alpha = 0.5f))

                // Performance Modes
                Text("Performance & Network Mode", color = CelestraTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CaviPerformanceMode.entries.forEach { perf ->
                        FilterChip(
                            selected = state.performanceMode == perf,
                            onClick = { onSelectPerformance(perf) },
                            label = { Text(perf.label, fontSize = 10.sp) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                HorizontalDivider(color = CelestraBorder.copy(alpha = 0.5f))

                when (state.activeMode) {
                    CaviVisualMode.INSTANT_VISION, CaviVisualMode.DEEP_VISION, CaviVisualMode.CONTINUOUS_VISION, CaviVisualMode.SPATIAL_MODE -> {
                        Text("Omnivision Scene Understanding", color = CelestraTextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        OutlinedTextField(
                            value = promptInput,
                            onValueChange = { promptInput = it },
                            label = { Text("What should Celestra look for or analyze?") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("cavi_scene_input")
                        )
                        Button(
                            onClick = { onRunSceneAnalysis(promptInput) },
                            colors = ButtonDefaults.buttonColors(containerColor = CelestraCyanDark),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("cavi_analyze_button")
                        ) {
                            Text("Run Omnivision Scene Scan", color = Color.White, fontWeight = FontWeight.Bold)
                        }

                        if (state.lastSceneReport != null) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(CelestraSurfaceVariant)
                                    .border(1.dp, CelestraBorder, RoundedCornerShape(8.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(state.lastSceneReport.sceneSummary, color = CelestraTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text("Layout: ${state.lastSceneReport.spatialLayout}", color = CelestraCyanDark, fontSize = 11.sp)
                                state.lastSceneReport.objects.forEach { obj ->
                                    Text("• ${obj.label} [${obj.category}] — ${obj.spatialRelationship}", color = CelestraTextSecondary, fontSize = 11.sp)
                                }
                            }
                        }
                    }

                    CaviVisualMode.VISUAL_TWIN_MODE -> {
                        Text("Visual Twin 2.0 (Digital Environment Intelligence)", color = CelestraTextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        val twin = state.visualTwin
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(CelestraSurfaceVariant)
                                .border(1.dp, CelestraBorder, RoundedCornerShape(8.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(twin.environmentName, color = CelestraTextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text(twin.disclaimer, color = CelestraEmerald, fontSize = 10.sp)
                            twin.nodes.forEach { node ->
                                Text("• ${node.objectName} (${node.category}) at (${node.position3d.x}, ${node.position3d.y}, ${node.position3d.z})", color = CelestraTextSecondary, fontSize = 11.sp)
                            }
                        }
                    }

                    CaviVisualMode.TEACH_ME_VISUAL -> {
                        Text("Teach Me Visual 3.0", color = CelestraTextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        OutlinedTextField(
                            value = teachingTopic,
                            onValueChange = { teachingTopic = it },
                            label = { Text("Topic to learn visually (e.g. Optics, Routing)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = { onRunTeaching(teachingTopic) },
                            colors = ButtonDefaults.buttonColors(containerColor = CelestraEmerald),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text("Generate Visual Lesson", color = Color.White, fontWeight = FontWeight.Bold)
                        }

                        if (state.activeLesson != null) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(CelestraSurfaceVariant)
                                    .border(1.dp, CelestraBorder, RoundedCornerShape(8.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(state.activeLesson.topic, color = CelestraTextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                state.activeLesson.steps.forEach { step ->
                                    Text("${step.stepIndex}. ${step.title}: ${step.explanation} [${step.keyHighlight}]", color = CelestraTextSecondary, fontSize = 11.sp)
                                }
                            }
                        }
                    }

                    CaviVisualMode.CREATIVE_STUDIO -> {
                        Text("Multimodal Generation Studio (Unlimited Free)", color = CelestraTextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        OutlinedTextField(
                            value = generationPrompt,
                            onValueChange = { generationPrompt = it },
                            label = { Text("Prompt for Image or Video creation") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onGenerateMedia("image", generationPrompt) },
                                colors = ButtonDefaults.buttonColors(containerColor = CelestraCyanDark),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Text("Generate Image", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            }
                            Button(
                                onClick = { onGenerateMedia("video", generationPrompt) },
                                colors = ButtonDefaults.buttonColors(containerColor = CelestraEmerald),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Text("Generate Video", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            }
                        }
                    }

                    else -> {
                        Text("Visual Memory 3.0 & Advanced Reasoning active.", color = CelestraTextSecondary, fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Close", color = CelestraCyanDark, fontWeight = FontWeight.Bold)
            }
        },
        containerColor = CelestraSurface
    )
}
