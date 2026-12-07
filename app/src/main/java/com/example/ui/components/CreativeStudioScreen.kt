package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import com.example.domain.GeneratedMediaItem
import com.example.domain.MediaAspectRatio
import com.example.domain.MediaType
import com.example.domain.MovieProject
import com.example.domain.ProofImage
import com.example.domain.StudioTab
import com.example.domain.VideoEditConfig
import com.example.domain.VideoFilterPreset
import com.example.domain.VideoInspectionInfo
import com.example.ui.theme.CelestraBorder
import com.example.ui.theme.CelestraCyan
import com.example.ui.theme.CelestraCyanDark
import com.example.ui.theme.CelestraEmerald
import com.example.ui.theme.CelestraSurface
import com.example.ui.theme.CelestraSurfaceVariant
import com.example.ui.theme.CelestraTextPrimary
import com.example.ui.theme.CelestraTextSecondary

@Composable
fun CreativeStudioScreen(
    activeTab: StudioTab,
    prompt: String,
    aspectRatio: MediaAspectRatio,
    filterPreset: VideoFilterPreset,
    useProModel: Boolean,
    imageInputUri: String?,
    durationSeconds: Int,
    movieSceneCount: Int,
    includeLetterbox: Boolean,
    narrateMovie: Boolean,
    videoInfo: VideoInspectionInfo?,
    videoEditConfig: VideoEditConfig?,
    aiEditPrompt: String,
    editedVideoUri: String?,
    movieProject: MovieProject?,
    statusText: String,
    isGenerating: Boolean,
    latestResult: GeneratedMediaItem?,
    gallery: List<GeneratedMediaItem>,
    onClose: () -> Unit,
    onSelectTab: (StudioTab) -> Unit,
    onPromptChange: (String) -> Unit,
    onAspectRatioChange: (MediaAspectRatio) -> Unit,
    onFilterChange: (VideoFilterPreset) -> Unit,
    onToggleProModel: (Boolean) -> Unit,
    onSetImageInputUri: (String?) -> Unit,
    onDurationChange: (Int) -> Unit,
    onMovieSceneCountChange: (Int) -> Unit,
    onToggleLetterbox: (Boolean) -> Unit,
    onToggleNarrateMovie: (Boolean) -> Unit,
    onLoadVideoIntoEditor: (String) -> Unit,
    onAiEditPromptChange: (String) -> Unit,
    onApplyAiVideoEdit: () -> Unit,
    onUpdateVideoConfig: ((VideoEditConfig) -> VideoEditConfig) -> Unit,
    onRenderEditedVideo: () -> Unit,
    onWriteMovieScript: () -> Unit,
    onRenderMovie: () -> Unit,
    onUpdateMovieScene: (Int, String?, String?) -> Unit,
    onRegenerateMovieScene: (Int) -> Unit,
    onSpeakMovieNarration: (MovieProject) -> Unit,
    onGenerateMedia: () -> Unit,
    onSaveMedia: (String, Boolean, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            onSetImageInputUri(uri.toString())
        }
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            onLoadVideoIntoEditor(uri.toString())
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("celestra_creative_studio")
    ) {
        // Studio Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CelestraSurface)
                .border(1.dp, CelestraBorder)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("studio_close_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Chat", tint = CelestraCyanDark)
                }
                Column {
                    Text("CELESTRA CREATIVE STUDIO", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = CelestraCyanDark)
                    Text("AI Images • Video AI • Video Editor • Movie Director", fontSize = 11.sp, color = CelestraTextSecondary)
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Pro 3", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = CelestraTextSecondary)
                Spacer(modifier = Modifier.width(4.dp))
                Switch(checked = useProModel, onCheckedChange = onToggleProModel)
            }
        }

        // 4 Studio Mode Tabs
        TabRow(
            selectedTabIndex = activeTab.ordinal,
            containerColor = CelestraSurface
        ) {
            StudioTab.entries.forEach { tab ->
                Tab(
                    selected = activeTab == tab,
                    onClick = { onSelectTab(tab) },
                    text = { Text(tab.label, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("studio_tab_${tab.name.lowercase()}")
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 760.dp)
                .align(Alignment.CenterHorizontally)
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Live Status Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(CelestraSurfaceVariant)
                    .border(1.dp, CelestraBorder, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isGenerating) {
                    CircularProgressIndicator(color = CelestraCyan, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = statusText,
                    color = CelestraCyanDark,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
            }

            when (activeTab) {
                StudioTab.IMAGE -> {
                    OutlinedButton(
                        onClick = {
                            imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        border = BorderStroke(1.dp, CelestraCyan),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("pick_image_button")
                    ) {
                        Icon(Icons.Default.Image, contentDescription = "Pick Photo to Edit", tint = CelestraCyan, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (imageInputUri == null) "Optional: Pick Photo for AI Editing" else "Reference Image Loaded (AI Edit Mode)",
                            color = CelestraCyan,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    if (!imageInputUri.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, CelestraBorder, RoundedCornerShape(10.dp))
                        ) {
                            SubcomposeAsyncImage(
                                model = ImageRequest.Builder(context).data(Uri.parse(imageInputUri)).crossfade(true).build(),
                                contentDescription = "Selected image to edit",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(160.dp)
                            )
                            IconButton(
                                onClick = { onSetImageInputUri(null) },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(48.dp)
                            ) {
                                Icon(Icons.Default.Clear, contentDescription = "Remove reference image", tint = Color.White)
                            }
                        }
                    }

                    OutlinedTextField(
                        value = prompt,
                        onValueChange = onPromptChange,
                        label = {
                            Text(
                                if (imageInputUri != null) "Describe How to Edit This Image"
                                else "Describe Any Image to Create"
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 100.dp)
                            .testTag("studio_prompt_input"),
                        maxLines = 5
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MediaAspectRatio.entries.forEach { ratio ->
                            FilterChip(
                                selected = aspectRatio == ratio,
                                onClick = { onAspectRatioChange(ratio) },
                                label = { Text(ratio.label, fontSize = 12.sp) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Button(
                        onClick = onGenerateMedia,
                        enabled = !isGenerating,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("studio_generate_button")
                    ) {
                        Icon(if (imageInputUri != null) Icons.Default.Edit else Icons.Default.AutoAwesome, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (imageInputUri != null) "Apply AI Image Edit" else "Generate AI Image",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                StudioTab.VIDEO -> {
                    OutlinedButton(
                        onClick = {
                            imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        border = BorderStroke(1.dp, CelestraCyan),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("pick_video_ref_image_button")
                    ) {
                        Icon(Icons.Default.Image, contentDescription = "Pick Photo for Image-to-Video", tint = CelestraCyan, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (imageInputUri == null) "Optional: Pick Photo for Image-to-Video" else "Reference Photo Loaded (Image-to-Video)",
                            color = CelestraCyan,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    if (!imageInputUri.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, CelestraBorder, RoundedCornerShape(10.dp))
                        ) {
                            SubcomposeAsyncImage(
                                model = ImageRequest.Builder(context).data(Uri.parse(imageInputUri)).crossfade(true).build(),
                                contentDescription = "Selected photo for Image-to-Video",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(150.dp)
                            )
                            IconButton(
                                onClick = { onSetImageInputUri(null) },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(48.dp)
                            ) {
                                Icon(Icons.Default.Clear, contentDescription = "Remove reference photo", tint = Color.White)
                            }
                        }
                    }

                    OutlinedTextField(
                        value = prompt,
                        onValueChange = onPromptChange,
                        label = {
                            Text(
                                if (imageInputUri != null) "Describe Motion / Animation for Photo"
                                else "Describe Any Video Scene You Want"
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 100.dp)
                            .testTag("studio_video_prompt_input"),
                        maxLines = 5
                    )

                    Text("Duration & Aspect Framing", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = CelestraTextSecondary)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(6, 10, 15, 20).forEach { sec ->
                            FilterChip(
                                selected = durationSeconds == sec,
                                onClick = { onDurationChange(sec) },
                                label = { Text("${sec}s", fontSize = 12.sp) },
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
                        VideoFilterPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = filterPreset == preset,
                                onClick = { onFilterChange(preset) },
                                label = { Text(preset.label, fontSize = 12.sp) }
                            )
                        }
                    }

                    Button(
                        onClick = onGenerateMedia,
                        enabled = !isGenerating,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("studio_generate_video_button")
                    ) {
                        Icon(Icons.Default.Videocam, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (imageInputUri != null) "Animate Photo to ${durationSeconds}s AI MP4" else "Create ${durationSeconds}s AI Video MP4",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                StudioTab.EDITOR -> {
                    StudioVideoEditorTab(
                        videoInfo = videoInfo,
                        editConfig = videoEditConfig,
                        aiEditPrompt = aiEditPrompt,
                        editedVideoUri = editedVideoUri,
                        isGenerating = isGenerating,
                        onPickVideo = {
                            videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                        },
                        onAiEditPromptChange = onAiEditPromptChange,
                        onApplyAiEdit = onApplyAiVideoEdit,
                        onUpdateConfig = onUpdateVideoConfig,
                        onRenderEditedVideo = onRenderEditedVideo,
                        onSaveVideo = { uri, hint -> onSaveMedia(uri, true, hint) }
                    )
                }

                StudioTab.MOVIE -> {
                    StudioMovieDirectorTab(
                        prompt = prompt,
                        sceneCount = movieSceneCount,
                        aspectRatio = aspectRatio,
                        filterPreset = filterPreset,
                        includeLetterbox = includeLetterbox,
                        narrateMovie = narrateMovie,
                        useProModel = useProModel,
                        isGenerating = isGenerating,
                        movieProject = movieProject,
                        onPromptChange = onPromptChange,
                        onSceneCountChange = onMovieSceneCountChange,
                        onAspectRatioChange = onAspectRatioChange,
                        onFilterChange = onFilterChange,
                        onToggleLetterbox = onToggleLetterbox,
                        onToggleNarrate = onToggleNarrateMovie,
                        onWriteScript = onWriteMovieScript,
                        onRenderMovie = onRenderMovie,
                        onUpdateScene = { idx, vp, sub -> onUpdateMovieScene(idx, vp, sub) },
                        onRegenerateScene = onRegenerateMovieScene,
                        onSpeakNarration = onSpeakMovieNarration,
                        onSaveMovie = { uri, hint -> onSaveMedia(uri, true, hint) }
                    )
                }
            }

            // Latest Output Preview (when Image or Video AI tabs produced media)
            if (latestResult != null && (activeTab == StudioTab.IMAGE || activeTab == StudioTab.VIDEO)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(CelestraSurface)
                        .border(1.dp, CelestraCyan, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(latestResult.revisedPrompt, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = CelestraCyanDark)
                    if (latestResult.type == MediaType.IMAGE && !latestResult.mediaUri.isNullOrBlank()) {
                        GeneratedImageDisplay(
                            imageUrl = latestResult.mediaUri,
                            promptText = latestResult.prompt,
                            styleLabel = latestResult.revisedPrompt,
                            onImageClick = { _: ProofImage -> },
                            onSaveClick = { onSaveMedia(latestResult.mediaUri, false, latestResult.prompt) },
                            onRegenerateClick = onGenerateMedia,
                            onEditClick = { onSetImageInputUri(latestResult.mediaUri) }
                        )
                    } else if (latestResult.type == MediaType.VIDEO || latestResult.type == MediaType.MOVIE) {
                        CelestraInlineVideoPlayer(
                            videoUrl = latestResult.mediaUri,
                            frameUris = latestResult.frameUris,
                            durationSeconds = latestResult.durationSeconds,
                            styleLabel = latestResult.revisedPrompt,
                            promptText = latestResult.prompt,
                            onSaveVideoClick = { uri -> onSaveMedia(uri, true, latestResult.prompt) },
                            onRegenerateClick = onGenerateMedia,
                            onEditVideoClick = { uri ->
                                onLoadVideoIntoEditor(uri)
                                onSelectTab(StudioTab.EDITOR)
                            }
                        )
                    }
                }
            }

            // Studio Creations Vault
            if (gallery.isNotEmpty()) {
                Text("Recent Creations (${gallery.size})", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = CelestraCyanDark)
                gallery.take(6).forEach { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(CelestraSurface)
                            .border(1.dp, CelestraBorder, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.prompt, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = CelestraTextPrimary)
                            Text("${item.type.label} • ${item.revisedPrompt}", fontSize = 11.sp, color = CelestraTextSecondary, maxLines = 1)
                        }
                        if (!item.mediaUri.isNullOrBlank()) {
                            OutlinedButton(
                                onClick = {
                                    val isVid = item.type != MediaType.IMAGE
                                    onSaveMedia(item.mediaUri, isVid, item.prompt)
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.Download, contentDescription = "Save creation", modifier = Modifier.size(15.dp), tint = CelestraCyan)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Save", fontSize = 11.sp, color = CelestraCyan)
                            }
                        }
                    }
                }
            }
        }
    }
}
