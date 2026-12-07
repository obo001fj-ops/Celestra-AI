package com.example.data.api

import com.example.domain.ProofItem
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

data class DefensiveResource(
    val id: String,
    val title: String,
    val category: String,
    val description: String,
    val url: String
)

data class DefensivePracticeGuide(
    val id: String,
    val title: String,
    val summary: String,
    val chatPrompt: String
)

data class HackingGlossaryTerm(
    val term: String,
    val definition: String,
    val defenseTip: String
)

private data class CisaKevFeed(
    val vulnerabilities: List<CisaKevEntry> = emptyList()
)

private data class CisaKevEntry(
    val cveID: String = "",
    val vendorProject: String = "",
    val product: String = "",
    val dateAdded: String = "",
    val requiredAction: String = ""
)

private data class NvdResponse(
    val vulnerabilities: List<NvdVulnerabilityWrapper> = emptyList()
)

private data class NvdVulnerabilityWrapper(
    val cve: NvdCveDetail? = null
)

private data class NvdCveDetail(
    val descriptions: List<NvdDescription> = emptyList()
)

private data class NvdDescription(
    val lang: String = "",
    val value: String = ""
)

class DefensiveSecurityClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    val onlineResources: List<DefensiveResource> = listOf(
        DefensiveResource(
            id = "owasp_top10",
            title = "OWASP Top 10 & Cheat Sheets",
            category = "Web App Defense",
            description = "Industry-standard secure coding guides against broken access control, injection, and misconfigurations.",
            url = "https://cheatsheetseries.owasp.org/"
        ),
        DefensiveResource(
            id = "cisa_kev",
            title = "CISA Advisories & KEV Catalog",
            category = "Threat & Patch Defense",
            description = "Official U.S. CISA guidance and Known Exploited Vulnerabilities prioritized for immediate patching.",
            url = "https://www.cisa.gov/known-exploited-vulnerabilities-catalog"
        ),
        DefensiveResource(
            id = "nist_csf",
            title = "NIST Cybersecurity Framework 2.0",
            category = "Risk Governance",
            description = "Core framework to Govern, Identify, Protect, Detect, Respond, and Recover across systems.",
            url = "https://www.nist.gov/cyberframework"
        ),
        DefensiveResource(
            id = "nvd_cve",
            title = "NIST National Vulnerability Database",
            category = "CVE Reference",
            description = "Authoritative repository of publicly disclosed software vulnerabilities, CVSS scores, and vendor fixes.",
            url = "https://nvd.nist.gov/"
        ),
        DefensiveResource(
            id = "cis_controls",
            title = "CIS Critical Security Controls",
            category = "System Hardening",
            description = "Actionable benchmarks and step-by-step hardening checklists for servers, cloud, browsers, and endpoints.",
            url = "https://www.cisecurity.org/controls"
        ),
        DefensiveResource(
            id = "fraud_reporting",
            title = "FTC ReportFraud & FBI IC3",
            category = "Cybercrime Reporting",
            description = "Official government channels to report scams, phishing sites, identity theft, and cybercrime safely.",
            url = "https://reportfraud.ftc.gov/"
        )
    )

    val practiceGuides: List<DefensivePracticeGuide> = listOf(
        DefensivePracticeGuide(
            id = "owasp_guide",
            title = "OWASP Web App Defense",
            summary = "Parameterized queries, strict access checks, CSP headers, and CSRF defense.",
            chatPrompt = "Explain OWASP Top 10 defensive best practices for securing web applications with verified sources."
        ),
        DefensivePracticeGuide(
            id = "cisa_alerts",
            title = "Latest CISA Patch Advisories",
            summary = "Live official known exploited vulnerabilities needing urgent security updates.",
            chatPrompt = "Show the latest CISA known exploited vulnerabilities and defensive patch advice."
        ),
        DefensivePracticeGuide(
            id = "phishing_fraud",
            title = "Phishing & Online Fraud Defense",
            summary = "How to spot spoofed domains, report fraud legitimately, and lock down accounts.",
            chatPrompt = "How do I defend against phishing, scam websites, and online fraud, and where should I report them?"
        ),
        DefensivePracticeGuide(
            id = "mfa_hardening",
            title = "MFA, Passkeys & Endpoint Hardening",
            summary = "Phishing-resistant FIDO2/WebAuthn passkeys, least privilege, backups, and firewalls.",
            chatPrompt = "Give a complete defensive cybersecurity checklist for passwords, MFA, firewalls, and backups."
        )
    )

    val hackingGlossary: List<HackingGlossaryTerm> = listOf(
        HackingGlossaryTerm(
            term = "Botnet",
            definition = "a network of \"zombie\" computers controlled without their owners' knowledge to send spam emails or attack a website.",
            defenseTip = "Keep OS and apps updated, run endpoint anti-malware, and block suspicious outbound traffic."
        ),
        HackingGlossaryTerm(
            term = "Circumvention device",
            definition = "software or hardware designed to bypass digital rights controls and convert electronic media such as DVDs and video games for use on devices other than those originally intended.",
            defenseTip = "Protect software and media with signed firmware, license verification, and hardware attestation."
        ),
        HackingGlossaryTerm(
            term = "DDoS (distributed denial-of-service)",
            definition = "an attack that slows or stops websites by overwhelming them with massive traffic from many compromised computers at once.",
            defenseTip = "Use CDN/WAF traffic scrubbing, rate limiting, Anycast routing, and upstream DDoS mitigation."
        ),
        HackingGlossaryTerm(
            term = "Phishing",
            definition = "fraudulent messages or spoofed websites that trick people into revealing passwords, OTP codes, or financial credentials.",
            defenseTip = "Verify sender domains, use a password manager (auto-fill stops lookalike sites), and enable FIDO2 passkeys."
        ),
        HackingGlossaryTerm(
            term = "Ransomware",
            definition = "malicious software that encrypts files or locks devices and demands payment for a decryption key.",
            defenseTip = "Maintain offline immutable 3-2-1 backups, enforce least privilege, and patch exposed remote services."
        ),
        HackingGlossaryTerm(
            term = "Malware",
            definition = "malicious software—including viruses, worms, spyware, and trojans—created to damage systems or steal data.",
            defenseTip = "Install apps only from verified stores, keep automatic updates active, and scan downloads."
        ),
        HackingGlossaryTerm(
            term = "Social Engineering",
            definition = "manipulating people psychologically into giving away confidential data or bypassing normal security rules.",
            defenseTip = "Confirm urgent money or credential requests via an independent trusted phone channel."
        ),
        HackingGlossaryTerm(
            term = "Trojan Horse",
            definition = "harmful software disguised as a useful or legitimate program to trick a user into running it.",
            defenseTip = "Verify publisher signatures and file hashes before installing unfamiliar executables."
        ),
        HackingGlossaryTerm(
            term = "Zero-Day",
            definition = "a newly discovered software vulnerability with no vendor patch yet available.",
            defenseTip = "Use defense-in-depth (sandboxing, WAF rules, and network segmentation) and apply vendor patches immediately on release."
        )
    )

    fun isSecurityOrDefenseQuery(query: String): Boolean {
        val lower = query.lowercase(Locale.US)
        val keywords = listOf(
            "cybersecurity", "cyber security", "defensive", "cisa", "owasp", "nist",
            "cve-", "nvd", "security best practice", "secure coding", "hardening",
            "phishing", "ransomware", "zero trust", "mfa", "passkey", "firewall",
            "security header", "hsts", "csp", "report fraud", "scam website", "kev",
            "botnet", "ddos", "circumvention device", "hacking terms", "malware", "social engineering"
        )
        return keywords.any { lower.contains(it) }
    }

    suspend fun fetchLiveDefensiveProofs(query: String): List<ProofItem> = withContext(Dispatchers.IO) {
        val lower = query.lowercase(Locale.US)
        val out = mutableListOf<ProofItem>()

        // 1. Live CISA KEV catalog lookup for CVE / CISA / patch / latest vulnerability questions
        if (lower.contains("cisa") || lower.contains("kev") || lower.contains("patch") || lower.contains("vulnerab")) {
            out.addAll(fetchCisaKevItems(query))
        }

        // 2. Live NVD CVE lookup if user mentions a specific CVE ID
        val cveMatch = Regex("""CVE-\d{4}-\d{4,}""", RegexOption.IGNORE_CASE).find(query)
        if (cveMatch != null) {
            out.addAll(fetchNvdCve(cveMatch.value.uppercase(Locale.US)))
        }

        // 3. Authoritative static references matching the topic
        val matchingResources = onlineResources.filter { res ->
            lower.contains("owasp") && res.id.contains("owasp") ||
                lower.contains("nist") && res.id.contains("nist") ||
                lower.contains("cisa") && res.id.contains("cisa") ||
                (lower.contains("fraud") || lower.contains("scam") || lower.contains("phish")) && res.id == "fraud_reporting" ||
                (lower.contains("harden") || lower.contains("cis") || lower.contains("checklist")) && res.id == "cis_controls"
        }
        matchingResources.forEach { res ->
            out.add(
                ProofItem(
                    sourceTitle = res.title,
                    summary = "${res.description} (${res.url})",
                    url = res.url
                )
            )
        }

        if (out.isEmpty()) {
            onlineResources.take(3).forEach { res ->
                out.add(
                    ProofItem(
                        sourceTitle = res.title,
                        summary = "${res.description} (${res.url})",
                        url = res.url
                    )
                )
            }
        }

        out.distinctBy { it.sourceTitle }.take(4)
    }

    private fun fetchCisaKevItems(query: String): List<ProofItem> {
        return try {
            val req = Request.Builder()
                .url("https://www.cisa.gov/sites/default/files/feeds/known_exploited_vulnerabilities.json")
                .addHeader("User-Agent", "CelestraAI/2.0 (Android; contact@celestra.app)")
                .get()
                .build()
            val resp = client.newCall(req).execute()
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful || body.isBlank()) return emptyList()
            parseCisaKevJson(body, query)
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun parseCisaKevJson(jsonBody: String, queryFilter: String = ""): List<ProofItem> {
        return try {
            val adapter = moshi.adapter(CisaKevFeed::class.java)
            val feed = adapter.fromJson(jsonBody) ?: return emptyList()
            val filterTokens = queryFilter.lowercase(Locale.US)
                .split(Regex("\\s+"))
                .filter { it.length > 3 && it !in setOf("show", "latest", "cisa", "defensive", "patch", "advice", "vulnerabilities", "known") }

            val collected = feed.vulnerabilities.mapNotNull { item ->
                if (item.cveID.isBlank()) return@mapNotNull null
                val combined = "${item.cveID} ${item.vendorProject} ${item.product} ${item.requiredAction}".lowercase(Locale.US)
                val matchesFilter = filterTokens.isEmpty() || filterTokens.any { combined.contains(it) }
                if (matchesFilter) {
                    ProofItem(
                        sourceTitle = "CISA KEV: ${item.cveID} (${item.vendorProject} ${item.product})",
                        summary = "Added ${item.dateAdded} — Required Defense: ${item.requiredAction}".trim(),
                        url = "https://nvd.nist.gov/vuln/detail/${item.cveID}"
                    )
                } else null
            }
            collected.takeLast(3).reversed()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun fetchNvdCve(cveId: String): List<ProofItem> {
        return try {
            val encoded = URLEncoder.encode(cveId, "UTF-8")
            val req = Request.Builder()
                .url("https://services.nvd.nist.gov/rest/json/cves/2.0?cveId=$encoded")
                .addHeader("User-Agent", "CelestraAI/2.0 (Android; contact@celestra.app)")
                .get()
                .build()
            val resp = client.newCall(req).execute()
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful || body.isBlank()) return emptyList()

            val adapter = moshi.adapter(NvdResponse::class.java)
            val nvd = adapter.fromJson(body) ?: return emptyList()
            val descText = nvd.vulnerabilities
                .firstOrNull()
                ?.cve
                ?.descriptions
                ?.firstOrNull { it.lang == "en" }
                ?.value
                .orEmpty()
            if (descText.isBlank()) return emptyList()
            listOf(
                ProofItem(
                    sourceTitle = "NVD Official Advisory: $cveId",
                    summary = descText.take(240),
                    url = "https://nvd.nist.gov/vuln/detail/$cveId"
                )
            )
        } catch (_: Exception) {
            emptyList()
        }
    }

    companion object {
        fun buildDefensiveChecklistText(): String {
            return buildString {
                appendLine("Cybersecurity Defensive Best Practices:")
                appendLine("1. Phishing-Resistant MFA: Enable FIDO2/WebAuthn passkeys or hardware security keys and use unique long passphrases via a password manager.")
                appendLine("2. Timely Patching: Prioritize CISA Known Exploited Vulnerabilities (KEV) and enable automatic OS, browser, and dependency updates.")
                appendLine("3. Web App & API Hardening (OWASP): Enforce parameterized SQL queries, output encoding against XSS, strict RBAC/authorization checks, and HTTPS security headers (CSP, HSTS, X-Frame-Options, SameSite cookies).")
                appendLine("4. Least Privilege & Zero Trust: Restrict admin/SSH access, close unused ports, segment networks, and verify every identity and device.")
                appendLine("5. Encrypted Offline Backups: Keep immutable 3-2-1 backups and test recovery regularly against ransomware.")
                appendLine("6. Official Cybercrime Reporting: Report online scams or phishing to https://reportfraud.ftc.gov/ or https://www.ic3.gov/.")
            }.trim()
        }
    }
}
