package com.example.ui.components

import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.VideoView
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.domain.ProofImage
import com.example.util.CelestraImageOutputProcessor
import com.example.ui.theme.CelestraBorder
import com.example.ui.theme.CelestraCyan
import com.example.ui.theme.CelestraCyanDark
import com.example.ui.theme.CelestraEmerald
import com.example.ui.theme.CelestraSurface
import com.example.ui.theme.CelestraSurfaceVariant
import com.example.ui.theme.CelestraTextMuted
import com.example.ui.theme.CelestraTextPrimary
import com.example.ui.theme.CelestraTextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun ProofPicturesDisplay(
    proofImages: List<ProofImage>,
    onImageClick: (ProofImage) -> Unit,
    modifier: Modifier = Modifier
) {
    if (proofImages.isEmpty()) return
    val context = LocalContext.current
    var failedUrls by remember(proofImages) { mutableStateOf(emptySet<String>()) }
    val availableImages = remember(proofImages, failedUrls) {
        proofImages.filter { it.url !in failedUrls }
    }
    if (availableImages.isEmpty()) return

    val primary = availableImages.first()
    val extras = availableImages.drop(1)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("proof_pictures_gallery"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Primary clear proof image shown directly in chat (auto-cycles through fallbacks on error)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(CelestraSurfaceVariant)
                .border(1.dp, CelestraBorder, RoundedCornerShape(10.dp))
                .clickable { onImageClick(primary) }
        ) {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(context)
                    .data(primary.url)
                    .addHeader("User-Agent", "CelestraAI/2.0 (Android; contact@celestra.app)")
                    .crossfade(true)
                    .build(),
                contentDescription = primary.caption,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp, max = 250.dp),
                onError = {
                    failedUrls = failedUrls + primary.url
                },
                loading = {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = CelestraCyan, modifier = Modifier.size(26.dp))
                    }
                }
            )

            // Caption + Tap to Zoom Pill
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Color(0xB80A2442))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = primary.caption,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.ZoomIn,
                        contentDescription = "Zoom picture",
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Tap to view", color = Color.White, fontSize = 10.sp)
                }
            }
        }

        // Additional visual proof pictures in clean horizontal strip
        if (extras.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                extras.forEach { proof ->
                    Box(
                        modifier = Modifier
                            .width(156.dp)
                            .height(112.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(CelestraSurfaceVariant)
                            .border(1.dp, CelestraBorder, RoundedCornerShape(8.dp))
                            .clickable { onImageClick(proof) }
                    ) {
                        SubcomposeAsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(proof.url)
                                .addHeader("User-Agent", "CelestraAI/2.0 (Android; contact@celestra.app)")
                                .crossfade(true)
                                .build(),
                            contentDescription = proof.caption,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                            onError = {
                                failedUrls = failedUrls + proof.url
                            },
                            loading = {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(color = CelestraCyan, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                }
                            }
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .background(Color(0xB00A2442))
                                .padding(horizontal = 6.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = proof.caption,
                                color = Color.White,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun GeneratedImageDisplay(
    imageUrl: String,
    promptText: String,
    styleLabel: String?,
    onImageClick: (ProofImage) -> Unit,
    onSaveClick: () -> Unit,
    onRegenerateClick: () -> Unit,
    onEditClick: (() -> Unit)? = null,
    onImageLoadFailed: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isLocalFile = imageUrl.startsWith("file://")
    val isDataOrBase64 = imageUrl.startsWith("data:image/", ignoreCase = true) ||
        (!imageUrl.startsWith("http", ignoreCase = true) &&
            !imageUrl.startsWith("file://") &&
            !imageUrl.startsWith("content://") &&
            CelestraImageOutputProcessor.decodeBase64Image(imageUrl) != null)

    var localImageBitmap by remember(imageUrl) { mutableStateOf<ImageBitmap?>(null) }
    var isDecodingLocal by remember(imageUrl) { mutableStateOf(isLocalFile || isDataOrBase64) }
    var decodeFailed by remember(imageUrl) { mutableStateOf(false) }
    var loadErrorTriggered by remember(imageUrl) { mutableStateOf(false) }

    LaunchedEffect(imageUrl) {
        if (isLocalFile || isDataOrBase64) {
            isDecodingLocal = true
            decodeFailed = false
            val decoded = withContext(Dispatchers.IO) {
                try {
                    if (isDataOrBase64) {
                        val payload = CelestraImageOutputProcessor.decodeBase64Image(imageUrl)
                            ?: return@withContext null
                        BitmapFactory.decodeByteArray(payload.bytes, 0, payload.bytes.size)
                            ?.asImageBitmap()
                    } else {
                        val path = Uri.parse(imageUrl).path ?: return@withContext null
                        val file = File(path)
                        if (!file.exists() || file.length() <= 64L) return@withContext null
                        BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
                    }
                } catch (_: Exception) {
                    null
                }
            }
            localImageBitmap = decoded
            isDecodingLocal = false
            if (decoded == null) {
                decodeFailed = true
                if (!loadErrorTriggered) {
                    loadErrorTriggered = true
                    onImageLoadFailed()
                }
            }
        } else {
            isDecodingLocal = false
            decodeFailed = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(CelestraSurfaceVariant)
            .border(1.dp, CelestraBorder, RoundedCornerShape(12.dp))
            .testTag("generated_image_card")
    ) {
        if (isLocalFile || isDataOrBase64) {
            val bmp = localImageBitmap
            when {
                bmp != null -> {
                    Image(
                        bitmap = bmp,
                        contentDescription = promptText,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 180.dp, max = 460.dp)
                            .clickable { onImageClick(ProofImage(imageUrl, promptText)) }
                            .testTag("generated_image_bitmap")
                    )
                }
                decodeFailed -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.BrokenImage,
                            contentDescription = "Image load failed",
                            tint = Color(0xFFEF4444),
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = "Image failed to render.",
                            color = CelestraTextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center
                        )
                        OutlinedButton(
                            onClick = onRegenerateClick,
                            border = BorderStroke(1.dp, CelestraCyan),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("generated_image_retry_button")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, tint = CelestraCyan, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Retry generation", color = CelestraCyan, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                isDecodingLocal -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = CelestraCyan, modifier = Modifier.size(30.dp))
                    }
                }
            }
        } else {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(context)
                    .data(imageUrl)
                    .addHeader("User-Agent", "CelestraAI/2.0 (Android; contact@celestra.app)")
                    .crossfade(true)
                    .build(),
                contentDescription = promptText,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp, max = 460.dp)
                    .clickable { onImageClick(ProofImage(imageUrl, promptText)) }
                    .testTag("generated_image_bitmap"),
                onError = {
                    if (!loadErrorTriggered) {
                        loadErrorTriggered = true
                        onImageLoadFailed()
                    }
                },
                loading = {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = CelestraCyan, modifier = Modifier.size(30.dp))
                    }
                },
                error = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.BrokenImage,
                            contentDescription = "Image load failed",
                            tint = Color(0xFFEF4444),
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = "Image failed to load.",
                            color = CelestraTextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center
                        )
                        OutlinedButton(
                            onClick = onRegenerateClick,
                            border = BorderStroke(1.dp, CelestraCyan),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("generated_image_retry_button")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, tint = CelestraCyan, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Retry generation", color = CelestraCyan, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onSaveClick,
                border = BorderStroke(1.dp, CelestraCyan),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .weight(1f)
            ) {
                Icon(Icons.Default.Download, contentDescription = "Save Image", tint = CelestraCyan, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Save", color = CelestraCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }

            if (onEditClick != null) {
                OutlinedButton(
                    onClick = onEditClick,
                    border = BorderStroke(1.dp, CelestraCyanDark),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .weight(1f)
                        .testTag("edit_generated_image_button")
                ) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit Image with AI", tint = CelestraCyanDark, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Edit", color = CelestraCyanDark, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }

            OutlinedButton(
                onClick = onRegenerateClick,
                border = BorderStroke(1.dp, CelestraEmerald),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .weight(1f)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "Regenerate Image", tint = CelestraEmerald, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Retry", color = CelestraEmerald, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

@Composable
fun CelestraInlineVideoPlayer(
    videoUrl: String?,
    frameUris: List<String>,
    durationSeconds: Int,
    styleLabel: String?,
    promptText: String,
    onSaveVideoClick: ((String) -> Unit)?,
    onRegenerateClick: () -> Unit,
    onEditVideoClick: ((String) -> Unit)? = null,
    onOpenMovieDirectorClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isPlaying by remember(videoUrl, frameUris) { mutableStateOf(true) }
    var currentProgress by remember(videoUrl, frameUris) { mutableFloatStateOf(0f) }
    var currentFrameIdx by remember(videoUrl, frameUris) { mutableIntStateOf(0) }
    var frameScale by remember(videoUrl, frameUris) { mutableFloatStateOf(1f) }
    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }

    // Storyboard motion playback fallback when MP4 encoder is unavailable or during frame preview
    LaunchedEffect(videoUrl, frameUris, isPlaying) {
        if (videoUrl == null && frameUris.isNotEmpty() && isPlaying) {
            val totalSteps = (durationSeconds * 20).coerceAtLeast(40)
            var step = (currentProgress * totalSteps).toInt()
            while (isPlaying) {
                delay(50L)
                step = (step + 1) % totalSteps
                val frac = step.toFloat() / totalSteps.toFloat()
                currentProgress = frac
                val idx = (frac * frameUris.size).toInt().coerceIn(0, frameUris.size - 1)
                currentFrameIdx = idx
                val localFrac = (frac * frameUris.size) - idx
                frameScale = 1.0f + (0.08f * localFrac)
            }
        }
    }

    // Track MP4 progress while VideoView plays
    LaunchedEffect(videoUrl, isPlaying, videoViewRef) {
        if (videoUrl != null && isPlaying) {
            while (isPlaying) {
                delay(200L)
                val vv = videoViewRef
                if (vv != null && vv.duration > 0) {
                    currentProgress = (vv.currentPosition.toFloat() / vv.duration.toFloat()).coerceIn(0f, 1f)
                }
            }
        }
    }

    DisposableEffect(videoViewRef) {
        onDispose {
            try {
                videoViewRef?.stopPlayback()
            } catch (_: Exception) {}
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(CelestraSurfaceVariant)
            .border(1.dp, CelestraBorder, RoundedCornerShape(10.dp))
            .testTag("generated_video_player")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Videocam, contentDescription = null, tint = CelestraCyan, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = styleLabel ?: "Generated Video • ${durationSeconds}s",
                    color = CelestraCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = if (videoUrl != null) "MP4" else "AI Motion",
                color = CelestraEmerald,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .background(Color(0xFF0A2442))
        ) {
            if (videoUrl != null) {
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            setVideoURI(Uri.parse(videoUrl))
                            setOnPreparedListener { mp ->
                                mp.isLooping = true
                                if (isPlaying) start()
                            }
                            videoViewRef = this
                        }
                    },
                    update = { vv ->
                        videoViewRef = vv
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else if (frameUris.isNotEmpty()) {
                Crossfade(
                    targetState = frameUris[currentFrameIdx],
                    animationSpec = tween(400),
                    label = "video_storyboard_fade"
                ) { frameUri ->
                    SubcomposeAsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(Uri.parse(frameUri))
                            .crossfade(false)
                            .build(),
                        contentDescription = promptText,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = frameScale,
                                scaleY = frameScale
                            )
                    )
                }
            }

            // Center Play/Pause Overlay Button
            IconButton(
                onClick = {
                    isPlaying = !isPlaying
                    if (videoUrl != null) {
                        val vv = videoViewRef
                        if (vv != null) {
                            if (isPlaying) vv.start() else vv.pause()
                        }
                    }
                },
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(Color(0x990A2442))
                    .border(1.dp, Color.White.copy(alpha = 0.7f), CircleShape)
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (isPlaying) "Pause Video" else "Play Video",
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }
        }

        LinearProgressIndicator(
            progress = { currentProgress },
            color = CelestraCyan,
            trackColor = CelestraBorder,
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
        )

        val elapsedSec = (currentProgress * durationSeconds).toInt().coerceIn(0, durationSeconds)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "00:${elapsedSec.toString().padStart(2, '0')} / 00:${durationSeconds.toString().padStart(2, '0')}",
                color = CelestraTextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        currentProgress = 0f
                        currentFrameIdx = 0
                        isPlaying = true
                        if (videoUrl != null) {
                            videoViewRef?.seekTo(0)
                            videoViewRef?.start()
                        }
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.Replay, contentDescription = "Replay Video", tint = CelestraCyan, modifier = Modifier.size(18.dp))
                }

                if (videoUrl != null && onEditVideoClick != null) {
                    IconButton(
                        onClick = { onEditVideoClick(videoUrl) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("edit_generated_video_button")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit Video", tint = CelestraCyanDark, modifier = Modifier.size(18.dp))
                    }
                }

                if (onOpenMovieDirectorClick != null) {
                    IconButton(
                        onClick = onOpenMovieDirectorClick,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("open_movie_director_button")
                    ) {
                        Icon(Icons.Default.Movie, contentDescription = "Customize Movie in Studio", tint = CelestraCyan, modifier = Modifier.size(18.dp))
                    }
                }

                if (videoUrl != null && onSaveVideoClick != null) {
                    IconButton(
                        onClick = { onSaveVideoClick(videoUrl) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = "Save Video to Gallery", tint = CelestraCyan, modifier = Modifier.size(18.dp))
                    }
                }

                IconButton(
                    onClick = onRegenerateClick,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Regenerate Video", tint = CelestraEmerald, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
fun FullScreenImageViewerDialog(
    proofImage: ProofImage,
    onDismiss: () -> Unit,
    onSaveClick: (String) -> Unit
) {
    val context = LocalContext.current
    val base64Bytes = remember(proofImage.url) {
        if (proofImage.url.startsWith("data:image/", ignoreCase = true) ||
            (!proofImage.url.startsWith("http", ignoreCase = true) &&
                !proofImage.url.startsWith("file://") &&
                !proofImage.url.startsWith("content://"))
        ) {
            CelestraImageOutputProcessor.decodeBase64Image(proofImage.url)?.bytes
        } else {
            null
        }
    }
    val requestData: Any = when {
        base64Bytes != null -> base64Bytes
        proofImage.url.startsWith("file://") || proofImage.url.startsWith("content://") -> Uri.parse(proofImage.url)
        else -> proofImage.url
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xEE07162A))
                .padding(16.dp)
        ) {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(context)
                    .data(requestData)
                    .addHeader("User-Agent", "CelestraAI/2.0 (Android; contact@celestra.app)")
                    .crossfade(true)
                    .build(),
                contentDescription = proofImage.caption,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = 56.dp),
                loading = {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = CelestraCyan)
                    }
                },
                error = {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.BrokenImage,
                            contentDescription = "Unable to open image",
                            tint = Color(0xFFEF4444),
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Unable to preview this image.",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            )

            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = proofImage.caption,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close Full Image", tint = Color.White)
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = { onSaveClick(proofImage.url) },
                    colors = ButtonDefaults.buttonColors(containerColor = CelestraCyanDark),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Default.Download, contentDescription = "Save to Gallery", tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save to Gallery", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = onDismiss,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Text("Done", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
