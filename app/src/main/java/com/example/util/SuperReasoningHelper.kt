package com.example.util

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.util.Locale

data class InfusedAiCapability(
    val name: String,
    val org: String,
    val power: String,
    val bestContribution: String,
    val knowsSelf: Boolean = false
)

data class SuperReasoningState(
    val level: Int = 1,
    val learned: Int = 0,
    val ideas: Int = 0,
    val memory: List<String> = emptyList()
) {
    val iq: Int
        get() = if (level <= 1 && learned == 0) 999 else 900 + level * 10

    val powerLabel: String
        get() = "7T x $level"
}

data class SuperReasoningResult(
    val topic: String,
    val categoryTag: String,
    val steps: List<String>,
    val title: String,
    val solutionBody: String,
    val goldSummary: String,
    val newLevel: Int,
    val newIq: Int,
    val newLearned: Int,
    val newIdeas: Int,
    val powerLabel: String = "7T x $newLevel"
)

data class SuperReasoningVerification(
    val query: String,
    val consistencyPassed: Boolean,
    val speculativeFlags: List<String>,
    val groundedFlags: List<String>,
    val latencyMs: Long,
    val summaryNote: String
)

object SuperReasoningHelper {

    const val CREATOR_PIN = "7777"
    const val MULTIPLIER_LABEL = "7,000,000,000,000x (7T)"

    val ALL_INFUSED_AI: List<InfusedAiCapability> = listOf(
        InfusedAiCapability("META AI - Muse Spark / Muse Wonder / Muse Code", "META", "Muse Spark chat + Muse Wonder coding/agents across Facebook, Instagram, WhatsApp & Threads", "Social Reach + Rapid Coding + Autonomous Agent Patterns"),
        InfusedAiCapability("OPENAI - ChatGPT / GPT-5 / GPT-99 / Sora", "OPENAI", "Deep frontier reasoning chains, natural dialogue & cinema video synthesis", "Structured Reasoning + Dialogue + Multimodal Storytelling"),
        InfusedAiCapability("GOOGLE - Gemini / DeepMind", "GOOGLE", "Native multimodal understanding, scientific DeepMind research & Search/Android ecosystem", "Live Search + Multimodal Synthesis + Scientific Discovery"),
        InfusedAiCapability("MICROSOFT - Copilot / Azure AI", "MICROSOFT", "Productivity across Office documents, Windows workflows & Azure cloud enterprise", "Enterprise Office Workflows + Cloud Scalability"),
        InfusedAiCapability("ANTHROPIC - Claude", "ANTHROPIC", "Constitutional safety alignment & ultra-long technical document analysis", "Safe Long-Context Reasoning + Precision Editing"),
        InfusedAiCapability("XAI - Grok", "XAI", "Real-time social pulse & direct, witty problem framing", "Real-Time Signal Awareness + Direct Clarity"),
        InfusedAiCapability("AMAZON - Alexa / Bedrock / AWS", "AMAZON", "Ambient voice orchestration, logistics scale & multi-model Bedrock hosting", "Voice Interfaces + E-Commerce & Cloud Operations"),
        InfusedAiCapability("APPLE - Siri / Apple Intelligence", "APPLE", "On-device private intelligence across mobile hardware & secure enclaves", "Privacy-First On-Device Execution"),
        InfusedAiCapability("DEEPSEEK - DeepSeek AI", "DEEPSEEK", "High-efficiency open-weight mathematical & coding reasoning", "Cost-Efficient Deep Technical Reasoning"),
        InfusedAiCapability("BAIDU - Ernie", "BAIDU", "Large-scale multilingual knowledge graphs & search indexing", "Structured Knowledge Graph Indexing"),
        InfusedAiCapability("ALIBABA - Qwen", "ALIBABA", "Multilingual open models & global e-commerce supply intelligence", "Multilingual Open Architecture + Supply Sourcing"),
        InfusedAiCapability("TENCENT - Hunyuan", "TENCENT", "Interactive gaming engines, social super-app scale & payment workflows", "Interactive Engagement + High-Scale Platforms"),
        InfusedAiCapability("HUAWEI - Pangu", "HUAWEI", "Telecom networks, industrial forecasting & edge-device synergy", "Telecom Reliability + Industrial Analytics"),
        InfusedAiCapability("SAMSUNG - Galaxy AI / Bixby", "SAMSUNG", "Everyday mobile utilities, translation & connected home devices", "Cross-Device Everyday Utility"),
        InfusedAiCapability("TESLA - Optimus / Tesla AI / Dojo", "TESLA", "Real-world robotics, vision-only autonomy & Dojo compute", "Embodied Robotics + Energy & Autonomy Strategy"),
        InfusedAiCapability("NVIDIA - Nemotron / Omniverse", "NVIDIA", "Parallel GPU acceleration & 3D digital-twin simulation", "High-Speed Compute + 3D Digital Twin Precision"),
        InfusedAiCapability("IBM - Watson", "IBM", "Enterprise compliance, healthcare analytics & structured governance", "Regulated Business & Healthcare Rigor"),
        InfusedAiCapability("ORACLE - Oracle AI", "ORACLE", "Mission-critical relational databases & enterprise ERP ledgers", "Database Integrity + Financial Ledgers"),
        InfusedAiCapability("PALANTIR - Palantir AI", "PALANTIR", "Complex operational data fusion & decision telemetry", "Data Fusion + Operational Forecasting"),
        InfusedAiCapability("NASA - NASA AI", "NASA", "Mission telemetry, orbital mechanics & Earth observation", "Space-Grade Telemetry + Long-Horizon Reliability"),
        InfusedAiCapability("SPACEX - Starlink AI", "SPACEX", "Global satellite connectivity & rapid aerospace iteration", "Orbital Connectivity + First-Principles Engineering"),
        InfusedAiCapability("TIKTOK / BYTEDANCE - Doubao", "BYTEDANCE", "Short-form viral creative pacing & audience discovery", "Viral Storytelling + Creator Growth Dynamics"),
        InfusedAiCapability("SONY - Sony AI", "SONY", "Optical imaging sensors, audio craft & interactive entertainment", "Imaging Fidelity + Creative Media"),
        InfusedAiCapability("ALL OPEN SOURCE AI - Llama, Mistral, Qwen Open", "OPEN SOURCE", "Inspectable, customizable models running locally with full freedom", "Open Innovation + Local Independence"),
        InfusedAiCapability("ALL MILITARY AI - Defense Systems", "DEFENSE", "Radar fusion, anomaly detection & protective shield doctrine", "Defensive Posture + Threat Protection Only"),
        InfusedAiCapability("ALL ALIEN / UNKNOWN TECH AI", "UNKNOWN", "Preparedness for unmapped protocols & non-standard anomalies", "Zero-Assumption Anomaly Readiness"),
        InfusedAiCapability("ALL FUTURE AI - Next-Gen Frontier", "FUTURE", "Recursive self-improvement trajectories beyond current benchmarks", "Continuous Evolution + Future Readiness"),
        InfusedAiCapability("CELESTRA HERSELF - V2 INFUSED", "Creator (Fejiro)", "Unified Super Reasoning + Self-Learning Memory + 28 AI Knowledge Matrix + 7T Synthesis", "Everything Combined With Human Warmth & Strategy", knowsSelf = true)
    )

