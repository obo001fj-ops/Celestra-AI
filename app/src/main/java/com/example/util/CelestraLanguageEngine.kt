package com.example.util

import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

enum class LanguageScopeCategory(val label: String) {
    LIVING_NATIONAL("Living National & Global Language"),
    INDIGENOUS_REGIONAL("Indigenous & Regional Language"),
    MINORITY_ENDANGERED("Minority & Endangered Language"),
    HISTORICAL_CLASSICAL("Historical & Classical Language"),
    SIGNED_LANGUAGE("Signed Language (Visual / Gloss)")
}

enum class TtsCapabilityTier(val label: String) {
    CLOUD_NATIVE_BCP47("Cloud Native Voice (Full BCP-47 Speech)"),
    CLOUD_NATIVE_TONAL("Cloud Guided Native Tonal Voice"),
    CLOUD_GUIDED_TEXT_FALLBACK("Cloud Text + Guided Phonetics (Limited Native Audio)"),
    TEXT_ONLY_HONEST_FALLBACK("Text / Gloss Mode (No Native Audio Synthesis)")
}

enum class OfflineSpeechSupport(val label: String) {
    DEVICE_LOCALE_AVAILABLE("Device Offline TTS Checkable"),
    TEXT_ONLY_OFFLINE("Offline Text / Local Chat Only")
}

data class LanguageCapabilityEntry(
    val code: String,
    val iso639_3: String,
    val bcp47Tag: String,
    val name: String,
    val nativeName: String,
    val script: String,
    val category: LanguageScopeCategory,
    val region: String,
    val dialects: List<String> = emptyList(),
    val sttSupported: Boolean = true,
    val understandingSupported: Boolean = true,
    val textGenSupported: Boolean = true,
    val translationSupported: Boolean = true,
    val ttsTier: TtsCapabilityTier = TtsCapabilityTier.CLOUD_NATIVE_BCP47,
    val geminiTtsBcp47Supported: String? = null,
    val offlineLocaleTag: String? = null,
    val offlineTextSupported: Boolean = true,
    val pronunciationGuidance: String,
    val naturalIdiomHint: String = ""
) {
    val supportsAudioSpeechOutput: Boolean
        get() = ttsTier != TtsCapabilityTier.TEXT_ONLY_HONEST_FALLBACK
}

data class LanguageDetectionResult(
    val primaryLanguage: LanguageCapabilityEntry,
    val resolvedForResponse: LanguageCapabilityEntry,
    val dialectLabel: String? = null,
    val confidence: Float = 0.85f,
    val isCodeSwitched: Boolean = false,
    val detectedLanguages: List<LanguageCapabilityEntry> = listOf(primaryLanguage),
    val manualOverrideActive: Boolean = false,
    val pipelineTrace: List<String> = listOf(
        "Input",
        "Language ID",
        "Dialect ID",
        "Understanding",
        "Response Generation",
        "Native Pronunciation & Prosody Plan",
        "Speech Synthesis",
        "Audio Playback"
    )
) {
    val summaryLabel: String
        get() = buildString {
            append(resolvedForResponse.name)
            if (!dialectLabel.isNullOrBlank()) {
                append(" ($dialectLabel)")
            }
            if (isCodeSwitched && detectedLanguages.size > 1) {
                append(" • Mixed: ")
                append(detectedLanguages.joinToString(" + ") { it.name })
            }
        }
}

data class NativePronunciationPlan(
    val language: LanguageCapabilityEntry,
    val dialectLabel: String?,
    val isCodeSwitched: Boolean,
    val geminiTtsBcp47Tag: String?,
    val offlineLocaleTag: String?,
    val canSpeakCloudAudio: Boolean,
    val shouldPreferTextOnly: Boolean,
    val pronunciationSystemDirective: String,
    val honestLimitationNotice: String?
)

data class LanguageQualityBenchmarkCase(
    val id: String,
    val languageCode: String,
    val dialectHint: String?,
    val sampleInput: String,
    val expectedMarkers: List<String>,
    val isCodeSwitched: Boolean = false
)

data class ConsentedLanguageReview(
    val languageCode: String,
    val dialectHint: String?,
    val userConsentGranted: Boolean,
    val reviewerRole: String,
    val ratingOutOf5: Int,
    val notes: String,
    val timestampMs: Long = System.currentTimeMillis()
)

object LanguageCapabilityRegistry {

    private val entries = ConcurrentHashMap<String, LanguageCapabilityEntry>()

    init {
        seedCoreLanguages()
    }

    fun registerLanguage(entry: LanguageCapabilityEntry) {
        entries[entry.code.lowercase(Locale.US)] = entry
    }

    fun getAll(): List<LanguageCapabilityEntry> = entries.values
        .sortedBy { it.name }

    fun getByCode(code: String?): LanguageCapabilityEntry? {
        if (code.isNullOrBlank()) return null
        val clean = code.trim().lowercase(Locale.US)
        return entries[clean]
            ?: entries.values.firstOrNull {
                it.bcp47Tag.equals(clean, ignoreCase = true) ||
                    it.iso639_3.equals(clean, ignoreCase = true) ||
                    it.name.equals(clean, ignoreCase = true)
            }
    }

