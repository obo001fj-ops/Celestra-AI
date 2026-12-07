package com.example.data.api

import com.example.domain.CodeBreakdownReport
import com.example.domain.CyberScanMode
import com.example.domain.SecurityCheckStatus
import com.example.domain.SecurityFinding
import com.example.domain.SecurityReviewResult
import com.example.domain.SecurityReviewSummary
import com.example.domain.SecurityThreatStory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetAddress
import java.net.URI
import java.net.UnknownHostException
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class ParsedCyberScan(
    val target: String,
    val mode: CyberScanMode,
    val scanAllApps: Boolean = false
)

data class NormalizedCyberTarget(
    val domain: String,
    val display: String,
    val category: String,
    val isKnownBrand: Boolean
)

/**
 * CELESTRA v6.0 - UNIVERSAL Scanner - Works For ALL Sites & Apps
 * - Resolves ANY name in the world: banks, fintechs, schools, churches, shops, apps, or companies
 * - Uses instant known-brand mapping, real live web search discovery (DuckDuckGo Lite), and multi-TLD candidate probing
 * - Emits live 4-step progress updates, inspects real TLS + HTTP response headers + HTML/JS DOM source breakdown
 * - Evaluates real live HTTP headers even when bot-challenge pages (403/429) return headers without full HTML
 */
class WebSecurityAuditClient {