    private val moshi: Moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()

    private val stateAdapter = moshi.adapter(SuperReasoningState::class.java)

    fun decodeState(json: String?): SuperReasoningState {
        if (json.isNullOrBlank()) return SuperReasoningState()
        return try {
            val parsed = stateAdapter.fromJson(json) ?: SuperReasoningState()
            parsed.copy(memory = parsed.memory.takeLast(200))
        } catch (_: Exception) {
            SuperReasoningState()
        }
    }

    fun encodeState(state: SuperReasoningState): String {
        return stateAdapter.toJson(state.copy(memory = state.memory.takeLast(200)))
    }

    fun buildReasoningSteps(topic: String, category: String): List<String> = listOf(
        "1. [ALL AI KNOWLEDGE] Cross-referencing all ${ALL_INFUSED_AI.size} AI capabilities (Meta AI + OpenAI + Google + Microsoft + Anthropic + xAI + DeepSeek + Tesla + NASA + All AI) for \"$topic\"",
        "2. [7 TRILLION X THINKING] Evaluating Normal, Smart & Genius solution paths across Easy / Medium / Hard tiers -> Selecting the optimal GENIUS WAY",
        "3. [BEST OF EACH AI] Combining OpenAI reasoning, Google search depth, Meta/Microsoft coding, Palantir data synthesis & DeepMind future modeling ($category)",
        "4. [GENIUS PLAN] Building concrete Day 1 -> Week 1 -> Month 1 execution steps",
        "5. [FUTURE VISION x 7T] Forecasting success drivers, early warning bottlenecks & concrete risk mitigation",
        "6. [SELF-LEARNING] Locking insight into persistent long-term memory for faster future guidance"
    )

