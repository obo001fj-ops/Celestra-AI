package com.example.util

import com.example.domain.AstrelSavedCode
import com.example.domain.CyberBubbleKind
import com.example.domain.CyberChatBubble
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.util.Locale

data class PersistedCyberBubbleRecord(
    val id: String = "",
    val kind: String = CyberBubbleKind.BOT_TEXT.name,
    val title: String = "",
    val text: String = "",
    val hint: String = "",
    val codeSnippet: String = ""
)

object AstrelPersistenceHelper {

    const val DEFAULT_CREATOR_KEY = "creator"
    const val DEFAULT_CREATOR_VALUE = "Fejiro"
    const val MAX_PERSISTED_BUBBLES = 500

    private val moshi: Moshi by lazy {
        Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    }

    private val mapAdapter by lazy {
        val type = Types.newParameterizedType(Map::class.java, String::class.java, String::class.java)
        moshi.adapter<Map<String, String>>(type)
    }

    private val bubbleListAdapter by lazy {
        val type = Types.newParameterizedType(List::class.java, PersistedCyberBubbleRecord::class.java)
        moshi.adapter<List<PersistedCyberBubbleRecord>>(type)
    }

    private val codeListAdapter by lazy {
        val type = Types.newParameterizedType(List::class.java, AstrelSavedCode::class.java)
        moshi.adapter<List<AstrelSavedCode>>(type)
    }

    fun ensureBaseMemories(map: Map<String, String>): LinkedHashMap<String, String> {
        val out = LinkedHashMap<String, String>()
        out[DEFAULT_CREATOR_KEY] = DEFAULT_CREATOR_VALUE
        map.forEach { (k, v) ->
            val key = k.trim()
            val valStr = v.trim()
            if (key.isNotBlank() && valStr.isNotBlank()) {
                if (key.equals(DEFAULT_CREATOR_KEY, ignoreCase = true)) {
                    out[DEFAULT_CREATOR_KEY] = DEFAULT_CREATOR_VALUE
                } else {
                    out[key] = valStr
                }
            }
        }
        return out
    }

    fun encodeMemoryMap(map: Map<String, String>): String {
        return mapAdapter.toJson(ensureBaseMemories(map))
    }

    fun decodeMemoryMap(json: String?): LinkedHashMap<String, String> {
        if (json.isNullOrBlank()) return ensureBaseMemories(emptyMap())
        return try {
            val loaded = mapAdapter.fromJson(json).orEmpty()
            ensureBaseMemories(loaded)
        } catch (_: Exception) {
            ensureBaseMemories(emptyMap())
        }
    }

    fun encodeChatBubbles(bubbles: List<CyberChatBubble>): String {
        val records = bubbles.takeLast(MAX_PERSISTED_BUBBLES).map { b ->
            val persistedText = if (b.scanResult != null && b.kind == CyberBubbleKind.BOT_SCORE_CARD) {
                "${b.text}\nScore: ${b.scanResult.postureScore}/100 (${b.scanResult.gradeInfo.grade} - ${b.scanResult.gradeInfo.label})"
            } else {
                b.text
            }
            PersistedCyberBubbleRecord(
                id = b.id,
                kind = b.kind.name,
                title = b.title,
                text = persistedText,
                hint = b.hint,
                codeSnippet = b.codeSnippet
            )
        }
        return bubbleListAdapter.toJson(records)
    }

    fun decodeChatBubbles(json: String?): List<CyberChatBubble> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val records = bubbleListAdapter.fromJson(json).orEmpty()
            records.mapNotNull { r ->
                val parsedKind = try {
                    CyberBubbleKind.valueOf(r.kind)
                } catch (_: Exception) {
                    CyberBubbleKind.BOT_TEXT
                }
                val safeKind = when (parsedKind) {
                    CyberBubbleKind.USER -> CyberBubbleKind.USER
                    CyberBubbleKind.BOT_TEXT,
                    CyberBubbleKind.BOT_SCORE_CARD,
                    CyberBubbleKind.BOT_SHORT_TABLE -> CyberBubbleKind.BOT_TEXT
                }
                if (r.title.isBlank() && r.text.isBlank()) return@mapNotNull null
                CyberChatBubble(
                    id = r.id.ifBlank { java.util.UUID.randomUUID().toString() },
                    kind = safeKind,
                    title = r.title,
                    text = r.text,
                    hint = r.hint,
                    codeSnippet = r.codeSnippet
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun encodeSavedCodes(codes: List<AstrelSavedCode>): String {
        return codeListAdapter.toJson(codes.take(100))
    }

    fun decodeSavedCodes(json: String?): List<AstrelSavedCode> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            codeListAdapter.fromJson(json).orEmpty().filter { it.code.isNotBlank() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun extractAutoLearnFacts(
        rawQuery: String,
        isCreatorMode: Boolean = false
    ): Map<String, String> {
        val trimmed = rawQuery.trim()
        if (trimmed.isBlank()) return emptyMap()
        val low = trimmed.lowercase(Locale.US)
        val extracted = LinkedHashMap<String, String>()

        if (low.contains("my name is ")) {
            val idx = low.indexOf("my name is ")
            val tail = trimmed.substring(idx + "my name is ".length).trim()
            val value = tail
                .split(Regex("""\s+(?:and|but)\s+|[.,!?;]""", RegexOption.IGNORE_CASE))
                .firstOrNull()
                ?.trim()
                .orEmpty()
            if (value.isNotBlank() && (isCreatorMode || !value.equals("fejiro", ignoreCase = true))) {
                extracted["User Name"] = value
            }
        }
        if (low.contains("remember ")) {
            val idx = low.indexOf("remember ")
            val note = trimmed.substring(idx + "remember ".length).trim()
            if (note.isNotBlank()) {
                extracted["Last Remember"] = note.take(140)
            }
        }
        if (low.contains("my project")) {
            extracted["Project"] = trimmed.take(140)
        }
        if (low.contains("i like ")) {
            val idx = low.indexOf("i like ")
            val liked = trimmed.substring(idx + "i like ".length).trim().trimEnd('.', '!', '?')
            if (liked.isNotBlank()) {
                extracted["Likes"] = liked.take(120)
            }
        }
        return extracted
    }

    fun buildWelcomeBubble(
        userName: String,
        isCreatorMode: Boolean,
        memoryCount: Int,
        restoredChatCount: Int
    ): CyberChatBubble {
        val greetName = if (isCreatorMode) "Boss" else userName.trim().ifBlank { "Friend" }
        return if (restoredChatCount == 0) {
            CyberChatBubble(
                kind = CyberBubbleKind.BOT_TEXT,
                title = "Hi $greetName 👋",
                text = "Welcome to CELESTRA v11 UNLIMITED.\n\n1. Big Memory — Search & remember across restarts.\n2. Run Code & Big Hand — Execute HTML/CSS/JS safely & open device tools.\n3. Vision — Analyze any photo or live camera scene.\n4. Sharp Brain & Cyber Scan — Smart reasoning, coding help & security audits.\n5. Make — Live 3D wireframes, images, and sound waves.\n\nType anything below. I will answer and remember.",
                hint = "Switch tabs above or ask a question below 👇"
            )
        } else {
            CyberChatBubble(
                kind = CyberBubbleKind.BOT_TEXT,
                title = "Welcome back, $greetName ❤️",
                text = "I remember $memoryCount item(s) and $restoredChatCount previous chat message(s).\n\nAsk Sharp Brain anything below or open any v11 tool tab above.",
                hint = "Your memory & chat history are preserved."
            )
        }
    }
}
