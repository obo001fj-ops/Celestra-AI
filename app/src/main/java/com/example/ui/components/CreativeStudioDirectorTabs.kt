package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.domain.CameraMotionStyle
import com.example.domain.MediaAspectRatio
import com.example.domain.MovieProject
import com.example.domain.VideoEditConfig
import com.example.domain.VideoFilterPreset
import com.example.domain.VideoInspectionInfo
import com.example.ui.theme.CelestraBorder
import com.example.ui.theme.CelestraCyan
import com.example.ui.theme.CelestraCyanDark
import com.example.ui.theme.CelestraEmerald
import com.example.ui.theme.CelestraInputBg
import com.example.ui.theme.CelestraSurface
import com.example.ui.theme.CelestraSurfaceVariant
import com.example.ui.theme.CelestraTextMuted
import com.example.ui.theme.CelestraTextPrimary
import com.example.ui.theme.CelestraTextSecondary

@Composable
fun StudioVideoEditorTab(
    videoInfo: VideoInspectionInfo?,
    editConfig: VideoEditConfig?,
    aiEditPrompt: String,
    editedVideoUri: String?,
    isGenerating: Boolean,
    onPickVideo: () -> Unit,
    onAiEditPromptChange: (String) -> Unit,
    onApplyAiEdit: () -> Unit,
    onUpdateConfig: ((VideoEditConfig) -> VideoEditConfig) -> Unit,
    onRenderEditedVideo: () -> Unit,
    onSaveVideo: (String, String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(
            onClick = onPickVideo,
            border = BorderStroke(1.dp, CelestraCyan),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("pick_video_button")
        ) {
            Icon(Icons.Default.VideoLibrary, contentDescription = "Pick Video", tint = CelestraCyan, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (videoInfo == null) "Select Video From Gallery" else "Change Source Video (${videoInfo.width}×${videoInfo.height} • ${"%.1f".format(videoInfo.durationSeconds)}s)",
                color = CelestraCyan,
                fontWeight = FontWeight.SemiBold
            )
        }

        if (editConfig != null && videoInfo != null) {
            // AI Natural Language Video Editor
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(CelestraSurface)
                    .border(1.dp, CelestraBorder, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "AI Smart Video Edit",
                    color = CelestraCyanDark,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                OutlinedTextField(
                    value = aiEditPrompt,
                    onValueChange = onAiEditPromptChange,
                    placeholder = {
                        Text(
                            "e.g. Trim 1s to 5s, make it cinema teal, add caption 'Lagos Sunset', 1.5x speed",
                            fontSize = 12.sp,
                            color = CelestraTextMuted
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("studio_ai_video_edit_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = CelestraInputBg,
                        unfocusedContainerColor = CelestraInputBg,
                        focusedBorderColor = CelestraCyan,
                        unfocusedBorderColor = CelestraBorder
                    ),
                    maxLines = 3
                )
                Button(
                    onClick = onApplyAiEdit,
                    enabled = !isGenerating && aiEditPrompt.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = CelestraCyanDark),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("studio_ai_edit_button")
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Apply AI Edit & Render MP4", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }

            // Precision Trim, Speed, Filter, Rotation & Caption Controls
            val maxDur = videoInfo.durationSeconds.coerceAtLeast(1f)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(CelestraSurface)
                    .border(1.dp, CelestraBorder, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Trim: ${"%.1f".format(editConfig.startSec)}s → ${"%.1f".format(editConfig.endSec)}s",
                    color = CelestraTextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
                RangeSlider(
                    value = editConfig.startSec..editConfig.endSec.coerceAtLeast(editConfig.startSec + 0.5f),
                    onValueChange = { range ->
                        onUpdateConfig { cfg ->
                            cfg.copy(
                                startSec = range.start.coerceIn(0f, (maxDur - 0.5f).coerceAtLeast(0f)),
                                endSec = range.endInclusive.coerceIn((range.start + 0.5f).coerceAtMost(maxDur), maxDur)
                            )
                        }
                    },
                    valueRange = 0f..maxDur
                )

                Text("Speed", color = CelestraTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(0.5f, 1.0f, 1.5f, 2.0f).forEach { spd ->
                        FilterChip(
                            selected = editConfig.speedMultiplier == spd,
                            onClick = { onUpdateConfig { it.copy(speedMultiplier = spd) } },
                            label = { Text("${spd}x", fontSize = 12.sp) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Text("Color Grade Filter", color = CelestraTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    VideoFilterPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = editConfig.filter == preset,
                            onClick = { onUpdateConfig { it.copy(filter = preset) } },
                            label = { Text(preset.label, fontSize = 12.sp) }
                        )
                    }
                }

                Text("Output Aspect Framing & Rotate", color = CelestraTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = editConfig.aspectRatio == null,
                        onClick = { onUpdateConfig { it.copy(aspectRatio = null) } },
                        label = { Text("Original", fontSize = 12.sp) }
                    )
                    MediaAspectRatio.entries.forEach { ratio ->
                        FilterChip(
                            selected = editConfig.aspectRatio == ratio,
                            onClick = { onUpdateConfig { it.copy(aspectRatio = ratio) } },
                            label = { Text(ratio.label, fontSize = 12.sp) }
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            onUpdateConfig { it.copy(rotationDegrees = (it.rotationDegrees + 90) % 360) }
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = "Rotate 90 degrees", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("${editConfig.rotationDegrees}°", fontSize = 12.sp)
                    }
                }

                OutlinedTextField(
                    value = editConfig.overlayText,
                    onValueChange = { txt -> onUpdateConfig { it.copy(overlayText = txt) } },
                    label = { Text("Burn-In Title / Caption Banner") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = onRenderEditedVideo,
                    enabled = !isGenerating,
                    colors = ButtonDefaults.buttonColors(containerColor = CelestraEmerald),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("studio_export_video_button")
                ) {
                    if (isGenerating) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text("Export Edited MP4", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }

            val previewUri = editedVideoUri ?: editConfig.sourceUri
            CelestraInlineVideoPlayer(
                videoUrl = previewUri,
                frameUris = emptyList(),
                durationSeconds = ((editConfig.endSec - editConfig.startSec) / editConfig.speedMultiplier).toInt().coerceAtLeast(1),
                styleLabel = if (editedVideoUri != null) "Edited MP4 (${editConfig.filter.label})" else "Source Preview",
                promptText = editConfig.overlayText.ifBlank { "Studio Video Editor" },
                onSaveVideoClick = { uri -> onSaveVideo(uri, editConfig.overlayText.ifBlank { "celestra_edited_video" }) },
                onRegenerateClick = onRenderEditedVideo
            )
        }
    }
}

@Composable
fun StudioMovieDirectorTab(
    prompt: String,
    sceneCount: Int,
    aspectRatio: MediaAspectRatio,
    filterPreset: VideoFilterPreset,
    includeLetterbox: Boolean,
    narrateMovie: Boolean,
    useProModel: Boolean,
    isGenerating: Boolean,
    movieProject: MovieProject?,
    onPromptChange: (String) -> Unit,
    onSceneCountChange: (Int) -> Unit,
    onAspectRatioChange: (MediaAspectRatio) -> Unit,
    onFilterChange: (VideoFilterPreset) -> Unit,
    onToggleLetterbox: (Boolean) -> Unit,
    onToggleNarrate: (Boolean) -> Unit,
    onWriteScript: () -> Unit,
    onRenderMovie: () -> Unit,
    onUpdateScene: (Int, String?, String?) -> Unit,
    onRegenerateScene: (Int) -> Unit,
    onSpeakNarration: (MovieProject) -> Unit,
    onSaveMovie: (String, String) -> Unit
) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = prompt,
            onValueChange = onPromptChange,
            label = { Text("Movie Story, Genre, Characters & Ending Instructions") },
            placeholder = { Text("e.g. A sci-fi adventure where a young Nigerian robotics prodigy discovers an ancient orbital station...") },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 104.dp)
                .testTag("studio_movie_prompt_input"),
            maxLines = 5
        )

        Text("Scenes (Movie Length)", color = CelestraTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(4 to "4 Shots (~22s)", 6 to "6 Shots (~32s)", 8 to "8 Shots (~42s)", 10 to "10 Shots (~54s)").forEach { (count, label) ->
                FilterChip(
                    selected = sceneCount == count,
                    onClick = { onSceneCountChange(count) },
                    label = { Text(label, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            MediaAspectRatio.entries.forEach { ratio ->
                FilterChip(
                    selected = aspectRatio == ratio,
                    onClick = { onAspectRatioChange(ratio) },
                    label = { Text(ratio.label, fontSize = 12.sp) }
                )
            }
            VideoFilterPreset.entries.forEach { f ->
                FilterChip(
                    selected = filterPreset == f,
                    onClick = { onFilterChange(f) },
                    label = { Text(f.label, fontSize = 12.sp) }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Cinema Letterbox", fontSize = 12.sp, color = CelestraTextPrimary)
                Spacer(modifier = Modifier.width(6.dp))
                Switch(checked = includeLetterbox, onCheckedChange = onToggleLetterbox)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("AI Voiceover", fontSize = 12.sp, color = CelestraTextPrimary)
                Spacer(modifier = Modifier.width(6.dp))
                Switch(checked = narrateMovie, onCheckedChange = onToggleNarrate)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onWriteScript,
                enabled = !isGenerating,
                border = BorderStroke(1.dp, CelestraCyanDark),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("studio_write_script_button")
            ) {
                Text("1. Write Script", color = CelestraCyanDark, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
            Button(
                onClick = onRenderMovie,
                enabled = !isGenerating,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .weight(1.2f)
                    .heightIn(min = 48.dp)
                    .testTag("studio_render_movie_button")
            ) {
                Icon(Icons.Default.Movie, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (movieProject != null) "2. Render Full Movie" else "Create Full Movie",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }
        }

        if (movieProject != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(CelestraSurface)
                    .border(1.dp, CelestraCyan, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(movieProject.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = CelestraCyanDark)
                        Text("${movieProject.genre} • ${movieProject.scenes.size} scenes • ${movieProject.totalDurationSeconds}s • ${if (useProModel) "Studio Pro" else "HD"}", fontSize = 11.sp, color = CelestraTextSecondary)
                    }
                    IconButton(
                        onClick = { onSpeakNarration(movieProject) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Narrate Movie Script", tint = CelestraCyan)
                    }
                }

                if (movieProject.renderedMp4Uri != null || movieProject.frameUris.isNotEmpty()) {
                    CelestraInlineVideoPlayer(
                        videoUrl = movieProject.renderedMp4Uri,
                        frameUris = movieProject.frameUris,
                        durationSeconds = movieProject.totalDurationSeconds,
                        styleLabel = "${movieProject.title} • ${movieProject.scenes.size} Scenes",
                        promptText = movieProject.characterBible,
                        onSaveVideoClick = { uri -> onSaveMovie(uri, movieProject.title) },
                        onRegenerateClick = onRenderMovie
                    )
                }

                Text("Editable Storyboard Scenes (${movieProject.scenes.size})", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = CelestraTextPrimary)
                movieProject.scenes.forEachIndexed { idx, scene ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(CelestraSurfaceVariant)
                            .border(1.dp, CelestraBorder, RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Scene ${scene.sceneNumber} • ${scene.actTitle} (${scene.durationSeconds}s • ${scene.cameraMotion.label})",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = CelestraCyanDark,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = { onRegenerateScene(idx) },
                                enabled = !isGenerating,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = "Regenerate Scene ${scene.sceneNumber}", modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Redo Shot", fontSize = 11.sp)
                            }
                        }

                        if (!scene.frameUri.isNullOrBlank()) {
                            SubcomposeAsyncImage(
                                model = ImageRequest.Builder(context).data(scene.frameUri).crossfade(true).build(),
                                contentDescription = "Scene ${scene.sceneNumber} frame",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(120.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                        }

                        OutlinedTextField(
                            value = scene.visualPrompt,
                            onValueChange = { onUpdateScene(idx, it, null) },
                            label = { Text("Visual Direction") },
                            textStyle = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.fillMaxWidth(),
                            maxLines = 3
                        )
                        OutlinedTextField(
                            value = scene.subtitleText,
                            onValueChange = { onUpdateScene(idx, null, it) },
                            label = { Text("Dialogue / Subtitle") },
                            textStyle = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.fillMaxWidth(),
                            maxLines = 2
                        )
                    }
                }
            }
        }
    }
}
