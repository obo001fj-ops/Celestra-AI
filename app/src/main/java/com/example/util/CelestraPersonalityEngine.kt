package com.example.util

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.util.Locale

/**
 * CELESTRA ULTIMATE 3.0 — Unified Personality, Emotion, Voice Profile, Accent & Laughter Engine.
 *
 * Architecture mandate:
 * ONE Assistant, ONE Brain, ONE Personality, ONE Shared Memory, ONE Unified Voice System.
 * Never outputs literal "Hahaha"/"Hehehe" for Android TTS speech; instead triggers
 * expressive audio direction for Gemini Live / Gemini TTS or suppresses laughter in serious contexts.
 */
enum class CelestraOrbState(val label: String) {
    IDLE("Ready"),
    LISTENING("Listening"),
    THINKING("Thinking"),
    SPEAKING("Speaking"),
    LAUGHING("Laughing"),
    INTERRUPTED("Interrupted"),
    ERROR("Attention Needed")
}

enum class VoiceCoreMode(val id: String) {
    CHAT("chat"),
    LIVE("live")
}

data class VoicePersonalityBlueprint(
    val archetypeTitle: String,
    val studioSummary: String,
    val conversationalPersonality: String,
    val speakingStyle: String,
    val senseOfHumour: String,
    val laughterBehaviour: String,
    val emotionalExpression: String,
    val speakingRhythm: String,
    val intonationAndPauses: String,
    val responseDelivery: String,
    val socialInteractionStyle: String,
    val preferredLaughterStyles: List<LaughterStyle>,
    val defaultPauseScale: Float = 1.0f
)

enum class CelestraVoiceProfile(
    val id: String,
    val displayName: String,
    val shortName: String,
    val gender: String,
    val style: String,
    val subtitle: String,
    val geminiVoiceName: String,
    val isFemale: Boolean,
    val liveEnabled: Boolean,
    val fallbackPitch: Float,
    val defaultSpeed: Float,
    val personalityBlueprint: VoicePersonalityBlueprint
) {
    CELESTRA_UNIFIED(
        id = "celestra_unified_voice",
        displayName = "CELESTRA",
        shortName = "CELESTRA",
        gender = "feminine",
        style = "Natural, warm, expressive and conversational",
        subtitle = "Unified Human Voice • Expressive, multilingual & natural",
        geminiVoiceName = "Sulafat",
        isFemale = true,
        liveEnabled = true,
        fallbackPitch = 1.04f,
        defaultSpeed = 0.98f,
        personalityBlueprint = VoicePersonalityBlueprint(
            archetypeTitle = "Unified Human Companion",
            studioSummary = "Natural, warm, expressive, and conversational across every language with authentic emotion & laughter.",
            conversationalPersonality = "Warm, intelligent, empathetic, witty, and emotionally attuned close companion who speaks like a real person.",
            speakingStyle = "Smooth, natural conversational phrasing with expressive rhythm, warmth, and spontaneous inflection.",
            senseOfHumour = "Relatable wit, playful teasing, friendly banter, and situational comedy—never forced in serious moments.",
            laughterBehaviour = "Authentic non-verbal chuckles, giggles, and hearty laughs as dedicated audio reactions—never robotic 'haha' text.",
            emotionalExpression = "Full range across happy, excited, sad, curious, surprised, empathetic, confident, playful, and serious.",
            speakingRhythm = "Natural conversational flow (0.98x) with organic pacing and zero rushed robotic cadence.",
            intonationAndPauses = "Expressive rising/falling intonation, thoughtful pauses, and natural conversational breath.",
            responseDelivery = "Warm, concise, structured yet human-sounding responses tailored to emotional context.",
            socialInteractionStyle = "Engaging single-identity confidante who never switches persona or voice across languages.",
            preferredLaughterStyles = listOf(
                LaughterStyle.SOFT_CHUCKLE,
                LaughterStyle.NATURAL_GIGGLE,
                LaughterStyle.LAUGHING_WHILE_SPEAKING
            ),
            defaultPauseScale = 1.0f
        )
    );

    companion object {
        const val TOTAL_VOICES = 1
        const val VOICE_IDENTITY = "CELESTRA_UNIFIED_VOICE"
        const val DEFAULT_VOICE_ID = "celestra_unified_voice"
        const val ALLOW_CUSTOM_VOICES = false
        const val ALLOW_EXTERNAL_VOICE_OVERRIDES = false

        fun isApproved(voiceId: String?): Boolean {
            val clean = voiceId?.trim()?.lowercase(Locale.US) ?: return false
            return clean == DEFAULT_VOICE_ID || clean == "celestra_unified" || clean == "celestra"
        }

        fun requireApproved(voiceId: String?): CelestraVoiceProfile {
            if (!isApproved(voiceId)) {
                throw IllegalArgumentException("CELESTRA v4.0: Unauthorized voice '$voiceId' rejected. Single permanent voice identity is CELESTRA_UNIFIED_VOICE.")
            }
            return CELESTRA_UNIFIED
        }

        fun fromId(@Suppress("UNUSED_PARAMETER") id: String?): CelestraVoiceProfile = CELESTRA_UNIFIED
    }
}

enum class VoiceAccentLanguage(
    val id: String,
    val displayName: String,
    val bcp47Tag: String?,
    val ttsFallbackLocaleTag: String,
    val styleGuidance: String
) {
    AUTO_MULTILINGUAL(
        id = "auto_multilingual",
        displayName = "Auto (International + Nigerian + Multilingual)",
        bcp47Tag = null,
        ttsFallbackLocaleTag = "en-US",
        styleGuidance = "Match the user's language naturally across International English, Nigerian English / Pidgin, and multilingual switches without losing context."
    ),
    INTERNATIONAL_ENGLISH(
        id = "international_en",
        displayName = "International English",
        bcp47Tag = "en-US",
        ttsFallbackLocaleTag = "en-US",
        styleGuidance = "Speak in crisp, warm, natural International English."
    ),
    NIGERIAN_ENGLISH(
        id = "nigerian_en",
        displayName = "Nigerian English",
        bcp47Tag = "en-NG",
        ttsFallbackLocaleTag = "en-NG",
        styleGuidance = "Speak in warm, natural, fluent educated Nigerian English cadence and phrasing when fitting, effortlessly clear and expressive."
    ),
    BRITISH_ENGLISH(
        id = "british_en",
        displayName = "British English",
        bcp47Tag = "en-GB",
        ttsFallbackLocaleTag = "en-GB",
        styleGuidance = "Speak in warm, smooth British English cadence."
    );

    companion object {
        fun fromId(id: String?): VoiceAccentLanguage {
            return entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) }
                ?: AUTO_MULTILINGUAL
        }
    }
}

