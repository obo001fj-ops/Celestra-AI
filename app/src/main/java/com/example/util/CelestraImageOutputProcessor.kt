package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

enum class SupportedImageFormat(
    val mimeType: String,
    val extension: String
) {
    PNG("image/png", "png"),
    JPEG("image/jpeg", "jpg"),
    WEBP("image/webp", "webp")
}

data class DecodedImagePayload(
    val bytes: ByteArray,
    val format: SupportedImageFormat,
    val mimeType: String
)

data class ParsedChatImageContent(
    val cleanText: String,
    val imageSource: String?,
    val format: SupportedImageFormat? = null
)

data class MaterializedImage(
    val uriString: String,
    val format: SupportedImageFormat,
    val width: Int,
    val height: Int
)

/**
 * Processes AI image outputs (HTTPS URLs, Base64 strings, data URIs, and local PNG/JPEG/WebP files)
 * and strips raw image Markdown/URLs/Base64 payloads so chat bubbles render actual images cleanly.
 */
object CelestraImageOutputProcessor {

    const val STATE_NONE = "NONE"
    const val STATE_PREPARING = "PREPARING"
    const val STATE_GENERATING = "GENERATING"
    const val STATE_SUCCESS = "SUCCESS"
    const val STATE_FAILED = "FAILED"

    private val BLOCKED_STOCK_HOSTS = setOf(
        "unsplash.com",
        "images.unsplash.com",
        "source.unsplash.com",
        "plus.unsplash.com",
        "pexels.com",
        "images.pexels.com",
        "pixabay.com",
        "shutterstock.com",
        "gettyimages.com",
        "istockphoto.com",
        "pollinations.ai",
        "image.pollinations.ai",
        "gen.pollinations.ai"
    )

    private val MARKDOWN_IMAGE_REGEX = Regex(
        """!\[([^]]*)]\(([^)\s]+(?:\s+"[^"]*")?)\)""",
        RegexOption.IGNORE_CASE
    )

    private val DATA_URI_IMAGE_REGEX = Regex(
        """data:image/(png|jpeg|jpg|webp);base64,([A-Za-z0-9+/=\s_-]+)""",
        RegexOption.IGNORE_CASE
    )

    private val RAW_BASE64_IMAGE_REGEX = Regex(
        """(?<![A-Za-z0-9+/=])(?:iVBORw0KGgo|/9j/|UklGR)[A-Za-z0-9+/=\r\n]{64,}"""
    )

    private val HTTPS_IMAGE_URL_REGEX = Regex(
        """https://[^\s<>"')]+?\.(?:png|jpe?g|webp)(?:\?[^\s<>"')]*)?""",
        RegexOption.IGNORE_CASE
    )

    private val FILE_IMAGE_URI_REGEX = Regex(
        """(?:file|content)://[^\s<>"')]+?\.(?:png|jpe?g|webp)(?:\?[^\s<>"')]*)?""",
        RegexOption.IGNORE_CASE
    )

    fun detectImageFormatFromBytes(bytes: ByteArray): SupportedImageFormat? {
        if (bytes.size < 12) return null
        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if (bytes[0] == 0x89.toByte() &&
            bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() &&
            bytes[3] == 0x47.toByte()
        ) {
            return SupportedImageFormat.PNG
        }
        // JPEG: FF D8 FF
        if (bytes[0] == 0xFF.toByte() &&
            bytes[1] == 0xD8.toByte() &&
            bytes[2] == 0xFF.toByte()
        ) {
            return SupportedImageFormat.JPEG
        }
        // WEBP: RIFF....WEBP
        if (bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() &&
            bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() &&
            bytes[11] == 'P'.code.toByte()
        ) {
            return SupportedImageFormat.WEBP
        }
        return null
    }

    fun formatFromMimeType(mimeType: String?): SupportedImageFormat? {
        return when (mimeType?.trim()?.lowercase(Locale.US)?.substringBefore(';')) {
            "image/png" -> SupportedImageFormat.PNG
            "image/jpeg", "image/jpg" -> SupportedImageFormat.JPEG
            "image/webp" -> SupportedImageFormat.WEBP
            else -> null
        }
    }

