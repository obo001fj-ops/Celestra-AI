package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import java.io.InputStream
import java.util.ArrayDeque
import java.util.Locale
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

enum class UltimateTaskCategory(
    val id: String,
    val label: String,
    val badgeEmoji: String
) {
    RESEARCH("research", "Research", "🔬"),
    PROGRAMMING("programming", "Programming", "💻"),
    MATHEMATICS("mathematics", "Mathematics", "📐"),
    CREATIVE("creative", "Creative", "🎨"),
    GENERAL("general", "General", "✨")
}

sealed interface ChatInputValidation {
    data class Valid(val cleaned: String) : ChatInputValidation
    data class Invalid(val reason: String) : ChatInputValidation
}

sealed interface ImageAttachmentValidation {
    data class Valid(val mimeType: String) : ImageAttachmentValidation
    data class Invalid(val reason: String) : ImageAttachmentValidation
}

data class UnifiedSystemStatus(
    val assistant: String = "CELESTRA AI",
    val version: String = "2.0",
    val status: String = "online",
    val architecture: String = "unified",
    val sessionId: String = "",
    val capabilities: List<String> = listOf(
        "reasoning",
        "research",
        "coding",
        "mathematics",
        "education",
        "image-understanding",
        "conversation-memory",
        "multilingual",
        "creative-intelligence"
    )
)

data class MediaEngineStatus(
    val engine: String = "CELESTRA MEDIA ENGINE 2.0",
    val imageGeneration: Boolean = true,
    val imageEditing: Boolean = true,
    val videoGeneration: Boolean = true,
    val imageToVideo: Boolean = true,
    val status: String = "online"
)

/**
 * Thread-safe sliding-window rate limiter to protect against accidental double-taps
 * or runaway query loops (default: 20 requests per 60 seconds).
 */
class SlidingWindowRateLimiter(
    private val maxRequests: Int = 20,
    private val windowMs: Long = 60_000L
) {
    private val timestampsByKey = mutableMapOf<String, ArrayDeque<Long>>()

    @Synchronized
    fun checkAndRecord(
        key: String = "default",
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        val queue = timestampsByKey.getOrPut(key) { ArrayDeque() }
        pruneOld(queue, nowMs)
        if (queue.size >= maxRequests) {
            return false
        }
        queue.addLast(nowMs)
        return true
    }

    @Synchronized
    fun remaining(
        key: String = "default",
        nowMs: Long = System.currentTimeMillis()
    ): Int {
        val queue = timestampsByKey[key] ?: return maxRequests
        pruneOld(queue, nowMs)
        return (maxRequests - queue.size).coerceAtLeast(0)
    }

    @Synchronized
    fun clear(key: String? = null) {
        if (key == null) {
            timestampsByKey.clear()
        } else {
            timestampsByKey.remove(key)
        }
    }

    private fun pruneOld(queue: ArrayDeque<Long>, nowMs: Long) {
        val cutoff = nowMs - windowMs
        while (queue.isNotEmpty() && queue.first <= cutoff) {
            queue.removeFirst()
        }
    }
}

object CelestraUltimateV2Helper {

    const val MAX_INPUT_CHARS = 20_000
    const val MAX_MEDIA_PROMPT_CHARS = 4_000
    const val MAX_IMAGE_BYTES = 12_000_000L
    const val SHORT_TERM_HISTORY_LIMIT = 20
    const val SUMMARY_TRIGGER_INTERVAL = 30
    const val MAX_DOCUMENT_TEXT_CHARS = 14_000

    private val IMAGE_EDIT_CAPTION_KEYWORDS = listOf(
        "edit", "change ", "make it ", "make the ", "add ", "remove ",
        "replace ", "turn into", "turn this into", "recolor", "cyberpunk",
        "anime style", "cartoon", "oil painting", "watercolor", "blur background"
    )

    private val IMAGE_ANIMATE_CAPTION_KEYWORDS = listOf(
        "animate", "make video", "create video", "generate video",
        "turn into video", "turn into a video", "bring to life", "mp4"
    )

    private val ALLOWED_IMAGE_MIME_TYPES = setOf(
        "image/jpeg",
        "image/jpg",
        "image/png",
        "image/webp"
    )

    private val AUTO_WEB_RESEARCH_TRIGGERS = listOf(
        "current ", "currently", "today", "latest ", "recent ", "recently",
        "who won", "who is the president", "who is the ceo", "who is the prime minister",
        "population of ", "exchange rate", "stock price", "release date",
        "2025", "2026", "verify ", "fact check", "real-time", "realtime"
    )