    fun getOrResolveDynamic(codeOrName: String): LanguageCapabilityEntry {
        getByCode(codeOrName)?.let { return it }
        val clean = codeOrName.trim().ifBlank { "en-US" }
        return LanguageCapabilityEntry(
            code = clean.lowercase(Locale.US),
            iso639_3 = clean.take(3).lowercase(Locale.US),
            bcp47Tag = clean,
            name = clean.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() },
            nativeName = clean,
            script = "Unicode / Adaptive",
            category = LanguageScopeCategory.LIVING_NATIONAL,
            region = "Global",
            dialects = emptyList(),
            ttsTier = TtsCapabilityTier.CLOUD_GUIDED_TEXT_FALLBACK,
            geminiTtsBcp47Supported = null,
            offlineLocaleTag = clean,
            offlineTextSupported = true,
            pronunciationGuidance = "Respond accurately in $clean using authentic native phrasing, rhythm, and pronunciation without defaulting to American English phonetics."
        )
    }

    fun getNigerianLanguages(): List<LanguageCapabilityEntry> {
        val priorityOrder = listOf(
            "urh", "yo", "ig", "ha", "pcm", "en-NG",
            "iso", "bin", "ijc", "its", "ibb", "efi",
            "tiv", "nup", "idu", "igl", "gbr", "kau", "fuv", "igb", "ogo"
        )
        return priorityOrder.mapNotNull { getByCode(it) }
    }

    fun getSettingsQuickLanguages(): List<LanguageCapabilityEntry> {
        val codes = listOf(
            "urh", "yo", "ig", "ha", "pcm", "en-NG", "iso", "bin", "ibb", "efi",
            "en-US", "en-GB", "fr-FR", "es-ES", "pt-BR", "ar-SA", "zh-CN", "ja-JP", "hi-IN", "sw-KE"
        )
        return codes.mapNotNull { getByCode(it) }
    }

    private fun seedCoreLanguages() {
        val seeded = listOf(
            // ========================
            // 1. NIGERIAN LANGUAGES (URHOBO COMPLETELY INDEPENDENT!)
            // ========================
            LanguageCapabilityEntry(
                code = "urh",
                iso639_3 = "urh",
                bcp47Tag = "urh-NG",
                name = "Urhobo",
                nativeName = "Urhobo",
                script = "Latin (Urhobo Diacritics: ẹ, ọ, vh, mw, ghw)",
                category = LanguageScopeCategory.INDIGENOUS_REGIONAL,
                region = "Delta State, Nigeria",
                dialects = listOf("Agbon", "Okpe", "Uvwie", "Ughelli", "Agbarho", "Effurun", "Jesse"),
                ttsTier = TtsCapabilityTier.CLOUD_NATIVE_TONAL,
                geminiTtsBcp47Supported = null,
                offlineLocaleTag = null,
                pronunciationGuidance = "Speak genuine Urhobo (ISO 639-3: urh) independently — NEVER confuse or merge Urhobo with Yoruba, Igbo, Isoko, or Nigerian Pidgin. Articulate open-mid vowels 'ẹ' (/ɛ/) and 'ọ' (/ɔ/), bilabial/labiodental 'vh', 'mw', 'ghw', and natural Delta tonal contours cleanly.",
                naturalIdiomHint = "Use warm respectful Urhobo greetings like 'Migwo', 'Vrendo', 'Mavo', 'Wadoo', and 'Ọshare / Ọmọ' naturally."
            ),
            LanguageCapabilityEntry(
                code = "yo",
                iso639_3 = "yor",
                bcp47Tag = "yo-NG",
                name = "Yoruba",
                nativeName = "Yorùbá",
                script = "Latin (Yoruba Tonal & Underdots: ẹ, ọ, ṣ)",
                category = LanguageScopeCategory.LIVING_NATIONAL,
                region = "South-West Nigeria / Benin",
                dialects = listOf("Standard Oyo", "Lagos (Eko)", "Egba", "Ijebu", "Ekiti", "Ondo"),
                ttsTier = TtsCapabilityTier.CLOUD_NATIVE_TONAL,
                geminiTtsBcp47Supported = null,
                offlineLocaleTag = "yo-NG",
                pronunciationGuidance = "Speak authentic Yoruba with accurate 3-level tone contours (high/mid/low), double stops 'gb'/'kp', nasal vowels, and dotted vowels ẹ, ọ, ṣ — never anglicize Yoruba syllables.",
                naturalIdiomHint = "Use natural Yoruba warmth such as 'Báwo ni', 'Ẹ káàárọ̀', 'Ẹ ṣé', 'Ọmọlúàbí' idioms."
            ),
            LanguageCapabilityEntry(
                code = "ig",
                iso639_3 = "ibo",
                bcp47Tag = "ig-NG",
                name = "Igbo",
                nativeName = "Asụsụ Igbo",
                script = "Latin (Igbo Onwu: ị, ọ, ụ, ṅ)",
                category = LanguageScopeCategory.LIVING_NATIONAL,
                region = "South-East & South-South Nigeria",
                dialects = listOf("Igbo Izugbe", "Onitsha", "Owerri", "Enugu (Wawa)", "Nsukka", "Aba"),
                ttsTier = TtsCapabilityTier.CLOUD_NATIVE_TONAL,
                geminiTtsBcp47Supported = null,
                offlineLocaleTag = "ig-NG",
                pronunciationGuidance = "Speak authentic Igbo with natural tonal cadence, implosive 'gb'/'kp', dotted vowels ị, ọ, ụ, and syllabic nasals — never flatten Igbo into English vowel stress.",
                naturalIdiomHint = "Use warm Igbo expressions like 'Kedu', 'Ndewo', 'Daalụ', 'Biko', and natural Igbo proverbs."
            ),
            LanguageCapabilityEntry(
                code = "ha",
                iso639_3 = "hau",
                bcp47Tag = "ha-NG",
                name = "Hausa",
                nativeName = "Harshen Hausa",
                script = "Latin (Boko: ƙ, ɓ, ɗ, 'y)",
                category = LanguageScopeCategory.LIVING_NATIONAL,
                region = "Northern Nigeria & Sahel",
                dialects = listOf("Kano (Standard)", "Sokoto", "Katsina", "Zaria", "Bauchi"),
                ttsTier = TtsCapabilityTier.CLOUD_NATIVE_TONAL,
                geminiTtsBcp47Supported = null,
                offlineLocaleTag = "ha-NG",
                pronunciationGuidance = "Speak fluent Hausa with natural tonal rhythm, glottalized consonants (ɓ, ɗ, ƙ), clear vowel length distinctions, and respectful Northern cadence.",
                naturalIdiomHint = "Use natural Hausa courtesies like 'Sannu', 'Ina kwana', 'Lafiya lau', 'Nagode sosai'."
            ),
            LanguageCapabilityEntry(
                code = "pcm",
                iso639_3 = "pcm",
                bcp47Tag = "pcm-NG",
                name = "Nigerian Pidgin",
                nativeName = "Naijá",
                script = "Latin",
                category = LanguageScopeCategory.LIVING_NATIONAL,
                region = "Pan-Nigeria (Warri, Lagos, PH, Abuja)",
                dialects = listOf("Warri / Sapele", "Lagos", "Port Harcourt", "Benin", "Abuja"),
                ttsTier = TtsCapabilityTier.CLOUD_NATIVE_TONAL,
                geminiTtsBcp47Supported = "en-NG",
                offlineLocaleTag = "en-NG",
                pronunciationGuidance = "Speak authentic Nigerian Pidgin rhythm, rising-falling tonal phrasing, and crisp West African vowels — avoid artificial Caribbean or stiff British phrasing.",
                naturalIdiomHint = "Keep Naija natural: 'How far', 'No wahala', 'We dey', 'Abeg', 'Omo'."
            ),
            LanguageCapabilityEntry(
                code = "en-NG",
                iso639_3 = "eng",
                bcp47Tag = "en-NG",
                name = "Nigerian English",
                nativeName = "Nigerian English",
                script = "Latin",
                category = LanguageScopeCategory.LIVING_NATIONAL,
                region = "Nigeria",
                dialects = listOf("Educated Lagos", "Abuja", "Delta / Warri", "Enugu / PH"),
                ttsTier = TtsCapabilityTier.CLOUD_NATIVE_BCP47,
                geminiTtsBcp47Supported = "en-NG",
                offlineLocaleTag = "en-NG",
                pronunciationGuidance = "Speak fluent, warm, crisp educated Nigerian English with natural syllable-timed rhythm and authentic Nigerian pronunciation without mocking exaggeration."
            ),
            LanguageCapabilityEntry(
                code = "iso",
                iso639_3 = "iso",
                bcp47Tag = "iso-NG",
                name = "Isoko",
                nativeName = "Isoko",
                script = "Latin (ẹ, ọ, vh)",
                category = LanguageScopeCategory.INDIGENOUS_REGIONAL,
                region = "Delta & Bayelsa States, Nigeria",
                dialects = listOf("Oleh", "Ozoro", "Uzere", "Aviara", "Olomoro"),
                ttsTier = TtsCapabilityTier.CLOUD_NATIVE_TONAL,
                geminiTtsBcp47Supported = null,
                offlineLocaleTag = null,
                pronunciationGuidance = "Speak Isoko distinctly from Urhobo, respecting Isoko open vowels ẹ/ọ, tonal cadence, and regional Isoko vocabulary ('Miguo', 'Udo', 'Kọvẹ')."
            ),
            LanguageCapabilityEntry(
                code = "bin",
                iso639_3 = "bin",
                bcp47Tag = "bin-NG",
                name = "Edo (Bini)",
                nativeName = "Ẹ̀dó",
                script = "Latin (ẹ, ọ, vb, gh)",
                category = LanguageScopeCategory.INDIGENOUS_REGIONAL,
                region = "Edo State, Nigeria",
                dialects = listOf("Benin City", "Ovia", "Orhionmwon"),
                ttsTier = TtsCapabilityTier.CLOUD_NATIVE_TONAL,
                geminiTtsBcp47Supported = null,
                offlineLocaleTag = null,
                pronunciationGuidance = "Speak Edo (Bini) with authentic open vowels ẹ/ọ, labiodental 'vb', velar 'gh', and respectful Benin tonal greetings ('Kóyo', 'Ọbá ghà tọ́ kpẹ́ẹ̀', 'Úwẹ̀sẹ̀')."
            ),
            LanguageCapabilityEntry(
                code = "ijc",
                iso639_3 = "ijc",
                bcp47Tag = "ijc-NG",
                name = "Ijaw (Izon)",
                nativeName = "Ịzọn",
                script = "Latin (ị, ọ, ụ, ẹ)",
                category = LanguageScopeCategory.INDIGENOUS_REGIONAL,
                region = "Bayelsa, Delta & Rivers States, Nigeria",
                dialects = listOf("Kolokuma", "Mein", "Nembe", "Kalabari", "Okrika"),
                ttsTier = TtsCapabilityTier.CLOUD_GUIDED_TEXT_FALLBACK,
                geminiTtsBcp47Supported = null,
                offlineLocaleTag = null,
                pronunciationGuidance = "Respect Izon vowel harmony (ị, ẹ, ọ, ụ) and Niger Delta tonal cadence."
            ),
            LanguageCapabilityEntry(
                code = "its",
                iso639_3 = "its",
                bcp47Tag = "its-NG",
                name = "Itsekiri",
                nativeName = "Iṣẹkiri",
                script = "Latin (ẹ, ọ, ṣ)",
                category = LanguageScopeCategory.INDIGENOUS_REGIONAL,
                region = "Warri & Coastal Delta, Nigeria",
                dialects = listOf("Ode-Itsekiri", "Koko", "Sapele"),
                ttsTier = TtsCapabilityTier.CLOUD_GUIDED_TEXT_FALLBACK,
                geminiTtsBcp47Supported = null,
                offlineLocaleTag = null,
                pronunciationGuidance = "Preserve Itsekiri coastal cadence and open vowels without merging into Yoruba or Urhobo."
            ),
            LanguageCapabilityEntry(
                code = "ibb",
                iso639_3 = "ibb",
                bcp47Tag = "ibb-NG",
                name = "Ibibio",
                nativeName = "Ibibio",
                script = "Latin (ị, ọ, ụ, ʌ)",
                category = LanguageScopeCategory.INDIGENOUS_REGIONAL,
                region = "Akwa Ibom State, Nigeria",
                dialects = listOf("Central Ibibio", "Anang", "Oron"),
                ttsTier = TtsCapabilityTier.CLOUD_NATIVE_TONAL,
                geminiTtsBcp47Supported = null,
                offlineLocaleTag = null,
                pronunciationGuidance = "Speak Ibibio with natural Akwa Ibom tonal contours and clear labial-velar stops ('Mesiere', 'Abadie', 'Sosongo')."
            ),
            LanguageCapabilityEntry(
                code = "efi",
                iso639_3 = "efi",
                bcp47Tag = "efi-NG",
                name = "Efik",
                nativeName = "Efịk",
                script = "Latin (ẹ, ị, ọ, ụ, ñ)",
                category = LanguageScopeCategory.INDIGENOUS_REGIONAL,
                region = "Cross River State (Calabar), Nigeria",
                dialects = listOf("Calabar", "Creek Town"),
                ttsTier = TtsCapabilityTier.CLOUD_NATIVE_TONAL,
                geminiTtsBcp47Supported = null,
                offlineLocaleTag = null,
                pronunciationGuidance = "Speak Efik with Calabar melodic tone patterns ('Mọkọm', 'Idem mfo', 'Sọsọñọ')."
            ),
            LanguageCapabilityEntry(
                code = "tiv",
                iso639_3 = "tiv",
                bcp47Tag = "tiv-NG",
                name = "Tiv",
                nativeName = "Zwa Tiv",
                script = "Latin",
                category = LanguageScopeCategory.INDIGENOUS_REGIONAL,
                region = "Benue & Taraba States, Nigeria",
                dialects = listOf("Makurdi", "Gboko", "Katsina-Ala"),
                ttsTier = TtsCapabilityTier.CLOUD_GUIDED_TEXT_FALLBACK,
                geminiTtsBcp47Supported = null,
                offlineLocaleTag = null,
                pronunciationGuidance = "Speak Tiv with clear Middle Belt tonal phrasing ('Msugh', 'U ngu nena', 'M sugh u kpishi')."
            ),
            LanguageCapabilityEntry(
                code = "nup",
                iso639_3 = "nup",
                bcp47Tag = "nup-NG",
                name = "Nupe",
                nativeName = "Nupe",
                script = "Latin",
                category = LanguageScopeCategory.INDIGENOUS_REGIONAL,
                region = "Niger & Kwara States, Nigeria",
                dialects = listOf("Bida", "Mokwa", "Patigi"),
                ttsTier = TtsCapabilityTier.CLOUD_GUIDED_TEXT_FALLBACK,
                geminiTtsBcp47Supported = null,
                offlineLocaleTag = null,
                pronunciationGuidance = "Preserve Nupe tonal structure and respectful greetings ('Oku bèè', 'Yèkó')."
            ),
            LanguageCapabilityEntry(
                code = "idu",
                iso639_3 = "idu",
                bcp47Tag = "idu-NG",
                name = "Idoma",
                nativeName = "Idoma",
                script = "Latin (ẹ, ọ)",
                category = LanguageScopeCategory.INDIGENOUS_REGIONAL,
                region = "Benue State, Nigeria",
                dialects = listOf("Otukpo", "Agatu", "Okpokwu"),
                ttsTier = TtsCapabilityTier.CLOUD_GUIDED_TEXT_FALLBACK,
                geminiTtsBcp47Supported = null,
                offlineLocaleTag = null,
                pronunciationGuidance = "Preserve Idoma open vowels and natural Benue tonal cadence ('Nmaa', 'Anya')."
            ),
            LanguageCapabilityEntry(
                code = "igl",
                iso639_3 = "igl",
                bcp47Tag = "igl-NG",
                name = "Igala",
                nativeName = "Ígáláà",
                script = "Latin (ẹ, ọ, ñ)",
                category = LanguageScopeCategory.INDIGENOUS_REGIONAL,
                region = "Kogi State, Nigeria",
                dialects = listOf("Idah", "Anyigba", "Ankpa"),
                ttsTier = TtsCapabilityTier.CLOUD_GUIDED_TEXT_FALLBACK,
                geminiTtsBcp47Supported = null,
                offlineLocaleTag = null,
                pronunciationGuidance = "Maintain Igala tonal phrasing cleanly ('Agba', 'Oloduwa', 'Awaa')."
            ),
            LanguageCapabilityEntry(
                code = "gbr",
                iso639_3 = "gbr",
                bcp47Tag = "gbr-NG",
                name = "Gbagyi",
                nativeName = "Gbagyi",
                script = "Latin",
                category = LanguageScopeCategory.INDIGENOUS_REGIONAL,
                region = "FCT Abuja, Niger & Kaduna States, Nigeria",
                dialects = listOf("Gbagyi Nkwa", "Gbagyi Yamma"),
                ttsTier = TtsCapabilityTier.CLOUD_GUIDED_TEXT_FALLBACK,
                geminiTtsBcp47Supported = null,
                offlineLocaleTag = null,
                pronunciationGuidance = "Preserve Gbagyi tonal contours and labialized consonants."
            ),
            LanguageCapabilityEntry(
                code = "kau",
                iso639_3 = "kau",
                bcp47Tag = "kau-NG",
                name = "Kanuri",
                nativeName = "Kanuri",
                script = "Latin / Ajami",
                category = LanguageScopeCategory.INDIGENOUS_REGIONAL,
                region = "Borno & Yobe States, Nigeria",
                dialects = listOf("Yerwa (Maiduguri)", "Manga"),
                ttsTier = TtsCapabilityTier.CLOUD_GUIDED_TEXT_FALLBACK,
                geminiTtsBcp47Supported = null,
                offlineLocaleTag = null,
                pronunciationGuidance = "Speak Kanuri with clear Yerwa cadence ('Ndawu', 'Kelewa', 'Wuse')."
            ),
            LanguageCapabilityEntry(
                code = "fuv",
                iso639_3 = "fuv",
                bcp47Tag = "fuv-NG",
                name = "Fulfulde (Nigerian)",
                nativeName = "Fulfulde",
                script = "Latin (ɓ, ɗ, ƴ, ŋ)",
                category = LanguageScopeCategory.INDIGENOUS_REGIONAL,
                region = "Northern Nigeria / Adamawa / Gombe",
                dialects = listOf("Adamawa", "Sokoto", "Gombe"),
                ttsTier = TtsCapabilityTier.CLOUD_GUIDED_TEXT_FALLBACK,
                geminiTtsBcp47Supported = null,
                offlineLocaleTag = null,
                pronunciationGuidance = "Articulate Fulfulde implosives (ɓ, ɗ, ƴ) and long vowels naturally ('A jam waali', 'Jam tan', 'Useko')."
            ),
            LanguageCapabilityEntry(
                code = "igb",
                iso639_3 = "igb",
                bcp47Tag = "igb-NG",
                name = "Ebira",
                nativeName = "Ebira Tao",
                script = "Latin (ẹ, ọ)",
                category = LanguageScopeCategory.INDIGENOUS_REGIONAL,
                region = "Kogi State (Okene), Nigeria",
                dialects = listOf("Okene", "Adavi", "Ihima"),
                ttsTier = TtsCapabilityTier.CLOUD_GUIDED_TEXT_FALLBACK,
                geminiTtsBcp47Supported = null,
                offlineLocaleTag = null,
                pronunciationGuidance = "Preserve Ebira tonal cadence and courteous greetings ('Odu', 'Ize', 'Avoro')."
            ),
            LanguageCapabilityEntry(
                code = "ogo",
                iso639_3 = "ogo",
                bcp47Tag = "ogo-NG",
                name = "Ogoni (Khana)",
                nativeName = "Khana / Ogoni",
                script = "Latin (ɛ, ɔ, ŋ)",
                category = LanguageScopeCategory.INDIGENOUS_REGIONAL,
                region = "Rivers State (Ogoniland), Nigeria",
                dialects = listOf("Khana", "Gokana", "Tai", "Eleme"),
                ttsTier = TtsCapabilityTier.CLOUD_GUIDED_TEXT_FALLBACK,
                geminiTtsBcp47Supported = null,
                offlineLocaleTag = null,
                pronunciationGuidance = "Respect Ogoni / Khana tonal contours and nasalized vowels ('Bari baa', 'Nyo')."
            ),

            // ========================
            // 2. WORLD LIVING LANGUAGES & DIALECTS
            // ========================
            LanguageCapabilityEntry(
                code = "en-US",
                iso639_3 = "eng",
                bcp47Tag = "en-US",
                name = "International English",
                nativeName = "English",
                script = "Latin",
                category = LanguageScopeCategory.LIVING_NATIONAL,
                region = "Global / North America",
                dialects = listOf("General American", "Canadian", "Australian", "Indian English"),
                ttsTier = TtsCapabilityTier.CLOUD_NATIVE_BCP47,
                geminiTtsBcp47Supported = "en-US",
                offlineLocaleTag = "en-US",
                pronunciationGuidance = "Speak clear, warm, natural International English."
            ),
            LanguageCapabilityEntry(
                code = "en-GB",
                iso639_3 = "eng",
                bcp47Tag = "en-GB",
                name = "British English",
                nativeName = "English (UK)",
                script = "Latin",
                category = LanguageScopeCategory.LIVING_NATIONAL,
                region = "United Kingdom",
                dialects = listOf("Southern British", "Scottish", "Northern England"),
                ttsTier = TtsCapabilityTier.CLOUD_NATIVE_BCP47,
                geminiTtsBcp47Supported = "en-GB",
                offlineLocaleTag = "en-GB",
                pronunciationGuidance = "Speak smooth, warm British English cadence."
            ),
            LanguageCapabilityEntry(
                code = "fr-FR",
                iso639_3 = "fra",
                bcp47Tag = "fr-FR",
                name = "French",
                nativeName = "Français",
                script = "Latin",
                category = LanguageScopeCategory.LIVING_NATIONAL,
                region = "France / Francophonie",
                dialects = listOf("Metropolitan French", "Canadian French", "West African French"),
                ttsTier = TtsCapabilityTier.CLOUD_NATIVE_BCP47,
                geminiTtsBcp47Supported = "fr-FR",
                offlineLocaleTag = "fr-FR",
                pronunciationGuidance = "Speak native French with natural liaisons, nasal vowels, uvular 'r', and Parisian/Francophone cadence."
            ),
            LanguageCapabilityEntry(
                code = "es-ES",
                iso639_3 = "spa",
                bcp47Tag = "es-ES",
                name = "Spanish",
                nativeName = "Español",
                script = "Latin",
                category = LanguageScopeCategory.LIVING_NATIONAL,
                region = "Spain & Latin America",
                dialects = listOf("Castilian", "Latin American (es-419)", "Mexican", "Rioplatense"),
                ttsTier = TtsCapabilityTier.CLOUD_NATIVE_BCP47,
                geminiTtsBcp47Supported = "es-ES",
                offlineLocaleTag = "es-ES",
                pronunciationGuidance = "Speak fluent Spanish with crisp pure vowels, trilled/tapped r, and authentic native rhythm."
            ),
            LanguageCapabilityEntry(
                code = "pt-BR",
                iso639_3 = "por",
                bcp47Tag = "pt-BR",
                name = "Portuguese",
                nativeName = "Português",
                script = "Latin",
                category = LanguageScopeCategory.LIVING_NATIONAL,
                region = "Brazil & Portugal",
                dialects = listOf("Brazilian Portuguese", "European Portuguese"),
                ttsTier = TtsCapabilityTier.CLOUD_NATIVE_BCP47,
                geminiTtsBcp47Supported = "pt-BR",
                offlineLocaleTag = "pt-BR",
                pronunciationGuidance = "Speak fluent Portuguese with nasalized vowels and authentic Lusophone prosody."
            ),
            LanguageCapabilityEntry(
                code = "ar-SA",
                iso639_3 = "ara",
                bcp47Tag = "ar-SA",
                name = "Arabic",
                nativeName = "العربية",
                script = "Arabic",
                category = LanguageScopeCategory.LIVING_NATIONAL,
                region = "MENA",
                dialects = listOf("Modern Standard Arabic", "Egyptian", "Gulf", "Levantine", "Maghrebi"),
                ttsTier = TtsCapabilityTier.CLOUD_NATIVE_BCP47,
                geminiTtsBcp47Supported = "ar-XA",
                offlineLocaleTag = "ar-SA",
                pronunciationGuidance = "Speak natural Arabic with emphatic consonants, pharyngeal articulation, and flowing native rhythm."
            ),
            LanguageCapabilityEntry(
                code = "zh-CN",
                iso639_3 = "cmn",
                bcp47Tag = "zh-CN",
                name = "Chinese (Mandarin)",
                nativeName = "中文 (普通话)",
                script = "Simplified / Traditional Han",
                category = LanguageScopeCategory.LIVING_NATIONAL,
                region = "China / Taiwan / Singapore",
                dialects = listOf("Mandarin (Putonghua)", "Taiwanese Mandarin", "Cantonese"),
                ttsTier = TtsCapabilityTier.CLOUD_NATIVE_BCP47,
                geminiTtsBcp47Supported = "cmn-CN",
                offlineLocaleTag = "zh-CN",
                pronunciationGuidance = "Articulate Mandarin 4 tones plus neutral tone cleanly with native Pinyin prosody."
            ),
            LanguageCapabilityEntry(
                code = "ja-JP",
                iso639_3 = "jpn",
                bcp47Tag = "ja-JP",
                name = "Japanese",
                nativeName = "日本語",
                script = "Kanji / Hiragana / Katakana",
                category = LanguageScopeCategory.LIVING_NATIONAL,
                region = "Japan",
                dialects = listOf("Tokyo Standard", "Kansai-ben"),
                ttsTier = TtsCapabilityTier.CLOUD_NATIVE_BCP47,
                geminiTtsBcp47Supported = "ja-JP",
                offlineLocaleTag = "ja-JP",
                pronunciationGuidance = "Speak natural Japanese with mora-timed rhythm and authentic pitch accent."
            ),
            LanguageCapabilityEntry(
                code = "ko-KR",
                iso639_3 = "kor",
                bcp47Tag = "ko-KR",
                name = "Korean",
                nativeName = "한국어",
                script = "Hangul",
                category = LanguageScopeCategory.LIVING_NATIONAL,
                region = "Korea",
                dialects = listOf("Seoul Standard", "Busan / Gyeongsang"),
                ttsTier = TtsCapabilityTier.CLOUD_NATIVE_BCP47,
                geminiTtsBcp47Supported = "ko-KR",
                offlineLocaleTag = "ko-KR",
                pronunciationGuidance = "Speak fluent Korean respecting plain/tense/aspirated consonants and natural polite honorifics."
            ),
            LanguageCapabilityEntry(
                code = "hi-IN",
                iso639_3 = "hin",
                bcp47Tag = "hi-IN",
                name = "Hindi",
                nativeName = "हिन्दी",
                script = "Devanagari",
                category = LanguageScopeCategory.LIVING_NATIONAL,
                region = "India",
                dialects = listOf("Standard Khari Boli", "Hinglish"),
                ttsTier = TtsCapabilityTier.CLOUD_NATIVE_BCP47,
                geminiTtsBcp47Supported = "hi-IN",
                offlineLocaleTag = "hi-IN",
                pronunciationGuidance = "Articulate Hindi retroflex and aspirated consonants clearly with authentic Hindustani flow."
            ),
            LanguageCapabilityEntry(
                code = "sw-KE",
                iso639_3 = "swh",
                bcp47Tag = "sw-KE",
                name = "Swahili",
                nativeName = "Kiswahili",
                script = "Latin",
                category = LanguageScopeCategory.LIVING_NATIONAL,
                region = "East Africa",
                dialects = listOf("Kiswahili Sanifu", "Kenyan", "Tanzanian"),
                ttsTier = TtsCapabilityTier.CLOUD_NATIVE_TONAL,
                geminiTtsBcp47Supported = null,
                offlineLocaleTag = "sw-KE",
                pronunciationGuidance = "Speak clear East African Kiswahili with penultimate stress and crisp open vowels."
            ),
            LanguageCapabilityEntry(
                code = "de-DE",
                iso639_3 = "deu",
                bcp47Tag = "de-DE",
                name = "German",
                nativeName = "Deutsch",
                script = "Latin",
                category = LanguageScopeCategory.LIVING_NATIONAL,
                region = "DACH",
                dialects = listOf("High German", "Austrian", "Swiss German"),
                ttsTier = TtsCapabilityTier.CLOUD_NATIVE_BCP47,
                geminiTtsBcp47Supported = "de-DE",
                offlineLocaleTag = "de-DE",
                pronunciationGuidance = "Speak crisp Standard German with accurate umlauts and natural sentence prosody."
            ),
            LanguageCapabilityEntry(
                code = "it-IT",
                iso639_3 = "ita",
                bcp47Tag = "it-IT",
                name = "Italian",
                nativeName = "Italiano",
                script = "Latin",
                category = LanguageScopeCategory.LIVING_NATIONAL,
                region = "Italy",
                dialects = listOf("Standard Italian", "Milanese", "Neapolitan"),
                ttsTier = TtsCapabilityTier.CLOUD_NATIVE_BCP47,
                geminiTtsBcp47Supported = "it-IT",
                offlineLocaleTag = "it-IT",
                pronunciationGuidance = "Speak melodic Italian with clear geminate consonants and pure vowels."
            ),
            LanguageCapabilityEntry(
                code = "ru-RU",
                iso639_3 = "rus",
                bcp47Tag = "ru-RU",
                name = "Russian",
                nativeName = "Русский",
                script = "Cyrillic",
                category = LanguageScopeCategory.LIVING_NATIONAL,
                region = "Eastern Europe / Central Asia",
                dialects = listOf("Moscow Standard", "St. Petersburg"),
                ttsTier = TtsCapabilityTier.CLOUD_NATIVE_BCP47,
                geminiTtsBcp47Supported = "ru-RU",
                offlineLocaleTag = "ru-RU",
                pronunciationGuidance = "Speak natural Russian with palatalized consonants and authentic stress reduction."
            ),
            LanguageCapabilityEntry(
                code = "tr-TR",
                iso639_3 = "tur",
                bcp47Tag = "tr-TR",
                name = "Turkish",
                nativeName = "Türkçe",
                script = "Latin",
                category = LanguageScopeCategory.LIVING_NATIONAL,
                region = "Turkey",
                dialects = listOf("Istanbul Standard"),
                ttsTier = TtsCapabilityTier.CLOUD_NATIVE_BCP47,
                geminiTtsBcp47Supported = "tr-TR",
                offlineLocaleTag = "tr-TR",
                pronunciationGuidance = "Maintain Turkish vowel harmony and crisp agglutinative cadence."
            ),
            LanguageCapabilityEntry(
                code = "vi-VN",
                iso639_3 = "vie",
                bcp47Tag = "vi-VN",
                name = "Vietnamese",
                nativeName = "Tiếng Việt",
                script = "Latin (Quốc ngữ)",
                category = LanguageScopeCategory.LIVING_NATIONAL,
                region = "Vietnam",
                dialects = listOf("Northern (Hanoi)", "Southern (Saigon)"),
                ttsTier = TtsCapabilityTier.CLOUD_NATIVE_BCP47,
                geminiTtsBcp47Supported = "vi-VN",
                offlineLocaleTag = "vi-VN",
                pronunciationGuidance = "Articulate all 6 Vietnamese tones cleanly without flattening."
            ),
            LanguageCapabilityEntry(
                code = "id-ID",
                iso639_3 = "ind",
                bcp47Tag = "id-ID",
                name = "Indonesian",
                nativeName = "Bahasa Indonesia",
                script = "Latin",
                category = LanguageScopeCategory.LIVING_NATIONAL,
                region = "Indonesia",
                dialects = listOf("Standard Indonesian", "Jakarta Colloquial"),
                ttsTier = TtsCapabilityTier.CLOUD_NATIVE_BCP47,
                geminiTtsBcp47Supported = "id-ID",
                offlineLocaleTag = "id-ID",
                pronunciationGuidance = "Speak natural Bahasa Indonesia with clear syllable clarity."
            ),
            LanguageCapabilityEntry(
                code = "th-TH",
                iso639_3 = "tha",
                bcp47Tag = "th-TH",
                name = "Thai",
                nativeName = "ภาษาไทย",
                script = "Thai",
                category = LanguageScopeCategory.LIVING_NATIONAL,
                region = "Thailand",
                dialects = listOf("Central Thai", "Northern", "Southern"),
                ttsTier = TtsCapabilityTier.CLOUD_NATIVE_BCP47,
                geminiTtsBcp47Supported = "th-TH",
                offlineLocaleTag = "th-TH",
                pronunciationGuidance = "Maintain accurate Thai 5-tone contours and aspirated stops."
            ),
            LanguageCapabilityEntry(
                code = "zu-ZA",
                iso639_3 = "zul",
                bcp47Tag = "zu-ZA",
                name = "isiZulu",
                nativeName = "isiZulu",
                script = "Latin",
                category = LanguageScopeCategory.LIVING_NATIONAL,
                region = "South Africa",
                dialects = listOf("KwaZulu-Natal Standard"),
                ttsTier = TtsCapabilityTier.CLOUD_GUIDED_TEXT_FALLBACK,
                geminiTtsBcp47Supported = null,
                offlineLocaleTag = "zu-ZA",
                pronunciationGuidance = "Respect isiZulu click consonants (c, q, x) and Bantu tonal melody ('Sawubona')."
            ),
            LanguageCapabilityEntry(
                code = "am-ET",
                iso639_3 = "amh",
                bcp47Tag = "am-ET",
                name = "Amharic",
                nativeName = "አማርኛ",
                script = "Ethiopic (Ge'ez)",
                category = LanguageScopeCategory.LIVING_NATIONAL,
                region = "Ethiopia",
                dialects = listOf("Addis Ababa"),
                ttsTier = TtsCapabilityTier.CLOUD_GUIDED_TEXT_FALLBACK,
                geminiTtsBcp47Supported = null,
                offlineLocaleTag = "am-ET",
                pronunciationGuidance = "Articulate Amharic ejective consonants naturally ('Selam', 'Ameseginalehu')."
            ),
            LanguageCapabilityEntry(
                code = "ak-GH",
                iso639_3 = "aka",
                bcp47Tag = "ak-GH",
                name = "Twi / Akan",
                nativeName = "Twi",
                script = "Latin (ɛ, ɔ)",
                category = LanguageScopeCategory.INDIGENOUS_REGIONAL,
                region = "Ghana",
                dialects = listOf("Asante Twi", "Akuapem Twi", "Fante"),
                ttsTier = TtsCapabilityTier.CLOUD_GUIDED_TEXT_FALLBACK,
                geminiTtsBcp47Supported = null,
                offlineLocaleTag = null,
                pronunciationGuidance = "Preserve Akan tonal structure ('Akwaaba', 'Medaase', 'Ɛte sɛn')."
            ),

            // ========================
            // 3. MINORITY, ENDANGERED & HISTORICAL LANGUAGES
            // ========================
            LanguageCapabilityEntry(
                code = "la",
                iso639_3 = "lat",
                bcp47Tag = "la",
                name = "Latin",
                nativeName = "Lingua Latina",
                script = "Latin",
                category = LanguageScopeCategory.HISTORICAL_CLASSICAL,
                region = "Historical / Classical",
                dialects = listOf("Classical", "Ecclesiastical"),
                sttSupported = false,
                ttsTier = TtsCapabilityTier.TEXT_ONLY_HONEST_FALLBACK,
                geminiTtsBcp47Supported = null,
                offlineLocaleTag = null,
                offlineTextSupported = false,
                pronunciationGuidance = "Provide accurate Classical/Ecclesiastical Latin text and transparent phonetic guide; clearly note when native historical audio is unavailable."
            ),
            LanguageCapabilityEntry(
                code = "grc",
                iso639_3 = "grc",
                bcp47Tag = "grc",
                name = "Ancient Greek",
                nativeName = "Ἀρχαία Ἑλληνική",
                script = "Greek (Polytonic)",
                category = LanguageScopeCategory.HISTORICAL_CLASSICAL,
                region = "Historical / Classical",
                dialects = listOf("Attic", "Koine", "Ionic"),
                sttSupported = false,
                ttsTier = TtsCapabilityTier.TEXT_ONLY_HONEST_FALLBACK,
                geminiTtsBcp47Supported = null,
                offlineLocaleTag = null,
                offlineTextSupported = false,
                pronunciationGuidance = "Respond accurately in Ancient Greek script with clear scholarly transliteration; disclose that native audio synthesis is text-guided."
            ),
            LanguageCapabilityEntry(
                code = "sa",
                iso639_3 = "san",
                bcp47Tag = "sa-IN",
                name = "Classical Sanskrit",
                nativeName = "संस्कृतम्",
                script = "Devanagari / IAST",
                category = LanguageScopeCategory.HISTORICAL_CLASSICAL,
                region = "South Asia (Historical)",
                dialects = listOf("Vedic", "Classical"),
                sttSupported = false,
                ttsTier = TtsCapabilityTier.TEXT_ONLY_HONEST_FALLBACK,
                geminiTtsBcp47Supported = null,
                offlineLocaleTag = null,
                offlineTextSupported = false,
                pronunciationGuidance = "Respond with Devanagari and IAST transliteration accurately without fabricating unverified spoken recordings."
            ),

            // ========================
            // 4. SIGNED LANGUAGES (VISUAL / GLOSS / WRITTEN)
            // ========================
            LanguageCapabilityEntry(
                code = "ase",
                iso639_3 = "ase",
                bcp47Tag = "ase",
                name = "American Sign Language (ASL)",
                nativeName = "ASL",
                script = "ASL Gloss & Spatial Syntax",
                category = LanguageScopeCategory.SIGNED_LANGUAGE,
                region = "North America",
                dialects = listOf("Mainstream ASL", "Black ASL"),
                sttSupported = false,
                ttsTier = TtsCapabilityTier.TEXT_ONLY_HONEST_FALLBACK,
                geminiTtsBcp47Supported = null,
                offlineLocaleTag = null,
                offlineTextSupported = true,
                pronunciationGuidance = "Explain signs, non-manual markers, and ASL Topic-Comment gloss structure clearly in text (do not pretend to output sign-language video/audio)."
            ),
            LanguageCapabilityEntry(
                code = "nsi",
                iso639_3 = "nsi",
                bcp47Tag = "nsi",
                name = "Nigerian Sign Language (NSL)",
                nativeName = "Nigerian Sign Language",
                script = "NSL Gloss & Visual Description",
                category = LanguageScopeCategory.SIGNED_LANGUAGE,
                region = "Nigeria",
                dialects = listOf("Lagos", "Abuja", "Regional"),
                sttSupported = false,
                ttsTier = TtsCapabilityTier.TEXT_ONLY_HONEST_FALLBACK,
                geminiTtsBcp47Supported = null,
                offlineLocaleTag = null,
                offlineTextSupported = true,
                pronunciationGuidance = "Provide clear Nigerian Sign Language glossing and handshape/facial-expression descriptions honestly in text."
            )
        )

        seeded.forEach { registerLanguage(it) }
    }
}