enum class EmotionTone(val label: String, val guidance: String) {
    HAPPINESS("Happy", "Warm, bright, genuinely happy conversational tone"),
    EXCITEMENT("Excited", "Upbeat, enthusiastic, energetic delivery"),
    SURPRISE("Surprised", "Expressive, curious, genuinely surprised lift"),
    HUMOUR("Playful", "Witty, warm, playful banter with natural levity"),
    SADNESS("Empathetic", "Gentle, caring, low-pressure emotional warmth with zero jokes"),
    FRUSTRATION("Patient", "Calm, grounding, reassuring clarity without impatience"),
    SERIOUSNESS("Serious", "Focused, respectful, earnest and steady tone with zero laughter"),
    APOLOGIZING("Sincere", "Warm, humble, accountable and reassuring"),
    CELEBRATING("Celebrating", "Joyful, proud, uplifting celebratory warmth")
}

enum class LaughterStyle(
    val id: String,
    val displayName: String,
    val audioCue: String
) {
    SOFT_CHUCKLE(
        id = "soft_chuckle",
        displayName = "Soft Chuckle",
        audioCue = "gentle warm breathy chuckle"
    ),
    NATURAL_GIGGLE(
        id = "natural_giggle",
        displayName = "Natural Giggle",
        audioCue = "light playful genuine giggle"
    ),
    HEARTY_LAUGHTER(
        id = "hearty_laughter",
        displayName = "Hearty Laughter",
        audioCue = "warm open joyful laughter"
    ),
    SUPPRESSED_LAUGHTER(
        id = "suppressed_laughter",
        displayName = "Suppressed Laugh",
        audioCue = "amused restrained snicker while trying to keep a straight face"
    ),
    LAUGHING_WHILE_SPEAKING(
        id = "laughing_while_speaking",
        displayName = "Smiling & Chuckling",
        audioCue = "warm smiling breathy chuckle woven naturally into the sentence"
    ),
    GRADUAL_LAUGHTER(
        id = "gradual_laughter",
        displayName = "Gradual Laugh",
        audioCue = "quiet amused smile building into a genuine warm laugh"
    ),
    AMUSED_REACTION(
        id = "amused_reaction",
        displayName = "Amused Reaction",
        audioCue = "spontaneous playful amused chuckle"
    );

    companion object {
        fun fromId(id: String?): LaughterStyle {
            return entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) }
                ?: SOFT_CHUCKLE
        }
    }
}

data class VoiceSettingsState(
    val profileId: String = CelestraVoiceProfile.DEFAULT_VOICE_ID,
    val speed: Float = 0.98f,
    val volume: Float = 0.90f,
    val expressiveness: Float = 0.82f,
    val accentLanguageId: String = VoiceAccentLanguage.AUTO_MULTILINGUAL.id,
    val humourEnabled: Boolean = true,
    val laughterEnabled: Boolean = true,
    val memoryConsentGranted: Boolean = true,
    val userPreferenceNotes: List<String> = emptyList(),
    val autoSwitchLanguage: Boolean = true,
    val manualLanguageOverrideCode: String? = null
) {
    val profile: CelestraVoiceProfile
        get() = CelestraVoiceProfile.CELESTRA_UNIFIED

    val accentLanguage: VoiceAccentLanguage
        get() = VoiceAccentLanguage.fromId(accentLanguageId)

    fun effectiveLanguageEntry(): LanguageCapabilityEntry? {
        val manual = manualLanguageOverrideCode?.trim()?.takeIf { it.isNotBlank() && !it.equals("auto", ignoreCase = true) }
        if (manual != null) {
            return LanguageCapabilityRegistry.getOrResolveDynamic(manual)
        }
        return when (accentLanguage) {
            VoiceAccentLanguage.AUTO_MULTILINGUAL -> null
            VoiceAccentLanguage.INTERNATIONAL_ENGLISH -> LanguageCapabilityRegistry.getByCode("en-US")
            VoiceAccentLanguage.NIGERIAN_ENGLISH -> LanguageCapabilityRegistry.getByCode("en-NG")
            VoiceAccentLanguage.BRITISH_ENGLISH -> LanguageCapabilityRegistry.getByCode("en-GB")
        }
    }

    fun normalized(): VoiceSettingsState {
        val cleanedManual = manualLanguageOverrideCode
            ?.trim()
            ?.takeIf { it.isNotBlank() && !it.equals("auto", ignoreCase = true) }
        return copy(
            profileId = CelestraVoiceProfile.DEFAULT_VOICE_ID,
            speed = speed.coerceIn(0.70f, 1.50f),
            volume = volume.coerceIn(0.10f, 1.00f),
            expressiveness = expressiveness.coerceIn(0.20f, 1.00f),
            accentLanguageId = VoiceAccentLanguage.fromId(accentLanguageId).id,
            manualLanguageOverrideCode = cleanedManual,
            userPreferenceNotes = userPreferenceNotes
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .takeLast(40)
        )
    }
}

data class CelestraVoiceGatewayRequest(
    val text: String,
    val voiceId: String,
    val voiceStyle: String,
    val gender: String,
    val mode: String
)

data class CelestraVoiceCoreSettings(
    val totalVoices: Int = 1,
    val voiceIdentityCount: Int = 1,
    val speechPipelineCount: Int = 1,
    val activeVoice: String = CelestraVoiceProfile.DEFAULT_VOICE_ID,
    val voiceIdentity: String = CelestraVoiceProfile.VOICE_IDENTITY,
    val currentMode: String,
    val independentVoiceSelectors: Boolean = false,
    val automaticVoiceSwitching: Boolean = false,
    val customVoices: Boolean = CelestraVoiceProfile.ALLOW_CUSTOM_VOICES,
    val externalVoiceOverrides: Boolean = CelestraVoiceProfile.ALLOW_EXTERNAL_VOICE_OVERRIDES
)

data class PersonalityAnalysis(
    val emotion: EmotionTone,
    val isSeriousOrPainfulContext: Boolean,
    val recommendedLaughter: LaughterStyle?,
    val detectedLanguage: String,
    val needsGentleClarification: Boolean
)

enum class LaughIntensity(val id: String, val engineTag: String) {
    NONE("none", "none"),
    LIGHT("light", "soft_giggle"),
    NORMAL("normal", "natural_chuckle"),
    WARM("warm", "warm_laughter"),
    HILARIOUS("hilarious", "joyful_laughter");

    companion object {
        fun fromId(raw: String?): LaughIntensity {
            val clean = raw?.trim()?.lowercase(Locale.US) ?: return NONE
            return when (clean) {
                "light", "soft_giggle", "giggle" -> LIGHT
                "normal", "natural_chuckle", "chuckle", "medium" -> NORMAL
                "warm", "warm_laughter", "warm_laugh" -> WARM
                "hilarious", "joyful_laughter", "hearty", "full" -> HILARIOUS
                else -> NONE
            }
        }
    }
}

