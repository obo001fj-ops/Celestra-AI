package com.example.data.api

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Log
import com.example.data.remote.CelestraCloudBackendClient
import com.example.domain.CameraMotionStyle
import com.example.domain.ImageGenerationSpec
import com.example.domain.MediaAspectRatio
import com.example.domain.MovieProject
import com.example.domain.MovieSceneSpec
import com.example.domain.VideoFilterPreset
import com.example.domain.VideoGenerationSpec
import com.example.util.CelestraImageOutputProcessor
import com.example.util.SupportedImageFormat
import com.google.android.gms.tasks.Tasks
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.GenerateContentResponse
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class GeneratedImageResult(
    val localUri: String,
    val remoteUrl: String,
    val styleLabel: String,
    val width: Int,
    val height: Int,
    val description: String = "",
    val mimeType: String = "image/jpeg"
)

data class GeneratedVideoResult(
    val mp4Uri: String?,
    val frameUris: List<String>,
    val durationSeconds: Int,
    val width: Int,
    val height: Int,
    val styleLabel: String
)

private data class FirebaseImageAttempt(
    val bitmap: Bitmap? = null,
    val directOutput: String? = null,
    val mimeType: String? = null,
    val errorMessage: String? = null
)

class MediaGeneratorClient {

    private companion object {
        const val TAG = "MediaGeneratorClient"
        const val GEMINI_FAST_IMAGE_MODEL = "gemini-nano-banana-2.1"
        const val GEMINI_PRO_IMAGE_MODEL = "gemini-3-pro-image"
        const val GEMINI_IMAGE_TIMEOUT_MS = 60_000L
        const val MAX_MEDIA_PROMPT_CHARS = 4_000
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val cloudBackendClient = CelestraCloudBackendClient()

    private val geminiFastImageModel by lazy {
        Firebase.ai.generativeModel(
            modelName = GEMINI_FAST_IMAGE_MODEL,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
    }

    private val geminiProImageModel by lazy {
        Firebase.ai.generativeModel(
            modelName = GEMINI_PRO_IMAGE_MODEL,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
    }

    private fun buildRatioModel(modelName: String, width: Int, height: Int) =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
                val targetRatio = when {
                    width > height -> AspectRatio.LANDSCAPE_16x9
                    height > width -> AspectRatio.PORTRAIT_9x16
                    else -> AspectRatio.SQUARE_1x1
                }
                imageConfig = ImageConfig.builder()
                    .setAspectRatio(targetRatio)
                    .build()
            }
        )

    suspend fun generateImage(
        context: Context,
        spec: ImageGenerationSpec,
        useProModel: Boolean = false
    ): Result<GeneratedImageResult> = withContext(Dispatchers.IO) {
        val safePrompt = spec.prompt.trim().take(MAX_MEDIA_PROMPT_CHARS)
        if (safePrompt.isBlank()) {
            return@withContext Result.failure(Exception("Please describe the image you want to generate."))
        }

        val orientationHint = when {
            spec.height > spec.width -> "vertical 9:16 portrait composition"
            spec.width > spec.height -> "wide 16:9 widescreen cinematic composition"
            else -> "balanced 1:1 square composition"
        }
        val richPrompt = "$safePrompt, ${spec.styleLabel}, $orientationHint, crisp, clear, vibrant, high detail"

        // 1. Primary: Direct Gemini Image Generation via Firebase AI Logic (gemini-nano-banana-2.1 / gemini-3-pro-image)
        val firebaseAttempt = generateImageViaFirebaseAiDetailed(
            prompt = richPrompt,
            width = spec.width,
            height = spec.height,
            useProModel = useProModel
        )

        val geminiBitmap = firebaseAttempt.bitmap
        if (geminiBitmap != null) {
            val savedUri = verifyAndSaveBitmap(context, geminiBitmap, "img_${System.currentTimeMillis()}.png", Bitmap.CompressFormat.PNG)
            if (savedUri != null) {
                val tier = if (useProModel) "Pro" else "HD"
                return@withContext Result.success(
                    GeneratedImageResult(
                        localUri = savedUri,
                        remoteUrl = savedUri,
                        styleLabel = "${spec.styleLabel} ($tier) • ${geminiBitmap.width}×${geminiBitmap.height}",
                        width = geminiBitmap.width,
                        height = geminiBitmap.height,
                        mimeType = SupportedImageFormat.PNG.mimeType
                    )
                )
            }
        }

        val directOutput = firebaseAttempt.directOutput
        if (!directOutput.isNullOrBlank()) {
            val materialized = CelestraImageOutputProcessor.materializeImageOutputToUri(
                context = context,
                rawOutput = directOutput,
                preferredMimeType = firebaseAttempt.mimeType
            )
            if (materialized != null) {
                val tier = if (useProModel) "Pro" else "HD"
                return@withContext Result.success(
                    GeneratedImageResult(
                        localUri = materialized.uriString,
                        remoteUrl = if (directOutput.startsWith("https://")) directOutput else materialized.uriString,
                        styleLabel = "${spec.styleLabel} ($tier) • ${materialized.width}×${materialized.height}",
                        width = materialized.width,
                        height = materialized.height,
                        mimeType = materialized.format.mimeType
                    )
                )
            }
        }

        // 2. Configured Cloud Image Endpoint (HTTPS URL or Base64 PNG/JPEG/WebP)
        val backendResult = requestImageViaCloudBackend(
            context = context,
            prompt = richPrompt,
            styleLabel = spec.styleLabel
        )
        if (backendResult.isSuccess) {
            return@withContext backendResult
        }

        val reason = firebaseAttempt.errorMessage
            ?: backendResult.exceptionOrNull()?.message
            ?: "The image model did not return a valid image. Please try again."
        Result.failure(Exception(reason))
    }

    /**
     * Real AI Image-to-Image Editing via Firebase AI Logic (gemini-nano-banana-2.1 / gemini-3-pro-image).
     */
    suspend fun editImage(
        context: Context,
        inputBitmap: Bitmap,
        editInstruction: String,
        useProModel: Boolean = false
    ): Result<GeneratedImageResult> = withContext(Dispatchers.IO) {
        val cleanInstruction = editInstruction.trim().take(MAX_MEDIA_PROMPT_CHARS).ifBlank {
            "Enhance lighting, sharpness, colors, and overall visual quality"
        }
        val modelsToTry = if (useProModel) {
            listOf(geminiProImageModel, geminiFastImageModel)
        } else {
            listOf(geminiFastImageModel, geminiProImageModel)
        }

        var lastError: String? = null
        for (model in modelsToTry) {
            try {
                val response = withTimeout(GEMINI_IMAGE_TIMEOUT_MS) {
                    model.generateContent(
                        content {
                            image(inputBitmap)
                            text("Edit this image precisely according to these instructions: $cleanInstruction")
                        }
                    )
                }
                val extracted = extractImageFromResponse(response)
                val edited = extracted.bitmap
                if (edited != null) {
                    val savedUri = verifyAndSaveBitmap(context, edited, "edited_${System.currentTimeMillis()}.png", Bitmap.CompressFormat.PNG)
                    if (savedUri != null) {
                        return@withContext Result.success(
                            GeneratedImageResult(
                                localUri = savedUri,
                                remoteUrl = savedUri,
                                styleLabel = "AI Edited • ${edited.width}×${edited.height}",
                                width = edited.width,
                                height = edited.height,
                                mimeType = SupportedImageFormat.PNG.mimeType
                            )
                        )
                    }
                }
                val direct = extracted.directOutput
                if (!direct.isNullOrBlank()) {
                    val materialized = CelestraImageOutputProcessor.materializeImageOutputToUri(
                        context = context,
                        rawOutput = direct,
                        preferredMimeType = extracted.mimeType
                    )
                    if (materialized != null) {
                        return@withContext Result.success(
                            GeneratedImageResult(
                                localUri = materialized.uriString,
                                remoteUrl = if (direct.startsWith("https://")) direct else materialized.uriString,
                                styleLabel = "AI Edited • ${materialized.width}×${materialized.height}",
                                width = materialized.width,
                                height = materialized.height,
                                mimeType = materialized.format.mimeType
                            )
                        )
                    }
                }
            } catch (e: TimeoutCancellationException) {
                lastError = "Image editing timed out after 60 seconds."
                Log.w(TAG, "Firebase AI edit timed out", e)
            } catch (e: QuotaExceededException) {
                lastError = "Image editing quota exceeded. Please try again shortly."
                Log.w(TAG, "Firebase AI edit quota exceeded", e)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e.localizedMessage?.takeIf { it.isNotBlank() }
                Log.w(TAG, "Firebase AI edit attempt failed", e)
            }
        }

        Result.failure(
            Exception(lastError ?: "Could not edit the image right now. Please try again.")
        )
    }

    private suspend fun generateImageViaFirebaseAi(
        prompt: String,
        width: Int = 1024,
        height: Int = 1024,
        useProModel: Boolean = false
    ): Bitmap? {
        return generateImageViaFirebaseAiDetailed(prompt, width, height, useProModel).bitmap
    }

    private suspend fun generateImageViaFirebaseAiDetailed(
        prompt: String,
        width: Int = 1024,
        height: Int = 1024,
        useProModel: Boolean = false
    ): FirebaseImageAttempt {
        val modelChain = if (useProModel) {
            listOf(
                GEMINI_PRO_IMAGE_MODEL to geminiProImageModel,
                GEMINI_FAST_IMAGE_MODEL to geminiFastImageModel
            )
        } else {
            listOf(
                GEMINI_FAST_IMAGE_MODEL to geminiFastImageModel,
                GEMINI_PRO_IMAGE_MODEL to geminiProImageModel
            )
        }

        var lastError: String? = null
        for ((modelName, baselineModel) in modelChain) {
            try {
                val response = withTimeout(GEMINI_IMAGE_TIMEOUT_MS) {
                    try {
                        buildRatioModel(modelName, width, height).generateContent(prompt)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        baselineModel.generateContent(prompt)
                    }
                }
                val attempt = extractImageFromResponse(response)
                if (attempt.bitmap != null || !attempt.directOutput.isNullOrBlank()) {
                    return attempt
                }
                lastError = "The image model ($modelName) returned no image data."
            } catch (e: TimeoutCancellationException) {
                lastError = "Image generation timed out after 60 seconds. Please retry."
                Log.w(TAG, "Firebase AI image ($modelName) timed out after ${GEMINI_IMAGE_TIMEOUT_MS}ms", e)
            } catch (e: QuotaExceededException) {
                lastError = "Image generation rate limit reached. Please wait a moment and retry."
                Log.w(TAG, "Firebase AI image ($modelName) quota exceeded", e)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Unable to reach image generation service."
                Log.w(TAG, "Firebase AI image ($modelName) failed: $lastError")
            }
        }
        return FirebaseImageAttempt(errorMessage = lastError)
    }

    private fun extractImageFromResponse(response: GenerateContentResponse): FirebaseImageAttempt {
        val parts = response.candidates.firstOrNull()?.content?.parts.orEmpty()
        val imagePartBitmap = parts.filterIsInstance<ImagePart>().firstOrNull()?.image
        if (imagePartBitmap != null) {
            return FirebaseImageAttempt(bitmap = imagePartBitmap, mimeType = SupportedImageFormat.PNG.mimeType)
        }

        val inlinePart = parts.filterIsInstance<InlineDataPart>()
            .firstOrNull { it.mimeType.startsWith("image/", ignoreCase = true) }
        if (inlinePart != null) {
            val rawBytes = inlinePart.inlineData
            val fmt = CelestraImageOutputProcessor.detectImageFormatFromBytes(rawBytes)
                ?: CelestraImageOutputProcessor.formatFromMimeType(inlinePart.mimeType)
            val bmp = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
            if (bmp != null) {
                return FirebaseImageAttempt(
                    bitmap = bmp,
                    mimeType = fmt?.mimeType ?: inlinePart.mimeType
                )
            }
        }

        val textPayload = response.text.orEmpty()
        if (textPayload.isNotBlank()) {
            val parsed = CelestraImageOutputProcessor.parseAssistantImagePayload(textPayload)
            if (!parsed.imageSource.isNullOrBlank()) {
                return FirebaseImageAttempt(
                    directOutput = parsed.imageSource,
                    mimeType = parsed.format?.mimeType
                )
            }
        }
        return FirebaseImageAttempt()
    }

    private fun requestImageViaCloudBackend(
        context: Context,
        prompt: String,
        styleLabel: String
    ): Result<GeneratedImageResult> {
        val baseUrl = cloudBackendClient.getConfiguredBaseUrl()
            ?: return Result.failure(Exception("Cloud image endpoint not configured"))

        return try {
            val idToken = runCatching {
                val user = FirebaseAuth.getInstance().currentUser ?: return@runCatching null
                Tasks.await(user.getIdToken(false), 6, TimeUnit.SECONDS)?.token
            }.getOrNull()

            if (idToken.isNullOrBlank()) {
                return Result.failure(Exception("Sign in to use the configured cloud image service"))
            }

            val bodyJson = JSONObject().apply {
                put("prompt", prompt)
            }
            val req = Request.Builder()
                .url("$baseUrl/api/media/image")
                .header("Authorization", "Bearer $idToken")
                .post(bodyJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val json = if (raw.isNotBlank()) JSONObject(raw) else JSONObject()
                if (!resp.isSuccessful) {
                    val serverErr = json.optString("error").ifBlank { "Image service HTTP ${resp.code}" }
                    return Result.failure(Exception(serverErr))
                }
                val mimeType = json.optString("mimeType", "").takeIf { it.isNotBlank() }
                val candidateOutput = json.optString("imageUrl", "").takeIf { it.isNotBlank() }
                    ?: json.optString("imageBase64", "").takeIf { it.isNotBlank() }
                    ?: return Result.failure(Exception("Cloud image provider returned no image payload"))

                val materialized = CelestraImageOutputProcessor.materializeImageOutputToUri(
                    context = context,
                    rawOutput = candidateOutput,
                    preferredMimeType = mimeType
                ) ?: return Result.failure(Exception("Could not decode image returned by cloud provider"))

                Result.success(
                    GeneratedImageResult(
                        localUri = materialized.uriString,
                        remoteUrl = if (candidateOutput.startsWith("https://")) candidateOutput else materialized.uriString,
                        styleLabel = "$styleLabel • ${materialized.width}×${materialized.height}",
                        width = materialized.width,
                        height = materialized.height,
                        mimeType = materialized.format.mimeType
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Cloud image request failed"))
        }
    }

    suspend fun generateVideo(
        context: Context,
        spec: VideoGenerationSpec,
        customScenes: List<MovieSceneSpec>? = null,
        filterPreset: VideoFilterPreset = VideoFilterPreset.ORIGINAL,
        includeLetterbox: Boolean = false,
        useProModel: Boolean = false,
        onStepUpdate: ((String) -> Unit)? = null
    ): Result<GeneratedVideoResult> = withContext(Dispatchers.IO) {
        try {
            val scenesToBuild = customScenes?.takeIf { it.isNotEmpty() } ?: buildStoryboardScenePrompts(
                spec.prompt,
                spec.styleLabel
            ).mapIndexed { index, promptText ->
                MovieSceneSpec(
                    sceneNumber = index + 1,
                    actTitle = "Shot ${index + 1}",
                    visualPrompt = promptText,
                    subtitleText = "",
                    durationSeconds = (spec.durationSeconds / 4).coerceAtLeast(2),
                    cameraMotion = CameraMotionStyle.entries[index % CameraMotionStyle.entries.size]
                )
            }

            val totalShots = scenesToBuild.size
            val baseSeed = System.currentTimeMillis()
            val generatedBitmaps = MutableList<Bitmap?>(totalShots) { null }

            onStepUpdate?.invoke("Synthesizing $totalShots AI video scenes...")
            coroutineScope {
                scenesToBuild.chunked(2).forEach { batch ->
                    batch.map { scene ->
                        async {
                            val bmp = generateSceneBitmap(
                                prompt = scene.visualPrompt,
                                width = spec.width,
                                height = spec.height,
                                seed = baseSeed + (scene.sceneNumber * 71L),
                                useProModel = useProModel
                            )
                            generatedBitmaps[scene.sceneNumber - 1] = bmp
                            onStepUpdate?.invoke("Synthesizing video scenes (${scene.sceneNumber}/$totalShots)...")
                        }
                    }.forEach { it.await() }
                }
            }

            val validBitmaps = generatedBitmaps.filterNotNull()
            if (validBitmaps.isEmpty()) {
                return@withContext Result.failure(
                    Exception("Unable to generate video scenes right now.")
                )
            }

            val ts = System.currentTimeMillis()
            val finalScenes = scenesToBuild.mapIndexed { idx, scene ->
                val bmp = generatedBitmaps[idx] ?: validBitmaps[idx % validBitmaps.size]
                val savedUri = saveBitmapToMediaCache(context, bmp, "vid_frame_${ts}_$idx.jpg")
                scene.copy(frameUri = savedUri) to bmp
            }

            val frameUris = finalScenes.mapNotNull { it.first.frameUri }
            val safeDuration = spec.durationSeconds.coerceIn(4, 90)
            onStepUpdate?.invoke("Rendering ${safeDuration}s ${spec.styleLabel} MP4 video...")

            val mp4File = File(getMediaCacheDir(context), "celestra_vid_$ts.mp4")
            val encodedOk = encodeStoryboardToMp4(
                scenesWithBitmaps = finalScenes,
                outputFile = mp4File,
                width = spec.width,
                height = spec.height,
                totalTargetDurationSec = safeDuration,
                filterPreset = filterPreset,
                includeLetterbox = includeLetterbox,
                openingTitle = null,
                closingCredit = null
            )

            val mp4Uri = if (encodedOk && mp4File.exists() && mp4File.length() > 1024L) {
                Uri.fromFile(mp4File).toString()
            } else {
                mp4File.delete()
                null
            }
            if (mp4Uri == null) {
                return@withContext Result.failure(
                    Exception("Video MP4 encoding failed or produced empty output. Please tap Retry.")
                )
            }

            Result.success(
                GeneratedVideoResult(
                    mp4Uri = mp4Uri,
                    frameUris = frameUris,
                    durationSeconds = safeDuration,
                    width = spec.width,
                    height = spec.height,
                    styleLabel = "${spec.styleLabel} • ${safeDuration}s"
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Image-to-Video synthesis (CELESTRA MEDIA ENGINE 2.0):
     * Evolves keyframes directly from an input Bitmap using Gemini image-to-image editing
     * and encodes a smooth cinematic MP4 with camera motion via MediaCodec.
     */
    suspend fun generateImageToVideo(
        context: Context,
        inputBitmap: Bitmap,
        spec: VideoGenerationSpec,
        filterPreset: VideoFilterPreset = VideoFilterPreset.ORIGINAL,
        includeLetterbox: Boolean = false,
        useProModel: Boolean = false,
        onStepUpdate: ((String) -> Unit)? = null
    ): Result<GeneratedVideoResult> = withContext(Dispatchers.IO) {
        try {
            val motionPrompt = spec.prompt.trim().take(MAX_MEDIA_PROMPT_CHARS).ifBlank {
                "smooth natural cinematic camera motion and atmospheric lighting"
            }
            val safeDuration = spec.durationSeconds.coerceIn(4, 24)
            val ts = System.currentTimeMillis()
            onStepUpdate?.invoke("Animating reference photo (keyframe 1/3)...")

            val keyframes = mutableListOf(inputBitmap)
            val evolutionPrompts = listOf(
                "Continue the exact same scene and subject smoothly into the next motion beat: $motionPrompt",
                "Advance the camera and subject motion slightly further in the same scene: $motionPrompt"
            )
            for ((idx, evoPrompt) in evolutionPrompts.withIndex()) {
                onStepUpdate?.invoke("Synthesizing motion frame ${idx + 2}/3...")
                val evoRes = editImage(
                    context = context,
                    inputBitmap = keyframes.last(),
                    editInstruction = evoPrompt,
                    useProModel = useProModel
                )
                val evolvedBmp = evoRes.getOrNull()?.localUri?.let { loadLocalBitmap(it) }
                keyframes.add(evolvedBmp ?: inputBitmap)
            }

            val scenesWithBitmaps = keyframes.mapIndexed { idx, bmp ->
                val savedUri = saveBitmapToMediaCache(context, bmp, "i2v_frame_${ts}_$idx.jpg")
                val motion = when (idx) {
                    0 -> CameraMotionStyle.ZOOM_IN
                    1 -> CameraMotionStyle.PAN_RIGHT
                    else -> CameraMotionStyle.DRAMATIC_PUSH
                }
                MovieSceneSpec(
                    sceneNumber = idx + 1,
                    actTitle = "Motion ${idx + 1}",
                    visualPrompt = motionPrompt,
                    subtitleText = "",
                    durationSeconds = (safeDuration / keyframes.size).coerceAtLeast(2),
                    cameraMotion = motion,
                    frameUri = savedUri
                ) to bmp
            }

            onStepUpdate?.invoke("Encoding ${safeDuration}s Image-to-Video MP4...")
            val mp4File = File(getMediaCacheDir(context), "celestra_i2v_$ts.mp4")
            val encodedOk = encodeStoryboardToMp4(
                scenesWithBitmaps = scenesWithBitmaps,
                outputFile = mp4File,
                width = spec.width,
                height = spec.height,
                totalTargetDurationSec = safeDuration,
                filterPreset = filterPreset,
                includeLetterbox = includeLetterbox,
                openingTitle = null,
                closingCredit = null
            )

            val mp4Uri = if (encodedOk && mp4File.exists() && mp4File.length() > 1024L) {
                Uri.fromFile(mp4File).toString()
            } else {
                mp4File.delete()
                null
            }
            if (mp4Uri == null) {
                return@withContext Result.failure(
                    Exception("Image-to-Video MP4 encoding failed or produced empty output. Please tap Retry.")
                )
            }
            val frameUris = scenesWithBitmaps.mapNotNull { it.first.frameUri }

            Result.success(
                GeneratedVideoResult(
                    mp4Uri = mp4Uri,
                    frameUris = frameUris,
                    durationSeconds = safeDuration,
                    width = spec.width,
                    height = spec.height,
                    styleLabel = "Image-to-Video • ${safeDuration}s"
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Produces a complete multi-act AI Movie MP4 from a MovieProject screenplay:
     * - Generates or reuses each scene keyframe via Gemini / AI image engines
     * - Encodes Opening Title Card, all scenes with Camera Motion, Color Grade, Subtitles & Cinema Letterbox, plus Credits
     */
    suspend fun renderMovieProject(
        context: Context,
        project: MovieProject,
        useProModel: Boolean = false,
        onStepUpdate: ((String) -> Unit)? = null
    ): Result<MovieProject> = withContext(Dispatchers.IO) {
        try {
            if (project.scenes.isEmpty()) {
                return@withContext Result.failure(Exception("Movie project has no scenes."))
            }
            val w = project.aspectRatio.videoWidth
            val h = project.aspectRatio.videoHeight
            val ts = System.currentTimeMillis()
            val baseSeed = ts

            val populatedScenes = mutableListOf<Pair<MovieSceneSpec, Bitmap>>()
            val fallbackCache = mutableListOf<Bitmap>()

            for ((index, scene) in project.scenes.withIndex()) {
                onStepUpdate?.invoke("Producing Scene ${index + 1}/${project.scenes.size}: ${scene.actTitle}...")
                var bmp = scene.frameUri?.let { loadLocalBitmap(it) }
                var savedUri = scene.frameUri
                if (bmp == null) {
                    val enrichedPrompt = "${scene.visualPrompt}. World & Character consistency: ${project.characterBible}. ${project.styleLabel}, cinematic film still"
                    bmp = generateSceneBitmap(
                        prompt = enrichedPrompt,
                        width = w,
                        height = h,
                        seed = baseSeed + (index * 101L),
                        useProModel = useProModel
                    )
                    if (bmp != null) {
                        savedUri = saveBitmapToMediaCache(context, bmp, "movie_${ts}_sc_$index.jpg")
                    }
                }
                if (bmp != null) {
                    fallbackCache.add(bmp)
                    populatedScenes.add(scene.copy(frameUri = savedUri) to bmp)
                } else if (fallbackCache.isNotEmpty()) {
                    val reuse = fallbackCache[index % fallbackCache.size]
                    populatedScenes.add(scene to reuse)
                }
            }

            if (populatedScenes.isEmpty()) {
                return@withContext Result.failure(
                    Exception("Unable to generate movie scenes right now.")
                )
            }

            val updatedScenes = populatedScenes.map { it.first }
            val totalDuration = updatedScenes.sumOf { it.durationSeconds }.coerceAtLeast(8)
            onStepUpdate?.invoke("Mastering ${totalDuration}s Full Movie MP4 (${project.title})...")

            val mp4File = File(getMediaCacheDir(context), "celestra_movie_$ts.mp4")
            val encodedOk = encodeStoryboardToMp4(
                scenesWithBitmaps = populatedScenes,
                outputFile = mp4File,
                width = w,
                height = h,
                totalTargetDurationSec = totalDuration,
                filterPreset = project.filter,
                includeLetterbox = project.includeLetterbox,
                openingTitle = if (project.includeTitleAndCredits) project.title else null,
                closingCredit = if (project.includeTitleAndCredits) "Directed with CELESTRA AI • ${project.genre}" else null
            )

            val mp4Uri = if (encodedOk && mp4File.exists() && mp4File.length() > 1024L) {
                Uri.fromFile(mp4File).toString()
            } else {
                mp4File.delete()
                null
            }
            if (mp4Uri == null) {
                return@withContext Result.failure(
                    Exception("Movie MP4 encoding failed or produced empty output. Please tap Retry.")
                )
            }

            Result.success(
                project.copy(
                    scenes = updatedScenes,
                    renderedMp4Uri = mp4Uri,
                    frameUris = updatedScenes.mapNotNull { it.frameUri },
                    totalDurationSeconds = totalDuration
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun regenerateSceneFrame(
        context: Context,
        project: MovieProject,
        sceneIndex: Int,
        customPrompt: String? = null,
        useProModel: Boolean = false
    ): Result<MovieProject> = withContext(Dispatchers.IO) {
        val scene = project.scenes.getOrNull(sceneIndex)
            ?: return@withContext Result.failure(Exception("Invalid scene index"))
        val effectivePrompt = customPrompt?.trim()?.takeIf { it.isNotBlank() } ?: scene.visualPrompt
        val enriched = "$effectivePrompt. Consistency: ${project.characterBible}. ${project.styleLabel}, cinematic frame"
        val bmp = generateSceneBitmap(
            prompt = enriched,
            width = project.aspectRatio.videoWidth,
            height = project.aspectRatio.videoHeight,
            seed = System.currentTimeMillis(),
            useProModel = useProModel
        ) ?: return@withContext Result.failure(Exception("Could not regenerate scene frame right now."))

        val savedUri = saveBitmapToMediaCache(context, bmp, "movie_regen_${System.currentTimeMillis()}_$sceneIndex.jpg")
            ?: return@withContext Result.failure(Exception("Failed to save regenerated scene frame."))

        val updatedScenes = project.scenes.mapIndexed { idx, s ->
            if (idx == sceneIndex) s.copy(visualPrompt = effectivePrompt, frameUri = savedUri) else s
        }
        Result.success(
            project.copy(
                scenes = updatedScenes,
                frameUris = updatedScenes.mapNotNull { it.frameUri }
            )
        )
    }

    fun buildStoryboardScenePrompts(basePrompt: String, styleLabel: String): List<String> {
        val cleanBase = basePrompt.trim()
        return listOf(
            "Opening wide establishing shot: $cleanBase, $styleLabel style, sharp focus, rich lighting",
            "Dynamic mid-motion shot with subject progressing forward: $cleanBase, $styleLabel style, cinematic composition",
            "Dramatic close-up peak action frame: $cleanBase, $styleLabel style, vivid details, motion energy",
            "Atmospheric sweeping finale shot: $cleanBase, $styleLabel style, cohesive mood, high quality"
        )
    }

    private suspend fun generateSceneBitmap(
        prompt: String,
        width: Int,
        height: Int,
        seed: Long,
        useProModel: Boolean
    ): Bitmap? {
        return generateImageViaFirebaseAi(
            prompt = prompt,
            width = width,
            height = height,
            useProModel = useProModel
        )
    }

    private fun loadLocalBitmap(uriString: String): Bitmap? {
        return try {
            val path = Uri.parse(uriString).path ?: return null
            val file = File(path)
            if (!file.exists() || file.length() <= 512L) return null
            BitmapFactory.decodeFile(file.absolutePath)
        } catch (_: Exception) {
            null
        }
    }

    private fun verifyAndSaveBitmap(
        context: Context,
        bitmap: Bitmap,
        filename: String,
        compressFormat: Bitmap.CompressFormat = Bitmap.CompressFormat.JPEG
    ): String? {
        if (bitmap.isRecycled || bitmap.width < 64 || bitmap.height < 64) return null
        val savedUri = saveBitmapToMediaCache(context, bitmap, filename, compressFormat) ?: return null
        val path = Uri.parse(savedUri).path ?: return null
        val file = File(path)
        if (!file.exists() || file.length() <= 1024L) {
            file.delete()
            return null
        }
        val verifyOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, verifyOpts)
        if (verifyOpts.outWidth < 64 || verifyOpts.outHeight < 64) {
            file.delete()
            return null
        }
        return savedUri
    }

    private fun encodeStoryboardToMp4(
        scenesWithBitmaps: List<Pair<MovieSceneSpec, Bitmap>>,
        outputFile: File,
        width: Int,
        height: Int,
        totalTargetDurationSec: Int,
        filterPreset: VideoFilterPreset,
        includeLetterbox: Boolean,
        openingTitle: String?,
        closingCredit: String?
    ): Boolean {
        if (scenesWithBitmaps.isEmpty()) return false
        var codec: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var inputSurface: android.view.Surface? = null
        var muxerStarted = false

        return try {
            val fps = 20
            val titleCardSec = if (!openingTitle.isNullOrBlank()) 2 else 0
            val creditCardSec = if (!closingCredit.isNullOrBlank()) 2 else 0
            val sceneDurationTotal = (totalTargetDurationSec - titleCardSec - creditCardSec).coerceAtLeast(scenesWithBitmaps.size * 2)
            val totalFrames = (sceneDurationTotal + titleCardSec + creditCardSec) * fps
            val frameDurationUs = 1_000_000L / fps

            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, 2_400_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = codec.createInputSurface()
            codec.start()

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val bufferInfo = MediaCodec.BufferInfo()
            var trackIndex = -1
            var encodedFrameCount = 0L

            val scaledPairs = scenesWithBitmaps.map { (spec, src) ->
                val bmp = if (src.width == width && src.height == height) src
                else Bitmap.createScaledBitmap(src, width, height, true)
                spec to bmp
            }

            val colorFilter = CelestraVideoEditor.buildColorFilter(filterPreset)?.let { ColorMatrixColorFilter(it) }
            val basePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                this.colorFilter = colorFilter
            }
            val blendPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                this.colorFilter = colorFilter
            }
            val barPaint = Paint().apply { color = Color.BLACK }
            val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = (height * 0.044f).coerceIn(18f, 34f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                setShadowLayer(6f, 0f, 2f, Color.BLACK)
            }
            val subtitleBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(170, 6, 12, 28)
            }
            val titleTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = (height * 0.085f).coerceIn(30f, 64f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
                setShadowLayer(10f, 0f, 3f, Color.argb(200, 0, 140, 255))
            }

            fun drainEncoder(endOfStream: Boolean) {
                if (endOfStream) codec?.signalEndOfInputStream()
                var spins = 0
                while (spins < 300) {
                    spins++
                    val outIndex = codec?.dequeueOutputBuffer(bufferInfo, 10_000L) ?: break
                    if (outIndex == MediaCodec.INFO_TRY_AGAIN_LATER) {
                        if (!endOfStream) break
                    } else if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (!muxerStarted) {
                            trackIndex = muxer!!.addTrack(codec!!.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    } else if (outIndex >= 0) {
                        val encodedData = codec!!.getOutputBuffer(outIndex)
                        if (encodedData != null && bufferInfo.size > 0 && muxerStarted &&
                            (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                        ) {
                            encodedData.position(bufferInfo.offset)
                            encodedData.limit(bufferInfo.offset + bufferInfo.size)
                            val deterministicInfo = MediaCodec.BufferInfo().apply {
                                set(bufferInfo.offset, bufferInfo.size, encodedFrameCount * frameDurationUs, bufferInfo.flags)
                            }
                            encodedFrameCount++
                            muxer!!.writeSampleData(trackIndex, encodedData, deterministicInfo)
                        }
                        codec.releaseOutputBuffer(outIndex, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                    }
                }
            }

            val titleFrames = titleCardSec * fps
            val creditFrames = creditCardSec * fps
            val sceneFramesTotal = (totalFrames - titleFrames - creditFrames).coerceAtLeast(scaledPairs.size)
            val framesPerScene = sceneFramesTotal.toFloat() / scaledPairs.size.toFloat()

            for (frameIdx in 0 until totalFrames) {
                val canvas = inputSurface.lockCanvas(null)
                try {
                    when {
                        frameIdx < titleFrames && !openingTitle.isNullOrBlank() -> {
                            val fadeAlpha = ((frameIdx.toFloat() / (titleFrames * 0.45f)).coerceIn(0f, 1f) * 255).toInt()
                            drawMovieTitleCard(canvas, width, height, openingTitle, scaledPairs.first().second, fadeAlpha, titleTextPaint)
                        }
                        frameIdx >= totalFrames - creditFrames && !closingCredit.isNullOrBlank() -> {
                            drawMovieTitleCard(canvas, width, height, closingCredit, scaledPairs.last().second, 240, subtitlePaint)
                        }
                        else -> {
                            val sceneFrameOffset = (frameIdx - titleFrames).coerceAtLeast(0)
                            val sceneFloat = (sceneFrameOffset / framesPerScene).coerceAtMost(scaledPairs.size - 0.001f)
                            val sceneIdx = sceneFloat.toInt()
                            val localProgress = sceneFloat - sceneIdx
                            val nextSceneIdx = (sceneIdx + 1).coerceAtMost(scaledPairs.size - 1)

                            val (currentSpec, currentBmp) = scaledPairs[sceneIdx]
                            val (_, nextBmp) = scaledPairs[nextSceneIdx]

                            drawMotionFrame(
                                canvas = canvas,
                                bitmap = currentBmp,
                                width = width,
                                height = height,
                                progress = localProgress,
                                motion = currentSpec.cameraMotion,
                                alpha = 255,
                                paint = basePaint
                            )

                            if (nextSceneIdx != sceneIdx && localProgress > 0.78f) {
                                val fadeFraction = ((localProgress - 0.78f) / 0.22f).coerceIn(0f, 1f)
                                drawMotionFrame(
                                    canvas = canvas,
                                    bitmap = nextBmp,
                                    width = width,
                                    height = height,
                                    progress = 0f,
                                    motion = scaledPairs[nextSceneIdx].first.cameraMotion,
                                    alpha = (fadeFraction * 255f).toInt().coerceIn(0, 255),
                                    paint = blendPaint
                                )
                            }

                            if (includeLetterbox) {
                                val barH = (height * 0.09f)
                                canvas.drawRect(0f, 0f, width.toFloat(), barH, barPaint)
                                canvas.drawRect(0f, height - barH, width.toFloat(), height.toFloat(), barPaint)
                            }

                            if (currentSpec.subtitleText.isNotBlank()) {
                                drawWrappedSubtitle(
                                    canvas = canvas,
                                    text = currentSpec.subtitleText,
                                    width = width,
                                    height = height,
                                    letterboxMargin = if (includeLetterbox) height * 0.10f else height * 0.05f,
                                    bgPaint = subtitleBgPaint,
                                    textPaint = subtitlePaint
                                )
                            }
                        }
                    }
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                }

                drainEncoder(endOfStream = false)
            }

            drainEncoder(endOfStream = true)
            muxerStarted
        } catch (_: Exception) {
            false
        } finally {
            try { inputSurface?.release() } catch (_: Exception) {}
            try { codec?.stop() } catch (_: Exception) {}
            try { codec?.release() } catch (_: Exception) {}
            try {
                if (muxerStarted) muxer?.stop()
                muxer?.release()
            } catch (_: Exception) {}
        }
    }

    private fun drawMovieTitleCard(
        canvas: Canvas,
        width: Int,
        height: Int,
        title: String,
        backdrop: Bitmap,
        textAlpha: Int,
        paint: TextPaint
    ) {
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { alpha = 95 }
        drawMotionFrame(canvas, backdrop, width, height, 0.2f, CameraMotionStyle.ZOOM_IN, 95, bgPaint)
        val gradientPaint = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, height.toFloat(),
                intArrayOf(Color.argb(215, 5, 10, 26), Color.argb(175, 10, 25, 58), Color.argb(230, 5, 10, 26)),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), gradientPaint)
        val oldAlpha = paint.alpha
        val oldAlign = paint.textAlign
        paint.alpha = textAlpha
        paint.textAlign = Paint.Align.LEFT
        val maxTextW = (width * 0.84f).toInt().coerceAtLeast(160)
        val layout = StaticLayout.Builder.obtain(title, 0, title.length, paint, maxTextW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(6f, 1.1f)
            .build()
        canvas.save()
        canvas.translate((width - maxTextW) / 2f, (height - layout.height) / 2f)
        layout.draw(canvas)
        canvas.restore()
        paint.alpha = oldAlpha
        paint.textAlign = oldAlign
    }

    private fun drawWrappedSubtitle(
        canvas: Canvas,
        text: String,
        width: Int,
        height: Int,
        letterboxMargin: Float,
        bgPaint: Paint,
        textPaint: TextPaint
    ) {
        val maxW = (width * 0.86f).toInt().coerceAtLeast(140)
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, textPaint, maxW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(2f, 1.05f)
            .build()
        val pad = 12f
        val boxBottom = height - letterboxMargin
        val boxTop = boxBottom - layout.height - pad * 2f
        val boxLeft = (width - maxW) / 2f - 16f
        val boxRight = width - boxLeft
        canvas.drawRoundRect(boxLeft, boxTop, boxRight, boxBottom, 14f, 14f, bgPaint)
        canvas.save()
        canvas.translate((width - maxW) / 2f, boxTop + pad)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun drawMotionFrame(
        canvas: Canvas,
        bitmap: Bitmap,
        width: Int,
        height: Int,
        progress: Float,
        motion: CameraMotionStyle,
        alpha: Int,
        paint: Paint
    ) {
        paint.alpha = alpha
        val scale = when (motion) {
            CameraMotionStyle.ZOOM_IN -> 1.0f + (0.10f * progress)
            CameraMotionStyle.ZOOM_OUT -> 1.10f - (0.10f * progress)
            CameraMotionStyle.PAN_LEFT -> 1.08f
            CameraMotionStyle.PAN_RIGHT -> 1.08f
            CameraMotionStyle.DRAMATIC_PUSH -> 1.02f + (0.14f * progress)
        }
        val panX = when (motion) {
            CameraMotionStyle.PAN_LEFT -> -(width * 0.045f) * (progress - 0.5f)
            CameraMotionStyle.PAN_RIGHT -> (width * 0.045f) * (progress - 0.5f)
            CameraMotionStyle.ZOOM_IN -> (width * 0.015f) * (progress - 0.5f)
            CameraMotionStyle.ZOOM_OUT -> -(width * 0.015f) * (progress - 0.5f)
            CameraMotionStyle.DRAMATIC_PUSH -> 0f
        }
        val matrix = Matrix().apply {
            val sx = (width.toFloat() / bitmap.width.coerceAtLeast(1)) * scale
            val sy = (height.toFloat() / bitmap.height.coerceAtLeast(1)) * scale
            val s = maxOf(sx, sy)
            val dx = (width - bitmap.width * s) / 2f + panX
            val dy = (height - bitmap.height * s) / 2f
            setScale(s, s)
            postTranslate(dx, dy)
        }
        canvas.drawBitmap(bitmap, matrix, paint)
    }

    suspend fun renderEdgeGpuHighResImage(
        context: Context,
        prompt: String,
        onProgress: ((Float) -> Unit)? = null
    ): Result<GeneratedImageResult> = withContext(Dispatchers.IO) {
        try {
            onProgress?.invoke(0.25f)
            val width = 1024
            val height = 1024
            val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)

            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, width.toFloat(), height.toFloat(),
                    intArrayOf(
                        Color.parseColor("#0EA5E9"),
                        Color.parseColor("#7C3AED"),
                        Color.parseColor("#EC4899"),
                        Color.parseColor("#F59E0B")
                    ),
                    floatArrayOf(0f, 0.38f, 0.72f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

            onProgress?.invoke(0.55f)
            val seed = prompt.hashCode().toLong()
            val rnd = kotlin.random.Random(seed)
            val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            for (i in 0 until 180) {
                starPaint.alpha = rnd.nextInt(70, 255)
                val cx = rnd.nextFloat() * width
                val cy = rnd.nextFloat() * height
                val r = 1.5f + rnd.nextFloat() * 4.5f
                canvas.drawCircle(cx, cy, r, starPaint)
            }

            // Center glowing aura orb
            val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(46, 255, 255, 255)
            }
            canvas.drawCircle(width / 2f, height * 0.44f, 260f, orbPaint)

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 72f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
                setShadowLayer(16f, 0f, 4f, Color.argb(140, 11, 7, 20))
            }
            canvas.drawText("CELESTRA", width / 2f, 440f, titlePaint)

            val promptPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 34f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val cleanPrompt = prompt.trim().take(72).ifBlank { "Edge High-Res Synthesis" }
            val maxW = (width * 0.80f).toInt()
            val layout = StaticLayout.Builder.obtain(cleanPrompt, 0, cleanPrompt.length, promptPaint, maxW)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setMaxLines(2)
                .build()
            canvas.save()
            canvas.translate((width - maxW) / 2f, 490f)
            layout.draw(canvas)
            canvas.restore()

            val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(220, 255, 255, 255)
                textSize = 24f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("High-Res • 1024×1024 • Edge Hardware Rendered", width / 2f, 640f, badgePaint)

            onProgress?.invoke(0.85f)
            val savedUri = saveBitmapToMediaCache(context, bmp, "edge_img_${System.currentTimeMillis()}.jpg")
                ?: return@withContext Result.failure(Exception("Could not save Edge High-Res image."))
            onProgress?.invoke(1.0f)

            Result.success(
                GeneratedImageResult(
                    localUri = savedUri,
                    remoteUrl = savedUri,
                    styleLabel = "Edge GPU HD • 1024×1024",
                    width = width,
                    height = height
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun renderEdgeGpuMp4Video(
        context: Context,
        prompt: String,
        durationSeconds: Int = 5,
        onProgress: ((Float) -> Unit)? = null
    ): Result<GeneratedVideoResult> = withContext(Dispatchers.IO) {
        val width = 640
        val height = 368 // multiple of 16 for hardware H.264 encoders
        val fps = 24
        val safeDuration = durationSeconds.coerceIn(3, 12)
        val totalFrames = safeDuration * fps
        val frameDurationUs = 1_000_000L / fps

        val ts = System.currentTimeMillis()
        val outFile = File(getMediaCacheDir(context), "edge_mp4_$ts.mp4")

        var codec: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var inputSurface: android.view.Surface? = null
        var muxerStarted = false

        try {
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, 2_200_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = codec.createInputSurface()
            codec.start()

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val bufferInfo = MediaCodec.BufferInfo()
            var trackIndex = -1
            var encodedFrames = 0L

            fun drainEncoder(endOfStream: Boolean) {
                if (endOfStream) codec?.signalEndOfInputStream()
                var spins = 0
                while (spins < 300) {
                    spins++
                    val outIdx = codec?.dequeueOutputBuffer(bufferInfo, 8_000L) ?: break
                    if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                        if (!endOfStream) break
                    } else if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (!muxerStarted) {
                            trackIndex = muxer!!.addTrack(codec!!.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    } else if (outIdx >= 0) {
                        val buf = codec!!.getOutputBuffer(outIdx)
                        if (buf != null && bufferInfo.size > 0 && muxerStarted &&
                            (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                        ) {
                            buf.position(bufferInfo.offset)
                            buf.limit(bufferInfo.offset + bufferInfo.size)
                            val fixed = MediaCodec.BufferInfo().apply {
                                set(bufferInfo.offset, bufferInfo.size, encodedFrames * frameDurationUs, bufferInfo.flags)
                            }
                            encodedFrames++
                            muxer!!.writeSampleData(trackIndex, buf, fixed)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                    }
                }
            }

            val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 42f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
                setShadowLayer(8f, 0f, 3f, Color.BLACK)
            }
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(235, 248, 250, 252)
                textSize = 20f
                textAlign = Paint.Align.CENTER
            }
            val cleanPrompt = prompt.trim().take(48).ifBlank { "Edge GPU Cinema" }

            for (f in 0 until totalFrames) {
                if (f % 8 == 0) {
                    onProgress?.invoke(((f + 1).toFloat() / totalFrames.toFloat()).coerceIn(0.05f, 0.96f))
                }
                val progress = f.toFloat() / totalFrames.toFloat()
                val angle = progress * Math.PI * 2.0
                val canvas = inputSurface.lockCanvas(null)
                try {
                    val shift = (progress * width * 0.45f)
                    val bgPaint = Paint().apply {
                        shader = LinearGradient(
                            shift, 0f, width.toFloat() + shift, height.toFloat(),
                            intArrayOf(
                                Color.parseColor("#0B0714"),
                                Color.parseColor("#7C3AED"),
                                Color.parseColor("#EC4899"),
                                Color.parseColor("#F59E0B")
                            ),
                            null,
                            Shader.TileMode.MIRROR
                        )
                    }
                    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

                    // Orbiting luminous energy rings & particles
                    for (p in 0 until 24) {
                        val theta = angle + (p * 0.2618)
                        val px = width / 2f + (kotlin.math.cos(theta) * (120f + (p % 4) * 28f)).toFloat()
                        val py = height / 2f + (kotlin.math.sin(theta * 1.3) * (65f + (p % 3) * 18f)).toFloat()
                        particlePaint.color = if (p % 2 == 0) Color.argb(190, 56, 189, 248) else Color.argb(190, 251, 191, 36)
                        canvas.drawCircle(px, py, 4f + (p % 5) * 2f, particlePaint)
                    }

                    canvas.drawText("CELESTRA", width / 2f, height * 0.43f, titlePaint)
                    canvas.drawText(cleanPrompt, width / 2f, height * 0.56f, subPaint)
                    subPaint.textSize = 15f
                    canvas.drawText("Edge GPU H.264 MP4 • ${f + 1}/$totalFrames", width / 2f, height * 0.72f, subPaint)
                    subPaint.textSize = 20f
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                }
                drainEncoder(endOfStream = false)
            }

            drainEncoder(endOfStream = true)
            if (muxerStarted && outFile.exists() && outFile.length() > 1024L) {
                onProgress?.invoke(1.0f)
                Result.success(
                    GeneratedVideoResult(
                        mp4Uri = Uri.fromFile(outFile).toString(),
                        frameUris = emptyList(),
                        durationSeconds = safeDuration,
                        width = width,
                        height = height,
                        styleLabel = "Edge GPU MP4 • ${safeDuration}s"
                    )
                )
            } else {
                outFile.delete()
                Result.failure(Exception("Hardware MP4 muxer produced no output."))
            }
        } catch (e: Exception) {
            outFile.delete()
            Result.failure(e)
        } finally {
            try { inputSurface?.release() } catch (_: Exception) {}
            try { codec?.stop() } catch (_: Exception) {}
            try { codec?.release() } catch (_: Exception) {}
            try {
                if (muxerStarted) muxer?.stop()
                muxer?.release()
            } catch (_: Exception) {}
        }
    }

    private fun getMediaCacheDir(context: Context): File {
        return File(context.cacheDir, "generated_media").apply { mkdirs() }
    }

    private fun saveBitmapToMediaCache(
        context: Context,
        bitmap: Bitmap,
        filename: String,
        compressFormat: Bitmap.CompressFormat = Bitmap.CompressFormat.JPEG
    ): String? {
        return try {
            val file = File(getMediaCacheDir(context), filename)
            FileOutputStream(file).use { out ->
                bitmap.compress(compressFormat, if (compressFormat == Bitmap.CompressFormat.PNG) 100 else 92, out)
            }
            Uri.fromFile(file).toString()
        } catch (_: Exception) {
            null
        }
    }

    suspend fun saveMediaToPhoneGallery(
        context: Context,
        mediaUrlOrUri: String,
        isVideo: Boolean,
        titleHint: String = "celestra_media"
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val safeName = titleHint
                .lowercase()
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .take(28)
                .ifBlank { "celestra" } + "_${System.currentTimeMillis()}"

            val decodedBase64 = if (!isVideo) CelestraImageOutputProcessor.decodeBase64Image(mediaUrlOrUri) else null
            val bytes: ByteArray = when {
                decodedBase64 != null -> decodedBase64.bytes
                mediaUrlOrUri.startsWith("file://") -> File(Uri.parse(mediaUrlOrUri).path!!).readBytes()
                mediaUrlOrUri.startsWith("content://") -> {
                    context.contentResolver.openInputStream(Uri.parse(mediaUrlOrUri))?.use { it.readBytes() }
                        ?: return@withContext Result.failure(Exception("Unable to read media stream"))
                }
                else -> {
                    val req = Request.Builder()
                        .url(mediaUrlOrUri)
                        .addHeader("User-Agent", "CelestraAI/2.0 (Android; contact@celestra.app)")
                        .get()
                        .build()
                    val resp = client.newCall(req).execute()
                    val data = resp.body?.bytes()
                    if (!resp.isSuccessful || data == null || data.isEmpty()) {
                        return@withContext Result.failure(Exception("Failed to download media"))
                    }
                    data
                }
            }

            val detectedImageFormat = if (!isVideo) {
                decodedBase64?.format ?: CelestraImageOutputProcessor.detectImageFormatFromBytes(bytes)
            } else null
            val fileExt = if (isVideo) "mp4" else (detectedImageFormat?.extension ?: "jpg")
            val mimeType = if (isVideo) "video/mp4" else (detectedImageFormat?.mimeType ?: "image/jpeg")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val collection = if (isVideo) {
                    MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                }
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, "$safeName.$fileExt")
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                    put(
                        MediaStore.MediaColumns.RELATIVE_PATH,
                        if (isVideo) "${Environment.DIRECTORY_MOVIES}/CELESTRA" else "${Environment.DIRECTORY_PICTURES}/CELESTRA"
                    )
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val itemUri = resolver.insert(collection, values)
                    ?: return@withContext Result.failure(Exception("Gallery storage unavailable"))
                resolver.openOutputStream(itemUri)?.use { out ->
                    out.write(bytes)
                } ?: return@withContext Result.failure(Exception("Could not write to gallery"))
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(itemUri, values, null, null)
                Result.success("Saved to phone ${if (isVideo) "Movies" else "Pictures"}/CELESTRA!")
            } else {
                val dir = context.getExternalFilesDir(
                    if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
                ) ?: context.filesDir
                val outFile = File(dir, "$safeName.$fileExt")
                FileOutputStream(outFile).use { it.write(bytes) }
                Result.success("Saved cleanly to ${outFile.name}")
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