    private val RESEARCH_KEYWORDS = listOf(
        "research", "study", "analyze", "analyse", "compare",
        "explain", "source", "paper", "thesis", "investigate"
    )
    private val PROGRAMMING_KEYWORDS = listOf(
        "code", "python", "kotlin", "java", "javascript", "typescript",
        "bug", "error", "api", "html", "css", "sql", "function", "debug", "compile"
    )
    private val MATH_KEYWORDS = listOf(
        "calculate", "solve", "math", "equation", "algebra",
        "calculus", "integral", "derivative", "geometry", "trigonometry", "matrix"
    )
    private val CREATIVE_KEYWORDS = listOf(
        "write", "story", "poem", "essay", "script", "novel", "screenplay", "lyrics"
    )

    fun classifyTask(question: String): UltimateTaskCategory {
        val low = question.lowercase(Locale.US)
        if (low.isBlank()) return UltimateTaskCategory.GENERAL

        fun matchesAny(keywords: List<String>): Boolean {
            return keywords.any { kw ->
                Regex("""\b${Regex.escape(kw)}\b""").containsMatchIn(low)
            }
        }

        return when {
            matchesAny(PROGRAMMING_KEYWORDS) -> UltimateTaskCategory.PROGRAMMING
            matchesAny(MATH_KEYWORDS) -> UltimateTaskCategory.MATHEMATICS
            matchesAny(RESEARCH_KEYWORDS) -> UltimateTaskCategory.RESEARCH
            matchesAny(CREATIVE_KEYWORDS) -> UltimateTaskCategory.CREATIVE
            else -> UltimateTaskCategory.GENERAL
        }
    }

    fun validateChatInput(text: String): ChatInputValidation {
        val cleaned = text.trim()
        if (cleaned.isBlank()) {
            return ChatInputValidation.Invalid("Please enter a message.")
        }
        if (cleaned.length > MAX_INPUT_CHARS) {
            return ChatInputValidation.Invalid(
                "Message is too long (${cleaned.length} chars). Maximum supported length is $MAX_INPUT_CHARS characters."
            )
        }
        return ChatInputValidation.Valid(cleaned)
    }

    fun validateImageAttachment(
        mimeType: String?,
        byteSize: Long
    ): ImageAttachmentValidation {
        val cleanMime = mimeType?.trim()?.lowercase(Locale.US).orEmpty()
        if (cleanMime.isNotBlank() && cleanMime !in ALLOWED_IMAGE_MIME_TYPES) {
            return ImageAttachmentValidation.Invalid(
                "Unsupported image format ($cleanMime). Please use JPEG, PNG, or WebP."
            )
        }
        if (byteSize > MAX_IMAGE_BYTES) {
            return ImageAttachmentValidation.Invalid(
                "Image exceeds the allowed 12 MB limit. Please select a smaller photo."
            )
        }
        return ImageAttachmentValidation.Valid(cleanMime.ifBlank { "image/jpeg" })
    }

    fun needsAutoWebResearch(question: String): Boolean {
        val low = question.lowercase(Locale.US).trim()
        if (low.isBlank()) return false
        return AUTO_WEB_RESEARCH_TRIGGERS.any { low.contains(it) }
    }

    fun buildStatus(
        sessionId: String,
        isOffline: Boolean,
        isThinking: Boolean
    ): UnifiedSystemStatus {
        val statusLabel = when {
            isOffline -> "offline"
            isThinking -> "thinking"
            else -> "online"
        }
        return UnifiedSystemStatus(
            sessionId = sessionId,
            status = statusLabel
        )
    }

    fun validateMediaPrompt(prompt: String): ChatInputValidation {
        val cleaned = prompt.trim()
        if (cleaned.isBlank()) {
            return ChatInputValidation.Invalid("A media prompt is required.")
        }
        return ChatInputValidation.Valid(cleaned.take(MAX_MEDIA_PROMPT_CHARS))
    }

    fun isImageEditCaption(caption: String): Boolean {
        val low = caption.trim().lowercase(Locale.US)
        if (low.isBlank() || isImageAnimateCaption(low)) return false
        return IMAGE_EDIT_CAPTION_KEYWORDS.any { low.contains(it) }
    }

    fun isImageAnimateCaption(caption: String): Boolean {
        val low = caption.trim().lowercase(Locale.US)
        if (low.isBlank()) return false
        return IMAGE_ANIMATE_CAPTION_KEYWORDS.any { low.contains(it) }
    }