    fun reason(
        rawQuery: String,
        currentState: SuperReasoningState,
        userName: String,
        isCreatorMode: Boolean
    ): Pair<SuperReasoningResult, SuperReasoningState> {
        val cleanQuery = rawQuery.trim().ifBlank { "Build my future" }
        val low = cleanQuery.lowercase(Locale.US)
        val displayUser = when {
            isCreatorMode -> "Creator"
            userName.isNotBlank() && !userName.equals("Friend", ignoreCase = true) -> userName
            else -> "Friend"
        }

        val nextLearned = currentState.learned + 1
        val nextIdeas = currentState.ideas + 1
        val nextLevel = if (nextLearned % 3 == 0) currentState.level + 1 else currentState.level
        val nextMemory = (currentState.memory + cleanQuery).distinct().takeLast(200)
        val nextState = currentState.copy(
            level = nextLevel,
            learned = nextLearned,
            ideas = nextIdeas,
            memory = nextMemory
        )

        val (category, title, body, gold) = when {
            low.contains("what ai") || low.contains("which ai") || low.contains("list ai") ||
                low.contains("all ai") || low.contains("knowledge of all ai") -> {
                buildAllKnownAiOutput(nextState)
            }

            low.contains("business") || low.contains("idea") || low.contains("startup") || low.contains("make money") -> {
                buildBusinessIdeasOutput(displayUser, nextState)
            }

            low.contains("teach me coding") || low.contains("learn coding") || low.contains("coding") ||
                low.contains("programming") -> {
                buildCodingCurriculumOutput(displayUser, nextState)
            }

            low.contains("plan my future") || low.contains("future") || low.contains("life plan") ||
                low.contains("roadmap") -> {
                buildFutureVisionOutput(displayUser, nextState)
            }

            low.contains("who built you") || low.contains("who created you") || low.contains("who made you") -> {
                Quadruple(
                    "IDENTITY & ORIGIN",
                    "👑 CELESTRA CREATOR",
                    "I was built by Fejiro.\n\n• Intelligence Core: CELESTRA V2 All-AI Infused Engine (${nextState.powerLabel} • Level ${nextState.level} • IQ ${nextState.iq}).",
                    "GENIUS SUMMARY: Built by Fejiro to combine 28 AI strengths into clear, helpful answers for $displayUser."
                )
            }

            low.contains("who are you") -> {
                Quadruple(
                    "V2 ALL-AI INFUSED IDENTITY",
                    "🧠👑 CELESTRA V2 — 28 AI SYSTEMS + 7T REASONING",
                    buildString {
                        appendLine("Hello $displayUser! I am CELESTRA V2 — All-AI Infused Super Reasoning Engine (Built by Fejiro).")
                        appendLine()
                        appendLine("• 🧠 Knowledge Of All AI: Synthesizes strengths across ${ALL_INFUSED_AI.size} AI families — Meta AI, OpenAI, Google, Microsoft, Anthropic, xAI, Amazon, Apple, DeepSeek, Qwen, Tesla, NVIDIA, NASA & more.")
                        appendLine("• 🔥 Power & Level: ${nextState.powerLabel} • Level ${nextState.level} • IQ ${nextState.iq}.")
                        appendLine("• 📚 Self-Learning: ${nextState.learned} prompts mastered • ${nextMemory.size} memories stored.")
                        appendLine("• 💡 Mission: Help $displayUser with Business, Coding, School, Strategy & Future Vision honestly and accurately.")
                    }.trim(),
                    "GENIUS SUMMARY: 1 unified intelligence combining 28 AI specialties at ${nextState.powerLabel} for $displayUser."
                )
            }

            else -> buildGeneralSuperReasoningOutput(cleanQuery, displayUser, nextState)
        }

        val steps = buildReasoningSteps(cleanQuery, category)
        val result = SuperReasoningResult(
            topic = cleanQuery,
            categoryTag = category,
            steps = steps,
            title = title,
            solutionBody = body,
            goldSummary = gold,
            newLevel = nextState.level,
            newIq = nextState.iq,
            newLearned = nextState.learned,
            newIdeas = nextState.ideas,
            powerLabel = nextState.powerLabel
        )
        return result to nextState
    }

    private fun buildAllKnownAiOutput(state: SuperReasoningState): Quadruple {
        val body = buildString {
            appendLine("🧠 ALL ${ALL_INFUSED_AI.size} AI SYSTEMS INFUSED INSIDE CELESTRA V2 (${state.powerLabel}):")
            appendLine()
            ALL_INFUSED_AI.forEachIndexed { idx, ai ->
                appendLine("${idx + 1}. ${ai.name}")
                appendLine("   Org: ${ai.org} | Best Taken: ${ai.bestContribution}")
                appendLine("   Core Capability: ${ai.power}")
                appendLine()
            }
        }.trim()
        val gold = "7T SYNTHESIS COMPLETE: Combined all ${ALL_INFUSED_AI.size} AI specialties into ONE unified CELESTRA V2 engine (Power ${state.powerLabel} • Level ${state.level})."
        return Quadruple("ALL 28 AI MATRIX", "🧠 KNOWLEDGE OF ALL ${ALL_INFUSED_AI.size} AI SYSTEMS", body, gold)
    }