    private val publicOnlyDns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val resolved = Dns.SYSTEM.lookup(hostname)
            if (resolved.isEmpty() || resolved.any { addr -> addr.hostAddress?.let { !isPublicIP(it) } != false }) {
                throw UnknownHostException("Local or private network addresses are blocked ($hostname).")
            }
            return resolved
        }
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .dns(publicOnlyDns)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun isPublicIP(ip: String): Boolean {
        val lower = ip.lowercase().trim()

        if (lower.contains(":")) {
            return !(
                lower == "::1" ||
                lower == "::" ||
                lower.startsWith("fc") ||
                lower.startsWith("fd") ||
                lower.startsWith("fe80:")
            )
        }

        val parts = lower.split(".").mapNotNull { it.toIntOrNull() }
        if (parts.size != 4) return false

        val (a, b, _, _) = parts
        return !(
            a == 10 ||
            a == 127 ||
            a == 0 ||
            a >= 224 ||
            (a == 169 && b == 254) ||
            (a == 172 && b in 16..31) ||
            (a == 192 && b == 168)
        )
    }

    suspend fun auditWebsite(
        urlInput: String,
        authorized: Boolean = true,
        allowedHosts: Set<String> = emptySet(),
        requireHostAllowance: Boolean = false,
        onProgressStep: (String) -> Unit = {}
    ): SecurityReviewResult = withContext(Dispatchers.IO) {
        val raw = urlInput.trim()
        val nowTimestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())

        if (!authorized) {
            return@withContext SecurityReviewResult(
                target = raw.ifBlank { "Unknown" },
                findings = emptyList(),
                summary = SecurityReviewSummary(0, 0, 0),
                assessedAt = nowTimestamp,
                error = "Assessment cancelled. Explicit permission ('yes') is required to assess this website.",
                scanType = "WEB"
            )
        }

        if (raw.isBlank()) {
            return@withContext SecurityReviewResult(
                target = "Unknown",
                findings = emptyList(),
                summary = SecurityReviewSummary(0, 0, 0),
                assessedAt = nowTimestamp,
                error = "Please provide an app name, company name, or domain (e.g. opay, outlier.com, gpt4).",
                scanType = "WEB"
            )
        }

        if (raw.startsWith("http://", ignoreCase = true)) {
            return@withContext SecurityReviewResult(
                target = raw,
                findings = emptyList(),
                summary = SecurityReviewSummary(0, 0, 0),
                assessedAt = nowTimestamp,
                error = "Please provide a valid HTTPS website.",
                scanType = "WEB"
            )
        }

        val smart = normalizeSmartTarget(raw)
        onProgressStep("Step 1/4: Finding real website for \"$raw\" ...")
        val hasExplicitProtocol = raw.startsWith("https://", ignoreCase = true)
        val hasExplicitDot = cleanTargetHost(raw).contains(".") && !cleanTargetHost(raw).contains(" ")

        // If user entered an explicit URL/domain or fast known brand, start with it;
        // otherwise search DuckDuckGo Lite dynamically for ANY bank/school/church/company name!
        val primaryDomain = when {
            hasExplicitProtocol -> {
                try {
                    URI(raw).host?.lowercase(Locale.US) ?: smart.domain
                } catch (_: Exception) {
                    smart.domain
                }
            }
            hasExplicitDot || smart.isKnownBrand -> smart.domain
            else -> {
                onProgressStep("🔎 Searching internet for \"$raw\" real website...")
                searchForOfficialDomain(raw) ?: smart.domain
            }
        }

        val initialUri = try {
            URI(if (hasExplicitProtocol) raw else "https://$primaryDomain")
        } catch (_: Exception) {
            return@withContext SecurityReviewResult(
                target = raw,
                findings = emptyList(),
                summary = SecurityReviewSummary(0, 0, 0),
                assessedAt = nowTimestamp,
                error = "Please provide a valid HTTPS website.",
                scanType = "WEB"
            )
        }

        val scheme = initialUri.scheme?.lowercase() ?: ""
        val initialHost = initialUri.host?.lowercase() ?: ""
        if (scheme != "https" || initialHost.isBlank() || !initialHost.contains(".")) {
            return@withContext SecurityReviewResult(
                target = initialHost.ifBlank { raw },
                findings = emptyList(),
                summary = SecurityReviewSummary(0, 0, 0),
                assessedAt = nowTimestamp,
                error = "Please provide a valid HTTPS website.",
                scanType = "WEB"
            )
        }

        if (requireHostAllowance && allowedHosts.isNotEmpty() && !allowedHosts.contains(initialHost)) {
            return@withContext SecurityReviewResult(
                target = initialHost,
                findings = emptyList(),
                summary = SecurityReviewSummary(0, 0, 0),
                assessedAt = nowTimestamp,
                error = "Domain '$initialHost' is not in the authorized assessing list.",
                scanType = "WEB"
            )
        }

        // Build candidate probe list: primary first, plus universal TLD guesses when user typed a generic name
        val candidatesToTry = buildList {
            add(initialHost)
            if (!hasExplicitProtocol && !hasExplicitDot) {
                guessDomainCandidates(raw).forEach { guess ->
                    if (!contains(guess) && (!requireHostAllowance || allowedHosts.isEmpty() || allowedHosts.contains(guess))) {
                        add(guess)
                    }
                }
            }
        }

        var workingHost = initialHost
        var lastErrorMsg: String? = null
        var blockedByPrivateIp = false

        var capturedResponseData: Triple<Int, String, okhttp3.Headers>? = null
        var capturedHandshake: okhttp3.Handshake? = null
        var capturedBody = ""

        for ((index, candidateHost) in candidatesToTry.withIndex()) {
            // SSRF Private IP Guard per candidate
            val addresses = try {
                InetAddress.getAllByName(candidateHost).mapNotNull { it.hostAddress }
            } catch (e: Exception) {
                if (index == 0) {
                    lastErrorMsg = "DNS resolution failed for $candidateHost: ${e.message}"
                }
                if (index == 0 && candidatesToTry.size > 1) {
                    onProgressStep("⚠️ $candidateHost did not respond. Trying other possible domains for \"$raw\" ...")
                }
                continue
            }

            if (addresses.isEmpty() || addresses.any { !isPublicIP(it) }) {
                if (candidatesToTry.size == 1) {
                    blockedByPrivateIp = true
                    break
                }
                continue
            }

            val candidateUrl = if (index == 0 && hasExplicitProtocol) raw else "https://$candidateHost/"
            if (index == 0) {
                onProgressStep("✅ Found: $candidateHost\nStep 2/4: Fetching security code from https://$candidateHost ...")
            } else {
                onProgressStep("Step 2/4: Trying https://$candidateHost ...")
            }

            val request = Request.Builder()
                .url(candidateUrl)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) CELESTRA-Astrel/6.0")
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .get()
                .build()

            try {
                client.newCall(request).execute().use { response ->
                    workingHost = candidateHost
                    capturedHandshake = response.handshake
                    val headers = response.headers
                    val code = response.code
                    val resolvedFinalUrl = response.request.url.toString()
                    val bodyText = try {
                        val contentType = headers["Content-Type"].orEmpty()
                        if (contentType.isBlank() || contentType.contains("html", ignoreCase = true) || contentType.contains("text", ignoreCase = true)) {
                            response.body?.string()?.take(500_000).orEmpty()
                        } else {
                            ""
                        }
                    } catch (_: Exception) {
                        ""
                    }
                    capturedBody = bodyText
                    capturedResponseData = Triple(code, resolvedFinalUrl, headers)
                }
                if (index > 0) {
                    onProgressStep("✅ Found working domain: $workingHost")
                }
                break
            } catch (e: Exception) {
                lastErrorMsg = e.message ?: "Connection failed"
                if (index == 0 && candidatesToTry.size > 1) {
                    onProgressStep("⚠️ $candidateHost did not respond. Trying other possible domains for \"$raw\" ...")
                }
            }
        }

        if (blockedByPrivateIp) {
            return@withContext SecurityReviewResult(
                target = initialHost,
                displayQuery = smart.display,
                resolvedTarget = initialHost,
                targetCategory = smart.category,
                findings = emptyList(),
                summary = SecurityReviewSummary(0, 0, 0),
                assessedAt = nowTimestamp,
                error = "Local or private network addresses are blocked.",
                scanType = "WEB"
            )
        }

        val responseData = capturedResponseData
        if (responseData == null) {
            return@withContext SecurityReviewResult(
                target = workingHost,
                displayQuery = smart.display,
                resolvedTarget = workingHost,
                targetCategory = smart.category,
                findings = emptyList(),
                summary = SecurityReviewSummary(0, 0, 0),
                assessedAt = nowTimestamp,
                error = "Assessment error for $workingHost: ${lastErrorMsg ?: "Check domain and internet connection"}",
                scanType = "WEB"
            )
        }

        try {
            onProgressStep("Step 3/4: Breaking code down, scoring weakness...")
            val (code, resolvedFinalUrl, headers) = responseData
            val hostname = workingHost
            val rawServer = headers["Server"]?.takeIf { it.isNotBlank() }
            val rawPoweredBy = headers["X-Powered-By"]?.takeIf { it.isNotBlank() }
            val serverHeader = rawServer ?: "Not disclosed"
            val serverBannerLabel = rawServer ?: rawPoweredBy ?: "Hidden"
            val liveHeadersCaptured = extractSecurityFirstHeaders(headers)
            val htmlBody = capturedBody

            val codeAnalysis = analyzeCodeBreakdown(
                source = htmlBody,
                fallbackTitle = hostname,
                isSourceCodeMode = false,
                headersFoundCount = headers.size,
                liveHeaders = liveHeadersCaptured,
                serverBanner = serverBannerLabel
            )

            // 1. TLS Encryption (20 pts)
            val (rawTlsPts, rawTlsFinding) = evaluateTls(capturedHandshake)
                val tlsPts = if ((codeAnalysis?.httpForms ?: 0) > 0) (rawTlsPts - 8).coerceAtLeast(0) else rawTlsPts
                val tlsFinding = if ((codeAnalysis?.httpForms ?: 0) > 0) {
                    rawTlsFinding.copy(
                        status = SecurityCheckStatus.REVIEW,
                        details = "${rawTlsFinding.details} Note: Found ${codeAnalysis?.httpForms} insecure http:// form action(s) in HTML.",
                        points = tlsPts
                    )
                } else {
                    rawTlsFinding
                }

                // 2. Content-Security-Policy (10 pts)
                val cspHeader = headers["Content-Security-Policy"]
                val hasAnyCsp = cspHeader != null || (codeAnalysis?.hasCspMeta == true)
                var cspPts = when {
                    !hasAnyCsp -> 0
                    cspHeader?.contains("unsafe-inline", ignoreCase = true) == true ||
                        cspHeader?.contains("unsafe-eval", ignoreCase = true) == true -> 8
                    else -> 10
                }
                if ((codeAnalysis?.dangerousSinks ?: 0) > 0) {
                    cspPts = (cspPts - 2).coerceAtLeast(0)
                }
                val cspFinding = SecurityFinding(
                    name = "Content-Security-Policy",
                    status = if (cspPts == 10) SecurityCheckStatus.PASS else SecurityCheckStatus.REVIEW,
                    details = buildString {
                        append(if (hasAnyCsp) "Content-Security-Policy is present ($cspPts/10)." else "Missing: Content-Security-Policy header.")
                        if ((codeAnalysis?.dangerousSinks ?: 0) > 0) {
                            append(" Detected ${codeAnalysis?.dangerousSinks} eval/innerHTML/document.write pattern(s) in HTML.")
                        }
                    },
                    points = cspPts,
                    maxPoints = 10,
                    plainDescription = "Blocks injected scripts"
                )

                // 3. HSTS Protection (10 pts)
                val hstsHeader = headers["Strict-Transport-Security"]
                val hstsPts = when {
                    hstsHeader == null -> 0
                    hstsHeader.contains("includeSubDomains", ignoreCase = true) -> 10
                    else -> 8
                }
                val hstsFinding = SecurityFinding(
                    name = "HSTS Protection",
                    status = if (hstsPts >= 8) SecurityCheckStatus.PASS else SecurityCheckStatus.REVIEW,
                    details = if (hstsHeader != null) "Strict-Transport-Security header is active." else "Missing: Strict-Transport-Security (HSTS) header.",
                    points = hstsPts,
                    maxPoints = 10,
                    plainDescription = "Forces HTTPS always"
                )

                // 4. Clickjacking Protection (5 pts)
                val xFrameHeader = headers["X-Frame-Options"]
                val hasFrameAncestors = cspHeader?.contains("frame-ancestors", ignoreCase = true) == true
                val framePts = if (xFrameHeader != null || hasFrameAncestors) 5 else 0
                val frameFinding = SecurityFinding(
                    name = "Clickjacking Protection",
                    status = if (framePts == 5) SecurityCheckStatus.PASS else SecurityCheckStatus.REVIEW,
                    details = if (framePts == 5) "Frame embedding restricted (${xFrameHeader ?: "CSP frame-ancestors"})." else "Missing: X-Frame-Options / frame-ancestors protection.",
                    points = framePts,
                    maxPoints = 5,
                    plainDescription = "Stops fake invisible buttons"
                )

                // 5. MIME Protection (5 pts)
                val xContentType = headers["X-Content-Type-Options"]
                val mimePts = if (xContentType?.contains("nosniff", ignoreCase = true) == true) 5 else 0
                val mimeFinding = SecurityFinding(
                    name = "MIME Protection",
                    status = if (mimePts == 5) SecurityCheckStatus.PASS else SecurityCheckStatus.REVIEW,
                    details = if (mimePts == 5) "X-Content-Type-Options: nosniff is enforced." else "Missing: X-Content-Type-Options: nosniff header.",
                    points = mimePts,
                    maxPoints = 5,
                    plainDescription = "Stops file-type trick"
                )

                // 6. Referrer Policy (5 pts)
                val refHeader = headers["Referrer-Policy"]
                val refPts = when {
                    refHeader == null -> 0
                    refHeader.contains("strict", ignoreCase = true) ||
                        refHeader.contains("no-referrer", ignoreCase = true) ||
                        refHeader.contains("same-origin", ignoreCase = true) -> 5
                    else -> 3
                }
                val refFinding = SecurityFinding(
                    name = "Referrer Policy",
                    status = if (refPts >= 5) SecurityCheckStatus.PASS else SecurityCheckStatus.REVIEW,
                    details = if (refHeader != null) "Referrer-Policy set to $refHeader." else "Missing: Referrer-Policy header.",
                    points = refPts,
                    maxPoints = 5,
                    plainDescription = "Stops leaking page URL"
                )

                // 7. Permissions-Policy (5 pts)
                val permHeader = headers["Permissions-Policy"] ?: headers["Feature-Policy"]
                val permPts = if (permHeader != null) 5 else 0
                val permFinding = SecurityFinding(
                    name = "Permissions-Policy",
                    status = if (permPts == 5) SecurityCheckStatus.PASS else SecurityCheckStatus.REVIEW,
                    details = if (permHeader != null) "Permissions-Policy restricts browser hardware APIs." else "Missing: Permissions-Policy header for camera/mic/location.",
                    points = permPts,
                    maxPoints = 5,
                    plainDescription = "Blocks camera / mic / location"
                )

                // 8. Cross-Origin Isolation: COOP + COEP (15 pts)
                val coopHeader = headers["Cross-Origin-Opener-Policy"]
                val coepHeader = headers["Cross-Origin-Embedder-Policy"]
                val coopPts = if (coopHeader != null) 8 else 0
                val coepPts = if (coepHeader != null) 7 else 0
                val isolationPts = coopPts + coepPts
                val isolationFinding = SecurityFinding(
                    name = "Cross-Origin Isolation (COOP + COEP)",
                    status = if (isolationPts == 15) SecurityCheckStatus.PASS else SecurityCheckStatus.REVIEW,
                    details = when {
                        isolationPts == 15 -> "Both COOP and COEP isolation headers are enforced."
                        coopHeader != null -> "COOP present; Cross-Origin-Embedder-Policy (COEP) missing."
                        coepHeader != null -> "COEP present; Cross-Origin-Opener-Policy (COOP) missing."
                        else -> "Missing: Cross-Origin-Opener-Policy and Cross-Origin-Embedder-Policy."
                    },
                    points = isolationPts,
                    maxPoints = 15,
                    plainDescription = "Stops Spectre memory leak"
                )

                // 9. Cookie Security (15 pts)
                val cookies = headers.values("Set-Cookie")
                val (rawCookiePts, rawCookieFinding) = evaluateCookies(cookies)
                val cookiePts = if ((codeAnalysis?.cookiesInJs ?: 0) > 0) (rawCookiePts - 4).coerceAtLeast(0) else rawCookiePts
                val cookieFinding = if ((codeAnalysis?.cookiesInJs ?: 0) > 0) {
                    rawCookieFinding.copy(
                        status = SecurityCheckStatus.REVIEW,
                        details = "${rawCookieFinding.details} Also observed ${codeAnalysis?.cookiesInJs} document.cookie access(es) in client JS.",
                        points = cookiePts
                    )
                } else {
                    rawCookieFinding
                }

                // 10. Server Hardening (10 pts)
                var serverPts = when {
                    rawServer == null && rawPoweredBy == null -> 10
                    rawPoweredBy == null && rawServer != null && !Regex("""\d+\.\d+""").containsMatchIn(rawServer) -> 8
                    else -> 5
                }
                if ((codeAnalysis?.hardcodedSecrets ?: 0) > 0) {
                    serverPts = (serverPts - 4).coerceAtLeast(0)
                }
                val serverFinding = SecurityFinding(
                    name = "Server Hardening",
                    status = if (serverPts >= 8) SecurityCheckStatus.PASS else SecurityCheckStatus.REVIEW,
                    details = buildString {
                        when {
                            rawServer == null && rawPoweredBy == null -> append("Server & X-Powered-By version banners are hidden.")
                            rawPoweredBy == null && rawServer != null && !Regex("""\d+\.\d+""").containsMatchIn(rawServer) ->
                                append("Server reports '$rawServer' without explicit version number.")
                            else -> append("Server banner exposes fingerprint details (${listOfNotNull(rawServer, rawPoweredBy).joinToString(" / ")}).")
                        }
                        if ((codeAnalysis?.hardcodedSecrets ?: 0) > 0) {
                            append(" Warning: Found ${codeAnalysis?.hardcodedSecrets} key/secret pattern(s) in page source.")
                        }
                    },
                    points = serverPts,
                    maxPoints = 10,
                    plainDescription = "Hides server version"
                )

                val allFindings = listOf(
                    tlsFinding,
                    cspFinding,
                    hstsFinding,
                    frameFinding,
                    mimeFinding,
                    refFinding,
                    permFinding,
                    isolationFinding,
                    cookieFinding,
                    serverFinding
                )

                val totalScore = (tlsPts + cspPts + hstsPts + framePts + mimePts + refPts + permPts + isolationPts + cookiePts + serverPts)
                    .coerceIn(0, 100)
                val passedCount = allFindings.count { it.status == SecurityCheckStatus.PASS }
                val reviewCount = allFindings.count { it.status == SecurityCheckStatus.REVIEW }

                val threats = buildWebThreatStories(
                    domain = hostname,
                    isolationPts = isolationPts,
                    permPts = permPts,
                    cookiePts = cookiePts,
                    cspPts = cspPts,
                    serverPts = serverPts,
                    hstsPts = hstsPts,
                    framePts = framePts,
                    hardcodedSecrets = codeAnalysis?.hardcodedSecrets ?: 0
                )

            val modeBanner = when {
                code in 400..499 && htmlBody.isNotBlank() ->
                    "⚠️ LIVE WAF / CHALLENGE RESPONSE (HTTP $code) — CELESTRA found $hostname for \"${smart.display}\" and audited real live TLS + ${headers.size} HTTP headers returned by the edge firewall."
                htmlBody.isNotBlank() ->
                    "✅ UNIVERSAL LIVE FETCH SUCCESS — CELESTRA resolved $hostname for \"${smart.display}\", fetched real security code (${htmlBody.length} chars) + ${headers.size} HTTP headers by itself. Works for ANY site/app."
                else ->
                    "✅ UNIVERSAL LIVE FETCH SUCCESS — CELESTRA resolved $hostname for \"${smart.display}\" and inspected live TLS + ${headers.size} HTTP response headers."
            }

            SecurityReviewResult(
                engine = "CELESTRA v6.0 - Astrel",
                target = hostname,
                findings = allFindings,
                summary = SecurityReviewSummary(
                    total = allFindings.size,
                    passed = passedCount,
                    needsReview = reviewCount
                ),
                httpStatus = code,
                finalUrl = resolvedFinalUrl,
                serverInfo = serverHeader,
                assessedAt = nowTimestamp,
                scanType = "WEB",
                displayQuery = smart.display,
                resolvedTarget = hostname,
                targetCategory = smart.category,
                weightedScore = totalScore,
                threatStories = threats,
                fullHardeningSnippet = FULL_WEB_HARDENING_BLOCK,
                simpleMeaning = buildSimpleHouseMeaning(smart.display, totalScore),
                finalVerdict = buildWebFinalVerdict(smart.display, hostname, totalScore),
                modeNote = modeBanner,
                codeBreakdown = codeAnalysis
            )
        } catch (e: Exception) {
            SecurityReviewResult(
                target = workingHost,
                displayQuery = smart.display,
                resolvedTarget = workingHost,
                targetCategory = smart.category,
                findings = emptyList(),
                summary = SecurityReviewSummary(0, 0, 0),
                assessedAt = nowTimestamp,
                error = "Assessment error: ${e.message ?: "Check domain and internet connection"}",
                scanType = "WEB"
            )
        }
    }

    private fun searchForOfficialDomain(query: String): String? {
        return try {
            val encoded = java.net.URLEncoder.encode("$query official website", "UTF-8")
            val req = Request.Builder()
                .url("https://lite.duckduckgo.com/lite/?q=$encoded")
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) CELESTRA-Astrel/6.0")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val html = resp.body?.string()?.take(200_000).orEmpty()
                extractDuckDuckGoDomain(html)
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * CELESTRA v4.0 — Line-by-line Code Breakdown Scanner ("Scan My Code" tab).
     * Works 100% locally on HTML / JavaScript / Python / SQL / HTTP header configs.
     */
    fun auditPastedCode(rawCode: String): SecurityReviewResult {
        val code = rawCode.trim()
        val nowTimestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())

        if (code.isBlank()) {
            return SecurityReviewResult(
                engine = "CELESTRA v6.0 - Astrel (CODE SCANNER)",
                target = "Your Code",
                findings = emptyList(),
                summary = SecurityReviewSummary(0, 0, 0),
                assessedAt = nowTimestamp,
                error = "Please paste your HTML, JavaScript, Python, or configuration code first.",
                scanType = "CODE"
            )
        }

        val analysis = analyzeCodeBreakdown(code, "Pasted Code", isSourceCodeMode = true)
        val lower = code.lowercase(Locale.US)

        val tlsPts = when {
            analysis.httpForms > 0 || analysis.httpLinks > 0 || lower.contains("http://") -> 8
            lower.contains("https://") -> 20
            else -> 15
        }
        val cspPts = when {
            analysis.hasCspMeta || lower.contains("content-security-policy") -> 10
            analysis.dangerousSinks > 0 || analysis.inlineScripts > 0 -> 3
            else -> 6
        }
        val hstsPts = if (lower.contains("strict-transport-security")) 10 else 0
        val framePts = if (lower.contains("x-frame-options") || lower.contains("frame-ancestors")) 5 else 0
        val mimePts = if (lower.contains("nosniff")) 5 else 0
        val refPts = if (lower.contains("referrer-policy")) 5 else 0
        val permPts = if (lower.contains("permissions-policy")) 5 else 0
        val coopPts = if (lower.contains("cross-origin-opener-policy")) 8 else 0
        val coepPts = if (lower.contains("cross-origin-embedder-policy")) 7 else 0
        val isolationPts = coopPts + coepPts
        val cookiePts = when {
            lower.contains("httponly") && lower.contains("secure") -> 15
            analysis.cookiesInJs > 0 || lower.contains("cookie") -> 7
            else -> 10
        }
        val serverPts = when {
            analysis.hardcodedSecrets > 0 -> 2
            lower.contains("server: hidden") -> 10
            lower.contains("server:") -> 6
            else -> 8
        }

        val findings = listOf(
            SecurityFinding(
                name = "TLS Encryption (HTTPS)",
                status = if (tlsPts >= 15) SecurityCheckStatus.PASS else SecurityCheckStatus.REVIEW,
                details = if (tlsPts < 15) "Found insecure http:// URL or form action in code." else "No insecure http:// scheme leaks detected.",
                points = tlsPts,
                maxPoints = 20,
                plainDescription = "Connection locked?"
            ),
            SecurityFinding(
                name = "Content-Security-Policy",
                status = if (cspPts >= 8) SecurityCheckStatus.PASS else SecurityCheckStatus.REVIEW,
                details = if (analysis.dangerousSinks > 0) "Detected ${analysis.dangerousSinks} dangerous sink(s) (eval/innerHTML/document.write/exec/raw SQL)." else if (cspPts == 10) "CSP rule found in code." else "No Content-Security-Policy directive found in snippet.",
                points = cspPts,
                maxPoints = 10,
                plainDescription = "Blocks injected scripts"
            ),
            SecurityFinding(
                name = "HSTS Protection",
                status = if (hstsPts == 10) SecurityCheckStatus.PASS else SecurityCheckStatus.REVIEW,
                details = if (hstsPts == 10) "Strict-Transport-Security configured." else "Missing Strict-Transport-Security header.",
                points = hstsPts,
                maxPoints = 10,
                plainDescription = "Forces HTTPS always"
            ),
            SecurityFinding(
                name = "Clickjacking Protection",
                status = if (framePts == 5) SecurityCheckStatus.PASS else SecurityCheckStatus.REVIEW,
                details = if (framePts == 5) "X-Frame-Options or frame-ancestors present." else "Missing X-Frame-Options: DENY.",
                points = framePts,
                maxPoints = 5,
                plainDescription = "Stops fake invisible buttons"
            ),
            SecurityFinding(
                name = "MIME Protection",
                status = if (mimePts == 5) SecurityCheckStatus.PASS else SecurityCheckStatus.REVIEW,
                details = if (mimePts == 5) "nosniff MIME lock present." else "Missing X-Content-Type-Options: nosniff.",
                points = mimePts,
                maxPoints = 5,
                plainDescription = "Stops file-type trick"
            ),
            SecurityFinding(
                name = "Referrer Policy",
                status = if (refPts == 5) SecurityCheckStatus.PASS else SecurityCheckStatus.REVIEW,
                details = if (refPts == 5) "Referrer-Policy configured." else "Missing Referrer-Policy header.",
                points = refPts,
                maxPoints = 5,
                plainDescription = "Stops leaking page URL"
            ),
            SecurityFinding(
                name = "Permissions-Policy",
                status = if (permPts == 5) SecurityCheckStatus.PASS else SecurityCheckStatus.REVIEW,
                details = if (permPts == 5) "Permissions-Policy configured." else "Missing Permissions-Policy restrictions.",
                points = permPts,
                maxPoints = 5,
                plainDescription = "Blocks camera / mic / location"
            ),
            SecurityFinding(
                name = "Cross-Origin Isolation (COOP + COEP)",
                status = if (isolationPts == 15) SecurityCheckStatus.PASS else SecurityCheckStatus.REVIEW,
                details = if (isolationPts == 15) "COOP + COEP isolation headers present." else "Missing COOP / COEP cross-origin isolation.",
                points = isolationPts,
                maxPoints = 15,
                plainDescription = "Stops Spectre memory leak"
            ),
            SecurityFinding(
                name = "Cookie Security",
                status = if (cookiePts >= 10) SecurityCheckStatus.PASS else SecurityCheckStatus.REVIEW,
                details = if (analysis.cookiesInJs > 0) "Client JS reads/writes document.cookie (${analysis.cookiesInJs}x)." else "Verify Secure, HttpOnly, SameSite=Strict on session cookies.",
                points = cookiePts,
                maxPoints = 15,
                plainDescription = "Stops session hijack"
            ),
            SecurityFinding(
                name = "Secrets & Server Hardening",
                status = if (serverPts >= 8) SecurityCheckStatus.PASS else SecurityCheckStatus.REVIEW,
                details = if (analysis.hardcodedSecrets > 0) "CRITICAL: Found ${analysis.hardcodedSecrets} hardcoded API key, secret, or password literal(s)!" else "No hardcoded API keys/passwords detected in snippet.",
                points = serverPts,
                maxPoints = 10,
                plainDescription = "No leaked keys or version banners"
            )
        )

        val totalScore = (tlsPts + cspPts + hstsPts + framePts + mimePts + refPts + permPts + isolationPts + cookiePts + serverPts)
            .coerceIn(0, 100)
        val passedCount = findings.count { it.status == SecurityCheckStatus.PASS }
        val reviewCount = findings.count { it.status == SecurityCheckStatus.REVIEW }

        val threats = buildWebThreatStories(
            domain = "your app/code",
            isolationPts = isolationPts,
            permPts = permPts,
            cookiePts = cookiePts,
            cspPts = cspPts,
            serverPts = serverPts,
            hstsPts = hstsPts,
            framePts = framePts,
            hardcodedSecrets = analysis.hardcodedSecrets
        )

        return SecurityReviewResult(
            engine = "CELESTRA v6.0 - Astrel (CODE SCANNER)",
            target = "Your Pasted Code",
            findings = findings,
            summary = SecurityReviewSummary(
                total = findings.size,
                passed = passedCount,
                needsReview = reviewCount
            ),
            limitations = "Static line-by-line AST/regex security analysis of pasted code (${code.length} characters).",
            serverInfo = "${code.length} chars • ${code.lines().size} line(s)",
            assessedAt = nowTimestamp,
            scanType = "CODE",
            displayQuery = "Pasted Code",
            resolvedTarget = "Source Analysis (${code.lines().size} lines)",
            targetCategory = "Code Breakdown & Secret Scan",
            weightedScore = totalScore,
            threatStories = threats,
            fullHardeningSnippet = FULL_WEB_HARDENING_BLOCK,
            simpleMeaning = buildSimpleHouseMeaning("Your Code", totalScore),
            finalVerdict = if (totalScore >= 70 && analysis.hardcodedSecrets == 0 && analysis.dangerousSinks == 0) {
                "YES, your code avoids common leaks ($totalScore/100). Add the missing server security headers below for full fortress protection."
            } else {
                "BE CAREFUL. CELESTRA found open risks in your code (${analysis.hardcodedSecrets} leaked secret(s), ${analysis.dangerousSinks} dangerous function(s), ${analysis.httpForms} HTTP form(s)). Fix the red threat boxes before deploying."
            },
            modeNote = "✅ CODE BREAKDOWN MODE — CELESTRA analyzed your pasted code line by line.",
            codeBreakdown = analysis
        )
    }

    private fun evaluateTls(handshake: okhttp3.Handshake?): Pair<Int, SecurityFinding> {
        if (handshake == null) {
            return 0 to SecurityFinding(
                name = "TLS Encryption (HTTPS)",
                status = SecurityCheckStatus.REVIEW,
                details = "No TLS handshake details were observed.",
                points = 0,
                maxPoints = 20,
                plainDescription = "Connection locked?"
            )
        }
        val tlsName = handshake.tlsVersion.javaName
        val cert = handshake.peerCertificates.firstOrNull() as? X509Certificate
        val expiryStr = cert?.notAfter?.let {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(it)
        } ?: "Unknown"
        val isTls13 = tlsName == "TLSv1.3"
        val isTls12 = tlsName == "TLSv1.2"
        val isExpired = cert?.notAfter?.before(Date()) == true
        val pts = when {
            isExpired -> 6
            isTls13 -> 20
            isTls12 -> 18
            else -> 10
        }
        val status = if (!isExpired && (isTls13 || isTls12)) SecurityCheckStatus.PASS else SecurityCheckStatus.REVIEW
        return pts to SecurityFinding(
            name = "TLS Encryption (HTTPS)",
            status = status,
            details = "$tlsName active (${handshake.cipherSuite.javaName}), valid until $expiryStr.",
            points = pts,
            maxPoints = 20,
            plainDescription = "Connection locked?"
        )
    }

    private fun evaluateCookies(cookies: List<String>): Pair<Int, SecurityFinding> {
        if (cookies.isEmpty()) {
            return 13 to SecurityFinding(
                name = "Cookie Security",
                status = SecurityCheckStatus.INFO,
                details = "No Set-Cookie headers sent on initial public page load (low cookie exposure).",
                points = 13,
                maxPoints = 15,
                plainDescription = "Stops session hijack"
            )
        }
        var secureCount = 0
        var httpOnlyCount = 0
        var sameSiteCount = 0
        cookies.forEach { cookie ->
            if (Regex(""";\s*secure""", RegexOption.IGNORE_CASE).containsMatchIn(cookie)) secureCount++
            if (Regex(""";\s*httponly""", RegexOption.IGNORE_CASE).containsMatchIn(cookie)) httpOnlyCount++
            if (Regex(""";\s*samesite=""", RegexOption.IGNORE_CASE).containsMatchIn(cookie)) sameSiteCount++
        }
        val allPass = secureCount == cookies.size && httpOnlyCount == cookies.size && sameSiteCount == cookies.size
        val partialPass = secureCount > 0 || httpOnlyCount > 0 || sameSiteCount > 0
        val pts = when {
            allPass -> 15
            partialPass -> 10
            else -> 4
        }
        return pts to SecurityFinding(
            name = "Cookie Security",
            status = if (allPass) SecurityCheckStatus.PASS else SecurityCheckStatus.REVIEW,
            details = if (allPass) {
                "All ${cookies.size} cookie(s) enforce Secure, HttpOnly, and SameSite flags."
            } else {
                "Observed ${cookies.size} cookie(s): some lack Secure, HttpOnly, or SameSite attributes."
            },
            points = pts,
            maxPoints = 15,
            plainDescription = "Stops session hijack"
        )
    }

    private fun buildWebThreatStories(
        domain: String,
        isolationPts: Int,
        permPts: Int,
        cookiePts: Int,
        cspPts: Int,
        serverPts: Int,
        hstsPts: Int,
        framePts: Int,
        hardcodedSecrets: Int = 0
    ): List<SecurityThreatStory> {
        val stories = mutableListOf<SecurityThreatStory>()
        if (hardcodedSecrets > 0) {
            stories += SecurityThreatStory(
                title = "THREAT: Leaked API Key / Hardcoded Secret ($hardcodedSecrets found)",
                howHackerInvades = "1. Attacker opens View Source or DevTools (or scans your repo).\n2. Sees hardcoded API key, token, or password directly inside code.\n3. Uses the leaked key to call your backend, steal user data, or drain billing.",
                solutionSummary = "Remove secrets from client/source code immediately. Move them to server environment variables and rotate the old key.",
                fixCode = "// Remove key from frontend. Use backend proxy + env variable:\nconst apiKey = process.env.API_KEY; // server only\n// Rotate old key immediately in dashboard"
            )
        }
        if (isolationPts < 15) {
            stories += SecurityThreatStory(
                title = "THREAT: Cross-Origin Leak / Spectre Attack",
                howHackerInvades = "1. Hacker sends you a link to an evil site.\n2. You open the evil site in one tab and $domain in another.\n3. Because COOP/COEP is missing ($isolationPts/15), the evil site measures timing and probes memory/tokens.\n4. Attacker infers sensitive session data over time.",
                solutionSummary = "Add COOP and COEP headers so browsers isolate tabs strictly.",
                fixCode = "Cross-Origin-Opener-Policy: same-origin\nCross-Origin-Embedder-Policy: require-corp"
            )
        }
        if (permPts < 5) {
            stories += SecurityThreatStory(
                title = "THREAT: Camera / Microphone / Location Abuse",
                howHackerInvades = "1. Hacker hides code inside an ad or third-party script.\n2. Code asks browser for camera, mic, or location.\n3. Because Permissions-Policy is missing, the browser does not auto-block.\n4. Attacker tracks location or tries to enable permissions.",
                solutionSummary = "Explicitly disable hardware APIs your site does not need.",
                fixCode = "Permissions-Policy: camera=(), microphone=(), geolocation=()"
            )
        }
        if (cookiePts < 15) {
            stories += SecurityThreatStory(
                title = "THREAT: Session Hijacking - Stealing Your Login",
                howHackerInvades = "1. You login on public Wi-Fi or an untrusted network.\n2. Without Secure + HttpOnly + SameSite, cookies can be read or replayed.\n3. Hacker pastes your session cookie into his browser.\n4. He is now logged in as YOU (for money apps, balances and transfers are exposed).",
                solutionSummary = "Lock cookies so JavaScript and cross-site requests cannot touch them.",
                fixCode = "Set-Cookie: session=YOUR_ID; Secure; HttpOnly; SameSite=Strict; Path=/; Max-Age=3600"
            )
        }
        if (cspPts < 10) {
            stories += SecurityThreatStory(
                title = "THREAT: XSS - Fake Login Page Injection",
                howHackerInvades = "1. Hacker finds an unfiltered input or dangerous eval/innerHTML/document.write sink.\n2. Injects a script showing a fake \"$domain Login\" form.\n3. User types password into the fake overlay.\n4. Credentials are sent straight to the hacker.",
                solutionSummary = "Restrict scripts via CSP and never pass user input to eval(), innerHTML, or document.write().",
                fixCode = "Content-Security-Policy: default-src 'self'; script-src 'self'; object-src 'none'\n// Never use eval(), innerHTML with user input, or document.write()"
            )
        }
        if (hstsPts < 10) {
            stories += SecurityThreatStory(
                title = "THREAT: HTTPS Downgrade / SSL Stripping",
                howHackerInvades = "1. User visits $domain over plain http:// on public Wi-Fi.\n2. Attacker intercepts the first unencrypted request.\n3. Without Strict-Transport-Security + includeSubDomains, downgrade attacks are easier.",
                solutionSummary = "Enforce HSTS across all subdomains and submit for preload.",
                fixCode = "Strict-Transport-Security: max-age=31536000; includeSubDomains; preload"
            )
        }
        if (framePts < 5) {
            stories += SecurityThreatStory(
                title = "THREAT: Clickjacking / Invisible Button Trap",
                howHackerInvades = "1. Hacker puts $domain inside an invisible <iframe> on his site.\n2. Places a fake 'WIN PRIZE' button directly on top.\n3. Clicking the fake button secretly clicks an action inside hidden $domain.",
                solutionSummary = "Block framing from all external sites.",
                fixCode = "X-Frame-Options: DENY\nContent-Security-Policy: frame-ancestors 'none'"
            )
        }
        if (serverPts < 10) {
            stories += SecurityThreatStory(
                title = "THREAT: Server Fingerprinting",
                howHackerInvades = "1. Hacker inspects Server/X-Powered-By headers on $domain.\n2. Searches for exact version CVEs (e.g. nginx 1.18).\n3. Targets only known software holes.",
                solutionSummary = "Hide server software and framework version banners.",
                fixCode = "Server: hidden\nX-Powered-By: hidden"
            )
        }
        return stories
    }

    companion object {
        const val FULL_WEB_HARDENING_BLOCK =
            "Strict-Transport-Security: max-age=31536000; includeSubDomains; preload\n" +
                "Content-Security-Policy: default-src 'self'; script-src 'self'; object-src 'none'; frame-ancestors 'none'\n" +
                "X-Frame-Options: DENY\n" +
                "X-Content-Type-Options: nosniff\n" +
                "Referrer-Policy: strict-origin-when-cross-origin\n" +
                "Permissions-Policy: camera=(), microphone=(), geolocation=()\n" +
                "Cross-Origin-Opener-Policy: same-origin\n" +
                "Cross-Origin-Embedder-Policy: require-corp\n" +
                "Set-Cookie: Secure; HttpOnly; SameSite=Strict"

        const val SAMPLE_VULNERABLE_CODE =
            "<form action=\"http://site.com/login\" method=\"POST\">\n" +
                "  <input type=\"text\" name=\"email\">\n" +
                "  <input type=\"password\" name=\"password\">\n" +
                "</form>\n" +
                "<script>\n" +
                "  const api_key = \"sk_live_sample_secret_123456\";\n" +
                "  document.write(location.hash);\n" +
                "  localStorage.setItem(\"token\", document.cookie);\n" +
                "</script>"

        fun extractSecurityFirstHeaders(headers: okhttp3.Headers, limit: Int = 12): List<Pair<String, String>> {
            val priorityNames = listOf(
                "strict-transport-security",
                "content-security-policy",
                "x-frame-options",
                "x-content-type-options",
                "referrer-policy",
                "permissions-policy",
                "cross-origin-opener-policy",
                "cross-origin-embedder-policy",
                "server",
                "x-powered-by",
                "set-cookie",
                "content-type"
            )
            val result = mutableListOf<Pair<String, String>>()
            val addedKeys = mutableSetOf<String>()
            fun sanitizeHeaderValue(name: String, value: String): String {
                val cleaned = if (name.equals("set-cookie", ignoreCase = true)) {
                    val cookieKey = value.substringBefore("=").trim()
                    val attrs = value.substringAfter(";", "")
                    if (attrs.isNotBlank()) "$cookieKey=[redacted];$attrs" else "$cookieKey=[redacted]"
                } else {
                    value
                }
                return if (cleaned.length > 110) cleaned.take(107) + "..." else cleaned
            }

            priorityNames.forEach { pri ->
                headers.names().firstOrNull { it.equals(pri, ignoreCase = true) }?.let { actualName ->
                    val valStr = headers.values(actualName).joinToString(", ")
                    if (valStr.isNotBlank()) {
                        result += actualName.lowercase(Locale.US) to sanitizeHeaderValue(actualName, valStr)
                        addedKeys += actualName.lowercase(Locale.US)
                    }
                }
            }
            for (name in headers.names()) {
                if (result.size >= limit) break
                val lower = name.lowercase(Locale.US)
                if (addedKeys.contains(lower)) continue
                val valStr = headers.values(name).joinToString(", ")
                if (valStr.isNotBlank()) {
                    result += lower to sanitizeHeaderValue(name, valStr)
                    addedKeys += lower
                }
            }
            return result.take(limit)
        }

        fun analyzeCodeBreakdown(
            source: String,
            fallbackTitle: String,
            isSourceCodeMode: Boolean = false,
            headersFoundCount: Int = 0,
            liveHeaders: List<Pair<String, String>> = emptyList(),
            serverBanner: String = "Hidden"
        ): CodeBreakdownReport {
            val lower = source.lowercase(Locale.US)
            val titleMatch = Regex("""<title>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                .find(source)?.groupValues?.getOrNull(1)?.trim()?.take(80)

            val inlineScripts = Regex("""<script(?![^>]*src=)""", RegexOption.IGNORE_CASE).findAll(source).count()
            val externalScripts = Regex("""<script[^>]*src=""", RegexOption.IGNORE_CASE).findAll(source).count()
            val forms = Regex("""<form\b""", RegexOption.IGNORE_CASE).findAll(source).count()
            val httpForms = if (isSourceCodeMode) {
                Regex("""action\s*=\s*["']http:|http://""", RegexOption.IGNORE_CASE).findAll(source).count()
            } else {
                Regex("""action\s*=\s*["']http:""", RegexOption.IGNORE_CASE).findAll(source).count()
            }
            val passwordFields = Regex("""type\s*=\s*["']password["']""", RegexOption.IGNORE_CASE).findAll(source).count()
            val inputs = Regex("""<input\b""", RegexOption.IGNORE_CASE).findAll(source).count()
            val iframes = Regex("""<iframe\b""", RegexOption.IGNORE_CASE).findAll(source).count()
            val dangerousSinks = if (isSourceCodeMode) {
                Regex("""eval\s*\(|innerHTML\s*=|document\.write|outerHTML\s*=|exec\s*\(|os\.system|subprocess|SELECT\s+.*\s+FROM""", RegexOption.IGNORE_CASE)
                    .findAll(source).count()
            } else {
                Regex("""eval\s*\(|innerHTML\s*=|document\.write|outerHTML\s*=""", RegexOption.IGNORE_CASE)
                    .findAll(source).count()
            }
            val httpLinks = Regex("""src\s*=\s*["']http:""", RegexOption.IGNORE_CASE).findAll(source).count()
            val cookiesInJs = Regex("""document\.cookie""", RegexOption.IGNORE_CASE).findAll(source).count()
            val localStorageUsage = Regex("""localStorage|sessionStorage""", RegexOption.IGNORE_CASE).findAll(source).count()
            val inlineEvents = Regex("""onerror\s*=|onclick\s*=|onload\s*=""", RegexOption.IGNORE_CASE).findAll(source).count()
            val hardcodedSecrets = if (isSourceCodeMode) {
                Regex("""(?:api[_-]?key|secret[_-]?key?|password|passwd|auth[_-]?token)\s*[:=]\s*["'][^"']{4,}["']""", RegexOption.IGNORE_CASE)
                    .findAll(source).count()
            } else {
                Regex("""api[_-]?key\s*[:=]\s*["'][^"']{10,}["']""", RegexOption.IGNORE_CASE)
                    .findAll(source).count()
            }

            return CodeBreakdownReport(
                title = titleMatch?.takeIf { it.isNotBlank() } ?: fallbackTitle,
                sizeChars = source.length,
                inlineScripts = inlineScripts,
                externalScripts = externalScripts,
                forms = forms,
                httpForms = httpForms,
                passwordFields = passwordFields,
                inputs = inputs,
                iframes = iframes,
                dangerousSinks = dangerousSinks,
                httpLinks = httpLinks,
                cookiesInJs = cookiesInJs,
                localStorageUsage = localStorageUsage,
                inlineEvents = inlineEvents,
                hardcodedSecrets = hardcodedSecrets,
                hasCspMeta = lower.contains("content-security-policy"),
                headersFoundCount = headersFoundCount,
                liveHeaders = liveHeaders,
                serverBanner = serverBanner
            )
        }

        private val BRAND_DOMAIN_MAP: Map<String, Pair<String, String>> = mapOf(
            // Nigerian Fintech / Apps & Banks
            "opay" to ("opay.com" to "Fintech / Money App"),
            "opay app" to ("opay.com" to "Fintech / Money App"),
            "opay digital" to ("opay.com" to "Fintech / Money App"),
            "palmpay" to ("palmpay.com" to "Fintech / Money App"),
            "palm pay" to ("palmpay.com" to "Fintech / Money App"),
            "moniepoint" to ("moniepoint.com" to "Fintech / Money App"),
            "monie point" to ("moniepoint.com" to "Fintech / Money App"),
            "kuda" to ("kuda.com" to "Bank App"),
            "kuda bank" to ("kuda.com" to "Bank App"),
            "piggyvest" to ("piggyvest.com" to "Fintech / Savings App"),
            "piggy vest" to ("piggyvest.com" to "Fintech / Savings App"),
            "flutterwave" to ("flutterwave.com" to "Fintech / Payments"),
            "paystack" to ("paystack.com" to "Fintech / Payments"),
            "gtb" to ("gtbank.com" to "Bank App"),
            "gtbank" to ("gtbank.com" to "Bank App"),
            "access bank" to ("accessbankplc.com" to "Bank App"),
            "first bank" to ("firstbanknigeria.com" to "Bank App"),
            "zenith" to ("zenithbank.com" to "Bank App"),
            "jumia" to ("jumia.com.ng" to "E-Commerce"),
            "konga" to ("konga.com" to "E-Commerce"),

            // Global Apps & AI Platforms
            "gpt4" to ("chatgpt.com" to "AI App"),
            "gpt-4" to ("chatgpt.com" to "AI App"),
            "chatgpt" to ("chatgpt.com" to "AI App"),
            "chat gpt" to ("chatgpt.com" to "AI App"),
            "openai" to ("openai.com" to "AI Platform"),
            "google play store" to ("play.google.com" to "App Store"),
            "play store" to ("play.google.com" to "App Store"),
            "google play" to ("play.google.com" to "App Store"),
            "app store" to ("apps.apple.com" to "App Store"),
            "apple store" to ("apps.apple.com" to "App Store"),
            "facebook" to ("facebook.com" to "Social App"),
            "fb" to ("facebook.com" to "Social App"),
            "instagram" to ("instagram.com" to "Social App"),
            "ig" to ("instagram.com" to "Social App"),
            "whatsapp" to ("whatsapp.com" to "Messaging App"),
            "whats app" to ("whatsapp.com" to "Messaging App"),
            "tiktok" to ("tiktok.com" to "Social Video App"),
            "telegram" to ("telegram.org" to "Messaging App"),
            "snapchat" to ("snapchat.com" to "Social App"),
            "x" to ("x.com" to "Social App"),
            "twitter" to ("x.com" to "Social App"),
            "youtube" to ("youtube.com" to "Video Platform"),
            "netflix" to ("netflix.com" to "Streaming App"),
            "amazon" to ("amazon.com" to "E-Commerce & Cloud"),
            "google" to ("google.com" to "Search & Cloud"),
            "gmail" to ("mail.google.com" to "Email App"),
            "github" to ("github.com" to "Developer Platform"),
            "outlier" to ("outlier.com" to "AI Work Platform"),
            "outlier.com" to ("outlier.com" to "AI Work Platform"),
            "datanotation" to ("datanotation.com" to "AI Data Platform"),
            "datanotation.com" to ("datanotation.com" to "AI Data Platform"),
            "dataanotion" to ("dataanotion.com" to "Web Platform"),
            "dataanotion.com" to ("dataanotion.com" to "Web Platform"),
            "binance" to ("binance.com" to "Crypto Exchange"),
            "spotify" to ("spotify.com" to "Music Streaming"),
            "uber" to ("uber.com" to "Ride-Hailing App"),
            "bolt" to ("bolt.eu" to "Ride-Hailing App"),
            "jamb" to ("jamb.gov.ng" to "Education / Exam Portal"),
            "access" to ("accessbankplc.com" to "Bank App"),
            "temu" to ("temu.com" to "E-Commerce App"),
            "shein" to ("shein.com" to "Fashion / E-Commerce"),
            "dangote" to ("dangote.com" to "Enterprise / Conglomerate")
        )

        private val DOMAIN_CATEGORIES = mapOf(
            "opay.com" to "Fintech / Money App",
            "palmpay.com" to "Fintech / Money App",
            "moniepoint.com" to "Fintech / Money App",
            "kuda.com" to "Bank App",
            "piggyvest.com" to "Fintech / Savings App",
            "flutterwave.com" to "Fintech / Payments",
            "paystack.com" to "Fintech / Payments",
            "gtbank.com" to "Bank App",
            "accessbankplc.com" to "Bank App",
            "firstbanknigeria.com" to "Bank App",
            "zenithbank.com" to "Bank App",
            "github.com" to "Developer Platform",
            "chatgpt.com" to "AI App",
            "openai.com" to "AI Platform",
            "play.google.com" to "App Store",
            "apps.apple.com" to "App Store",
            "outlier.com" to "AI Work Platform",
            "datanotation.com" to "AI Data Platform",
            "dataanotion.com" to "Web Platform",
            "jamb.gov.ng" to "Education / Exam Portal",
            "temu.com" to "E-Commerce App",
            "shein.com" to "Fashion / E-Commerce",
            "dangote.com" to "Enterprise / Conglomerate",
            "binance.com" to "Crypto Exchange",
            "netflix.com" to "Streaming App"
        )

        fun cleanTargetHost(raw: String): String {
            return raw.trim()
                .lowercase(Locale.US)
                .replace(Regex("""^https?://""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""^www\.""", RegexOption.IGNORE_CASE), "")
                .substringBefore("/")
                .substringBefore("?")
                .trimEnd('.', ',', ';', ')', '!', '?')
                .trim()
        }

        fun guessDomainCandidates(rawInput: String): List<String> {
            val cleaned = cleanTargetHost(rawInput)
                .replace(Regex("""[^a-z0-9 .-]"""), "")
                .trim()
            if (cleaned.isBlank()) return listOf("opay.com")
            val compact = cleaned.replace(Regex("""\s+"""), "")
            val dashed = cleaned.replace(Regex("""\s+"""), "-")
            val candidates = linkedSetOf<String>()
            if (cleaned.contains(".") && !cleaned.contains(" ")) {
                candidates.add(cleaned)
            }
            if (compact.isNotBlank()) {
                candidates.add("$compact.com")
                candidates.add("$compact.com.ng")
                candidates.add("$compact.ng")
                candidates.add("$compact.io")
                candidates.add("$compact.org")
                candidates.add("$compact.net")
                if (dashed.isNotBlank() && dashed != compact) {
                    candidates.add("$dashed.com")
                }
                candidates.add("$compact.co")
                candidates.add("$compact.app")
                candidates.add("$compact.ai")
            }
            return candidates.toList()
        }

        fun extractDuckDuckGoDomain(html: String): String? {
            if (html.isBlank()) return null
            val patterns = listOf(
                Regex("""result-link[^>]*href=["'](?://|https?://)([^/"'?]+)""", RegexOption.IGNORE_CASE),
                Regex("""uddg=https?%3A%2F%2F([^%&/"']+)""", RegexOption.IGNORE_CASE),
                Regex("""href=["']https?://([^/"'?]+)""", RegexOption.IGNORE_CASE)
            )
            for (regex in patterns) {
                for (m in regex.findAll(html)) {
                    val host = m.groupValues.getOrNull(1)
                        ?.lowercase(Locale.US)
                        ?.removePrefix("www.")
                        ?.trim()
                        .orEmpty()
                    if (host.contains(".") &&
                        !host.contains("duckduckgo") &&
                        !host.contains("allorigins") &&
                        !host.contains("w3.org")
                    ) {
                        return host
                    }
                }
            }
            return null
        }

        fun normalizeSmartTarget(rawInput: String): NormalizedCyberTarget {
            val trimmedDisplay = rawInput.trim().trimEnd('.', ',', ';', ')', '!', '?')
            if (trimmedDisplay.isBlank()) {
                return NormalizedCyberTarget("opay.com", "opay", "Fintech / Money App", true)
            }

            val strippedScheme = trimmedDisplay
                .replace(Regex("""^https?://""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""^www\.""" , RegexOption.IGNORE_CASE), "")
            val cleanedKey = strippedScheme.lowercase(Locale.US)
                .replace(Regex("""[^a-z0-9 .-]+"""), "")
                .replace(Regex("""\s+"""), " ")
                .trim()

            BRAND_DOMAIN_MAP[cleanedKey]?.let { (domain, category) ->
                return NormalizedCyberTarget(
                    domain = domain,
                    display = trimmedDisplay,
                    category = category,
                    isKnownBrand = true
                )
            }

            val hostCandidate = strippedScheme.substringBefore("/").substringBefore("?")
                .trim().lowercase(Locale.US)
            if (hostCandidate.contains(".") && !hostCandidate.contains(" ")) {
                val category = DOMAIN_CATEGORIES[hostCandidate] ?: "Website / Web App"
                return NormalizedCyberTarget(
                    domain = hostCandidate,
                    display = trimmedDisplay,
                    category = category,
                    isKnownBrand = DOMAIN_CATEGORIES.containsKey(hostCandidate)
                )
            }

            val slug = cleanedKey.replace(" ", "")
            val finalDomain = if (slug.isNotBlank()) "$slug.com" else "example.com"
            return NormalizedCyberTarget(
                domain = finalDomain,
                display = trimmedDisplay,
                category = "Website / Web App",
                isKnownBrand = false
            )
        }

        fun resolveKnownBrandDomain(rawInput: String): NormalizedCyberTarget? {
            val smart = normalizeSmartTarget(rawInput)
            return if (smart.isKnownBrand) smart else null
        }

        fun buildSimpleHouseMeaning(display: String, score: Int): String {
            return when {
                score >= 85 -> "Think of $display as a house. Score $score/100 means the doors are strong and the locks are good. Everyday attackers cannot break right in, though fixing any remaining headers brings it closer to a fortress."
                score >= 70 -> "Think of $display as a house. Score $score/100 means the main doors are strong, but a few windows are left open. Smart attackers probe those open headers first."
                else -> "Think of $display as a house with missing locks ($score/100). Important security headers or protections are missing, so users should be careful on untrusted networks."
            }
        }

        fun buildWebFinalVerdict(display: String, domain: String, score: Int): String {
            return if (score >= 70) {
                "YES, safe for daily use. $display ($domain) has strong baseline HTTPS encryption and core locks. Fix the flagged headers above to turn it into a true fortress."
            } else {
                "BE CAREFUL. $display ($domain) has open security gaps ($score/100). Avoid sensitive logins over public Wi-Fi until the missing protections are fixed."
            }
        }

        private val DOMAIN_REGEX = Regex(
            """(?:https?://)?(?:www\.)?[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?(?:\.[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)+\.[a-z]{2,}(?:/[^\s]*)?""",
            RegexOption.IGNORE_CASE
        )

        private val SINGLE_LABEL_DOMAIN_REGEX = Regex(
            """^(?:https?://)?(?:www\.)?[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.(?:com|org|net|io|dev|ai|app|co|edu|gov|info|biz|me|xyz|tech|cloud|uk|ng|ca|de|fr)(?:/[^\s]*)?$""",
            RegexOption.IGNORE_CASE
        )

        private val NON_CYBER_SCAN_NOUNS = setOf(
            "qr", "qr code", "barcode", "bar code", "photo", "picture", "image",
            "camera", "document", "receipt", "homework", "page", "pages", "text",
            "face", "object", "plant", "food", "paper", "card", "id"
        )

        private val COMMON_WEB_TLDS = setOf(
            "com", "org", "net", "io", "dev", "ai", "app", "co", "edu", "gov",
            "info", "biz", "me", "xyz", "tech", "cloud", "uk", "ng", "ca", "de",
            "fr", "au", "in", "za", "ke", "gh", "us", "tv", "cc", "gg", "online", "site", "store"
        )

        fun looksLikeWebDomain(raw: String): Boolean {
            val clean = raw.trim().trimEnd('.', ',', ';', ')', '!', '?')
            if (clean.isBlank() || clean.contains(' ')) return false
            if (clean.startsWith("https://", ignoreCase = true) || clean.startsWith("http://", ignoreCase = true)) {
                return true
            }
            val hostPart = clean.substringBefore("/").substringBefore("?").lowercase(Locale.US)
            if (!hostPart.matches(Regex("""^[a-z0-9-]+(?:\.[a-z0-9-]+)+$"""))) return false
            val segments = hostPart.split(".")
            val tld = segments.lastOrNull().orEmpty()
            if (tld !in COMMON_WEB_TLDS) return false
            if (segments.size >= 3 && segments.first() in setOf("com", "org", "net", "io") && tld !in setOf("com", "org", "net", "edu", "gov")) {
                return false
            }
            return SINGLE_LABEL_DOMAIN_REGEX.containsMatchIn(clean) || DOMAIN_REGEX.matches(clean) || tld in COMMON_WEB_TLDS
        }

        fun normalizeDomainOrUrl(rawInput: String): String {
            val trimmed = rawInput.trim().trimEnd('.', ',', ';', ')', '!', '?')
            if (trimmed.isBlank()) return ""
            if (trimmed.startsWith("https://", ignoreCase = true) || trimmed.startsWith("http://", ignoreCase = true)) {
                return trimmed
            }
            return "https://${normalizeSmartTarget(trimmed).domain}"
        }

        fun parseCyberDefenceChatRequest(rawText: String): ParsedCyberScan? {
            val trimmed = rawText.trim()
            if (trimmed.isBlank()) return null
            val lower = trimmed.lowercase(Locale.US)

            if (Regex(
                    """\b(?:(?:(?:cyber\s*)?defen[cs]e\s+)?(?:scan|assess|audit)|check\s+security(?:\s+of)?)(?:\s+(?:for|of|on))?\s+(?:all\s+(?:my\s+|the\s+)?apps|my\s+apps|phone\s+apps|installed\s+apps|apps\s+(?:offline|on my phone))\b""",
                    RegexOption.IGNORE_CASE
                ).containsMatchIn(lower)
            ) {
                return ParsedCyberScan(target = "All Installed Apps", mode = CyberScanMode.APP, scanAllApps = true)
            }

            val commandRegex = Regex(
                """^(?:please\s+|can you\s+|could you\s+)?(?:run\s+(?:a\s+)?)?(?:(?:cyber\s*)?defen[cs]e(?:\s+(?:scan|check|audit))?|security\s+(?:scan|audit|check)|vulnerability\s+scan|scan|assess|check\s+security)(?:\s+(?:for|of|on))?\s+(.+)$""",
                RegexOption.IGNORE_CASE
            )
            val match = commandRegex.find(trimmed) ?: return null
            var targetPart = match.groupValues[1]
                .trim()
                .trimEnd('.', ',', ';', ')', '!', '?')
                .trim()
            if (targetPart.isBlank()) return null

            val targetLower = targetPart.lowercase(Locale.US)
            if (NON_CYBER_SCAN_NOUNS.any { noun ->
                    targetLower == noun || targetLower.startsWith("$noun ") || targetLower.startsWith("a $noun") || targetLower.startsWith("this $noun") || targetLower.startsWith("the $noun")
                }
            ) {
                return null
            }

            val hasExplicitWebHint = Regex("""\b(website|web\s*site|web|site|domain|url|online)\b""", RegexOption.IGNORE_CASE)
                .containsMatchIn(targetPart)
            val hasExplicitAppHint = Regex("""\b(app|application|apk|offline|on my phone|not web)\b""", RegexOption.IGNORE_CASE)
                .containsMatchIn(targetPart)

            targetPart = targetPart
                .replace(Regex("""\b(the\s+)?(website|web\s*site|site|domain|url|app|application|apk|on my phone|offline|not web online|not web|online)\b""", RegexOption.IGNORE_CASE), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
                .trimEnd('.', ',', ';', ')', '!', '?')

            if (targetPart.isBlank()) return null

            val isUrlOrDomain = looksLikeWebDomain(targetPart)
            return when {
                isUrlOrDomain -> ParsedCyberScan(target = targetPart, mode = CyberScanMode.WEB)
                hasExplicitWebHint && !hasExplicitAppHint -> ParsedCyberScan(
                    target = normalizeDomainOrUrl(targetPart).removePrefix("https://"),
                    mode = CyberScanMode.WEB
                )
                hasExplicitAppHint -> ParsedCyberScan(target = targetPart, mode = CyberScanMode.APP)
                else -> ParsedCyberScan(target = targetPart, mode = CyberScanMode.AUTO)
            }
        }

        fun formatCyberDefenceReport(result: SecurityReviewResult): String {
            if (!result.error.isNullOrBlank()) {
                return result.error
            }
            if (result.scanType == "APP" || result.scanType == "DEVICE_APPS") {
                return AppSecurityAuditClient.formatAppSecurityReport(result)
            }
            val missing = result.findings.filter { it.status == SecurityCheckStatus.REVIEW }
            val grade = result.gradeInfo
            return buildString {
                appendLine("CELESTRA AI SECURITY ENGINE (v6.0 - Astrel)")
                if (result.modeNote.isNotBlank()) {
                    appendLine(result.modeNote)
                }
                if (result.displayQuery.isNotBlank() && !result.displayQuery.equals(result.target, ignoreCase = true)) {
                    appendLine("Query: ${result.displayQuery} -> ${result.target} (${result.targetCategory})")
                }
                appendLine("Target: ${result.target}")
                appendLine("Posture Score: ${result.postureScore}/100 (${grade.grade} - ${grade.label})")
                if (result.assessedAt.isNotBlank()) {
                    appendLine("Time: ${result.assessedAt}")
                }
                appendLine()
                result.findings.forEach { finding ->
                    val badge = when (finding.status) {
                        SecurityCheckStatus.PASS -> "[OK]"
                        SecurityCheckStatus.REVIEW -> "[REVIEW]"
                        SecurityCheckStatus.INFO -> "[INFO]"
                    }
                    val ptsText = if (finding.maxPoints > 0 && finding.points >= 0) " (${finding.points}/${finding.maxPoints})" else ""
                    appendLine("$badge ${finding.name}$ptsText")
                }
                result.codeBreakdown?.let { cb ->
                    appendLine()
                    appendLine("CODE BREAKDOWN (${cb.sizeChars} chars • Headers Found: ${cb.headersFoundCount} • Server: ${cb.serverBanner}):")
                    if (cb.liveHeaders.isNotEmpty()) {
                        cb.liveHeaders.take(6).forEach { (hKey, hVal) ->
                            appendLine("  * $hKey: $hVal")
                        }
                    }
                    appendLine("- Inline Scripts: ${cb.inlineScripts} • External Scripts: ${cb.externalScripts}")
                    appendLine("- Forms: ${cb.forms} (HTTP Forms: ${cb.httpForms}, Password Fields: ${cb.passwordFields}, Inputs: ${cb.inputs})")
                    appendLine("- Dangerous Functions (eval/innerHTML/document.write): ${cb.dangerousSinks}")
                    appendLine("- HTTP Links: ${cb.httpLinks} • document.cookie in JS: ${cb.cookiesInJs} • localStorage: ${cb.localStorageUsage}")
                    appendLine("- Hardcoded API Keys / Secrets: ${cb.hardcodedSecrets}")
                }
                if (result.scanType != "CODE") {
                    appendLine()
                    appendLine("HTTPS STATUS: ${result.finalUrl ?: "https://${result.target}"}")
                    appendLine("HTTP STATUS: ${result.httpStatus ?: "Unknown"}")
                    appendLine("SERVER INFORMATION: ${result.serverInfo}")
                }
                if (result.simpleMeaning.isNotBlank()) {
                    appendLine()
                    appendLine("SIMPLE MEANING: ${result.simpleMeaning}")
                }
                appendLine()
                appendLine("SECURITY REPORT:")
                if (missing.isEmpty()) {
                    appendLine("- No missing security headers detected.")
                } else {
                    missing.forEach { item ->
                        appendLine("- Missing: ${item.name}")
                    }
                }
                if (result.finalVerdict.isNotBlank()) {
                    appendLine()
                    appendLine("VERDICT: ${result.finalVerdict}")
                }
                append("ASSESSMENT COMPLETED")
            }.trim()
        }

        fun buildShortProblemLines(result: SecurityReviewResult): List<String> {
            if (result.scanType == "APP" || result.scanType == "DEVICE_APPS") {
                val appIssues = result.findings
                    .filter { it.status == SecurityCheckStatus.REVIEW }
                    .take(3)
                    .map { "⚠️ ${it.name}\n${it.details}" }
                return if (appIssues.isEmpty()) {
                    listOf("✅ No big APK problem found. Looking strong.")
                } else {
                    appIssues
                }
            }
            val probs = mutableListOf<String>()
            fun scoreFor(vararg prefixes: String): Pair<Int, Int>? {
                val f = result.findings.firstOrNull { item ->
                    prefixes.any { p -> item.name.contains(p, ignoreCase = true) }
                } ?: return null
                return f.points to f.maxPoints
            }
            if ((result.codeBreakdown?.hardcodedSecrets ?: 0) > 0) {
                probs += "🔐 Secret API key leaked in code.\nAnyone can inspect source and steal the key. Rotate it now."
            }
            scoreFor("Cookie")?.let { (pts, max) ->
                if (max > 0 && pts < max) {
                    probs += "🔑 Login key not locked well ($pts/$max).\nHacker can copy your login key on untrusted networks."
                }
            }
            scoreFor("Content-Security-Policy")?.let { (pts, max) ->
                if (max > 0 && pts < max) {
                    probs += "🛡️ Script guard missing ($pts/$max).\nHacker can inject a fake login form."
                }
            }
            scoreFor("Clickjacking")?.let { (pts, max) ->
                if (max > 0 && pts < max) {
                    probs += "🪟 Invisible button trap open ($pts/$max).\nHacker can hide real buttons under fake ones."
                }
            }
            scoreFor("Permissions-Policy")?.let { (pts, max) ->
                if (max > 0 && pts < max) {
                    probs += "📷 Camera / Mic blocker missing ($pts/$max).\nUntrusted scripts could prompt for device permissions."
                }
            }
            scoreFor("Cross-Origin")?.let { (pts, max) ->
                if (max > 0 && pts < max) {
                    probs += "👀 Memory isolation missing ($pts/$max).\nEvil tab can try side-channel timing probes."
                }
            }
            scoreFor("HSTS")?.let { (pts, max) ->
                if (max > 0 && pts < max) {
                    probs += "🔒 Always-HTTPS lock partial ($pts/$max).\nFirst connection can be probed on free Wi-Fi."
                }
            }
            if (probs.isEmpty()) {
                probs += "✅ No big problem found. Very strong protection."
            }
            return probs.take(3)
        }

        fun buildShortScoreTableLines(result: SecurityReviewResult): List<Pair<String, String>> {
            val labelMap = mapOf(
                "TLS Encryption (HTTPS)" to "Door lock",
                "Content-Security-Policy" to "Guard",
                "HSTS Protection" to "Always lock",
                "Clickjacking Protection" to "Invisible button",
                "MIME Protection" to "File check",
                "Referrer Policy" to "No leak",
                "Permissions-Policy" to "Camera blocker",
                "Cross-Origin Isolation (COOP + COEP)" to "Memory blocker",
                "Cookie Security" to "Login key",
                "Server Hardening" to "Hide server",
                "Secrets & Server Hardening" to "Hide server & secrets"
            )
            return result.findings.map { f ->
                val shortLabel = labelMap[f.name] ?: f.name
                val scoreValue = if (f.maxPoints > 0 && f.points >= 0) {
                    "${f.points}/${f.maxPoints}"
                } else {
                    when (f.status) {
                        SecurityCheckStatus.PASS -> "SECURE"
                        SecurityCheckStatus.REVIEW -> "REVIEW"
                        SecurityCheckStatus.INFO -> "INFO"
                    }
                }
                shortLabel to scoreValue
            }
        }

        fun buildWhatsAppScanBubbles(result: SecurityReviewResult): List<com.example.domain.CyberChatBubble> {
            if (!result.error.isNullOrBlank()) {
                return listOf(
                    com.example.domain.CyberChatBubble(
                        kind = com.example.domain.CyberBubbleKind.BOT_TEXT,
                        title = "Scan Issue ⚠️",
                        text = result.error,
                        hint = "Try typing a domain directly like example.com or check internet connection."
                    )
                )
            }
            val display = result.displayQuery.ifBlank { result.target }
            val domain = result.resolvedTarget.ifBlank { result.target }
            val score = result.postureScore
            val probs = buildShortProblemLines(result)
            val shortFixSnippet = if (result.scanType == "APP" || result.scanType == "DEVICE_APPS") {
                result.threatStories.firstOrNull()?.fixCode ?: result.fullHardeningSnippet
            } else {
                "Content-Security-Policy: default-src 'self'\nX-Frame-Options: DENY\nPermissions-Policy: camera=(), microphone=()\nSet-Cookie: Secure; HttpOnly; SameSite=Strict"
            }

            val meaningLine = when {
                score >= 85 -> "Door strong and locks are good.\nEveryday hackers cannot break straight in."
                score >= 70 -> "Door strong. Small windows open.\n\nIt is not broken. It just needs small fixes."
                else -> "Door strong, but some windows are open.\n\nBe careful on free Wi-Fi until fixed."
            }

            return listOf(
                com.example.domain.CyberChatBubble(
                    kind = com.example.domain.CyberBubbleKind.BOT_SCORE_CARD,
                    title = "Done ✅",
                    text = "$display\nSite / Target: $domain",
                    hint = "Ask me: \"What does score mean?\"",
                    scanResult = result
                ),
                com.example.domain.CyberChatBubble(
                    kind = com.example.domain.CyberBubbleKind.BOT_TEXT,
                    title = "What does it mean?",
                    text = "$display is like a house.\nScore $score/100 means:\n$meaningLine",
                    hint = "Ask me: \"Is it safe to use?\""
                ),
                com.example.domain.CyberChatBubble(
                    kind = com.example.domain.CyberBubbleKind.BOT_TEXT,
                    title = "Main problems - top things:",
                    text = probs.joinToString("\n\n"),
                    hint = "Ask me about any one. Type it below."
                ),
                com.example.domain.CyberChatBubble(
                    kind = com.example.domain.CyberBubbleKind.BOT_TEXT,
                    title = "What should you do?",
                    text = "1. Use your own mobile data. No free Wi-Fi.\n2. Log out after you finish.\n3. Do not click strange links.\n\nThat already blocks most hackers.",
                    hint = "Ask me anything below. Type your own question."
                ),
                com.example.domain.CyberChatBubble(
                    kind = com.example.domain.CyberBubbleKind.BOT_SHORT_TABLE,
                    title = "Full score:",
                    text = "Breakdown for $domain",
                    hint = "Ask me: \"Explain one for me\"",
                    codeSnippet = shortFixSnippet,
                    scanResult = result
                )
            )
        }

        fun answerCyberQuestionShort(
            rawQ: String,
            lastResult: SecurityReviewResult?,
            memoryEntries: Map<String, String> = emptyMap(),
            userName: String = "Friend",
            isCreatorMode: Boolean = false
        ): String {
            val trimmed = rawQ.trim()
            if (trimmed.isBlank()) return ""
            val q = trimmed.lowercase(Locale.US)
            val safeUser = userName.trim().ifBlank { "Friend" }
            val hasValidScan = lastResult != null && lastResult.error.isNullOrBlank()
            val d = if (hasValidScan) lastResult!!.resolvedTarget.ifBlank { lastResult.target } else "this site"
            val name = if (hasValidScan) lastResult!!.displayQuery.ifBlank { d } else d
            val score = if (hasValidScan) lastResult!!.postureScore else 0
            val missingNames = if (hasValidScan) {
                lastResult!!.findings
                    .filter { it.status == SecurityCheckStatus.REVIEW }
                    .take(3)
                    .joinToString(", ") { it.name }
            } else {
                ""
            }

            if (q.contains("who built you") || q.contains("who created you") || q.contains("who made you") || q.contains("your creator")) {
                return "Fejiro built me.\n\nMy creator is always Fejiro."
            }
            if (q.contains("who are you") || q.contains("your name")) {
                return "I am CELESTRA Astrel v11, created by Fejiro.\n\nI have Big Memory, Safe Sandbox, Vision, Sharp Brain reasoning, Cyber Scanner, and 3D/Image/Sound tools.\n\nAsk me anything."
            }
            if (q.contains("memory") || q.contains("remember") || q.contains("forget")) {
                val listText = if (memoryEntries.isEmpty()) {
                    "No custom entries saved yet."
                } else {
                    memoryEntries.entries.take(15).joinToString("\n") { (k, v) -> "$k: $v" }
                }
                return "My memory ($safeUser):\n\nI remember ${memoryEntries.size} thing(s).\n\n$listText\n\nNothing is lost when you close the app."
            }
            if (q.contains("vision") || q.contains("camera") || q.contains("see photo")) {
                return "I can see and analyze photos right now, $safeUser.\n\nTap the 👁️ Vision tab above to pick a photo or open the live camera."
            }
            if (q.contains("sandbox") || (q.contains("run") && q.contains("code"))) {
                return "I can run code right now, $safeUser.\n\nTap the 🧪 Run Code tab above.\nPaste HTML, CSS, or JavaScript and press RUN CODE NOW.\n\nIt executes inside an isolated sandbox."
            }
            if (q.contains("3d") || q.contains("make image") || q.contains("make sound") || q.contains("draw")) {
                return "I can create 3D, images, and sound right now, $safeUser.\n\nTap the 🎨 Make 3D / Image / Sound tab above.\nType what you want and pick 3D, Image, or Sound."
            }
            if (q == "hi" || q == "hello" || q == "hey" || q.startsWith("hi ") || q.startsWith("hello ") || q.startsWith("hey ")) {
                val greetTarget = if (isCreatorMode) "Boss" else safeUser
                return "Hi $greetTarget 👋\n\nI am here and ready.\n\nWhat would you like me to do? Ask me anything, scan a site, use Vision, run code, or check Memory."
            }
            if (q.contains("thank")) {
                val greetTarget = if (isCreatorMode) "Boss" else safeUser
                return "You are welcome, $greetTarget 😊\n\nAsk me anything else anytime."
            }

            if (!hasValidScan) {
                if (q.contains("xss")) {
                    return "XSS = fake login.\n\nScan one site or app first above to check its script guard, then ask me anything."
                }
                if (q.contains("cookie") || q.contains("session")) {
                    return "Cookie = your login key.\n\nScan one site or app first above to inspect its cookies, then ask me anything."
                }
                return "Scan one site or app first above.\nThen ask me anything.\n\nI will answer short and simple, and remember our conversation."
            }

            return when {
                q.contains("xss") || q.contains("fake login") || q.contains("fake") ->
                    "XSS = fake login.\n\nHacker puts a fake login inside a real site.\nYou type your password, it goes to the hacker.\n\nStay safe:\nNever click login links from WhatsApp/SMS.\nType $d yourself."

                q.contains("cookie") || q.contains("session") || q.contains("login key") || q.contains("hijack") ->
                    "Cookie = your login key.\n\nWhen you log in, $name gives your browser a key.\nIf a hacker steals that key, they enter without your password.\n\nStay safe:\nNo free Wi-Fi.\nLog out when done."

                q.contains("clickjack") || q.contains("invisible") || q.contains("button") || q.contains("win prize") ->
                    "Clickjacking = invisible button.\n\nHacker hides $name inside an invisible box.\nPuts a fake WIN PRIZE button on top.\nYou tap prize, you actually tap an action inside $name.\n\nStay safe:\nAvoid shady WIN PRIZE popups."

                q.contains("safe") || q.contains("use") || q.contains("can i login") || q.contains("enter") ->
                    "Can you use $name?\n\nScore is $score/100.\n" +
                        (if (score >= 70) "Yes. Use your own mobile data. Avoid free Wi-Fi." else "Be careful. Avoid sensitive logins on free Wi-Fi.") +
                        "\n\nLog out after you finish."

                q.contains("https") || q.contains("lock") || q.contains("tls") || q.contains("padlock") ->
                    "HTTPS = door lock.\n\nPadlock means your typing is scrambled from others.\nNo padlock means attackers on the network can read it.\n\nAlways check for the lock before typing passwords."

                q.contains("score") || q.contains("mean") || q.contains("grade") || q.contains("explain") ->
                    "Score = security exam score.\n\n100 = fortress.\n70-84 = good.\n50-69 = fair.\nBelow 50 = weak.\n\n$name scored $score/100 (${lastResult!!.gradeInfo.grade})." +
                        if (missingNames.isNotBlank()) "\nOpen gaps: $missingNames." else "\nCore locks look strong."

                q.contains("hacker") || q.contains("hack") || q.contains("break") || q.contains("invade") ->
                    "How a hacker tries $name:\n\n1. Fake login injection (XSS).\n2. Copying an unlocked login cookie.\n3. Invisible clickjacking buttons.\n\nBlock them:\nUse your own data.\nLog out after.\nDon't click strange links."

                q.contains("fix") || q.contains("stop") || q.contains("protect") || q.contains("solution") ->
                    "How to stop hackers:\n\nFor you:\nUse your mobile data.\nLog out after.\nIgnore weird links.\n\nFor the owner:\nAdd CSP guard + lock cookies (Secure, HttpOnly) + block iframes."

                q.contains("camera") || q.contains("mic") || q.contains("location") ->
                    "Camera / Mic safety:\n\nIf a site without Permissions-Policy runs bad ad scripts, it can ask for camera, mic, or location.\nIf you didn't start a call or photo upload, tap DENY."

                q.contains("password") ->
                    "Password rule:\n\nUse a strong unique password only you know.\nDo not use your name or birthday.\nNever share it in chats.\nChange it if you logged in on public Wi-Fi."

                q.contains("wifi") || q.contains("free") ->
                    "Free Wi-Fi = danger.\n\nAnyone on the same open router can try to sniff or hijack sessions.\nUse your own mobile data for money/bank apps."

                q.contains("header") || q.contains("server") || q.contains("code") -> {
                    val cb = lastResult!!.codeBreakdown
                    if (cb != null) {
                        "Live scan details for $d:\n\nHeaders found: ${cb.headersFoundCount} • Server: ${cb.serverBanner}\nInline scripts: ${cb.inlineScripts} • Dangerous sinks: ${cb.dangerousSinks}\nHardcoded API keys: ${cb.hardcodedSecrets}."
                    } else {
                        "Headers & target check for $d:\nServer: ${lastResult.serverInfo}\nStatus: ${lastResult.httpStatus ?: "Offline APK"}."
                    }
                }

                else -> {
                    val gapText = if (missingNames.isNotBlank()) missingNames else "minor header hardening"
                    "Good question.\n\nFor $name (score $score/100):\nMain area to watch is $gapText.\n\nStay safe:\nUse your own data.\nLog out after.\nDo not click strange links.\n\nAsk about XSS, cookies, headers, or memory if you want more detail."
                }
            }
        }

        fun shouldUseLocalAstrelFastReply(
            rawQ: String,
            lastResult: SecurityReviewResult?
        ): Boolean {
            val q = rawQ.trim().lowercase(Locale.US)
            if (q.isBlank()) return true
            val identityOrToolKeywords = listOf(
                "who built you", "who created you", "who made you", "your creator",
                "who are you", "your name",
                "in your memory", "my memory", "what do you remember", "forget",
                "run code", "sandbox", "make 3d", "make image", "make sound"
            )
            if (identityOrToolKeywords.any { q.contains(it) }) return true
            if (q in setOf("hi", "hello", "hey") || q.startsWith("thank")) return true

            val hasValidScan = lastResult != null && lastResult.error.isNullOrBlank()
            if (!hasValidScan) return false

            val cyberKeywords = listOf(
                "xss", "fake login", "cookie", "session", "login key", "hijack",
                "clickjack", "invisible button", "win prize",
                "is it safe", "safe to use", "can i login",
                "https", "padlock", "tls", "score", "grade",
                "header", "server", "wifi", "free wifi"
            )
            return cyberKeywords.any { q.contains(it) }
        }
    }
}
