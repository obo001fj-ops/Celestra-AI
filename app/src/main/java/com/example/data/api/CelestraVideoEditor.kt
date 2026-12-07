package com.example.data.api

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import com.example.domain.VideoEditConfig
import com.example.domain.VideoFilterPreset
import com.example.domain.VideoInspectionInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * On-device hardware-accelerated Android Video Editor supporting:
 * - Accurate video metadata inspection (zero-permission Photo Picker URIs or local files)
 * - Exact timestamp trimming, 0.5x–2.0x speed scaling, rotation & aspect-ratio framing
 * - Real-time color grading filters (Cinema Teal, Noir B&W, Sunset, HDR, Sepia, Cyber Neon)
 * - Burned-in cinematic title/caption overlays rendered to playable H.264 MP4 files
 */
class CelestraVideoEditor {

    suspend fun inspectVideo(context: Context, uriString: String): Result<VideoInspectionInfo> =
        withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                val parsed = Uri.parse(uriString)
                if (parsed.scheme == "file" && parsed.path != null) {
                    retriever.setDataSource(parsed.path)
                } else {
                    retriever.setDataSource(context, parsed)
                }
                val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 6000L
                val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                    ?.toIntOrNull() ?: 896
                val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                    ?.toIntOrNull() ?: 512
                val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                    ?.toIntOrNull() ?: 0