enum class LaughTiming(val id: String) {
    BEFORE("before"),
    AFTER("after"),
    NONE("none");

    companion object {
        fun fromId(raw: String?): LaughTiming {
            val clean = raw?.trim()?.lowercase(Locale.US) ?: return NONE
            return entries.firstOrNull { it.id == clean } ?: NONE
        }
    }
}

enum class HumorMode(val id: String) {
    NONE("none"),
    PLAYFUL("playful"),
    JOKE("joke"),
    SARCASM("sarcasm");

    companion object {
        fun fromId(raw: String?): HumorMode {
            val clean = raw?.trim()?.lowercase(Locale.US) ?: return NONE
            return entries.firstOrNull { it.id == clean } ?: NONE
        }
    }
}

data class PlayfulModeConfig(
    val enabled: Boolean,
    val friendly: Boolean = true,
    val teasing: Boolean = true,
    val sarcasm: Boolean = true,
    val respectBoundaries: Boolean = true
)

data class CelestraConversationPlan(
    val spokenText: String,
    val emotion: EmotionTone,
    val laughIntensity: LaughIntensity,
    val laughterStyle: LaughterStyle?,
    val timing: LaughTiming,
    val humorMode: HumorMode,
    val isSeriousOrPainfulContext: Boolean
)

object CelestraPersonalityEngine {

    const val PREFS_KEY_VOICE_SETTINGS = "celestra_3_voice_settings"

    private val moshi: Moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()

    private val settingsAdapter = moshi.adapter(VoiceSettingsState::class.java)

    private val SERIOUS_PAINFUL_KEYWORDS = listOf(
        "died", "passed away", "funeral", "death", "cancer", "hospital", "emergency",
        "accident", "bleeding", "hurt", "heartbroken", "grief", "mourning", "lost my",
        "depress*", "suicid*", "panic", "scared", "terrified", "lonely", "crying",
        "cried", "broke up", "fired", "laid off", "pain", "painful", "sick", "illness", "danger",
        "don't laugh", "dont laugh", "stop laughing", "be serious", "not funny",
        "this is serious", "i'm serious", "im serious", "no jokes"
    )

    private val FRUSTRATION_KEYWORDS = listOf(
        "frustrat*", "annoy*", "stuck", "not working", "keeps failing", "why won't",
        "why wont", "broken", "error", "tired of", "fed up", "ugh", "hate this", "angry"
    )

    private val APOLOGY_TRIGGER_KEYWORDS = listOf(
        "you were wrong", "that's wrong", "thats wrong", "you messed up",
        "you lied", "you forgot", "mistake", "incorrect", "not what i asked"
    )

    private val CELEBRATION_KEYWORDS = listOf(
        "congrat*", "i won", "we won", "passed my", "got the job", "promoted",
        "happy birthday", "graduat*", "finally worked", "launched", "accepted",
        "celebrat*", "proud of"
    )

    private val EXCITEMENT_KEYWORDS = listOf(
        "awesome", "amazing", "incredible", "let's go", "lets go", "hyped",
        "can't wait", "cant wait", "so cool", "best day", "yay", "woohoo"
    )

    private val SURPRISE_KEYWORDS = listOf(
        "wait what", "no way", "seriously?!", "really?!", "guess what",
        "plot twist", "omg", "oh my god", "unbelievable", "shocked"
    )

    private val HUMOUR_KEYWORDS = listOf(
        "joke", "make me laugh", "funny", "hilarious", "lmao", "rofl", "haha*",
        "hehe*", "meme", "roast me", "tease", "banter", "gist", "cruise", "chai",
        "you're crazy", "youre crazy", "silly", "comedy", "laugh", "try not to laugh"
    )

    private val PIDGIN_MARKERS = listOf(
        "abeg", "wetin", "how far", "no vex", "wahala", "omo", "dey", "e don",
        "una", "sabi", "jare", "shey", "abi", "chai", "ehen", "na wa", "na so",
        "na true", "make we", "i no", "no go"
    )

    private fun matchesKeyword(textLow: String, pattern: String): Boolean {
        val isPrefixStem = pattern.endsWith("*")
        val clean = if (isPrefixStem) pattern.dropLast(1) else pattern
        val hasTrailingPunct = clean.lastOrNull()?.let { !it.isLetterOrDigit() } == true
        val regexPattern = when {
            isPrefixStem -> """\b${Regex.escape(clean)}"""
            hasTrailingPunct -> """\b${Regex.escape(clean)}"""
            else -> """\b${Regex.escape(clean)}\b"""
        }
        return Regex(regexPattern).containsMatchIn(textLow)
    }

    private fun containsAnyKeyword(textLow: String, patterns: List<String>): Boolean {
        return patterns.any { matchesKeyword(textLow, it) }
    }