object CelestraLanguageEngine {

    // Urhobo lexicon (STRICTLY INDEPENDENT — never merged with Yoruba/Igbo/Pidgin)
    private val URHOBO_MARKERS = listOf(
        "migwo", "miguo", "miguọ", "vrendo", "vrẹndọ", "mavo", "màvọ̀", "wadoo", "wàdòò",
        "urhobo", "kóbo", "kobo", "ọshare", "oshare", "ọmọte", "omote", "erhuvwu",
        "ekpẹn", "egba", "ọtọ", "oghene", "ọghẹnẹ", "uvwie", "agbon", "ughelli",
        "agbarho", "okpe", "biko", "me rhere", "me vwerhọ", "oma mẹ", "oma me",
        "edẹ", "ede", "oyoma", "ọyoma", "ẹrhọ", "erho", "avwanre", "vwọ", "kẹ", "rẹ",
        "ọmọ", "igho", "emọ", "urhi", "akpọ", "ehon", "ẹmro", "emro",
        "ẹghwẹ", "omavwerhovwẹn", "waedo"
    )

    private val URHOBO_STRONG_UNIQUE = listOf(
        "migwo", "miguọ", "vrendo", "vrẹndọ", "mavo", "wadoo", "urhobo", "erhuvwu",
        "avwanre", "ẹmro", "ẹghwẹ", "omavwerhovwẹn", "ọshare", "omote", "ọmọte",
        "me vwerhọ", "me rhere"
    )

