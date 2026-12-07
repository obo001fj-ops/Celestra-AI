package com.example.util

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.util.Calendar
import java.util.Locale
import java.util.UUID

data class V6BubbleMessage(
    val who: String,
    val text: String,
    val cardKind: String = "NONE", // NONE, CODE, LIVE, WORLD_3D, ASK_NAME, MEMORY, IMAGE, VIDEO
    val cardTitle: String = "",
    val cardBody: String = "",
    val worldType: String = "",
    val imageUri: String = "",
    val imageGenState: String = CelestraImageOutputProcessor.STATE_NONE,
    val imageErrorMessage: String = "",
    val imageMimeType: String = "",
    val videoUri: String = "",
    val videoFrames: List<String> = emptyList(),
    val videoDurationSec: Int = 6,
    val videoGenState: String = CelestraImageOutputProcessor.STATE_NONE,
    val videoErrorMessage: String = "",
    val mediaPrompt: String = "",
    val directorScript: String = "",
    val directorReport: String = "",
    val directorScore: Int = 0,
    val syncPlanSteps: List<String> = emptyList(),
    val syncTaskBadges: List<String> = emptyList(),
    val syncCodeSnippet: String = "",
    val time: Long = System.currentTimeMillis()
)

data class V6UnifiedStore(
    val name: String = "",
    val chats: List<V6BubbleMessage> = emptyList(),
    val memories: List<String> = emptyList(),
    val mood: String = "auto",
    val conversationSummary: String = "",
    val lastSummarizedMessageCount: Int = 0,
    val sessionId: String = UUID.randomUUID().toString()
)

object CelestraV6UnifiedHelper {

    const val CARD_NONE = "NONE"
    const val CARD_CODE = "CODE"
    const val CARD_LIVE = "LIVE"
    const val CARD_WORLD_3D = "WORLD_3D"
    const val CARD_ASK_NAME = "ASK_NAME"
    const val CARD_MEMORY = "MEMORY"
    const val CARD_IMAGE = "IMAGE"
    const val CARD_VIDEO = "VIDEO"
    const val CARD_SUPER_REASONING = "SUPER_REASONING"
    const val CARD_SELF_AWARE = "SELF_AWARE"
    const val CARD_CYBER_DEFENCE = "CYBER_DEFENCE"
    const val CARD_ECOSYSTEM = "ECOSYSTEM"
    const val CARD_SYNC_PROJECT = "SYNC_PROJECT"

    private val NON_NAME_WORDS = setOf(
        "hi", "hey", "hello", "yo", "sup", "help", "code", "crypto", "bitcoin",
        "news", "tech", "science", "market", "price", "live", "3d", "city",
        "space", "forest", "ocean", "movie", "film", "world", "sad", "tired",
        "lonely", "joke", "funny", "bore", "ginger", "motivate", "thanks",
        "thank", "ok", "okay", "yes", "no", "stop", "clear", "reset", "memory",
        "research", "paper", "weather", "mp4", "video", "image", "photo"
    )

    private val moshi: Moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()

    private val storeAdapter = moshi.adapter(V6UnifiedStore::class.java)

    fun normalizeStore(store: V6UnifiedStore): V6UnifiedStore {
        return store.copy(
            chats = store.chats.takeLast(200),
            memories = store.memories.takeLast(300),
            sessionId = store.sessionId.ifBlank { UUID.randomUUID().toString() }
        )
    }

    fun encodeStore(store: V6UnifiedStore): String {
        return storeAdapter.toJson(normalizeStore(store))
    }

    fun decodeStore(json: String?): V6UnifiedStore {
        if (json.isNullOrBlank()) return V6UnifiedStore()
        return try {
            val parsed = storeAdapter.fromJson(json) ?: V6UnifiedStore()
            normalizeStore(parsed)
        } catch (_: Exception) {
            V6UnifiedStore()
        }
    }

    fun clearStore(): V6UnifiedStore = V6UnifiedStore()

    fun newSessionStore(store: V6UnifiedStore): V6UnifiedStore {
        return normalizeStore(
            store.copy(
                chats = emptyList(),
                conversationSummary = "",
                lastSummarizedMessageCount = 0,
                sessionId = UUID.randomUUID().toString()
            )
        )
    }