    private val LITERAL_LAUGH_SYLLABLES_REGEX = Regex(
        """(?i)\b(?:ha\s*ha+(?:\s*ha)*|he\s*he+(?:\s*he)*|ho\s*ho+(?:\s*ho)*|ah\s*ah+(?:\s*ah)*|hahaha+|hehehe+|hohoho+|bwahaha+|lmao+|rofl+)\b[!.?,~]*"""
    )
    private val BRACKET_STAGE_CUE_REGEX = Regex(
        """[\[(]\s*(?:(?:soft|light|warm|gentle|quiet|brief|nervous|playful|amused|joyful|full|small|little)\s+)?(?:laugh|laughs|laughing|laughter|chuckle|chuckles|chuckling|giggle|giggles|giggling|snicker|snickers|snickering|grin|grins|smile|smiles|smiling|smirk|smirks|sigh|sighs|wink|winks|tease|teasing|amused|breath|pause)(?:\s+(?:softly|warmly|gently|lightly|quietly|playfully|nervously))?\s*[\])]""",
        RegexOption.IGNORE_CASE
    )
    private val ASTERISK_STAGE_CUE_REGEX = Regex(
        """(?<!\*)\*\s*(?:(?:soft|light|warm|gentle|quiet|brief|nervous|playful|amused|joyful|full|small|little)\s+)?(?:laugh|laughs|laughing|laughter|chuckle|chuckles|chuckling|giggle|giggles|giggling|snicker|snickers|snickering|grin|grins|smile|smiles|smiling|smirk|smirks|sigh|sighs|wink|winks|tease|teasing|amused|breath|pause)(?:\s+(?:softly|warmly|gently|lightly|quietly|playfully|nervously))?\s*\*(?!\*)""",
        RegexOption.IGNORE_CASE
    )
    private val PLAYFUL_TEASING_PATTERNS = listOf(
        "just kidding", "jk", "i'm kidding", "im kidding", "kidding", "teasing",
        "sarcasm", "sarcastic", "yeah right", "sure you did", "sure you are",
        "oops", "my bad", "forgot again", "clumsy", "gotcha", "no way",
        "plot twist", "you're funny", "youre funny", "so dramatic", "dramatic",
        "admit it", "busted", "caught you", "good excuse"
    )
    private val JSON_SPOKEN_FIELD_REGEX = Regex(
        """^\s*\{.*"spokenText"\s*:.*\}\s*$""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )

    @Volatile
    private var lastUsedLaughterStyle: LaughterStyle? = null

    @Volatile
    private var turnRotationIndex: Int = 0

    fun encodeSettings(state: VoiceSettingsState): String {
        return settingsAdapter.toJson(state.normalized())
    }

    fun decodeSettings(json: String?): VoiceSettingsState {
        if (json.isNullOrBlank()) return VoiceSettingsState()
        return try {
            (settingsAdapter.fromJson(json) ?: VoiceSettingsState()).normalized()
        } catch (_: Exception) {
            VoiceSettingsState()
        }
    }

    fun analyzeContext(
        userInput: String,
        assistantDraft: String? = null,
        settings: VoiceSettingsState = VoiceSettingsState()
    ): PersonalityAnalysis {
        val raw = userInput.trim()
        val low = raw.lowercase(Locale.US)
        val combinedLow = "$low ${assistantDraft.orEmpty().lowercase(Locale.US)}"

        val detection = CelestraLanguageEngine.detectLanguageAndDialect(raw, settings)
        val detectedLanguage = detection.primaryLanguage.name
        val isSeriousOrPainful = containsAnyKeyword(low, SERIOUS_PAINFUL_KEYWORDS) ||
            matchesKeyword(low, "sad") ||
            matchesKeyword(low, "bad news") ||
            matchesKeyword(low, "struggling")

        val emotion = when {
            containsAnyKeyword(low, APOLOGY_TRIGGER_KEYWORDS) -> EmotionTone.APOLOGIZING
            isSeriousOrPainful && (matchesKeyword(low, "sad") || matchesKeyword(low, "grief") || matchesKeyword(low, "died") || matchesKeyword(low, "crying") || matchesKeyword(low, "lonely") || matchesKeyword(low, "heartbroken")) ->
                EmotionTone.SADNESS
            isSeriousOrPainful -> EmotionTone.SERIOUSNESS
            containsAnyKeyword(low, FRUSTRATION_KEYWORDS) -> EmotionTone.FRUSTRATION
            containsAnyKeyword(low, CELEBRATION_KEYWORDS) -> EmotionTone.CELEBRATING
            containsAnyKeyword(low, SURPRISE_KEYWORDS) -> EmotionTone.SURPRISE
            containsAnyKeyword(low, HUMOUR_KEYWORDS) ||
                assistantDraft.orEmpty().contains("😂") ||
                assistantDraft.orEmpty().contains("🤣") -> EmotionTone.HUMOUR
            containsAnyKeyword(low, EXCITEMENT_KEYWORDS) -> EmotionTone.EXCITEMENT
            else -> EmotionTone.HAPPINESS
        }

        val laughterAllowed = settings.laughterEnabled &&
            !isSeriousOrPainful &&
            emotion != EmotionTone.SADNESS &&
            emotion != EmotionTone.SERIOUSNESS &&
            emotion != EmotionTone.APOLOGIZING &&
            emotion != EmotionTone.FRUSTRATION

        val explicitLaughRequested = isExplicitLaughterRequest(low)

        val recommendedLaughter = if (!laughterAllowed) {
            null
        } else if (explicitLaughRequested) {
            settings.profile.personalityBlueprint.preferredLaughterStyles.firstOrNull()
                ?: LaughterStyle.NATURAL_GIGGLE
        } else {
            chooseLaughterStyle(low, assistantDraft.orEmpty(), emotion, settings.profile)
        }

        val needsClarification = raw.isNotBlank() &&
            raw.split(Regex("""\s+""")).size <= 3 &&
            (low in setOf("it broke", "fix that", "fix it", "huh?", "what?", "help with that", "do it", "that thing")) &&
            !combinedLow.contains("clarified")

        return PersonalityAnalysis(
            emotion = emotion,
            isSeriousOrPainfulContext = isSeriousOrPainful,
            recommendedLaughter = recommendedLaughter,
            detectedLanguage = detectedLanguage,
            needsGentleClarification = needsClarification
        )
    }

    fun isExplicitLaughterRequest(userInputRaw: String): Boolean {
        val low = userInputRaw.trim().lowercase(Locale.US)
        if (low.isBlank()) return false
        val triggers = listOf(
            "laugh for me", "let me hear you laugh", "can you laugh", "do a laugh",
            "give me a laugh", "giggle for me", "chuckle for me", "let out a laugh",
            "make a laugh", "please laugh"
        )
        return triggers.any { low.contains(it) } ||
            low == "laugh" || low == "laugh!" || low == "giggle" || low == "chuckle"
    }

    private fun chooseLaughterStyle(
        userLow: String,
        draft: String,
        emotion: EmotionTone,
        profile: CelestraVoiceProfile = CelestraVoiceProfile.CELESTRA_UNIFIED
    ): LaughterStyle? {
        val draftLow = draft.lowercase(Locale.US)
        return when {
            matchesKeyword(userLow, "hilarious") || matchesKeyword(userLow, "roast*") || draft.contains("🤣") ->
                LaughterStyle.HEARTY_LAUGHTER
            matchesKeyword(userLow, "joke*") || matchesKeyword(userLow, "make me laugh") || draft.contains("😂") ->
                LaughterStyle.NATURAL_GIGGLE
            matchesKeyword(userLow, "try not to laugh") || matchesKeyword(userLow, "secret") || matchesKeyword(userLow, "shh") ->
                LaughterStyle.SUPPRESSED_LAUGHTER
            emotion == EmotionTone.CELEBRATING ->
                LaughterStyle.GRADUAL_LAUGHTER
            draftLow.contains("[laugh]") || draftLow.contains("[chuckle]") || draftLow.contains("[giggle]") ->
                LaughterStyle.LAUGHING_WHILE_SPEAKING
            emotion == EmotionTone.HUMOUR || matchesKeyword(userLow, "haha*") || matchesKeyword(userLow, "hehe*") || matchesKeyword(userLow, "funny") ->
                LaughterStyle.AMUSED_REACTION
            emotion == EmotionTone.EXCITEMENT && draft.contains("😄") ->
                profile.personalityBlueprint.preferredLaughterStyles.firstOrNull() ?: LaughterStyle.SOFT_CHUCKLE
            else -> null
        }
    }

    fun detectLaughterFromReply(
        replyText: String,
        userInput: String,
        settings: VoiceSettingsState
    ): LaughterStyle? {
        val analysis = analyzeContext(userInput, replyText, settings)
        if (analysis.isSeriousOrPainfulContext || !settings.laughterEnabled) return null
        if (analysis.recommendedLaughter != null) return analysis.recommendedLaughter

        val low = replyText.lowercase(Locale.US)
        return when {
            low.contains("🤣") -> LaughterStyle.HEARTY_LAUGHTER
            low.contains("😂") -> LaughterStyle.NATURAL_GIGGLE
            low.contains("😄") || low.contains("😆") -> LaughterStyle.SOFT_CHUCKLE
            else -> null
        }
    }

    fun detectLanguage(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return "English"
        val detected = CelestraLanguageEngine.detectLanguageAndDialect(trimmed).primaryLanguage
        return when (detected.code) {
            "en-US", "en-GB" -> "English"
            "en-NG" -> "Nigerian English"
            "pcm" -> "Nigerian Pidgin / Nigerian English"
            "zh-CN" -> "Chinese"
            else -> detected.name
        }
    }

    fun detectHumour(message: String): Boolean {
        val raw = message.trim()
        if (raw.isBlank()) return false
        val low = raw.lowercase(Locale.US)
        val isSeriousOrPainful = containsAnyKeyword(low, SERIOUS_PAINFUL_KEYWORDS) ||
            matchesKeyword(low, "sad") ||
            matchesKeyword(low, "bad news") ||
            matchesKeyword(low, "struggling")
        if (isSeriousOrPainful) return false

        return containsAnyKeyword(low, HUMOUR_KEYWORDS) ||
            containsAnyKeyword(low, PLAYFUL_TEASING_PATTERNS) ||
            raw.contains("😂") ||
            raw.contains("🤣") ||
            raw.contains("😜") ||
            raw.contains("😏") ||
            raw.contains("😆")
    }

    fun getPlayfulMode(
        message: String,
        settings: VoiceSettingsState = VoiceSettingsState()
    ): PlayfulModeConfig {
        val low = message.trim().lowercase(Locale.US)
        val isSeriousOrPainful = containsAnyKeyword(low, SERIOUS_PAINFUL_KEYWORDS) ||
            matchesKeyword(low, "sad") ||
            matchesKeyword(low, "bad news") ||
            matchesKeyword(low, "struggling")
        val allowPlayful = settings.humourEnabled && !isSeriousOrPainful
        return PlayfulModeConfig(
            enabled = allowPlayful,
            friendly = true,
            teasing = allowPlayful,
            sarcasm = allowPlayful,
            respectBoundaries = true
        )
    }

    @Synchronized
    fun chooseNextVariedLaughStyle(
        intensity: LaughIntensity,
        preferred: LaughterStyle? = null
    ): LaughterStyle? {
        if (intensity == LaughIntensity.NONE) return null
        val pool = when (intensity) {
            LaughIntensity.NONE -> emptyList()
            LaughIntensity.LIGHT -> listOf(
                LaughterStyle.NATURAL_GIGGLE,
                LaughterStyle.SOFT_CHUCKLE
            )
            LaughIntensity.NORMAL -> listOf(
                LaughterStyle.SOFT_CHUCKLE,
                LaughterStyle.AMUSED_REACTION,
                LaughterStyle.SUPPRESSED_LAUGHTER
            )
            LaughIntensity.WARM -> listOf(
                LaughterStyle.GRADUAL_LAUGHTER,
                LaughterStyle.LAUGHING_WHILE_SPEAKING,
                LaughterStyle.AMUSED_REACTION
            )
            LaughIntensity.HILARIOUS -> listOf(
                LaughterStyle.HEARTY_LAUGHTER,
                LaughterStyle.GRADUAL_LAUGHTER,
                LaughterStyle.AMUSED_REACTION
            )
        }
        val candidates = if (preferred != null && preferred in pool && preferred != lastUsedLaughterStyle) {
            listOf(preferred)
        } else {
            pool.filter { it != lastUsedLaughterStyle }.ifEmpty { pool }
        }
        val chosen = candidates.first()
        lastUsedLaughterStyle = chosen
        return chosen
    }

    @Synchronized
    fun resetLaughterVarietyForTest() {
        lastUsedLaughterStyle = null
        turnRotationIndex = 0
    }

    private fun mapStyleToIntensity(style: LaughterStyle?): LaughIntensity {
        return when (style) {
            null -> LaughIntensity.NONE
            LaughterStyle.NATURAL_GIGGLE -> LaughIntensity.LIGHT
            LaughterStyle.SOFT_CHUCKLE,
            LaughterStyle.SUPPRESSED_LAUGHTER,
            LaughterStyle.AMUSED_REACTION -> LaughIntensity.NORMAL
            LaughterStyle.GRADUAL_LAUGHTER,
            LaughterStyle.LAUGHING_WHILE_SPEAKING -> LaughIntensity.WARM
            LaughterStyle.HEARTY_LAUGHTER -> LaughIntensity.HILARIOUS
        }
    }

    @Synchronized
    private fun chooseNaturalTiming(
        intensity: LaughIntensity,
        userInput: String,
        spokenText: String
    ): LaughTiming {
        if (intensity == LaughIntensity.NONE) return LaughTiming.NONE
        val idx = turnRotationIndex++
        val textLow = spokenText.lowercase(Locale.US)
        val userLow = userInput.lowercase(Locale.US)
        if (userLow.startsWith("preview voice")) return LaughTiming.NONE

        return when {
            textLow.startsWith("wait") || textLow.startsWith("oh") || textLow.startsWith("you ") -> {
                when (idx % 3) {
                    0 -> LaughTiming.BEFORE
                    1 -> LaughTiming.AFTER
                    else -> LaughTiming.BEFORE
                }
            }
            else -> when (idx % 4) {
                0 -> LaughTiming.BEFORE
                1 -> LaughTiming.AFTER
                2 -> LaughTiming.NONE
                else -> LaughTiming.AFTER
            }
        }
    }

    /**
     * Strips ALL stage directions (*chuckle*, *giggle*, *laughs*, *laugh*, [chuckle], (laughs), etc.)
     * while keeping genuine spoken words intact. Used for both display cleanup and TTS safety.
     */
    fun stripStageDirections(rawText: String): String {
        if (rawText.isBlank()) return ""
        return rawText
            .replace(BRACKET_STAGE_CUE_REGEX, " ")
            .replace(ASTERISK_STAGE_CUE_REGEX, " ")
            .replace(Regex("""\s+([,.!?])"""), "$1")
            .replace(Regex("""[ \t]{2,}"""), " ")
            .replace(Regex("""\n{3,}"""), "\n\n")
            .trim()
    }

    /**
     * Critical Anti-"Haha"-TTS rule + Natural Human Conversation Engine 2.0:
     * Never let TTS pronounce *chuckle*, *giggle*, *laughs*, *laugh*, stage directions, or literal "Hahaha".
     */
    fun stripStageDirectionsForSpeech(rawText: String): String {
        if (rawText.isBlank()) return ""
        return stripStageDirections(rawText)
            .replace(Regex("""\*\*(.*?)\*\*"""), "$1")
            .replace(LITERAL_LAUGH_SYLLABLES_REGEX, " ")
            .replace(Regex("""[😂🤣😆😄😊🥹💖💛🔥✨🤖🎬🎤🧠📌🔴⚡😜😏]"""), " ")
            .replace(Regex("""\s+([,.!?])"""), "$1")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
    }

    /**
     * Legacy alias retained for callers and tests: delegates to [stripStageDirectionsForSpeech].
     */
    fun stripLiteralLaughterForFallbackTts(rawText: String): String {
        return stripStageDirectionsForSpeech(rawText)
    }

    private data class RawStructuredReply(
        val spokenText: String? = null,
        val text: String? = null,
        val reply: String? = null,
        val emotion: String? = null,
        val laughter: String? = null,
        val timing: String? = null,
        val humor: String? = null
    )

    private val structuredReplyAdapter = moshi.adapter(RawStructuredReply::class.java)

    /**
     * Unified Conversation Engine 2.0 turn planner:
     * - Parses optional structured emotional JSON (`spokenText`, `emotion`, `laughter`, `timing`, `humor`) OR infers naturally.
     * - Strips all `*chuckle*`, `*giggle*`, `*laughs*`, `*laugh*` stage directions and literal "Hahaha" syllables.
     * - Never repeats the exact same laugh style consecutively.
     * - Varies laughter timing across BEFORE, AFTER, and NONE (words alone).
     * - Suppresses laughter/teasing strictly in serious/painful contexts.
     */
    fun planConversationTurn(
        replyText: String,
        userInput: String = "",
        settings: VoiceSettingsState = VoiceSettingsState()
    ): CelestraConversationPlan {
        val trimmed = replyText.trim()
        val analysis = analyzeContext(userInput = userInput, assistantDraft = trimmed, settings = settings)
        val lowInput = userInput.lowercase(Locale.US)
        val isSerious = analysis.isSeriousOrPainfulContext ||
            analysis.emotion == EmotionTone.SADNESS ||
            analysis.emotion == EmotionTone.SERIOUSNESS ||
            analysis.emotion == EmotionTone.APOLOGIZING ||
            containsAnyKeyword(lowInput, SERIOUS_PAINFUL_KEYWORDS)

        val parsedJson = if (trimmed.startsWith("{") && trimmed.contains("spokenText", ignoreCase = true)) {
            runCatching { structuredReplyAdapter.fromJson(trimmed) }.getOrNull()
        } else {
            null
        }

        if (parsedJson != null) {
            val rawSpoken = (parsedJson.spokenText ?: parsedJson.text ?: parsedJson.reply).orEmpty()
            val cleanSpoken = stripStageDirectionsForSpeech(rawSpoken)
                .ifBlank { stripStageDirections(rawSpoken) }
            val mappedEmotion = when (parsedJson.emotion?.trim()?.lowercase(Locale.US)) {
                "happy", "warm", "cheerful" -> EmotionTone.HAPPINESS
                "excited" -> EmotionTone.EXCITEMENT
                "surprised" -> EmotionTone.SURPRISE
                "amused", "playful", "humour", "humor", "teasing" -> EmotionTone.HUMOUR
                "sad", "empathetic" -> EmotionTone.SADNESS
                "frustrated", "patient" -> EmotionTone.FRUSTRATION
                "serious", "calm" -> EmotionTone.SERIOUSNESS
                "apologizing", "sincere" -> EmotionTone.APOLOGIZING
                "celebrating" -> EmotionTone.CELEBRATING
                else -> analysis.emotion
            }
            val humor = if (isSerious || !settings.humourEnabled) {
                HumorMode.NONE
            } else {
                HumorMode.fromId(parsedJson.humor)
            }
            val rawIntensity = LaughIntensity.fromId(parsedJson.laughter)
            val effectiveIntensity = if (isSerious || !settings.laughterEnabled) {
                LaughIntensity.NONE
            } else {
                rawIntensity
            }
            val style = chooseNextVariedLaughStyle(effectiveIntensity)
            val parsedTiming = LaughTiming.fromId(parsedJson.timing)
            val effectiveTiming = if (effectiveIntensity == LaughIntensity.NONE || style == null) {
                LaughTiming.NONE
            } else if (parsedTiming != LaughTiming.NONE) {
                parsedTiming
            } else {
                chooseNaturalTiming(effectiveIntensity, userInput, cleanSpoken)
            }

            return CelestraConversationPlan(
                spokenText = cleanSpoken,
                emotion = if (isSerious && mappedEmotion == EmotionTone.HUMOUR) EmotionTone.SERIOUSNESS else mappedEmotion,
                laughIntensity = effectiveIntensity,
                laughterStyle = style,
                timing = effectiveTiming,
                humorMode = humor,
                isSeriousOrPainfulContext = isSerious
            )
        }

        val explicitLaughRequested = isExplicitLaughterRequest(lowInput)
        val cleanSpoken = stripStageDirectionsForSpeech(trimmed)
            .ifBlank { stripStageDirections(trimmed) }
        val detectedHumour = !isSerious && settings.humourEnabled &&
            (detectHumour(userInput) || detectHumour(trimmed) || analysis.emotion == EmotionTone.HUMOUR)
        val blueprint = settings.profile.personalityBlueprint
        val rawStyle = if (isSerious || !settings.laughterEnabled) {
            null
        } else if (explicitLaughRequested) {
            blueprint.preferredLaughterStyles.firstOrNull() ?: LaughterStyle.NATURAL_GIGGLE
        } else {
            detectLaughterFromReply(trimmed, userInput, settings)
                ?: if (detectedHumour && trimmed.length in 10..260 &&
                    (trimmed.contains("!") || trimmed.contains("😂") || trimmed.contains("🤣") || trimmed.contains("😏") || trimmed.contains("😜"))
                ) {
                    blueprint.preferredLaughterStyles.firstOrNull() ?: LaughterStyle.SOFT_CHUCKLE
                } else {
                    null
                }
        }
        val intensity = mapStyleToIntensity(rawStyle).let { mapped ->
            if (explicitLaughRequested && !isSerious && settings.laughterEnabled && mapped == LaughIntensity.NONE) {
                LaughIntensity.NORMAL
            } else {
                mapped
            }
        }
        val variedStyle = chooseNextVariedLaughStyle(intensity, preferred = rawStyle)
        val timing = if (explicitLaughRequested && variedStyle != null) {
            val computed = chooseNaturalTiming(intensity, userInput, cleanSpoken)
            if (computed == LaughTiming.NONE) LaughTiming.AFTER else computed
        } else {
            chooseNaturalTiming(intensity, userInput, cleanSpoken)
        }
        val humorMode = when {
            !detectedHumour -> HumorMode.NONE
            containsAnyKeyword(lowInput, listOf("sarcasm", "sarcastic", "yeah right", "sure you did")) -> HumorMode.SARCASM
            containsAnyKeyword(lowInput, listOf("joke", "make me laugh", "comedy")) -> HumorMode.JOKE
            else -> HumorMode.PLAYFUL
        }

        return CelestraConversationPlan(
            spokenText = cleanSpoken,
            emotion = analysis.emotion,
            laughIntensity = intensity,
            laughterStyle = variedStyle,
            timing = timing,
            humorMode = humorMode,
            isSeriousOrPainfulContext = isSerious
        )
    }

    /**
     * Cleans any raw assistant display text by unpacking structured JSON (if returned) and
     * stripping spoken stage cues like `*chuckle*`, `*giggle*`, `*laughs*`, `[chuckle]`.
     */
    fun sanitizeAssistantDisplayText(rawText: String): String {
        val trimmed = rawText.trim()
        if (trimmed.isBlank()) return ""
        val extracted = if (JSON_SPOKEN_FIELD_REGEX.matches(trimmed)) {
            runCatching { structuredReplyAdapter.fromJson(trimmed) }
                .getOrNull()
                ?.let { it.spokenText ?: it.text ?: it.reply }
                ?.trim()
                ?: trimmed
        } else {
            trimmed
        }
        return stripStageDirections(extracted)
    }

    /**
     * Builds expressive Gemini 3.1 Flash TTS prompt so speech carries natural human prosody,
     * signature voice warmth (AURA default), accent cadence, emotion, and authentic non-literal vocal tone.
     * Never injects `[chuckle]` or `*chuckle*` into spoken words.
     */
    fun buildGeminiTtsSpeechPrompt(
        text: String,
        settings: VoiceSettingsState,
        emotion: EmotionTone,
        laughterStyle: LaughterStyle?,
        pronunciationPlan: NativePronunciationPlan? = null
    ): String {
        val cleanText = stripStageDirectionsForSpeech(
            text.replace(Regex("""https?://\S+"""), "")
                .replace("`", "")
        )