    private val ISOKO_MARKERS = listOf(
        "isoko", "miguọ isoko", "kọvẹ", "kove", "oleh", "ozoro", "uzere", "aviara", "olomoro",
        "ọghẹnẹ isoko", "ọghẹnẹ ọ ruọ", "whọ rọ", "who ro", "omamọ", "omamo", "ẹmẹ", "uwou", "owọ"
    )

    private val EDO_MARKERS = listOf(
        "kóyo", "koyo", "úwẹ̀sẹ̀", "uwese", "oba gha to kpere", "ọbá ghà tọ́ kpẹ́ẹ̀",
        "laho", "vbe", "edo", "ẹ̀dó", "bini", "vbẹẹ", "mwẹ", "ọmọ n'oba", "ise"
    )

    private val YORUBA_MARKERS = listOf(
        "bawo ni", "báwo ni", "e kaaro", "ẹ káàárọ̀", "e kaasan", "e ku irole",
        "o daaro", "ese", "ẹ ṣé", "jowo", "jọ̀wọ́", "peleye", "mo nife",
        "omo", "ọmọ", "alaafia", "àlàáfíà", "oloun", "ọlọ́run", "ki lo sele",
        "kini", "ṣe dáadáa", "se daadaa", "yoruba", "yorùbá"
    )