    fun isValidHttpsImageUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true)) return false
        val afterScheme = trimmed.substringAfter("://")
        val host = afterScheme.substringBefore('/').substringBefore('?').substringBefore(':').lowercase(Locale.US)
        if (host.isBlank() || !host.contains('.') || host.contains("example.") || host == "localhost") {
            return false
        }
        if (BLOCKED_STOCK_HOSTS.any { blocked -> host == blocked || host.endsWith(".$blocked") }) {
            return false
        }
        return true
    }

    fun decodeBase64Image(rawOrDataUri: String): DecodedImagePayload? {
        val trimmed = rawOrDataUri.trim()
        if (trimmed.isBlank()) return null

        var declaredMime: String? = null
        val base64Body = if (trimmed.startsWith("data:image/", ignoreCase = true)) {
            val match = DATA_URI_IMAGE_REGEX.find(trimmed) ?: return null
            val subtype = match.groupValues[1].lowercase(Locale.US)
            declaredMime = if (subtype == "jpg") "image/jpeg" else "image/$subtype"
            match.groupValues[2]
        } else {
            trimmed
        }.replace("\\s+".toRegex(), "")

        if (base64Body.length < 16) return null

        val bytes = try {
            val normalized = base64Body.replace('-', '+').replace('_', '/')
            val padded = when (normalized.length % 4) {
                2 -> "$normalized=="
                3 -> "$normalized="
                else -> normalized
            }
            java.util.Base64.getDecoder().decode(padded)
        } catch (_: Exception) {
            try {
                Base64.decode(base64Body, Base64.DEFAULT)
            } catch (_: Exception) {
                return null
            }
        }
        if (bytes.isEmpty()) return null

        val detectedFormat = detectImageFormatFromBytes(bytes) ?: formatFromMimeType(declaredMime) ?: return null
        return DecodedImagePayload(
            bytes = bytes,
            format = detectedFormat,
            mimeType = detectedFormat.mimeType
        )
    }

    fun parseAssistantImagePayload(rawText: String): ParsedChatImageContent {
        if (rawText.isBlank()) return ParsedChatImageContent(cleanText = "", imageSource = null)

        var extractedSource: String? = null
        var detectedFormat: SupportedImageFormat? = null
        var working = rawText

        // 1. Markdown image syntax ![alt](src)
        for (match in MARKDOWN_IMAGE_REGEX.findAll(rawText)) {
            val rawTarget = match.groupValues[2].trim().substringBefore(" \"").trim()
            when {
                rawTarget.startsWith("data:image/", ignoreCase = true) -> {
                    val decoded = decodeBase64Image(rawTarget)
                    if (decoded != null && extractedSource == null) {
                        extractedSource = rawTarget
                        detectedFormat = decoded.format
                    }
                }
                isValidHttpsImageUrl(rawTarget) || rawTarget.startsWith("file://") || rawTarget.startsWith("content://") -> {
                    if (extractedSource == null) {
                        extractedSource = rawTarget
                    }
                }
            }
        }
        working = MARKDOWN_IMAGE_REGEX.replace(working, "")

        // 2. Embedded data:image/(png|jpeg|webp);base64,...
        val dataMatch = DATA_URI_IMAGE_REGEX.find(working)
        if (dataMatch != null) {
            val fullDataUri = dataMatch.value.replace("\\s+".toRegex(), "")
            val decoded = decodeBase64Image(fullDataUri)
            if (decoded != null && extractedSource == null) {
                extractedSource = fullDataUri
                detectedFormat = decoded.format
            }
            working = DATA_URI_IMAGE_REGEX.replace(working, "")
        }

        // 3. Raw standalone Base64 image blobs (PNG/JPEG/WebP signatures)
        val rawB64Match = RAW_BASE64_IMAGE_REGEX.find(working)
        if (rawB64Match != null) {
            val decoded = decodeBase64Image(rawB64Match.value)
            if (decoded != null && extractedSource == null) {
                extractedSource = "data:${decoded.mimeType};base64," + rawB64Match.value.replace("\\s+".toRegex(), "")
                detectedFormat = decoded.format
            }
            working = RAW_BASE64_IMAGE_REGEX.replace(working, "")
        }

        // 4. Raw HTTPS image URLs (.png/.jpg/.jpeg/.webp)
        val httpsMatch = HTTPS_IMAGE_URL_REGEX.find(working)
        if (httpsMatch != null) {
            val candidateUrl = httpsMatch.value.trimEnd('.', ',', ';', ')')
            if (isValidHttpsImageUrl(candidateUrl) && extractedSource == null) {
                extractedSource = candidateUrl
            }
            working = HTTPS_IMAGE_URL_REGEX.replace(working, "")
        }

        // 5. Raw file:// or content:// image paths
        val fileMatch = FILE_IMAGE_URI_REGEX.find(working)
        if (fileMatch != null) {
            val candidateFile = fileMatch.value.trimEnd('.', ',', ';', ')')
            if (extractedSource == null) {
                extractedSource = candidateFile
            }
            working = FILE_IMAGE_URI_REGEX.replace(working, "")
        }

        val cleanedText = working
            .replace(Regex("""(?im)^\s*(?:image\s*(?:url|link)?\s*:|download\s*(?:url|link)?\s*:)\s*$"""), "")
            .replace(Regex("""\n{3,}"""), "\n\n")
            .trim()

        return ParsedChatImageContent(
            cleanText = cleanedText,
            imageSource = extractedSource,
            format = detectedFormat
        )
    }

    /**
     * Defense-in-depth UI sanitizer ensuring chat bubbles NEVER render raw image Markdown,
     * Base64 strings, or raw image URLs as plain text.
     */
    fun stripRawImageSyntaxForDisplay(rawText: String): String {
        if (rawText.isBlank()) return ""
        return parseAssistantImagePayload(rawText).cleanText
    }

    /**
     * Converts raw image output (Base64, data URI, HTTPS URL, or local file URI) into a verified
     * displayable source URI, saving decoded Base64 images to the app cache directory.
     */
    fun materializeImageOutputToUri(
        context: Context,
        rawOutput: String,
        preferredMimeType: String? = null
    ): MaterializedImage? {
        val trimmed = rawOutput.trim()
        if (trimmed.isBlank()) return null

        // Case 1: Base64 / data URI (PNG, JPEG, WebP)
        val decoded = decodeBase64Image(trimmed)
        if (decoded != null) {
            val bmp = BitmapFactory.decodeByteArray(decoded.bytes, 0, decoded.bytes.size)
                ?: return null
            if (bmp.width < 16 || bmp.height < 16) return null
            val cacheDir = File(context.cacheDir, "generated_media").apply { mkdirs() }
            val outFile = File(cacheDir, "gen_${System.currentTimeMillis()}.${decoded.format.extension}")
            return try {
                FileOutputStream(outFile).use { it.write(decoded.bytes) }
                if (!outFile.exists() || outFile.length() < 64L) {
                    outFile.delete()
                    null
                } else {
                    MaterializedImage(
                        uriString = Uri.fromFile(outFile).toString(),
                        format = decoded.format,
                        width = bmp.width,
                        height = bmp.height
                    )
                }
            } catch (_: Exception) {
                outFile.delete()
                null
            }
        }

        // Case 2: Valid HTTPS URL
        if (isValidHttpsImageUrl(trimmed)) {
            val extFormat = when {
                trimmed.contains(".png", ignoreCase = true) -> SupportedImageFormat.PNG
                trimmed.contains(".webp", ignoreCase = true) -> SupportedImageFormat.WEBP
                else -> formatFromMimeType(preferredMimeType) ?: SupportedImageFormat.JPEG
            }
            return MaterializedImage(
                uriString = trimmed,
                format = extFormat,
                width = 1024,
                height = 1024
            )
        }

        // Case 3: Local file:// URI or filesystem path
        if (trimmed.startsWith("file://") || trimmed.startsWith("/")) {
            val path = if (trimmed.startsWith("file://")) Uri.parse(trimmed).path else trimmed
            if (path.isNullOrBlank()) return null
            val file = File(path)
            if (!file.exists() || file.length() < 64L) return null
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, opts)
            if (opts.outWidth < 16 || opts.outHeight < 16) return null
            val fmt = when (file.extension.lowercase(Locale.US)) {
                "png" -> SupportedImageFormat.PNG
                "webp" -> SupportedImageFormat.WEBP
                else -> SupportedImageFormat.JPEG
            }
            return MaterializedImage(
                uriString = Uri.fromFile(file).toString(),
                format = fmt,
                width = opts.outWidth,
                height = opts.outHeight
            )
        }

        return null
    }

    fun saveBitmapToCache(
        context: Context,
        bitmap: Bitmap,
        format: SupportedImageFormat = SupportedImageFormat.PNG,
        prefix: String = "celestra_img"
    ): MaterializedImage? {
        if (bitmap.isRecycled || bitmap.width < 16 || bitmap.height < 16) return null
        val cacheDir = File(context.cacheDir, "generated_media").apply { mkdirs() }
        val file = File(cacheDir, "${prefix}_${System.currentTimeMillis()}.${format.extension}")
        val compressFormat = when (format) {
            SupportedImageFormat.PNG -> Bitmap.CompressFormat.PNG
            SupportedImageFormat.JPEG -> Bitmap.CompressFormat.JPEG
            SupportedImageFormat.WEBP -> if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
        }
        return try {
            FileOutputStream(file).use { out ->
                bitmap.compress(compressFormat, 94, out)
            }
            if (!file.exists() || file.length() < 64L) {
                file.delete()
                null
            } else {
                MaterializedImage(
                    uriString = Uri.fromFile(file).toString(),
                    format = format,
                    width = bitmap.width,
                    height = bitmap.height
                )
            }
        } catch (_: Exception) {
            file.delete()
            null
        }
    }
}