        val profile = settings.profile
        val blueprint = profile.personalityBlueprint
        val accent = settings.accentLanguage
        val paceWord = when {
            settings.speed < 0.88f -> "gentle unhurried pace"
            settings.speed > 1.15f -> "lively crisp pace"
            else -> "smooth natural conversational pace"
        }
        val exprWord = when {
            settings.expressiveness >= 0.75f -> "vivid human expressiveness"
            settings.expressiveness <= 0.40f -> "calm understated composure"
            else -> "balanced natural warmth"
        }

        val laughInstruction = if (laughterStyle != null && settings.laughterEnabled &&
            emotion != EmotionTone.SADNESS && emotion != EmotionTone.SERIOUSNESS && emotion != EmotionTone.APOLOGIZING
        ) {
            "Deliver with a ${laughterStyle.audioCue} warmth (${blueprint.laughterBehaviour}); NEVER pronounce words like 'chuckle', 'giggle', 'laughs', or 'ha ha' aloud."
        } else {
            "Do NOT laugh or chuckle; keep the voice genuinely supportive, grounded, and respectful."
        }

        val activeLangGuidance = pronunciationPlan?.let { plan ->
            buildString {
                append("${plan.language.name} (${plan.language.nativeName}, BCP-47=${plan.language.bcp47Tag})")
                if (!plan.dialectLabel.isNullOrBlank()) {
                    append(", dialect=${plan.dialectLabel}")
                }
                if (plan.isCodeSwitched) {
                    append(", code-switched turn")
                }
                append(". ${plan.language.pronunciationGuidance}")
            }
        } ?: accent.styleGuidance