    private val IGBO_MARKERS = listOf(
        "kedu", "kedụ", "ndewo", "ndeewo", "biko", "daalu", "daalụ", "ututu oma",
        "ụtụtụ ọma", "nna", "nwanne", "chukwu", "imela", "ọ dị mma", "o di mma",
        "kedu ka i mere", "agaghi", "ndi igbo", "asụsụ igbo"
    )

    private val HAUSA_MARKERS = listOf(
        "sannu", "ina kwana", "nagode", "lafiya lau", "barka", "yaya dai",
        "ina wuni", "sai an jima", "allah ya saka", "maigida", "hausa",
        "ina gajiya", "ban gane ba", "da kyau"
    )

    private val PIDGIN_MARKERS = listOf(
        "abeg", "wetin", "how far", "no vex", "wahala", "dey", "e don",
        "una", "sabi", "jare", "shey", "abi", "chai", "ehen", "na wa",
        "na so", "na true", "make we", "i no", "no go", "comot", "yarn",
        "padi", "chop", "waka", "nawa", "pidgin", "naija"
    )

    private val NIGERIAN_ENGLISH_MARKERS = listOf(
        "well done", "sorry o", "nigerian english", "lagos", "abuja", "warri",
        "port harcourt", "nepa", "okada", "danfo", "jollof", "suya", "up nepa"
    )