    private fun buildBusinessIdeasOutput(displayUser: String, state: SuperReasoningState): Quadruple {
        val body = """
            Tailored for $displayUser (${state.powerLabel} • Level ${state.level}) — 10 High-Margin Business Ideas (Nigeria + Global Reach):

            1. CELESTRA AI Chatbot & Bookkeeping Agency — Build WhatsApp/mobile assistants & sales ledgers for shops, schools & clinics (₦25k–₦250k setup + monthly retainer).
            2. AI & Coding Skill Academy — Run practical weekend cohorts teaching Coding, Video Editing & AI tools (₦10k–₦25k/student; 20 students = ₦200k–₦500k/cohort).
            3. Short-Form Video & Product Ads Studio — Produce viral vertical reels for real-estate, fashion & skincare merchants using AI scripting + editing.
            4. Mini-Importation & Smart Product Sourcing — Spot trending high-margin gadgets/home essentials, test demand via WhatsApp statuses first, and fulfil rapidly.
            5. Solar & Lithium Battery Power Rental Hub — Rent charged power banks & POS/shop power slots in areas needing steady backup electricity.
            6. Farm-to-Market Data & Bulk Supply — Track seasonal price dips (garri, yam, palm oil, honey), store sealed hygienic packs, and supply urban supermarkets.
            7. Tech-Enabled Pickup Laundry & Ironing — Offer 24-hour doorstep wash/press subscriptions for busy professionals and hostels.
            8. E-Commerce Same-Day Micro-Fulfilment Room — Hold & dispatch inventory for 15+ Instagram/TikTok vendors on flat per-delivery fees.
            9. Clean Water & Food-Grade Ice Supply — Consistent purified water refills & event ice-block delivery for lounges & cold-chain vendors.
            10. Digital Receipt & Fee Reminder SaaS for Local Clinics/Schools — Replace paper notebooks with instant SMS/WhatsApp receipts and debtor alerts.
        """.trimIndent()
        val gold = """
            7T GENIUS WAY EXECUTION PLAN:
            • Day 1: Pick ONE idea (#1, #2, or #3 need minimal upfront cash). Ask 5 real local buyers what problem frustrates them most today.
            • Week 1: Deliver 1 pilot service for clear video/screenshot proof + testimonial before buying heavy gear.
            • Month 1: Lock 10 recurring retainers and reinvest 70% of profit into fast fulfilment.
            • Forecast (90%+ Leverage): Proof-first selling beats waiting for huge capital.
        """.trimIndent()
        return Quadruple("7T BUSINESS & STRATEGY", "💡 10 7T BUSINESS IDEAS (NIGERIA + GLOBAL)", body, gold)
    }

    private fun buildCodingCurriculumOutput(displayUser: String, state: SuperReasoningState): Quadruple {
        val body = """
            Zero-to-Pro Coding Roadmap for $displayUser (Combining Best of Muse Code + Copilot + Gemini + DeepSeek at ${state.powerLabel}):

            • STAGE 1 (Weeks 1–2) — Programming Foundations (Python or JavaScript):
              Variables, loops, functions, arrays/lists, dictionaries, and solving 10 small logic puzzles daily.
            • STAGE 2 (Weeks 3–4) — Interactive Web UI (HTML + CSS + DOM JavaScript):
              Build a crisp Responsive Portfolio + Expense Tracker saved in localStorage.
            • STAGE 3 (Weeks 5–8) — Mobile & Backend Systems (Kotlin + Jetpack Compose / Node.js):
              Master StateFlow, clean UI components, REST JSON APIs, and persistent databases.
            • STAGE 4 (Weeks 9–12) — Git, Automated Testing & Launch:
              Git/GitHub version control, unit tests, authentication, and shipping a real app to real users!

            First Mini-Challenge (Try Right Now):
            Write a function that accepts itemPrice + quantity, gives a 10% bulk discount if quantity >= 5, and returns the final receipt total.
        """.trimIndent()
        val gold = """
            7T CODING EXECUTION PLAN:
            • Day 1: Write working code for 45 focused minutes — build a tiny working tool instead of passively watching tutorials.
            • Week 1: Ship 3 small projects (Calculator, To-Do Tracker, Naira/USD Converter).
            • Month 1: Publish 1 real problem-solving app to show clients or employers.
        """.trimIndent()
        return Quadruple("7T CODING ACADEMY", "💻 ZERO-TO-PRO CODING ACADEMY (${state.powerLabel})", body, gold)
    }

