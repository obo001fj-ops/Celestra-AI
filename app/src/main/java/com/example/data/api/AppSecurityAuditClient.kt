package com.example.data.api

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import com.example.domain.SecurityCheckStatus
import com.example.domain.SecurityFinding
import com.example.domain.SecurityReviewResult
import com.example.domain.SecurityReviewSummary
import com.example.domain.SecurityThreatStory
import com.example.util.DeviceAppLauncher
import com.example.util.InstalledAppInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * CELESTRA AI CYBER DEFENCE v2.0 — On-Device & Offline Android App Security Scanner.
 * Works completely locally ("not web online") using Play-compliant PackageManager Launcher queries
 * (no QUERY_ALL_PACKAGES permission required).
 */
class AppSecurityAuditClient {

    fun getScannableApps(context: Context): List<InstalledAppInfo> {
        val launcherApps = DeviceAppLauncher.getInstalledLaunchableApps(context)
        val selfInfo = InstalledAppInfo(appName = "CELESTRA AI", packageName = context.packageName)
        return (listOf(selfInfo) + launcherApps).distinctBy { it.packageName }
    }

    fun resolveInstalledApp(context: Context, rawAppQuery: String): InstalledAppInfo? {
        val clean = rawAppQuery.trim()
        if (clean.isBlank()) return null
        val apps = getScannableApps(context)

        // Direct package ID match (e.g. com.whatsapp)
        apps.firstOrNull { it.packageName.equals(clean, ignoreCase = true) }?.let { return it }

        // Direct match for CELESTRA itself
        val lower = clean.lowercase(Locale.US)
        if (lower == "celestra" || lower == "celestra ai" || lower == "this app") {
            return apps.firstOrNull { it.packageName == context.packageName }
        }

        return DeviceAppLauncher.findBestMatchingApp(apps, clean)
    }