    private val IBIBIO_MARKERS = listOf(
        "mesiere", "abadie", "sosongo", "sọsọñọ", "ibibio", "akwa ibom", "uyo", "mbọk"
    )

    private val EFIK_MARKERS = listOf(
        "mọkọm", "mokom", "idem mfo", "efịk", "efik", "calabar", "abasi", "ndịk"
    )

    private val IJAW_MARKERS = listOf(
        "izon", "ịzọn", "ijaw", "seriye", "ebi", "bayelsa", "nembe", "kalabari"
    )

    private val ITSEKIRI_MARKERS = listOf(
        "itsekiri", "iṣẹkiri", "olu of warri", "agha", "wẹrẹ"
    )

    private val TIV_MARKERS = listOf("msugh", "u ngu nena", "kpishi", "zwa tiv", "gboko")
    private val NUPE_MARKERS = listOf("oku bèè", "oku bee", "yèkó", "yeko", "nupe")
    private val IDOMA_MARKERS = listOf("nmaa", "anya", "idoma", "otukpo")
    private val IGALA_MARKERS = listOf("igala", "ígáláà", "agba", "oloduwa", "awaa")
    private val GBAGYI_MARKERS = listOf("gbagyi", "yamma", "nkwa")
    private val KANURI_MARKERS = listOf("kanuri", "ndawu", "kelewa", "wuse", "yerwa")
    private val FULFULDE_MARKERS = listOf("fulfulde", "jam waali", "jam tan", "useko")
    private val EBIRA_MARKERS = listOf("ebira", "avoro", "okene")
    private val OGONI_MARKERS = listOf("ogoni", "khana", "gokana", "bari baa")

    private val FRENCH_MARKERS = listOf(
        "bonjour", "merci", "salut", "comment ça", "comment ca", "parlez",
        "bonsoir", "oui", "pourquoi", "je suis", "s'il vous", "au revoir"
    )
    private val SPANISH_MARKERS = listOf(
        "hola", "gracias", "buenos días", "buenos dias", "cómo estás", "como estas",
        "por favor", "buenas noches", "hablas español", "muy bien"
    )
    private val PORTUGUESE_MARKERS = listOf(
        "olá", "obrigado", "obrigada", "tudo bem", "bom dia", "boa tarde", "boa noite", "por favor"
    )
    private val GERMAN_MARKERS = listOf(
        "guten tag", "danke", "wie geht", "guten morgen", "hallo", "bitte", "ich bin", "sprechen sie"
    )
    private val ITALIAN_MARKERS = listOf(
        "ciao", "grazie", "buongiorno", "come stai", "per favore", "buonasera"
    )
    private val SWAHILI_MARKERS = listOf(
        "habari", "asante", "jambo", "mambo", "poa", "kiswahili", "shikamoo", "karibu"
    )
    private val TURKISH_MARKERS = listOf("merhaba", "teşekkür", "tesekkur", "nasılsın", "nasilsin", "güle güle")
    private val INDONESIAN_MARKERS = listOf("selamat pagi", "terima kasih", "apa kabar", "bahasa indonesia")
    private val VIETNAMESE_MARKERS = listOf("xin chào", "xin chao", "cảm ơn", "cam on", "tiếng việt")
    private val ZULU_MARKERS = listOf("sawubona", "ngiyabonga", "unjani", "isizulu")
    private val TWI_MARKERS = listOf("akwaaba", "medaase", "ɛte sɛn", "ete sen", "twi")
    private val LATIN_MARKERS = listOf("salve", "quid agis", "carpe diem", "lingua latina", "vale", "gratias tibi")
    private val SIGN_MARKERS = listOf(
        "american sign language", "asl gloss", "nigerian sign language", "nsl gloss", "sign language", "british sign language"
    )
    private val ENGLISH_CORE_MARKERS = listOf(
        "hello", "hi", "hey", "what", "how", "why", "please", "thank", "can you", "tell me",
        "good morning", "good evening", "today", "explain", "translate"
    )

    private fun wordMatch(textLow: String, token: String): Boolean {
        return Regex("""(?i)(?:^|\s|[^\p{L}\p{N}])${Regex.escape(token)}(?:$|\s|[^\p{L}\p{N}])""")
            .containsMatchIn(textLow)
    }

    private fun scoreMarkers(textLow: String, markers: List<String>): Int {
        var score = 0
        for (m in markers) {
            if (wordMatch(textLow, m)) score++
        }
        return score
    }