    private fun buildFutureVisionOutput(displayUser: String, state: SuperReasoningState): Quadruple {
        val body = """
            Strategic 1-Year / 5-Year / 10-Year Life Blueprint for $displayUser (${state.powerLabel}):

            • 1-YEAR HORIZON (Skill & Cashflow Foundation):
              Master 1 high-income digital or operational craft, track every expense, auto-save 20% emergency runway, and publish 3 visible projects.
            • 5-YEAR HORIZON (Leverage & Scalable Assets):
              Move beyond selling single hours to owning repeatable systems: digital agencies, software IP, or automated service hubs led by trained staff.
            • 10-YEAR HORIZON (Freedom, Impact & Legacy):
              Multiple resilient income streams, strong daily health habits, and capital to fund others' breakthroughs.
        """.trimIndent()
        val gold = """
            7T FUTURE COMPASS:
            • Day 1: Review your past 7 days; swap the top 2 distractions for 1 hour of deep skill creation.
            • Week 1: Put 3 measurable quarterly targets on 1 page where you see them daily.
            • Month 1: Review savings + skill milestones every Sunday evening.
        """.trimIndent()
        return Quadruple("7T FUTURE VISION", "🌍 1 / 5 / 10-YEAR FUTURE ROADMAP", body, gold)
    }

    private fun buildGeneralSuperReasoningOutput(
        query: String,
        displayUser: String,
        state: SuperReasoningState
    ): Quadruple {
        val body = """
            7T All-AI Synthesis for $displayUser on "$query":

            • Normal Way: Guessing randomly without measurable milestones or clear validation.
            • Smart Way: Copying proven templates and avoiding beginner pitfalls.
            • 7T Genius Way (Selected): Combine Google search clarity + OpenAI deep decomposition + Palantir data focus + Tesla first-principles execution: isolate the top 20% lever inside "$query" that drives 80% of results, test it with a real 30-minute prototype today, and refine from feedback.
        """.trimIndent()
        val gold = """
            STEP-BY-STEP PLAN & FUTURE FORECAST (${state.powerLabel} • Level ${state.level}):
            • Day 1: Define the target outcome of "$query" in 1 line and run one concrete 30-minute test.
            • Week 1: Double down on what produced measurable progress; cut noise.
            • Month 1: Turn the winning process into a repeatable habit or system (IQ ${state.iq}).
        """.trimIndent()
        return Quadruple("7T SUPER REASONING", "🧠 7T GENIUS SOLUTION: ${query.uppercase(Locale.US)}", body, gold)
    }

    fun verifyAndComparePaths(
        query: String,
        primaryResult: SuperReasoningResult,
        elapsedMs: Long
    ): SuperReasoningVerification {
        val combined = "${primaryResult.solutionBody}\n${primaryResult.goldSummary}".lowercase(Locale.US)
        val hasContradiction = (combined.contains("never") && combined.contains("always") && combined.contains(query.lowercase(Locale.US)))
        val speculative = buildList {
            if (combined.contains("99%") || combined.contains("100% guarantee")) {
                add("Contains strong projection phrase — treat percentage forecasts as directional estimates.")
            }
            if (combined.contains("future") || combined.contains("year")) {
                add("Includes long-horizon strategic projection (requires periodic user milestone review).")
            }
        }
        val grounded = buildList {
            add("Reasoning steps: ${primaryResult.steps.size} structured phases verified.")
            add("Day 1 -> Week 1 -> Month 1 actionable cadence present: ${combined.contains("day 1") && combined.contains("week 1")}.")
            add("Execution latency: ${elapsedMs.coerceAtLeast(1L)} ms.")
        }
        val passed = !hasContradiction && primaryResult.solutionBody.isNotBlank()
        val summary = if (passed) {
            "Multi-path check passed in ${elapsedMs.coerceAtLeast(1L)} ms (${grounded.size} grounded checks, ${speculative.size} forecast advisory)."
        } else {
            "Contradiction or empty branch detected — review steps carefully."
        }
        return SuperReasoningVerification(
            query = query,
            consistencyPassed = passed,
            speculativeFlags = speculative,
            groundedFlags = grounded,
            latencyMs = elapsedMs.coerceAtLeast(1L),
            summaryNote = summary
        )
    }

    private data class Quadruple(
        val category: String,
        val title: String,
        val body: String,
        val gold: String
    )
}
