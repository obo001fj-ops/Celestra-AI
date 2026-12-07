package com.example.domain

enum class SecurityCheckStatus {
    PASS, REVIEW, INFO
}

enum class CyberScanMode(val label: String) {
    AUTO("Auto"),
    WEB("Web (.com / URL)"),
    APP("App (Offline / Device)")
}

data class SecurityFinding(
    val name: String,
    val status: SecurityCheckStatus,
    val details: String,
    val points: Int = -1,
    val maxPoints: Int = 0,
    val plainDescription: String = ""
)

data class SecurityThreatStory(
    val title: String,
    val howHackerInvades: String,
    val solutionSummary: String,
    val fixCode: String
)

data class SecurityGradeInfo(
    val grade: String,
    val label: String
)

data class CodeBreakdownReport(
    val title: String,
    val sizeChars: Int,
    val inlineScripts: Int,
    val externalScripts: Int,
    val forms: Int,
    val httpForms: Int,
    val passwordFields: Int,
    val inputs: Int,
    val iframes: Int,
    val dangerousSinks: Int,
    val httpLinks: Int,
    val cookiesInJs: Int,
    val localStorageUsage: Int,
    val inlineEvents: Int,
    val hardcodedSecrets: Int,
    val hasCspMeta: Boolean,
    val headersFoundCount: Int = 0,
    val liveHeaders: List<Pair<String, String>> = emptyList(),
    val serverBanner: String = "Hidden"
)

data class SecurityReviewSummary(
    val total: Int,
    val passed: Int,
    val needsReview: Int
)

data class SecurityReviewResult(
    val engine: String = "CELESTRA v6.0 - Astrel",
    val target: String,
    val findings: List<SecurityFinding>,
    val summary: SecurityReviewSummary,
    val limitations: String = "This is a defensive security posture review, not a complete penetration test.",
    val isRedirect: Boolean = false,
    val httpStatus: Int? = null,
    val finalUrl: String? = null,
    val serverInfo: String = "Not disclosed",
    val assessedAt: String = "",
    val error: String? = null,
    val scanType: String = "WEB",
    val packageName: String? = null,
    val displayQuery: String = "",
    val resolvedTarget: String = "",
    val targetCategory: String = "",
    val weightedScore: Int? = null,
    val threatStories: List<SecurityThreatStory> = emptyList(),
    val fullHardeningSnippet: String = "",
    val simpleMeaning: String = "",
    val finalVerdict: String = "",
    val modeNote: String = "",
    val codeBreakdown: CodeBreakdownReport? = null
) {
    val postureScore: Int
        get() {
            if (weightedScore != null) return weightedScore.coerceIn(0, 100)
            val evaluated = summary.passed + summary.needsReview
            if (evaluated <= 0) return if (error == null) 100 else 0
            return ((summary.passed * 100f) / evaluated).toInt().coerceIn(0, 100)
        }

    val gradeInfo: SecurityGradeInfo
        get() = when {
            postureScore >= 95 -> SecurityGradeInfo("A+", "FORTRESS")
            postureScore >= 85 -> SecurityGradeInfo("A", "STRONG")
            postureScore >= 70 -> SecurityGradeInfo("B", "GOOD")
            postureScore >= 50 -> SecurityGradeInfo("C", "FAIR")
            postureScore >= 30 -> SecurityGradeInfo("D", "WEAK")
            else -> SecurityGradeInfo("F", "CRITICAL")
        }
}

enum class CyberBubbleKind {
    USER,
    BOT_TEXT,
    BOT_SCORE_CARD,
    BOT_SHORT_TABLE
}

data class CyberChatBubble(
    val id: String = java.util.UUID.randomUUID().toString(),
    val kind: CyberBubbleKind,
    val title: String = "",
    val text: String = "",
    val hint: String = "",
    val codeSnippet: String = "",
    val scanResult: SecurityReviewResult? = null
)

enum class AstrelUnlimitedTab(val label: String) {
    CHAT("💬 Chat"),
    SCAN("🛡️ Scan Site"),
    MEMORY("🧠 My Memory"),
    SANDBOX("🧪 Run Code"),
    VISION("👁️ Vision"),
    MAKE("🎨 Make 3D / Image / Sound")
}

enum class SandboxCodeType(val label: String) {
    HTML("HTML / Website"),
    JS("JavaScript - Run & See Result"),
    CSS("CSS + HTML")
}

data class AstrelSavedCode(
    val id: String = java.util.UUID.randomUUID().toString(),
    val codeType: String,
    val code: String,
    val savedAt: String
)