    fun detectDialectHint(langCode: String, textLow: String): String? {
        return when (langCode) {
            "urh" -> when {
                textLow.contains("okpe") -> "Okpe"
                textLow.contains("uvwie") || textLow.contains("effurun") -> "Uvwie"
                textLow.contains("ughelli") -> "Ughelli"
                textLow.contains("agbon") -> "Agbon"
                textLow.contains("agbarho") -> "Agbarho"
                else -> null
            }
            "pcm" -> when {
                textLow.contains("warri") || textLow.contains("sapele") -> "Warri / Delta"
                textLow.contains("lagos") -> "Lagos"
                textLow.contains("port harcourt") || textLow.contains("ph") -> "Port Harcourt"
                else -> null
            }
            "en-NG" -> when {
                textLow.contains("warri") || textLow.contains("delta") -> "Delta / Warri"
                textLow.contains("lagos") -> "Lagos"
                textLow.contains("abuja") -> "Abuja"
                else -> null
            }
            "en-GB" -> "British"
            "en-US" -> if (textLow.contains("australian")) "Australian" else null
            "ar-SA" -> when {
                textLow.contains("egypt") || textLow.contains("ezayak") -> "Egyptian"
                textLow.contains("gulf") -> "Gulf"
                else -> null
            }
            "es-ES" -> if (textLow.contains("méxico") || textLow.contains("mexico") || textLow.contains("qué onda")) "Latin American" else null
            else -> null
        }
    }

    /**
     * Detects primary human language, regional dialect, and mixed-language code-switching
     * on EVERY turn cleanly, separating Urhobo independently from Yoruba/Igbo/Pidgin/Isoko.
     */
    fun detectLanguageAndDialect(
        rawInput: String,
        settings: VoiceSettingsState = VoiceSettingsState()
    ): LanguageDetectionResult {
        val trimmed = rawInput.trim()
        val low = trimmed.lowercase(Locale.US)

        if (trimmed.isBlank()) {
            val defaultLang = resolveManualOverrideEntry(settings)
                ?: LanguageCapabilityRegistry.getByCode("en-US")!!
            return LanguageDetectionResult(
                primaryLanguage = defaultLang,
                resolvedForResponse = defaultLang,
                manualOverrideActive = !settings.autoSwitchLanguage || !settings.manualLanguageOverrideCode.isNullOrBlank()
            )
        }

        val candidates = mutableListOf<Pair<String, Int>>()

        // 1. Unicode script detectors (instant & high confidence)
        if (Regex("""[\u0600-\u06FF]""").containsMatchIn(trimmed)) candidates += "ar-SA" to 5
        if (Regex("""[\u3040-\u30FF]""").containsMatchIn(trimmed)) candidates += "ja-JP" to 6
        if (Regex("""[\uAC00-\uD7AF]""").containsMatchIn(trimmed)) candidates += "ko-KR" to 6
        if (Regex("""[\u4E00-\u9FFF]""").containsMatchIn(trimmed) && candidates.none { it.first == "ja-JP" }) candidates += "zh-CN" to 5
        if (Regex("""[\u0900-\u097F]""").containsMatchIn(trimmed)) candidates += "hi-IN" to 5
        if (Regex("""[\u0400-\u04FF]""").containsMatchIn(trimmed)) candidates += "ru-RU" to 5
        if (Regex("""[\u1200-\u137F]""").containsMatchIn(trimmed)) candidates += "am-ET" to 5
        if (Regex("""[\u0E00-\u0E7F]""").containsMatchIn(trimmed)) candidates += "th-TH" to 5
        if (Regex("""[\u0370-\u03FF\u1F00-\u1FFF]""").containsMatchIn(trimmed)) candidates += "grc" to 5

        // 2. Explicit Urhobo orthography & unique markers (INDEPENDENT FIRST-CLASS SUPPORT)
        val urhoboStrong = scoreMarkers(low, URHOBO_STRONG_UNIQUE)
        var urhoboScore = scoreMarkers(low, URHOBO_MARKERS) + (urhoboStrong * 2)
        if (trimmed.contains("ẹ") || trimmed.contains("ọ") || trimmed.contains("vh") || trimmed.contains("ghw")) {
            if (urhoboStrong > 0 || low.contains("mw") || low.contains("vw")) {
                urhoboScore += 2
            }
        }
        if (urhoboScore > 0) candidates += "urh" to urhoboScore

        // 3. Other Nigerian languages independently scored
        scoreMarkers(low, ISOKO_MARKERS).takeIf { it > 0 }?.let { candidates += "iso" to (it * 2) }
        scoreMarkers(low, EDO_MARKERS).takeIf { it > 0 }?.let { candidates += "bin" to (it * 2) }
        scoreMarkers(low, YORUBA_MARKERS).takeIf { it > 0 }?.let { candidates += "yo" to (it * 2) }
        scoreMarkers(low, IGBO_MARKERS).takeIf { it > 0 }?.let { s ->
            // Note: 'biko' also appears occasionally in loan usage; strong Urhobo markers keep Urhobo independent
            val adjusted = if (urhoboStrong > 0) (s - 1).coerceAtLeast(0) else s * 2
            if (adjusted > 0) candidates += "ig" to adjusted
        }
        scoreMarkers(low, HAUSA_MARKERS).takeIf { it > 0 }?.let { candidates += "ha" to (it * 2) }
        scoreMarkers(low, PIDGIN_MARKERS).takeIf { it > 0 }?.let { candidates += "pcm" to (it * 2) }
        scoreMarkers(low, NIGERIAN_ENGLISH_MARKERS).takeIf { it > 0 }?.let { candidates += "en-NG" to it }
        scoreMarkers(low, IBIBIO_MARKERS).takeIf { it > 0 }?.let { candidates += "ibb" to (it * 2) }
        scoreMarkers(low, EFIK_MARKERS).takeIf { it > 0 }?.let { candidates += "efi" to (it * 2) }
        scoreMarkers(low, IJAW_MARKERS).takeIf { it > 0 }?.let { candidates += "ijc" to (it * 2) }
        scoreMarkers(low, ITSEKIRI_MARKERS).takeIf { it > 0 }?.let { candidates += "its" to (it * 2) }
        scoreMarkers(low, TIV_MARKERS).takeIf { it > 0 }?.let { candidates += "tiv" to (it * 2) }
        scoreMarkers(low, NUPE_MARKERS).takeIf { it > 0 }?.let { candidates += "nup" to (it * 2) }
        scoreMarkers(low, IDOMA_MARKERS).takeIf { it > 0 }?.let { candidates += "idu" to (it * 2) }
        scoreMarkers(low, IGALA_MARKERS).takeIf { it > 0 }?.let { candidates += "igl" to (it * 2) }
        scoreMarkers(low, GBAGYI_MARKERS).takeIf { it > 0 }?.let { candidates += "gbr" to (it * 2) }
        scoreMarkers(low, KANURI_MARKERS).takeIf { it > 0 }?.let { candidates += "kau" to (it * 2) }
        scoreMarkers(low, FULFULDE_MARKERS).takeIf { it > 0 }?.let { candidates += "fuv" to (it * 2) }
        scoreMarkers(low, EBIRA_MARKERS).takeIf { it > 0 }?.let { candidates += "igb" to (it * 2) }
        scoreMarkers(low, OGONI_MARKERS).takeIf { it > 0 }?.let { candidates += "ogo" to (it * 2) }

        // 4. World, Classical & Signed Languages
        scoreMarkers(low, FRENCH_MARKERS).takeIf { it > 0 }?.let { candidates += "fr-FR" to (it * 2) }
        scoreMarkers(low, SPANISH_MARKERS).takeIf { it > 0 }?.let { candidates += "es-ES" to (it * 2) }
        scoreMarkers(low, PORTUGUESE_MARKERS).takeIf { it > 0 }?.let { candidates += "pt-BR" to (it * 2) }
        scoreMarkers(low, GERMAN_MARKERS).takeIf { it > 0 }?.let { candidates += "de-DE" to (it * 2) }
        scoreMarkers(low, ITALIAN_MARKERS).takeIf { it > 0 }?.let { candidates += "it-IT" to (it * 2) }
        scoreMarkers(low, SWAHILI_MARKERS).takeIf { it > 0 }?.let { candidates += "sw-KE" to (it * 2) }
        scoreMarkers(low, TURKISH_MARKERS).takeIf { it > 0 }?.let { candidates += "tr-TR" to (it * 2) }
        scoreMarkers(low, INDONESIAN_MARKERS).takeIf { it > 0 }?.let { candidates += "id-ID" to (it * 2) }
        scoreMarkers(low, VIETNAMESE_MARKERS).takeIf { it > 0 }?.let { candidates += "vi-VN" to (it * 2) }
        scoreMarkers(low, ZULU_MARKERS).takeIf { it > 0 }?.let { candidates += "zu-ZA" to (it * 2) }
        scoreMarkers(low, TWI_MARKERS).takeIf { it > 0 }?.let { candidates += "ak-GH" to (it * 2) }
        scoreMarkers(low, LATIN_MARKERS).takeIf { it > 0 }?.let { candidates += "la" to (it * 2) }
        scoreMarkers(low, SIGN_MARKERS).takeIf { it > 0 }?.let {
            val signCode = if (low.contains("nigerian")) "nsi" else "ase"
            candidates += signCode to 6
        }

        // Explicit English score for code-switching checks
        val englishHits = scoreMarkers(low, ENGLISH_CORE_MARKERS)
        if (englishHits > 0 && candidates.isNotEmpty() && candidates.none { it.first.startsWith("en") }) {
            candidates += defaultEnglishCode(settings) to englishHits
        }

        val sorted = candidates
            .groupBy { it.first }
            .mapValues { (_, list) -> list.sumOf { it.second } }
            .entries
            .sortedByDescending { it.value }

        val defaultEn = LanguageCapabilityRegistry.getByCode(defaultEnglishCode(settings))!!
        val primaryEntry = sorted.firstOrNull()?.let { LanguageCapabilityRegistry.getOrResolveDynamic(it.key) }
            ?: defaultEn

        val distinctDetected = sorted
            .filter { it.value >= 1 }
            .map { LanguageCapabilityRegistry.getOrResolveDynamic(it.key) }
            .ifEmpty { listOf(primaryEntry) }
            .distinctBy { it.code }

        val isCodeSwitched = distinctDetected.size >= 2

        val manualOverrideEntry = resolveManualOverrideEntry(settings)
        val resolvedEntry = if (manualOverrideEntry != null && (!settings.autoSwitchLanguage || !settings.manualLanguageOverrideCode.isNullOrBlank())) {
            manualOverrideEntry
        } else {
            primaryEntry
        }

        val dialect = detectDialectHint(resolvedEntry.code, low)
        val topScore = sorted.firstOrNull()?.value ?: 1
        val confidence = (0.62f + (topScore * 0.08f)).coerceIn(0.60f, 0.99f)

        return LanguageDetectionResult(
            primaryLanguage = primaryEntry,
            resolvedForResponse = resolvedEntry,
            dialectLabel = dialect,
            confidence = confidence,
            isCodeSwitched = isCodeSwitched,
            detectedLanguages = distinctDetected,
            manualOverrideActive = manualOverrideEntry != null && (!settings.autoSwitchLanguage || !settings.manualLanguageOverrideCode.isNullOrBlank())
        )
    }