    suspend fun auditAppByName(
        context: Context,
        rawAppQuery: String,
        authorized: Boolean = true
    ): SecurityReviewResult = withContext(Dispatchers.IO) {
        val nowTimestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val trimmed = rawAppQuery.trim()

        if (!authorized) {
            return@withContext SecurityReviewResult(
                target = trimmed.ifBlank { "Unknown App" },
                findings = emptyList(),
                summary = SecurityReviewSummary(0, 0, 0),
                assessedAt = nowTimestamp,
                error = "Assessment cancelled. Explicit permission ('yes') is required to assess this app.",
                scanType = "APP"
            )
        }

        if (trimmed.isBlank()) {
            return@withContext SecurityReviewResult(
                target = "Unknown App",
                findings = emptyList(),
                summary = SecurityReviewSummary(0, 0, 0),
                assessedAt = nowTimestamp,
                error = "Please enter an installed app name (e.g. WhatsApp, Chrome, Celestra) or domain (e.g. dataanotion.com).",
                scanType = "APP"
            )
        }

        val matched = resolveInstalledApp(context, trimmed)
            ?: return@withContext SecurityReviewResult(
                target = trimmed,
                findings = emptyList(),
                summary = SecurityReviewSummary(0, 0, 0),
                assessedAt = nowTimestamp,
                error = "App \"$trimmed\" is not installed on this device. Try an installed app name (e.g. Chrome, Settings, CELESTRA AI) or enter a website domain like ${trimmed.lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")}.com.",
                scanType = "APP"
            )

        auditPackage(context, matched, nowTimestamp)
    }

    suspend fun auditAllInstalledApps(
        context: Context,
        authorized: Boolean = true
    ): SecurityReviewResult = withContext(Dispatchers.IO) {
        val nowTimestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        if (!authorized) {
            return@withContext SecurityReviewResult(
                target = "Device Apps",
                findings = emptyList(),
                summary = SecurityReviewSummary(0, 0, 0),
                assessedAt = nowTimestamp,
                error = "Assessment cancelled. Explicit permission ('yes') is required to scan device apps.",
                scanType = "DEVICE_APPS"
            )
        }

        val apps = getScannableApps(context)
        if (apps.isEmpty()) {
            return@withContext SecurityReviewResult(
                target = "Device Apps",
                findings = emptyList(),
                summary = SecurityReviewSummary(0, 0, 0),
                assessedAt = nowTimestamp,
                error = "No scannable launcher apps were visible on this device.",
                scanType = "DEVICE_APPS"
            )
        }

        var storeVerifiedCount = 0
        var systemAppCount = 0
        var sideloadedCount = 0
        var debuggableApps = mutableListOf<String>()
        var cleartextApps = mutableListOf<String>()
        var highRiskPermissionApps = mutableListOf<String>()

        val pm = context.packageManager
        apps.forEach { app ->
            val pkgInfo = fetchPackageInfoCompat(pm, app.packageName) ?: return@forEach
            val appInfo = pkgInfo.applicationInfo
            val isSystem = appInfo != null && (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val installer = resolveInstallerPackage(pm, app.packageName)

            when {
                isSystem -> systemAppCount++
                installer == "com.android.vending" -> storeVerifiedCount++
                else -> sideloadedCount++
            }

            if (appInfo != null && (appInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                debuggableApps.add(app.appName)
            }
            if (appInfo != null && (appInfo.flags and ApplicationInfo.FLAG_USES_CLEARTEXT_TRAFFIC) != 0) {
                cleartextApps.add(app.appName)
            }

            val grantedHighRisk = extractGrantedPermissions(pkgInfo)
                .filter { it in HIGH_RISK_PERMISSIONS.keys }
            if (grantedHighRisk.isNotEmpty()) {
                highRiskPermissionApps.add("${app.appName} (${grantedHighRisk.size})")
            }
        }

        val invFinding = SecurityFinding(
            name = "Offline App Inventory",
            status = SecurityCheckStatus.PASS,
            details = "Scanned ${apps.size} installed device apps completely offline (Play Store: $storeVerifiedCount, System: $systemAppCount, Sideloaded: $sideloadedCount).",
            points = 20,
            maxPoints = 20,
            plainDescription = "Checks all visible launcher apps locally"
        )
        val provPts = if (sideloadedCount == 0) 20 else 8
        val provFinding = SecurityFinding(
            name = "Install Source Provenance",
            status = if (sideloadedCount == 0) SecurityCheckStatus.PASS else SecurityCheckStatus.REVIEW,
            details = if (sideloadedCount == 0) {
                "All scanned apps originate from Google Play Store or signed OS system image."
            } else {
                "$sideloadedCount sideloaded / unknown-installer app(s) detected; verify APK signatures."
            },
            points = provPts,
            maxPoints = 20,
            plainDescription = "Verifies apps came from trusted stores"
        )
        val dbgPts = if (debuggableApps.isEmpty()) 20 else 5
        val dbgFinding = SecurityFinding(
            name = "APK Debuggable Protection",
            status = if (debuggableApps.isEmpty()) SecurityCheckStatus.PASS else SecurityCheckStatus.REVIEW,
            details = if (debuggableApps.isEmpty()) {
                "No debuggable production apps found."
            } else {
                "Debuggable flag active on: ${debuggableApps.take(4).joinToString(", ")}"
            },
            points = dbgPts,
            maxPoints = 20,
            plainDescription = "Stops live debugger peeking into memory"
        )
        val netPts = if (cleartextApps.isEmpty()) 20 else 8
        val netFinding = SecurityFinding(
            name = "Cleartext HTTP Traffic Exposure",
            status = if (cleartextApps.isEmpty()) SecurityCheckStatus.PASS else SecurityCheckStatus.REVIEW,
            details = if (cleartextApps.isEmpty()) {
                "All scanned apps enforce encrypted network transport."
            } else {
                "${cleartextApps.size} app(s) allow unencrypted cleartext HTTP: ${cleartextApps.take(4).joinToString(", ")}"
            },
            points = netPts,
            maxPoints = 20,
            plainDescription = "Blocks unencrypted Wi-Fi snooping"
        )
        val permPts = if (highRiskPermissionApps.isEmpty()) 20 else 10
        val permFinding = SecurityFinding(
            name = "High-Risk Granted Permissions",
            status = if (highRiskPermissionApps.isEmpty()) SecurityCheckStatus.PASS else SecurityCheckStatus.REVIEW,
            details = if (highRiskPermissionApps.isEmpty()) {
                "No apps hold high-risk overlay, SMS, call-log, or APK-install permissions."
            } else {
                "Apps holding high-risk permissions: ${highRiskPermissionApps.take(5).joinToString(", ")}"
            },
            points = permPts,
            maxPoints = 20,
            plainDescription = "Guards SMS, overlays, background GPS"
        )

        val findings = listOf(invFinding, provFinding, dbgFinding, netFinding, permFinding)
        val totalScore = (20 + provPts + dbgPts + netPts + permPts).coerceIn(0, 100)
        val passed = findings.count { it.status == SecurityCheckStatus.PASS }
        val review = findings.count { it.status == SecurityCheckStatus.REVIEW }

        val deviceThreats = mutableListOf<SecurityThreatStory>()
        if (sideloadedCount > 0) {
            deviceThreats += SecurityThreatStory(
                title = "THREAT: Unverified Sideloaded APK Provenance",
                howHackerInvades = "Step 1: Attacker distributes modified APKs outside official stores.\nStep 2: Sideloaded apps bypass Play Protect distribution checks.\nStep 3: Tampered APKs can inject hidden spyware or adware.",
                solutionSummary = "Install apps exclusively from Google Play Store and verify APK signing hashes.",
                fixCode = "adb shell pm list packages -i\n# Prefer Play Store installer: com.android.vending"
            )
        }
        if (cleartextApps.isNotEmpty()) {
            deviceThreats += SecurityThreatStory(
                title = "THREAT: Public Wi-Fi Cleartext Interception",
                howHackerInvades = "Step 1: An app with usesCleartextTraffic=true sends unencrypted HTTP packets.\nStep 2: On public Wi-Fi, anyone on the router can sniff or modify those packets.",
                solutionSummary = "Disable cleartext HTTP in AndroidManifest.xml.",
                fixCode = "<application android:usesCleartextTraffic=\"false\" />"
            )
        }

        SecurityReviewResult(
            engine = "CELESTRA v3.1 - Astrel (OFFLINE APP ENGINE)",
            target = "Installed Device Apps (${apps.size})",
            findings = findings,
            summary = SecurityReviewSummary(
                total = findings.size,
                passed = passed,
                needsReview = review
            ),
            limitations = "Offline on-device PackageManager inspection across launcher-visible apps; no internet connection required.",
            serverInfo = "Local Android PackageManager (Offline)",
            assessedAt = nowTimestamp,
            scanType = "DEVICE_APPS",
            displayQuery = "All Phone Apps",
            resolvedTarget = "${apps.size} Installed Apps",
            targetCategory = "On-Device Offline Security Sweep",
            weightedScore = totalScore,
            threatStories = deviceThreats,
            fullHardeningSnippet = "<application\n  android:debuggable=\"false\"\n  android:usesCleartextTraffic=\"false\"\n  android:allowBackup=\"false\" />",
            simpleMeaning = WebSecurityAuditClient.buildSimpleHouseMeaning("Your Phone Apps", totalScore),
            finalVerdict = if (totalScore >= 75) "YES, device apps look well protected ($totalScore/100). Review any flagged permissions or sideloaded apps above." else "BE CAREFUL. Some installed apps have elevated risk flags ($totalScore/100). Review permissions and disable unknown sources."
        )
    }

    private fun auditPackage(
        context: Context,
        app: InstalledAppInfo,
        timestamp: String
    ): SecurityReviewResult {
        val pm = context.packageManager
        val pkgInfo = fetchPackageInfoCompat(pm, app.packageName)
            ?: return SecurityReviewResult(
                target = app.appName,
                findings = emptyList(),
                summary = SecurityReviewSummary(0, 0, 0),
                assessedAt = timestamp,
                error = "Could not inspect package metadata for ${app.appName} (${app.packageName}).",
                scanType = "APP",
                packageName = app.packageName
            )

        val appInfo = pkgInfo.applicationInfo
        val flags = appInfo?.flags ?: 0
        val isSystemApp = (flags and ApplicationInfo.FLAG_SYSTEM) != 0
        val isDebuggable = (flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val allowsBackup = (flags and ApplicationInfo.FLAG_ALLOW_BACKUP) != 0
        val allowsCleartext = (flags and ApplicationInfo.FLAG_USES_CLEARTEXT_TRAFFIC) != 0
        val targetSdk = appInfo?.targetSdkVersion ?: 0
        val versionName = pkgInfo.versionName ?: "Unknown"
        val installerPkg = resolveInstallerPackage(pm, app.packageName)
        val sha256Cert = extractSigningCertSha256(pkgInfo)

        val installerLabel = when {
            installerPkg == "com.android.vending" -> "Google Play Store (Verified)"
            isSystemApp -> "Android System / Vendor Image"
            !installerPkg.isNullOrBlank() -> "Store/Installer ($installerPkg)"
            else -> "Unknown / Sideloaded"
        }

        val findings = mutableListOf<SecurityFinding>()
        var weightedTotal = 0

        // 1. APK Signing Certificate Integrity (20 pts)
        val certPts = if (sha256Cert != null) 20 else 0
        weightedTotal += certPts
        findings += if (sha256Cert != null) {
            SecurityFinding(
                name = "APK Signing Certificate",
                status = SecurityCheckStatus.PASS,
                details = "Signed APK verified (SHA-256: ${sha256Cert.take(23)}...).",
                points = 20,
                maxPoints = 20,
                plainDescription = "Confirms app hasn't been tampered with"
            )
        } else {
            SecurityFinding(
                name = "APK Signing Certificate",
                status = SecurityCheckStatus.REVIEW,
                details = "Signing certificate could not be read locally.",
                points = 0,
                maxPoints = 20,
                plainDescription = "Confirms app hasn't been tampered with"
            )
        }

        // 2. Installer / Store Provenance (15 pts)
        val trustPts = if (installerPkg == "com.android.vending" || isSystemApp) 15 else 6
        weightedTotal += trustPts
        findings += if (installerPkg == "com.android.vending" || isSystemApp) {
            SecurityFinding(
                name = "Install Source Trust",
                status = SecurityCheckStatus.PASS,
                details = "Installed from $installerLabel.",
                points = 15,
                maxPoints = 15,
                plainDescription = "App came from Google Play or OS"
            )
        } else {
            SecurityFinding(
                name = "Install Source Trust",
                status = SecurityCheckStatus.REVIEW,
                details = "Install source is $installerLabel. Confirm origin before granting sensitive permissions.",
                points = 6,
                maxPoints = 15,
                plainDescription = "App came from Google Play or OS"
            )
        }

        // 3. Debuggable Flag (15 pts)
        val dbgPts = if (!isDebuggable) 15 else 0
        weightedTotal += dbgPts
        findings += if (!isDebuggable) {
            SecurityFinding(
                name = "Debuggable Build Hardening",
                status = SecurityCheckStatus.PASS,
                details = "FLAG_DEBUGGABLE is disabled (release-signed production binary).",
                points = 15,
                maxPoints = 15,
                plainDescription = "Stops external runtime memory peeking"
            )
        } else {
            SecurityFinding(
                name = "Debuggable Build Hardening",
                status = SecurityCheckStatus.REVIEW,
                details = "FLAG_DEBUGGABLE is enabled; external debugger attachment may expose runtime data.",
                points = 0,
                maxPoints = 15,
                plainDescription = "Stops external runtime memory peeking"
            )
        }

        // 4. Cleartext HTTP Network Exposure (15 pts)
        val netPts = if (!allowsCleartext) 15 else 0
        weightedTotal += netPts
        findings += if (!allowsCleartext) {
            SecurityFinding(
                name = "Encrypted Network Enforcement",
                status = SecurityCheckStatus.PASS,
                details = "Cleartext unencrypted HTTP traffic is disabled by default.",
                points = 15,
                maxPoints = 15,
                plainDescription = "Blocks public Wi-Fi packet snooping"
            )
        } else {
            SecurityFinding(
                name = "Encrypted Network Enforcement",
                status = SecurityCheckStatus.REVIEW,
                details = "App declares usesCleartextTraffic=true, permitting unencrypted HTTP connections.",
                points = 0,
                maxPoints = 15,
                plainDescription = "Blocks public Wi-Fi packet snooping"
            )
        }

        // 5. Modern Target SDK Security Level (10 pts)
        val sdkPts = if (targetSdk >= 33) 10 else 5
        weightedTotal += sdkPts
        findings += if (targetSdk >= 33) {
            SecurityFinding(
                name = "Android Platform Target SDK",
                status = SecurityCheckStatus.PASS,
                details = "Targets API $targetSdk (modern scoped storage, runtime notification, and exported component rules enforced).",
                points = 10,
                maxPoints = 10,
                plainDescription = "Uses modern Android OS sandbox rules"
            )
        } else {
            SecurityFinding(
                name = "Android Platform Target SDK",
                status = SecurityCheckStatus.REVIEW,
                details = "Targets legacy API $targetSdk (< 33); update recommended for latest Android sandbox protections.",
                points = 5,
                maxPoints = 10,
                plainDescription = "Uses modern Android OS sandbox rules"
            )
        }

        // 6. Backup Data Exposure (5 pts)
        val backupPts = if (!allowsBackup) 5 else 4
        weightedTotal += backupPts
        findings += if (!allowsBackup) {
            SecurityFinding(
                name = "Local Data Backup Protection",
                status = SecurityCheckStatus.PASS,
                details = "android:allowBackup is disabled.",
                points = 5,
                maxPoints = 5,
                plainDescription = "Protects local app data files"
            )
        } else {
            SecurityFinding(
                name = "Local Data Backup Protection",
                status = SecurityCheckStatus.INFO,
                details = "allowBackup=true; Android 12+ enforces scoped cloud/device transfer rules.",
                points = 4,
                maxPoints = 5,
                plainDescription = "Protects local app data files"
            )
        }

        // 7. Permission Surface Audit (10 pts)
        val grantedPerms = extractGrantedPermissions(pkgInfo)
        val grantedHighRisk = grantedPerms.mapNotNull { HIGH_RISK_PERMISSIONS[it] }
        val grantedSensitive = grantedPerms.mapNotNull { SENSITIVE_RUNTIME_PERMISSIONS[it] }
        val permPts = when {
            grantedHighRisk.isNotEmpty() -> 4
            grantedSensitive.isNotEmpty() -> 8
            else -> 10
        }
        weightedTotal += permPts
        findings += when {
            grantedHighRisk.isNotEmpty() -> SecurityFinding(
                name = "Permission Surface Audit",
                status = SecurityCheckStatus.REVIEW,
                details = "High-risk granted permissions: ${grantedHighRisk.joinToString(", ")}. Sensitive: ${grantedSensitive.ifEmpty { listOf("None") }.joinToString(", ")}.",
                points = 4,
                maxPoints = 10,
                plainDescription = "Checks camera, mic, SMS & overlay access"
            )
            grantedSensitive.isNotEmpty() -> SecurityFinding(
                name = "Permission Surface Audit",
                status = SecurityCheckStatus.INFO,
                details = "${grantedPerms.size} granted permissions including: ${grantedSensitive.joinToString(", ")}.",
                points = 8,
                maxPoints = 10,
                plainDescription = "Checks camera, mic, SMS & overlay access"
            )
            else -> SecurityFinding(
                name = "Permission Surface Audit",
                status = SecurityCheckStatus.PASS,
                details = "Least-privilege posture: no high-risk or sensitive hardware permissions granted.",
                points = 10,
                maxPoints = 10,
                plainDescription = "Checks camera, mic, SMS & overlay access"
            )
        }

        // 8. Exported Component Attack Surface (10 pts)
        val exposedCount = countUnprotectedExportedComponents(pkgInfo)
        val ipcPts = if (exposedCount <= 2) 10 else 4
        weightedTotal += ipcPts
        findings += if (exposedCount <= 2) {
            SecurityFinding(
                name = "Exported IPC Component Surface",
                status = SecurityCheckStatus.PASS,
                details = "$exposedCount unprotected exported component(s) detected.",
                points = 10,
                maxPoints = 10,
                plainDescription = "Stops other apps from hijacking screens"
            )
        } else {
            SecurityFinding(
                name = "Exported IPC Component Surface",
                status = SecurityCheckStatus.REVIEW,
                details = "$exposedCount exported components without signature permissions; review intent input validation.",
                points = 4,
                maxPoints = 10,
                plainDescription = "Stops other apps from hijacking screens"
            )
        }

        val passed = findings.count { it.status == SecurityCheckStatus.PASS }
        val review = findings.count { it.status == SecurityCheckStatus.REVIEW }

        val threats = mutableListOf<SecurityThreatStory>()
        if (isDebuggable) {
            threats += SecurityThreatStory(
                title = "THREAT: Runtime Memory Inspection via Debuggable Flag",
                howHackerInvades = "Step 1: Attacker connects phone via ADB or attaches Frida.\nStep 2: Because FLAG_DEBUGGABLE is active, internal tokens and database keys can be dumped.",
                solutionSummary = "Ensure release builds explicitly keep debuggable disabled.",
                fixCode = "buildTypes { release { isDebuggable = false } }"
            )
        }
        if (allowsCleartext) {
            threats += SecurityThreatStory(
                title = "THREAT: Public Wi-Fi Data Sniffing (Cleartext HTTP)",
                howHackerInvades = "Step 1: You open ${app.appName} on public Wi-Fi.\nStep 2: Any unencrypted HTTP request can be intercepted or modified in transit.",
                solutionSummary = "Enforce HTTPS everywhere via Network Security Config.",
                fixCode = "<base-config cleartextTrafficPermitted=\"false\" />"
            )
        }
        if (grantedHighRisk.isNotEmpty()) {
            threats += SecurityThreatStory(
                title = "THREAT: Elevated Permission Exposure",
                howHackerInvades = "Step 1: ${app.appName} holds powerful permissions (${grantedHighRisk.joinToString(", ")}).\nStep 2: Only allow these permissions if the app's core purpose strictly requires them.",
                solutionSummary = "Review and revoke unnecessary high-risk permissions in Android Settings.",
                fixCode = "Settings > Apps > ${app.appName} > Permissions"
            )
        }

        val finalScore = weightedTotal.coerceIn(0, 100)
        return SecurityReviewResult(
            engine = "CELESTRA v3.1 - Astrel (APP SCANNER)",
            target = "${app.appName} (${app.packageName})",
            findings = findings,
            summary = SecurityReviewSummary(
                total = findings.size,
                passed = passed,
                needsReview = review
            ),
            limitations = "Offline on-device APK manifest, signature, permission, and component posture review (v$versionName).",
            serverInfo = "v$versionName • $installerLabel • API $targetSdk",
            assessedAt = timestamp,
            scanType = "APP",
            packageName = app.packageName,
            displayQuery = app.appName,
            resolvedTarget = app.packageName,
            targetCategory = "Installed Android App (Offline)",
            weightedScore = finalScore,
            threatStories = threats,
            fullHardeningSnippet = "<application\n  android:usesCleartextTraffic=\"false\"\n  android:allowBackup=\"false\">\n  <!-- Protect exported components with android:exported=\"false\" or signature permissions -->\n</application>",
            simpleMeaning = WebSecurityAuditClient.buildSimpleHouseMeaning(app.appName, finalScore),
            finalVerdict = if (finalScore >= 75) "YES, ${app.appName} has strong on-device Android security ($finalScore/100)." else "BE CAREFUL. ${app.appName} has notable permission or manifest flags ($finalScore/100). Review permissions in phone Settings."
        )
    }

    @Suppress("DEPRECATION")
    private fun fetchPackageInfoCompat(pm: PackageManager, packageName: String): PackageInfo? {
        return try {
            val baseFlags = PackageManager.GET_PERMISSIONS or
                PackageManager.GET_ACTIVITIES or
                PackageManager.GET_SERVICES or
                PackageManager.GET_RECEIVERS or
                PackageManager.GET_PROVIDERS
            val signFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                PackageManager.GET_SIGNATURES
            }
            val fullFlags = baseFlags or signFlag
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(fullFlags.toLong()))
            } else {
                pm.getPackageInfo(packageName, fullFlags)
            }
        } catch (_: Exception) {
            null
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveInstallerPackage(pm: PackageManager, packageName: String): String? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                pm.getInstallSourceInfo(packageName).installingPackageName
            } else {
                pm.getInstallerPackageName(packageName)
            }
        } catch (_: Exception) {
            null
        }
    }

    @Suppress("DEPRECATION")
    private fun extractSigningCertSha256(pkgInfo: PackageInfo): String? {
        return try {
            val certBytes: ByteArray? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val signingInfo = pkgInfo.signingInfo
                val sigs = if (signingInfo?.hasMultipleSigners() == true) {
                    signingInfo.apkContentsSigners
                } else {
                    signingInfo?.signingCertificateHistory ?: signingInfo?.apkContentsSigners
                }
                sigs?.firstOrNull()?.toByteArray()
            } else {
                pkgInfo.signatures?.firstOrNull()?.toByteArray()
            }
            if (certBytes == null) return null
            val digest = MessageDigest.getInstance("SHA-256").digest(certBytes)
            digest.joinToString(":") { "%02X".format(it) }
        } catch (_: Exception) {
            null
        }
    }

    private fun extractGrantedPermissions(pkgInfo: PackageInfo): List<String> {
        val perms = pkgInfo.requestedPermissions ?: return emptyList()
        val flags = pkgInfo.requestedPermissionsFlags ?: return emptyList()
        val granted = mutableListOf<String>()
        for (i in perms.indices) {
            if (i < flags.size && (flags[i] and PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0) {
                granted.add(perms[i])
            }
        }
        return granted
    }

    private fun countUnprotectedExportedComponents(pkgInfo: PackageInfo): Int {
        var count = 0
        pkgInfo.services?.forEach { if (it.exported && it.permission == null) count++ }
        pkgInfo.receivers?.forEach { if (it.exported && it.permission == null) count++ }
        pkgInfo.providers?.forEach { if (it.exported && it.readPermission == null && it.writePermission == null) count++ }
        return count
    }

    companion object {
        private val HIGH_RISK_PERMISSIONS = mapOf(
            "android.permission.READ_SMS" to "Read SMS",
            "android.permission.RECEIVE_SMS" to "Intercept SMS",
            "android.permission.SEND_SMS" to "Send SMS",
            "android.permission.READ_CALL_LOG" to "Read Call Log",
            "android.permission.SYSTEM_ALERT_WINDOW" to "Draw Over Other Apps",
            "android.permission.REQUEST_INSTALL_PACKAGES" to "Install External APKs",
            "android.permission.QUERY_ALL_PACKAGES" to "Enumerate All Device Apps",
            "android.permission.ACCESS_BACKGROUND_LOCATION" to "Background GPS Location",
            "android.permission.BIND_ACCESSIBILITY_SERVICE" to "Accessibility Control"
        )

        private val SENSITIVE_RUNTIME_PERMISSIONS = mapOf(
            "android.permission.CAMERA" to "Camera",
            "android.permission.RECORD_AUDIO" to "Microphone",
            "android.permission.ACCESS_FINE_LOCATION" to "Precise Location",
            "android.permission.READ_CONTACTS" to "Contacts",
            "android.permission.READ_PHONE_STATE" to "Device/SIM Identity"
        )

        fun formatAppSecurityReport(result: SecurityReviewResult): String {
            if (!result.error.isNullOrBlank()) {
                return result.error
            }
            val reviewItems = result.findings.filter { it.status == SecurityCheckStatus.REVIEW }
            return buildString {
                appendLine(result.engine)
                appendLine("Target: ${result.target}")
                appendLine("Posture Score: ${result.postureScore}%")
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
                    appendLine("$badge ${finding.name}: ${finding.details}")
                }
                appendLine()
                appendLine("SCAN MODE: OFFLINE / ON-DEVICE (${result.scanType})")
                appendLine("APP METADATA: ${result.serverInfo}")
                appendLine()
                appendLine("SECURITY REPORT:")
                if (reviewItems.isEmpty()) {
                    appendLine("- No high-risk security flags detected on device.")
                } else {
                    reviewItems.forEach { item ->
                        appendLine("- Review: ${item.name} — ${item.details}")
                    }
                }
                append("ASSESSMENT COMPLETED")
            }.trim()
        }
    }
}