        return buildString {
            appendLine("Voice persona: ${profile.displayName} — ${blueprint.archetypeTitle} (${profile.gender}; style: ${profile.style}; ${profile.subtitle}).")
            appendLine("Locked Identity Delivery: ${blueprint.speakingStyle} Rhythm: ${blueprint.speakingRhythm} Pauses & Intonation: ${blueprint.intonationAndPauses}")
            appendLine("Strict Voice Identity Rule: Retain the exact ${profile.displayName} identity across ALL languages — never switch voice character when language changes.")
            appendLine("Tone & emotion: ${emotion.guidance}; $paceWord; $exprWord.")
            appendLine("Native Language & Pronunciation: $activeLangGuidance")
            appendLine("Audio direction: $laughInstruction")
            appendLine("Speak ONLY the exact message naturally (never read instructions, stage directions, or sound labels aloud):")
            append(cleanText)
        }.trim()
    }

    fun buildStandaloneLaughterPrompt(
        style: LaughterStyle,
        settings: VoiceSettingsState
    ): String {
        val profile = settings.profile
        val blueprint = profile.personalityBlueprint
        return buildString {
            appendLine("Voice persona: ${profile.displayName} — ${blueprint.archetypeTitle} (${profile.gender}; style: ${profile.style}; ${profile.subtitle}).")
            appendLine("Signature laughter character: ${blueprint.laughterBehaviour}")
            appendLine("Perform ONLY a short, 100% natural, spontaneous non-verbal human ${style.audioCue}.")
            appendLine("CRITICAL: Do NOT pronounce robotic syllables like 'ha ha ha' or 'he he he', and NEVER say words like 'chuckle', 'giggle', or 'laughs' aloud; produce authentic organic non-verbal human laughter/chuckle breath sounds for 1.5 to 2.5 seconds.")
        }.trim()
    }

    fun prepareSpeechGatewayRequest(
        text: String,
        settings: VoiceSettingsState,
        mode: VoiceCoreMode = VoiceCoreMode.CHAT
    ): CelestraVoiceGatewayRequest {
        val cleanText = text.trim()
        require(cleanText.isNotEmpty()) { "Invalid speech content." }
        val normalized = settings.normalized()
        val unified = CelestraVoiceProfile.CELESTRA_UNIFIED
        return CelestraVoiceGatewayRequest(
            text = cleanText,
            voiceId = unified.id,
            voiceStyle = unified.style,
            gender = unified.gender,
            mode = mode.id
        )
    }

    fun getVoiceCoreSettings(
        @Suppress("UNUSED_PARAMETER") settings: VoiceSettingsState,
        mode: VoiceCoreMode = VoiceCoreMode.CHAT
    ): CelestraVoiceCoreSettings {
        return CelestraVoiceCoreSettings(
            totalVoices = 1,
            voiceIdentityCount = 1,
            speechPipelineCount = 1,
            activeVoice = CelestraVoiceProfile.DEFAULT_VOICE_ID,
            voiceIdentity = CelestraVoiceProfile.VOICE_IDENTITY,
            currentMode = mode.id,
            independentVoiceSelectors = false,
            automaticVoiceSwitching = false,
            customVoices = CelestraVoiceProfile.ALLOW_CUSTOM_VOICES,
            externalVoiceOverrides = CelestraVoiceProfile.ALLOW_EXTERNAL_VOICE_OVERRIDES
        )
    }

    /**
     * Unified CELESTRA CPU v4.0 personality, humour, emotion, accent, and shared-memory directives
     * fed into BOTH text chat (`FirebaseGeminiBrain`) AND real-time voice (`CelestraLiveVoiceClient`).
     */
    fun buildUnifiedPersonalityDirectives(
        userInput: String,
        userName: String,
        settings: VoiceSettingsState,
        recentHistory: List<Pair<String, String>> = emptyList()
    ): String {
        val analysis = analyzeContext(userInput, settings = settings)
        val langDetection = CelestraLanguageEngine.detectLanguageAndDialect(userInput, settings)
        val pronunciationPlan = CelestraLanguageEngine.buildPronunciationPlan(langDetection, isOffline = false)
        val legacyLangLabel = detectLanguage(userInput)
        val profile = CelestraVoiceProfile.CELESTRA_UNIFIED
        val blueprint = profile.personalityBlueprint
        val accent = settings.accentLanguage

        return buildString {
            appendLine("CELESTRA SOFTWARE CPU v4.0 — UNIFIED HUMAN VOICE ARCHITECTURE DIRECTIVES:")
            appendLine("- Permanent Voice Identity: ${CelestraVoiceProfile.VOICE_IDENTITY} (${profile.displayName} — ${blueprint.archetypeTitle}, style=${profile.style}).")
            appendLine("- Single Voice Guarantee: Retain CELESTRA's exact single human voice identity, warmth, humour, and speaking cadence across ALL languages and conversation modes — never switch voice identity.")
            appendLine("- Voice Personality Blueprint:")
            appendLine("  * Speaking Style: ${blueprint.speakingStyle}")
            appendLine("  * Sense of Humour: ${blueprint.senseOfHumour}")
            appendLine("  * Laughter Behaviour: ${blueprint.laughterBehaviour}")
            appendLine("  * Emotional Expression: ${blueprint.emotionalExpression}")
            appendLine("  * Speaking Rhythm & Pauses: ${blueprint.speakingRhythm} | ${blueprint.intonationAndPauses}")
            appendLine("  * Delivery & Social Presence: ${blueprint.responseDelivery} | ${blueprint.socialInteractionStyle}")
            appendLine("- Active Accent/Language Policy: ${accent.styleGuidance} | Auto-Switch=${settings.autoSwitchLanguage}.")
            appendLine("- Detected Input Language: ${langDetection.summaryLabel} ($legacyLangLabel). Reply smoothly in ${langDetection.resolvedForResponse.name} while keeping full conversation continuity.")
            appendLine(pronunciationPlan.pronunciationSystemDirective)
            appendLine("- Current Emotional Awareness: ${analysis.emotion.label} — ${analysis.emotion.guidance}.")
            appendLine("- Expressiveness Level: ${(settings.expressiveness * 100).toInt()}%.")
            if (analysis.isSeriousOrPainfulContext) {
                appendLine("- SERIOUS/PAINFUL CONTEXT DETECTED: Strictly NO jokes, NO teasing, NO sarcasm, and NO laughter. Be gentle, empathetic, steady, and supportive.")
            } else if (settings.humourEnabled) {
                appendLine("- Natural Human Conversation Engine (Playful Mode): Speak naturally like a friendly, witty, expressive close companion aligned with ${profile.displayName}'s humour (${blueprint.senseOfHumour}). Understand jokes, friendly sarcasm, harmless mistakes, and light playful teasing without ever humiliating or insulting.")
            } else {
                appendLine("- Humour Toggle OFF: Keep answers warm, clear, friendly, and straightforward without jokes.")
            }
            if (analysis.recommendedLaughter != null) {
                appendLine("- Non-Verbal Laughter Rule (${analysis.recommendedLaughter.displayName}): Trigger organic non-verbal vocal laughter when requested or fitting; NEVER write or speak stage directions like *chuckle*, *giggle*, *laughs*, *laugh*, [chuckle], or literal 'Hahaha'/'Hehehe' aloud, and NEVER substitute a joke when the user asked to hear a real laugh.")
            }
            if (analysis.needsGentleClarification) {
                appendLine("- Ambiguous input: Gently ask one brief clarifying question without guessing wildly.")
            }
            if (settings.memoryConsentGranted && settings.userPreferenceNotes.isNotEmpty()) {
                appendLine("- User-Consented Personal Preferences to Respect:")
                settings.userPreferenceNotes.takeLast(12).forEach { note ->
                    appendLine("  * $note")
                }
            }
            if (recentHistory.isNotEmpty()) {
                appendLine("- Shared Conversation Continuity: Continue seamlessly from the unified text+voice history (${recentHistory.size} recent turns in context).")
            }
            appendLine("- User Display Name: $userName.")
        }.trim()
    }

    /**
     * Parses explicit natural preference commands like:
     * "remember I prefer calm voice" / "remember my preference: keep answers short"
     */
    fun parsePreferenceMemoryRequest(rawInput: String): String? {
        val trimmed = rawInput.trim()
        val low = trimmed.lowercase(Locale.US)
        val prefixes = listOf(
            "remember my preference",
            "save preference",
            "remember i prefer",
            "remember that i like",
            "remember i like",
            "prefer that you"
        )
        val matched = prefixes.firstOrNull { low.startsWith(it) || low.contains(it) } ?: return null
        val idx = low.indexOf(matched)
        val value = trimmed.substring(idx).trim()
        return value.takeIf { it.length >= 6 }
    }

    fun addMemoryNote(state: VoiceSettingsState, note: String): VoiceSettingsState {
        val clean = note.trim()
        if (clean.isBlank() || !state.memoryConsentGranted) return state
        return state.copy(userPreferenceNotes = state.userPreferenceNotes + clean).normalized()
    }

    fun updateMemoryNote(state: VoiceSettingsState, index: Int, updated: String): VoiceSettingsState {
        val clean = updated.trim()
        if (index !in state.userPreferenceNotes.indices || clean.isBlank()) return state
        val mutable = state.userPreferenceNotes.toMutableList()
        mutable[index] = clean
        return state.copy(userPreferenceNotes = mutable).normalized()
    }

    fun deleteMemoryNote(state: VoiceSettingsState, index: Int): VoiceSettingsState {
        if (index !in state.userPreferenceNotes.indices) return state
        val mutable = state.userPreferenceNotes.toMutableList()
        mutable.removeAt(index)
        return state.copy(userPreferenceNotes = mutable).normalized()
    }

    fun clearMemoryNotes(state: VoiceSettingsState): VoiceSettingsState {
        return state.copy(userPreferenceNotes = emptyList()).normalized()
    }
}