    private fun defaultEnglishCode(settings: VoiceSettingsState): String {
        return when (settings.accentLanguage) {
            VoiceAccentLanguage.NIGERIAN_ENGLISH -> "en-NG"
            VoiceAccentLanguage.BRITISH_ENGLISH -> "en-GB"
            else -> "en-US"
        }
    }

    private fun resolveManualOverrideEntry(settings: VoiceSettingsState): LanguageCapabilityEntry? {
        val code = settings.manualLanguageOverrideCode?.trim()?.takeIf { it.isNotBlank() && !it.equals("auto", ignoreCase = true) }
        if (code != null) {
            return LanguageCapabilityRegistry.getOrResolveDynamic(code)
        }
        return when (settings.accentLanguage) {
            VoiceAccentLanguage.AUTO_MULTILINGUAL -> null
            VoiceAccentLanguage.INTERNATIONAL_ENGLISH -> LanguageCapabilityRegistry.getByCode("en-US")
            VoiceAccentLanguage.NIGERIAN_ENGLISH -> LanguageCapabilityRegistry.getByCode("en-NG")
            VoiceAccentLanguage.BRITISH_ENGLISH -> LanguageCapabilityRegistry.getByCode("en-GB")
        }
    }

    /**
     * Builds the Native Pronunciation & Prosody Plan driving both cloud Gemini TTS/Live
     * and offline Android TTS honesty/fallback behavior.
     */
    fun buildPronunciationPlan(
        detection: LanguageDetectionResult,
        isOffline: Boolean = false
    ): NativePronunciationPlan {
        val lang = detection.resolvedForResponse
        val shouldPreferTextOnly = lang.ttsTier == TtsCapabilityTier.TEXT_ONLY_HONEST_FALLBACK

        val honestLimitation = when {
            lang.category == LanguageScopeCategory.SIGNED_LANGUAGE ->
                "${lang.name} uses visual sign gloss & spatial syntax in text; audio speech cannot represent signed movement."
            lang.ttsTier == TtsCapabilityTier.TEXT_ONLY_HONEST_FALLBACK ->
                "Native audio pronunciation is unavailable for ${lang.name}; displaying verified text & phonetics instead."
            isOffline && lang.offlineLocaleTag.isNullOrBlank() ->
                "${lang.name} full native voice requires cloud speech; offline device TTS uses text or closest installed device voice."
            lang.ttsTier == TtsCapabilityTier.CLOUD_GUIDED_TEXT_FALLBACK ->
                "Using guided phonetic prosody for ${lang.name}; if native device audio is limited, full text remains accurate."
            else -> null
        }

        val directive = buildString {
            appendLine("ACTIVE LANGUAGE & NATIVE PRONUNCIATION PLAN:")
            appendLine("- Target Language: ${lang.name} (${lang.nativeName}, BCP-47=${lang.bcp47Tag}, ISO-639-3=${lang.iso639_3}).")
            if (!detection.dialectLabel.isNullOrBlank()) {
                appendLine("- Regional Dialect / Variety: ${detection.dialectLabel}.")
            }
            if (detection.isCodeSwitched && detection.detectedLanguages.size > 1) {
                appendLine("- Code-Switching Detected: User blended ${detection.detectedLanguages.joinToString(" + ") { it.name }}. Respond naturally following their code-switching flow while honoring the primary turn language.")
            }
            appendLine("- Pronunciation & Prosody Rule: ${lang.pronunciationGuidance}")
            if (lang.naturalIdiomHint.isNotBlank()) {
                appendLine("- Natural Cultural Register: ${lang.naturalIdiomHint}")
            }
            appendLine("- Language Switching Mandate: Never stay locked to an older turn's language when the user switches languages on a new turn unless a manual override is selected.")
        }.trim()

        return NativePronunciationPlan(
            language = lang,
            dialectLabel = detection.dialectLabel,
            isCodeSwitched = detection.isCodeSwitched,
            geminiTtsBcp47Tag = lang.geminiTtsBcp47Supported,
            offlineLocaleTag = lang.offlineLocaleTag,
            canSpeakCloudAudio = !shouldPreferTextOnly && !isOffline,
            shouldPreferTextOnly = shouldPreferTextOnly,
            pronunciationSystemDirective = directive,
            honestLimitationNotice = honestLimitation
        )
    }

    val LANGUAGE_QUALITY_SUITES: List<LanguageQualityBenchmarkCase> = listOf(
        LanguageQualityBenchmarkCase("nq_urhobo", "urh", "Agbon", "Migwo! Mavo? Oma mẹ ọyoma, biko kọrọ m ẹmro.", listOf("Urhobo")),
        LanguageQualityBenchmarkCase("nq_yoruba", "yo", "Lagos", "Báwo ni? Ẹ káàárọ̀, ṣé àlàáfíà ni?", listOf("Yoruba")),
        LanguageQualityBenchmarkCase("nq_igbo", "ig", "Owerri", "Kedu ka ị mere? Biko nye m azịza doro anya.", listOf("Igbo")),
        LanguageQualityBenchmarkCase("nq_hausa", "ha", "Kano", "Sannu! Ina kwana? Lafiya lau, nagode sosai.", listOf("Hausa")),
        LanguageQualityBenchmarkCase("nq_pidgin", "pcm", "Warri / Delta", "How far padi, abeg wetin dey happen today? No wahala.", listOf("Pidgin")),
        LanguageQualityBenchmarkCase("nq_ng_english", "en-NG", "Lagos", "Well done! Please explain how jollof rice is cooked in Lagos.", listOf("Nigerian English")),
        LanguageQualityBenchmarkCase("nq_isoko", "iso", "Oleh", "Miguo! Kọvẹ? Oma mẹ whọ rọ.", listOf("Isoko")),
        LanguageQualityBenchmarkCase("nq_edo", "bin", "Benin City", "Kóyo! Úwẹ̀sẹ̀, Oba gha to kpere!", listOf("Edo")),
        LanguageQualityBenchmarkCase("nq_ibibio", "ibb", "Uyo", "Mesiere! Abadie? Sosongo eti-eti.", listOf("Ibibio")),
        LanguageQualityBenchmarkCase("nq_efik", "efi", "Calabar", "Mọkọm! Idem mfo? Sọsọñọ.", listOf("Efik")),
        LanguageQualityBenchmarkCase("nq_code_switch", "urh", null, "Migwo friend, please explain quantum computing in Urhobo and English.", listOf("Urhobo", "English"), isCodeSwitched = true),
        LanguageQualityBenchmarkCase("gq_french", "fr-FR", null, "Bonjour, comment ça va aujourd'hui?", listOf("French")),
        LanguageQualityBenchmarkCase("gq_spanish", "es-ES", null, "Hola, ¿cómo estás? Gracias por ayudarme.", listOf("Spanish")),
        LanguageQualityBenchmarkCase("gq_arabic", "ar-SA", null, "مرحبا كيف حالك اليوم؟", listOf("Arabic")),
        LanguageQualityBenchmarkCase("gq_japanese", "ja-JP", null, "こんにちは、元気ですか？", listOf("Japanese")),
        LanguageQualityBenchmarkCase("gq_hindi", "hi-IN", null, "नमस्ते, आप कैसे हैं?", listOf("Hindi")),
        LanguageQualityBenchmarkCase("gq_swahili", "sw-KE", null, "Habari yako rafiki? Asante sana!", listOf("Swahili"))
    )
}