    fun shouldAutoSummarize(messageCount: Int, lastSummarizedCount: Int): Boolean {
        if (messageCount < SUMMARY_TRIGGER_INTERVAL) return false
        return (messageCount - lastSummarizedCount) >= SUMMARY_TRIGGER_INTERVAL
    }

    fun buildAutoSummaryPrompt(
        previousSummary: String,
        messagesToSummarize: List<Pair<String, String>>
    ): String {
        val formattedTurnLines = messagesToSummarize
            .filter { it.second.isNotBlank() }
            .takeLast(SUMMARY_TRIGGER_INTERVAL)
            .joinToString("\n") { (who, text) ->
                val speaker = if (who.equals("user", ignoreCase = true) || who == "me") "User" else "CELESTRA"
                "$speaker: ${text.take(400)}"
            }

        return buildString {
            appendLine("Summarize the key facts, user goals, preferences, and active topics from this conversation in 5 concise bullet lines.")
            if (previousSummary.isNotBlank()) {
                appendLine()
                appendLine("PREVIOUS ROLLING SUMMARY:")
                appendLine(previousSummary.take(1200))
            }
            appendLine()
            appendLine("RECENT MESSAGES:")
            appendLine(formattedTurnLines)
            appendLine()
            append("Output ONLY the updated 5 concise lines with no preamble.")
        }
    }

    /**
     * Extracts readable paragraph text from a .docx ZIP archive (`word/document.xml`)
     * without external dependencies. Safe for both Android runtime and JVM unit tests.
     */
    fun extractDocxText(inputStream: InputStream): String {
        val docXmlBytes: ByteArray = ZipInputStream(inputStream).use { zip ->
            var entry = zip.nextEntry
            var found: ByteArray? = null
            while (entry != null) {
                if (!entry.isDirectory && entry.name.equals("word/document.xml", ignoreCase = true)) {
                    found = zip.readBytes()
                    break
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
            found
        } ?: return ""

        return try {
            val factory = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = true
                runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
                runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
                runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            }
            val document = factory.newDocumentBuilder().parse(docXmlBytes.inputStream())
            val paragraphs = document.getElementsByTagNameNS("*", "p")
            val out = StringBuilder()
            for (i in 0 until paragraphs.length) {
                val pNode = paragraphs.item(i)
                val line = StringBuilder()
                collectDocxNodeText(pNode, line)
                val trimmed = line.toString().trim()
                if (trimmed.isNotEmpty()) {
                    if (out.isNotEmpty()) out.append('\n')
                    out.append(trimmed)
                }
                if (out.length >= MAX_DOCUMENT_TEXT_CHARS) break
            }
            out.toString().take(MAX_DOCUMENT_TEXT_CHARS).trim()
        } catch (_: Exception) {
            ""
        }
    }

    private fun collectDocxNodeText(node: org.w3c.dom.Node, out: StringBuilder) {
        val local = node.localName ?: node.nodeName.substringAfter(':')
        when (local) {
            "t", "delText" -> {
                val txt = node.textContent
                if (!txt.isNullOrEmpty()) out.append(txt)
                return
            }
            "tab" -> {
                out.append('\t')
                return
            }
            "br", "cr" -> {
                out.append('\n')
                return
            }
        }
        val children = node.childNodes
        for (i in 0 until children.length) {
            collectDocxNodeText(children.item(i), out)
        }
    }

    /**
     * Renders up to [maxPages] pages of a PDF URI into clean white-background bitmaps
     * using Android's native [PdfRenderer].
     */
    fun extractPdfPageBitmaps(
        context: Context,
        uri: Uri,
        maxPages: Int = 3,
        maxDimPx: Int = 1400
    ): List<Bitmap> {
        val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return emptyList()
        return pfd.use { descriptor ->
            val renderer = PdfRenderer(descriptor)
            renderer.use { pdf ->
                val count = pdf.pageCount.coerceAtMost(maxPages)
                val bitmaps = mutableListOf<Bitmap>()
                for (index in 0 until count) {
                    pdf.openPage(index).use { page ->
                        val rawW = page.width.coerceAtLeast(1)
                        val rawH = page.height.coerceAtLeast(1)
                        val scale = (maxDimPx.toFloat() / maxOf(rawW, rawH).toFloat()).coerceIn(0.25f, 2.5f)
                        val targetW = (rawW * scale).toInt().coerceAtLeast(1)
                        val targetH = (rawH * scale).toInt().coerceAtLeast(1)
                        val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                        Canvas(bmp).drawColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bitmaps.add(bmp)
                    }
                }
                bitmaps
            }
        }
    }
}