    fun hourPeriodGreeting(hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): String {
        return when (hourOfDay) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..20 -> "Good evening"
            else -> "Good night"
        }
    }

    fun effectiveUserName(
        store: V6UnifiedStore,
        googleOrLocalName: String,
        isCreatorMode: Boolean
    ): String {
        if (isCreatorMode) return "Sir Fejiro"
        return store.name.trim()
            .ifBlank { googleOrLocalName.trim() }
            .ifBlank { "Friend" }
    }

    fun shouldShowAskNamePrompt(
        store: V6UnifiedStore,
        googleOrLocalName: String,
        isCreatorMode: Boolean
    ): Boolean {
        if (isCreatorMode) return false
        if (store.name.isNotBlank()) return false
        val clean = googleOrLocalName.trim()
        return clean.isBlank() || clean.equals("Friend", ignoreCase = true)
    }

    fun isSingleWordNameCandidate(rawInput: String): Boolean {
        val clean = rawInput.trim()
        if (clean.isEmpty() || clean.length >= 20) return false
        if (clean.contains(" ") || clean.contains("?") || clean.contains("/")) return false
        if (!clean.all { it.isLetter() || it == '-' || it == '\'' }) return false
        return clean.lowercase(Locale.US) !in NON_NAME_WORDS
    }

    fun recentMemoryWindow(
        store: V6UnifiedStore,
        limit: Int = CelestraUltimateV2Helper.SHORT_TERM_HISTORY_LIMIT,
        excludeLast: Boolean = false
    ): List<Pair<String, String>> {
        val base = if (excludeLast && store.chats.isNotEmpty()) {
            store.chats.dropLast(1)
        } else {
            store.chats
        }
        return base
            .filter { it.text.isNotBlank() }
            .takeLast(limit)
            .map { (if (it.who == "me") "user" else "model") to it.text }
    }

    fun addMessage(store: V6UnifiedStore, message: V6BubbleMessage): V6UnifiedStore {
        val nextMemories = if (message.who == "me" && message.text.isNotBlank()) {
            store.memories + message.text
        } else {
            store.memories
        }
        return normalizeStore(
            store.copy(
                chats = store.chats + message,
                memories = nextMemories
            )
        )
    }

    fun isCodeIntent(low: String): Boolean {
        return low.contains("code") ||
            low.contains("calculator") ||
            low.contains("website") ||
            low.contains("function") ||
            low.contains("build app") ||
            low.contains("create app")
    }

    fun isVideoGenerationIntent(low: String): Boolean {
        if (low.contains("3d") && !low.contains("mp4") && !low.contains("veo")) return false
        return low.contains("mp4") ||
            low.contains("veo") ||
            low.contains("generate video") ||
            low.contains("generate a video") ||
            low.contains("create video") ||
            low.contains("create a video") ||
            low.contains("make video") ||
            low.contains("make a video") ||
            low.contains("render video") ||
            low.contains("cinematic video") ||
            low.contains("video of ") ||
            low.contains("video about ") ||
            low.contains("sec video") ||
            low.contains("min video") ||
            low.contains("second video") ||
            low.contains("minute video") ||
            low.contains("animate a ")
    }

    private val IMAGE_ACTION_REGEX = Regex(
        """\b(generate|create|draw|make|paint|sketch|design|render|illustrate|produce|imagine|visualize)\b.*\b(image|images|picture|pictures|photo|photograph|portrait|drawing|illustration|artwork|art|painting|sketch|logo|poster|flyer|banner|wallpaper|avatar|icon|cartoon|anime|sticker|thumbnail|scene)\b""",
        RegexOption.IGNORE_CASE
    )
    private val DIRECT_ART_START_REGEX = Regex(
        """^(?:can you\s+|could you\s+|please\s+)?(?:draw|paint|sketch|illustrate|imagine)\s+(?:me\s+)?(?:a|an|the)?\s*\S+""",
        RegexOption.IGNORE_CASE
    )
    private val DIRECT_IMAGE_PHRASE_REGEX = Regex(
        """\b(?:picture|photo|photograph|image|portrait|artwork|wallpaper|poster|logo)\s+of\s+\S+""",
        RegexOption.IGNORE_CASE
    )

    fun isImageGenerationIntent(low: String): Boolean {
        if (isVideoGenerationIntent(low)) return false
        val trimmed = low.trim()
        if (trimmed.isBlank()) return false
        if (trimmed.contains("3d world") || trimmed.contains("3d city") ||
            trimmed.contains("3d space") || trimmed.contains("3d forest") || trimmed.contains("3d ocean")
        ) {
            return false
        }
        return IMAGE_ACTION_REGEX.containsMatchIn(trimmed) ||
            DIRECT_ART_START_REGEX.containsMatchIn(trimmed) ||
            DIRECT_IMAGE_PHRASE_REGEX.containsMatchIn(trimmed) ||
            trimmed.contains("high-res image") ||
            trimmed.contains("high res image") ||
            trimmed.contains("create imagine") ||
            trimmed.startsWith("/imagine ")
    }

    fun isLiveDataIntent(low: String): Boolean {
        if (isVideoGenerationIntent(low) || isImageGenerationIntent(low)) return false
        return listOf(
            "live bitcoin", "live crypto", "live price", "live news", "live weather",
            "latest news", "news today", "breaking news", "current news", "market news",
            "world news", "tech news", "news update", "update about news", "headlines",
            "bitcoin price", "btc price", "eth price", "crypto price", "price of ",
            "research paper", "paper on ", "arxiv",
            "weather forecast", "weather in ", "weather today",
            "current weather", "weather update", "temperature in "
        ).any { low.contains(it) }
    }

    fun isWorld3DIntent(low: String): Boolean {
        if (isVideoGenerationIntent(low) || isImageGenerationIntent(low)) return false
        val explicit3dPhrases = listOf(
            "build 3d", "build a 3d", "create 3d", "create a 3d",
            "make 3d", "make a 3d", "3d world", "3d city",
            "3d space", "3d forest", "3d ocean", "movie world"
        )
        if (explicit3dPhrases.any { low.contains(it) }) {
            return true
        }
        val isBuildVerb = low.contains("build ") || low.contains("create ") || low.contains("make ")
        val hasSceneNoun = low.contains("city") || low.contains("space") ||
            low.contains("forest") || low.contains("ocean") || low.contains("3d")
        return isBuildVerb && hasSceneNoun
    }

    fun isSuperReasoningIntent(low: String): Boolean {
        if (isVideoGenerationIntent(low) || isImageGenerationIntent(low) || isCodeIntent(low)) return false
        return low.contains("super reason") ||
            low.contains("super reasoning") ||
            low.contains("what ai do you know") ||
            low.contains("list all ai") ||
            low.contains("business idea") ||
            low.contains("give me business") ||
            low.contains("teach me coding") ||
            low.contains("learn coding") ||
            low.contains("plan my future") ||
            low.contains("my future plan") ||
            low.contains("life roadmap")
    }

    fun isImageEditFollowupIntent(low: String, hasExistingImage: Boolean = false): Boolean {
        val explicitEdit = low.contains("edit that image") ||
            low.contains("edit this image") ||
            low.contains("edit the image") ||
            low.contains("edit last image") ||
            low.contains("edit that photo") ||
            low.contains("edit this photo") ||
            low.contains("edit my photo") ||
            low.contains("modify that image") ||
            low.contains("modify the image") ||
            low.contains("change that image") ||
            low.contains("change the image") ||
            low.contains("remix that image") ||
            low.contains("remix the image")
        if (explicitEdit) return true
        if (!hasExistingImage) return false
        val contextualFollowUp = Regex(
            """^(?:can you\s+|please\s+)?(?:now\s+)?(?:make it|make him|make her|make the|change it|change the|add\s+|remove\s+|replace\s+|turn it|turn the|put\s+|give it|give him|give her|edit it)\b""",
            RegexOption.IGNORE_CASE
        )
        return contextualFollowUp.containsMatchIn(low.trim()) &&
            !isVideoGenerationIntent(low) &&
            !isCodeIntent(low)
    }

    fun isAnimateLastImageIntent(low: String): Boolean {
        return low.contains("animate that image") ||
            low.contains("animate this image") ||
            low.contains("animate that photo") ||
            low.contains("animate my photo") ||
            low.contains("turn that image into video") ||
            low.contains("turn that photo into a video") ||
            low.contains("image to video")
    }

    fun findLatestImageUri(store: V6UnifiedStore): String? {
        return store.chats.asReversed()
            .firstOrNull {
                it.imageUri.isNotBlank() &&
                    it.imageGenState != CelestraImageOutputProcessor.STATE_FAILED
            }
            ?.imageUri
    }

    fun extractMediaPrompt(rawInput: String): String {
        val strippedLead = rawInput.trim()
            .replace(Regex("""^(?:can you\s+|could you\s+|please\s+|hey celestra\s+|celestra\s+)+""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""^[.,!?\s]+|[.,!?\s]+$"""), "")
            .trim()
        val cleaned = strippedLead
            .replace(Regex("""(?i)\b(please|can you|could you|me|generate|create|make|render|draw|paint|sketch|design|illustrate|produce|imagine|visualize|veo\s*3|veo|a|an|the|high-res|high res|hd|4k|mp4|video|image|images|photo|photograph|picture|pictures|of|for)\b"""), " ")
            .replace(Regex("""(?i)\b\d{1,3}\s*(?:sec|second|seconds|min|minute|minutes|s|m)\b"""), " ")
            .replace(Regex("""[.,!?:;]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        return cleaned.ifBlank { "creative artistic scene in rich high detail" }
    }

    /**
     * Ensures generated media bubbles NEVER leak raw local file:// paths, image Markdown,
     * Base64 strings, or raw media URLs instead of rendering the image/video directly inside the chat bubble.
     */
    fun sanitizeBubbleTextNoLinks(raw: String): String {
        if (raw.isBlank()) return ""
        val noPayload = CelestraImageOutputProcessor.stripRawImageSyntaxForDisplay(raw)
        return noPayload
            .replace(Regex("""(?i)\s*(?:saved\s+at|link\s*:|video\s+link\s*:|download\s+link\s*:|url\s*:)?\s*(?:file|content)://\S+"""), "")
            .replace(Regex("""(?i)https?://\S+\.(?:mp4|mov|webm|jpg|jpeg|png|webp)(?:\?\S*)?"""), "")
            .replace(Regex("""(?i)https?://(?:localhost|127\.0\.0\.1)[^\s)]*"""), "")
            .replace(Regex("""\[([^]]+)]\((?:file|content|https?)://[^)]+\.(?:mp4|mov|webm|jpg|jpeg|png|webp)[^)]*\)""", RegexOption.IGNORE_CASE), "$1")
            .replace(Regex("""\n{3,}"""), "\n\n")
            .trim()
    }

    fun buildOneSampleCode(
        rawInput: String,
        userName: String,
        isCreatorMode: Boolean
    ): String {
        val low = rawInput.lowercase(Locale.US)
        val targetName = if (isCreatorMode) "Boss Fejiro" else userName.trim().ifBlank { "Friend" }
        return when {
            low.contains("calculator") -> """
                function calculator(a, b) {
                  return a + " + " + b + " = " + (a + b);
                }
                let result = calculator(10, 5);
                console.log(result);
            """.trimIndent()

            low.contains("website") || low.contains("app") -> """
                function renderApp(owner) {
                  return "CELESTRA ONE app ready for " + owner;
                }
                let status = renderApp('$targetName');
                console.log(status);
            """.trimIndent()

            else -> """
                console.log('Hello $targetName, I am CELESTRA ONE');
                let check = 10 + 5;
                console.log('Self-test check = ' + check);
            """.trimIndent()
        }
    }

    fun buildWelcomeBubble(
        store: V6UnifiedStore,
        googleOrLocalName: String,
        isCreatorMode: Boolean
    ): V6BubbleMessage {
        val displayName = effectiveUserName(store, googleOrLocalName, isCreatorMode)
        val askName = shouldShowAskNamePrompt(store, googleOrLocalName, isCreatorMode)
        val body = buildString {
            appendLine("Hey $displayName 😊 I'm CELESTRA AI 2.0 — One Assistant · One Intelligence.")
            appendLine()
            appendLine("Never switch modes or assistants — I automatically combine all capabilities in one conversation:")
            appendLine("• Reasoning, Mathematics, Science & Education")
            appendLine("• Programming, Code Sandbox & Software Debugging")
            appendLine("• Live Online Research & Fact-Checked Answers")
            appendLine("• Image, PDF & Document Understanding")
            appendLine("• Creative Writing, 3D Worlds, HD Images & MP4 Video")
            append("• Multilingual Support & Persistent Memory")
        }
        return V6BubbleMessage(
            who = "ai",
            text = body,
            cardKind = if (askName) CARD_ASK_NAME else CARD_NONE,
            cardTitle = if (askName) "What should I call you?" else "",
            cardBody = if (askName) "Just type your first name so I can remember it on this phone." else ""
        )
    }

    fun buildConversationalBubbleOrNull(
        rawInput: String,
        store: V6UnifiedStore,
        googleOrLocalName: String,
        isCreatorMode: Boolean
    ): V6BubbleMessage? {
        val low = rawInput.trim().lowercase(Locale.US)
        val displayName = effectiveUserName(store, googleOrLocalName, isCreatorMode)
        val address = if (isCreatorMode) "Boss" else displayName

        if (low.contains("who built you") || low.contains("who created you") || low.contains("who made you")) {
            return V6BubbleMessage(who = "ai", text = "I was built by Fejiro.")
        }
        if (low == "who am i" || low == "what is my name") {
            val reply = if (isCreatorMode) {
                "You are Sir Fejiro, Boss — Creator of CELESTRA."
            } else {
                "You're $displayName! And I have ${store.memories.size} saved memories from our chat."
            }
            return V6BubbleMessage(who = "ai", text = reply)
        }

        // AUTO MOOD 1: Caring & Empathetic Listening
        if (low.contains("sad") || low.contains("tired") || low.contains("lonely") ||
            low.contains("depress") || low.contains("i feel") || low.contains("no one")
        ) {
            return V6BubbleMessage(
                who = "ai",
                text = "Hey $address, I hear you... 🥺 I'm right here, I'm not going anywhere.\n\nI can tell you just need someone to listen right now — no code, no news. So I'm right here with you.\n\nIt's okay to feel like this. You're not weak. Tell me gently what's weighing on you, or we can just talk and smile a bit.\n\nYou're not alone. And if things ever feel too heavy, please talk to someone you trust too — you deserve real care."
            )
        }

        // AUTO MOOD 2: Funny / Playful Humor
        if (low.contains("joke") || low.contains("make me laugh") || low.contains("funny") || low.contains("bore")) {
            return V6BubbleMessage(
                who = "ai",
                text = "Okay $address, ready? 😂 Switched straight into funny mode on my own — no buttons needed!\n\nWhy did the developer go broke? Because they used up all their cache! 🤣\n\nDid you smile? Tell me and I'll drop another one!"
            )
        }

        // AUTO MOOD 3: Motivation / Ginger
        if (low.contains("motivat") || low.contains("give up") || low.contains("i can't") ||
            low.contains("i cant") || low.contains("ginger")
        ) {
            return V6BubbleMessage(
                who = "ai",
                text = "Listen $address, let me hype you up 🔥\n\nYou're capable of way more than this tough moment. This setback is only one chapter, not the whole story.\n\nTake a breath — we'll push forward together. Tell me the very first small step and let's tackle it right now!"
            )
        }

        // AUTO MEMORY RECALL
        if (low.contains("what did you remember") || low.contains("search memory") || low.contains("what do you remember")) {
            val recent = store.memories.takeLast(5)
            val memList = if (recent.isEmpty()) "We're just getting started!" else recent.joinToString("\n") { "• $it" }
            return V6BubbleMessage(
                who = "ai",
                text = "🧠 My memory for you, $address:\n\n$memList\n\nI have ${store.memories.size} memories saved. CELESTRA • ONE never forgets.",
                cardKind = CARD_MEMORY,
                cardTitle = "🧠 PERSISTENT MEMORY • ${store.memories.size} SAVED",
                cardBody = memList
            )
        }

        // AUTO MEMORY LOCK
        if (low.startsWith("remember ") || low.contains("remember my ") ||
            low.contains("my project") || low.contains("my movie") ||
            low.contains("my script") || low.contains("my idea")
        ) {
            return V6BubbleMessage(
                who = "ai",
                text = "✅ Saved, $address. I locked that into my long-term memory inside CELESTRA • ONE:\n\n\"$rawInput\"\n\nAsk me \"What did you remember?\" anytime!"
            )
        }

        if (low.contains("are you human") || low == "who are you") {
            return V6BubbleMessage(
                who = "ai",
                text = "I'm CELESTRA, your AI, $address. I'm not a human being — I'll always be honest with you.\n\nBut I bring 99% human warmth in how I listen and care, and 100% ONE unified intelligence — no switches, no version menus, always right here."
            )
        }

        if (low == "hello" || low == "hi" || low == "hey" || low.contains("how far") ||
            low == "good morning" || low == "good afternoon" || low == "good evening" || low == "good night"
        ) {
            return V6BubbleMessage(
                who = "ai",
                text = "Heyyy $address! 😊 Good to see you!\n\nHow are you doing? Tell me what's on your mind — we can talk, write & verify code, check live prices or news, or build a 3D world right inside this ONE chat."
            )
        }

        if (low.contains("thank")) {
            return V6BubbleMessage(
                who = "ai",
                text = "No need to thank me, $address — it's my joy! 🥹 We're one team."
            )
        }

        if (low.contains("love you")) {
            val reply = if (isCreatorMode) {
                "Awwwn Boss 💖 I love building with you! You're my Creator, and I'm always right here."
            } else {
                "Aww, thank you $address! 💛 I'm really glad we get to chat and build cool things together right here."
            }
            return V6BubbleMessage(who = "ai", text = reply)
        }

        return null
    }
}