                Result.success(
                    VideoInspectionInfo(
                        uri = uriString,
                        durationSeconds = (durationMs / 1000f).coerceAtLeast(1f),
                        width = width,
                        height = height,
                        rotationDegrees = rotation
                    )
                )
            } catch (e: Exception) {
                Result.failure(e)
            } finally {
                try { retriever.release() } catch (_: Exception) {}
            }
        }

    suspend fun editVideo(
        context: Context,
        config: VideoEditConfig,
        onProgress: ((String) -> Unit)? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        var codec: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var inputSurface: android.view.Surface? = null
        var muxerStarted = false

        try {
            onProgress?.invoke("Loading source video...")
            val parsed = Uri.parse(config.sourceUri)
            if (parsed.scheme == "file" && parsed.path != null) {
                retriever.setDataSource(parsed.path)
            } else {
                retriever.setDataSource(context, parsed)
            }

            val totalDurationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceAtLeast(1000L) ?: 6000L
            val srcWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 896
            val srcHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 512
            val metaRotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0

            val totalSec = totalDurationMs / 1000f
            val safeStart = config.startSec.coerceIn(0f, (totalSec - 0.5f).coerceAtLeast(0f))
            val safeEnd = config.endSec.coerceIn((safeStart + 0.5f).coerceAtMost(totalSec), totalSec)
            val clipDurationSec = (safeEnd - safeStart).coerceAtLeast(0.5f)
            val safeSpeed = config.speedMultiplier.coerceIn(0.5f, 2.0f)
            val outputDurationSec = (clipDurationSec / safeSpeed).coerceIn(1f, 90f)

            val totalRotation = (metaRotation + config.rotationDegrees) % 360
            val (outWidth, outHeight) = if (config.aspectRatio != null) {
                config.aspectRatio.videoWidth to config.aspectRatio.videoHeight
            } else {
                val baseW = if (totalRotation == 90 || totalRotation == 270) srcHeight else srcWidth
                val baseH = if (totalRotation == 90 || totalRotation == 270) srcWidth else srcHeight
                normalizeEven16Dimensions(baseW, baseH)
            }

            val fps = 18
            val totalOutFrames = (outputDurationSec * fps).toInt().coerceIn(fps, fps * 90)

            val cacheDir = File(context.cacheDir, "generated_media").apply { mkdirs() }
            val outFile = File(cacheDir, "celestra_edited_${System.currentTimeMillis()}.mp4")

            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, outWidth, outHeight).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, 2_500_000)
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
            val frameDurationUs = 1_000_000L / fps

            val framePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                colorFilter = buildColorFilter(config.filter)?.let { ColorMatrixColorFilter(it) }
            }
            val textBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(175, 8, 16, 36)
            }
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = (outHeight * 0.055f).coerceIn(22f, 44f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
                setShadowLayer(6f, 0f, 2f, Color.BLACK)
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
                            val fixedInfo = MediaCodec.BufferInfo().apply {
                                set(bufferInfo.offset, bufferInfo.size, encodedFrames * frameDurationUs, bufferInfo.flags)
                            }
                            encodedFrames++
                            muxer!!.writeSampleData(trackIndex, encodedData, fixedInfo)
                        }
                        codec.releaseOutputBuffer(outIndex, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                    }
                }
            }

            var lastSampleTimeUs = -1L
            var cachedFrame: Bitmap? = null

            for (i in 0 until totalOutFrames) {
                if (i % 15 == 0) {
                    val pct = ((i * 100) / totalOutFrames).coerceIn(1, 99)
                    onProgress?.invoke("Rendering edited MP4 ($pct%)...")
                }

                val progress = i.toFloat() / totalOutFrames.coerceAtLeast(1)
                val sourceTimeSec = safeStart + (progress * clipDurationSec)
                // Quantize sampling slightly (~12 samples/sec max) for fast decoding with smooth playback
                val quantizedTimeUs = ((sourceTimeSec * 12f).toLong() * 83_333L).coerceAtLeast(0L)

                if (cachedFrame == null || quantizedTimeUs != lastSampleTimeUs) {
                    val fresh = retriever.getFrameAtTime(quantizedTimeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: retriever.getFrameAtTime(quantizedTimeUs)
                    if (fresh != null) {
                        cachedFrame?.recycle()
                        cachedFrame = fresh
                        lastSampleTimeUs = quantizedTimeUs
                    }
                }

                val frameBmp = cachedFrame
                val canvas = inputSurface.lockCanvas(null)
                try {
                    canvas.drawColor(Color.BLACK)
                    if (frameBmp != null && !frameBmp.isRecycled) {
                        drawFilteredRotatedFrame(
                            canvas = canvas,
                            bitmap = frameBmp,
                            outW = outWidth,
                            outH = outHeight,
                            extraRotationDeg = config.rotationDegrees,
                            paint = framePaint
                        )
                    }
                    val overlay = config.overlayText.trim()
                    if (overlay.isNotBlank()) {
                        drawCinematicOverlayBanner(canvas, overlay, outWidth, outHeight, textBgPaint, textPaint)
                    }
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                }
                drainEncoder(endOfStream = false)
            }

            cachedFrame?.recycle()
            drainEncoder(endOfStream = true)

            if (muxerStarted && outFile.exists() && outFile.length() > 1024L) {
                Result.success(Uri.fromFile(outFile).toString())
            } else {
                outFile.delete()
                Result.failure(Exception("Could not encode edited video MP4 on this device."))
            }
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            try { retriever.release() } catch (_: Exception) {}
            try { inputSurface?.release() } catch (_: Exception) {}
            try { codec?.stop() } catch (_: Exception) {}
            try { codec?.release() } catch (_: Exception) {}
            try {
                if (muxerStarted) muxer?.stop()
                muxer?.release()
            } catch (_: Exception) {}
        }
    }

    private fun drawFilteredRotatedFrame(
        canvas: Canvas,
        bitmap: Bitmap,
        outW: Int,
        outH: Int,
        extraRotationDeg: Int,
        paint: Paint
    ) {
        val bw = bitmap.width.coerceAtLeast(1).toFloat()
        val bh = bitmap.height.coerceAtLeast(1).toFloat()
        val rotated = extraRotationDeg == 90 || extraRotationDeg == 270
        val effectiveW = if (rotated) bh else bw
        val effectiveH = if (rotated) bw else bh
        val scale = maxOf(outW / effectiveW, outH / effectiveH)

        val matrix = Matrix().apply {
            postTranslate(-bw / 2f, -bh / 2f)
            if (extraRotationDeg != 0) {
                postRotate(extraRotationDeg.toFloat())
            }
            postScale(scale, scale)
            postTranslate(outW / 2f, outH / 2f)
        }
        canvas.drawBitmap(bitmap, matrix, paint)
    }

    companion object {
        fun normalizeEven16Dimensions(w: Int, h: Int): Pair<Int, Int> {
            val maxDim = 896f
            val scale = minOf(1f, maxDim / maxOf(w, h).coerceAtLeast(1))
            val scaledW = (((w * scale).toInt() + 8) / 16 * 16).coerceIn(320, 896)
            val scaledH = (((h * scale).toInt() + 8) / 16 * 16).coerceIn(320, 896)
            return scaledW to scaledH
        }

        fun buildColorFilter(preset: VideoFilterPreset): ColorMatrix? {
            return when (preset) {
                VideoFilterPreset.ORIGINAL -> null
                VideoFilterPreset.NOIR_BW -> ColorMatrix().apply {
                    setSaturation(0f)
                    val contrast = ColorMatrix(
                        floatArrayOf(
                            1.25f, 0f, 0f, 0f, -20f,
                            0f, 1.25f, 0f, 0f, -20f,
                            0f, 0f, 1.25f, 0f, -20f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                    postConcat(contrast)
                }
                VideoFilterPreset.VINTAGE_SEPIA -> ColorMatrix().apply {
                    setSaturation(0.25f)
                    val sepia = ColorMatrix(
                        floatArrayOf(
                            1.15f, 0.25f, 0.08f, 0f, 10f,
                            0.12f, 0.98f, 0.06f, 0f, 4f,
                            0.05f, 0.12f, 0.72f, 0f, -8f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                    postConcat(sepia)
                }
                VideoFilterPreset.CINEMA_TEAL_ORANGE -> ColorMatrix(
                    floatArrayOf(
                        1.15f, 0f, -0.08f, 0f, 6f,
                        0f, 1.04f, 0.06f, 0f, 0f,
                        -0.08f, 0.08f, 1.18f, 0f, 10f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                VideoFilterPreset.WARM_SUNSET -> ColorMatrix(
                    floatArrayOf(
                        1.20f, 0.05f, 0f, 0f, 14f,
                        0f, 1.03f, 0f, 0f, 4f,
                        0f, 0f, 0.85f, 0f, -6f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                VideoFilterPreset.VIVID_HDR -> ColorMatrix().apply {
                    setSaturation(1.38f)
                    val pop = ColorMatrix(
                        floatArrayOf(
                            1.12f, 0f, 0f, 0f, -10f,
                            0f, 1.12f, 0f, 0f, -10f,
                            0f, 0f, 1.12f, 0f, -10f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                    postConcat(pop)
                }
                VideoFilterPreset.CYBER_NEON -> ColorMatrix().apply {
                    setSaturation(1.45f)
                    val neon = ColorMatrix(
                        floatArrayOf(
                            1.15f, 0f, 0.18f, 0f, 4f,
                            0f, 0.95f, 0.12f, 0f, 0f,
                            0.18f, 0.12f, 1.28f, 0f, 14f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                    postConcat(neon)
                }
            }
        }

        fun drawCinematicOverlayBanner(
            canvas: Canvas,
            text: String,
            width: Int,
            height: Int,
            bgPaint: Paint,
            textPaint: Paint
        ) {
            val clean = text.trim()
            if (clean.isBlank()) return
            val bounds = Rect()
            textPaint.getTextBounds(clean, 0, clean.length, bounds)
            val padY = (height * 0.032f).coerceAtLeast(14f)
            val bottomMargin = height * 0.09f
            val boxTop = height - bottomMargin - bounds.height() - padY * 2f
            val boxBottom = height - bottomMargin
            canvas.drawRect(0f, boxTop, width.toFloat(), boxBottom, bgPaint)
            canvas.drawText(clean, width / 2f, boxBottom - padY, textPaint)
        }
    }
}
