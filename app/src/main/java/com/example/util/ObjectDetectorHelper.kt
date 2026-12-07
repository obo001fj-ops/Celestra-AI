package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.coroutines.resume

data class DetectedObjectResult(
    val rawLabel: String,
    val cleanName: String,
    val confidence: Float
)

object ObjectDetectorHelper {

    fun cleanLabelName(raw: String): String {
        val primary = raw.split(",").firstOrNull()?.trim().orEmpty().lowercase(Locale.US)
        return when {
            primary == "cellular telephone" || primary == "mobile phone" || primary == "smartphone" -> "phone"
            primary == "laptop" || primary == "notebook" -> "laptop computer"
            primary == "monitor" || primary == "computer monitor" -> "computer monitor"
            primary == "television" || primary == "tv" -> "television"
            else -> primary
        }.ifBlank { "object" }
    }

    suspend fun detectPrimaryObject(bitmap: Bitmap): DetectedObjectResult? = suspendCancellableCoroutine { cont ->
        try {
            val image = InputImage.fromBitmap(bitmap, 0)
            val labeler = ImageLabeling.getClient(
                ImageLabelerOptions.Builder()
                    .setConfidenceThreshold(0.45f)
                    .build()
            )
            labeler.process(image)
                .addOnSuccessListener { labels ->
                    val top = labels.maxByOrNull { it.confidence }
                    if (top != null && top.text.isNotBlank()) {
                        cont.resume(
                            DetectedObjectResult(
                                rawLabel = top.text,
                                cleanName = cleanLabelName(top.text),
                                confidence = top.confidence
                            )
                        )
                    } else {
                        cont.resume(null)
                    }
                    labeler.close()
                }
                .addOnFailureListener {
                    cont.resume(null)
                    labeler.close()
                }
        } catch (_: Exception) {
            cont.resume(null)
        }
    }

    suspend fun detectTopLabels(bitmap: Bitmap, maxLabels: Int = 4): List<DetectedObjectResult> =
        suspendCancellableCoroutine { cont ->
            try {
                val image = InputImage.fromBitmap(bitmap, 0)
                val labeler = ImageLabeling.getClient(
                    ImageLabelerOptions.Builder()
                        .setConfidenceThreshold(0.35f)
                        .build()
                )
                labeler.process(image)
                    .addOnSuccessListener { labels ->
                        val topList = labels
                            .sortedByDescending { it.confidence }
                            .take(maxLabels)
                            .filter { it.text.isNotBlank() }
                            .map { label ->
                                DetectedObjectResult(
                                    rawLabel = label.text,
                                    cleanName = cleanLabelName(label.text),
                                    confidence = label.confidence
                                )
                            }
                        cont.resume(topList)
                        labeler.close()
                    }
                    .addOnFailureListener {
                        cont.resume(emptyList())
                        labeler.close()
                    }
            } catch (_: Exception) {
                cont.resume(emptyList())
            }
        }

    suspend fun decodeScaledBitmapFromUri(context: Context, uri: Uri, maxDim: Int = 1024): Bitmap? =
        withContext(Dispatchers.IO) {
            try {
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, options)
                }

                var sampleSize = 1
                while (options.outWidth / sampleSize > maxDim || options.outHeight / sampleSize > maxDim) {
                    sampleSize *= 2
                }

                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                }
            } catch (_: Exception) {
                null
            }
        }

    suspend fun saveBitmapToCacheUri(context: Context, bitmap: Bitmap): String? =
        withContext(Dispatchers.IO) {
            try {
                val dir = File(context.cacheDir, "detected_photos").apply { mkdirs() }
                val file = File(dir, "photo_${System.currentTimeMillis()}.jpg")
                FileOutputStream(file).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
                }
                Uri.fromFile(file).toString()
            } catch (_: Exception) {
                null
            }
        }

    fun bitmapToBase64Jpeg(bitmap: Bitmap): String {
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, stream)
        return Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
    }

    fun bitmapToVisionBase64Jpeg(bitmap: Bitmap, maxSide: Int = 640): String {
        val w = bitmap.width.coerceAtLeast(1)
        val h = bitmap.height.coerceAtLeast(1)
        val scale = minOf(1f, maxSide.toFloat() / maxOf(w, h).toFloat())
        val scaled = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                bitmap,
                (w * scale).toInt().coerceAtLeast(1),
                (h * scale).toInt().coerceAtLeast(1),
                true
            )
        } else {
            bitmap
        }
        val stream = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 78, stream)
        return Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
    }
}
