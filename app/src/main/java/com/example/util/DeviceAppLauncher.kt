package com.example.util

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.example.domain.ResearchSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

data class InstalledAppInfo(
    val appName: String,
    val packageName: String
)

sealed class DeviceCommandPlan {
    data class OpenApp(val appQuery: String) : DeviceCommandPlan()
    data class OpenAppAndSearch(val appQuery: String, val searchQuery: String) : DeviceCommandPlan()
    data class OpenWhatsAppMessage(
        val recipientName: String?,
        val messageOrTask: String,
        val isWriteRequest: Boolean
    ) : DeviceCommandPlan()
    data class SearchPlayStore(val query: String) : DeviceCommandPlan()
    data class SearchAppleStore(val query: String) : DeviceCommandPlan()
    data class SearchWebsite(val queryOrUrl: String) : DeviceCommandPlan()
    data class SearchMaps(val query: String, val isDirections: Boolean = false) : DeviceCommandPlan()
    data object ShowAllApps : DeviceCommandPlan()
}

data class ActionExecutionResult(
    val launched: Boolean,
    val summaryText: String,
    val actionUri: String? = null,
    val fallbackUri: String? = null,
    val actionLabel: String? = null,
    val displayUrl: String? = null,
    val matchedApp: InstalledAppInfo? = null
)

object DeviceAppLauncher {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private val knownAppPackageAliases: Map<String, List<String>> = mapOf(
        "whatsapp" to listOf("com.whatsapp", "com.whatsapp.w4b"),
        "whatsapp business" to listOf("com.whatsapp.w4b", "com.whatsapp"),
        "google" to listOf("com.google.android.googlequicksearchbox", "com.android.chrome"),
        "google app" to listOf("com.google.android.googlequicksearchbox", "com.android.chrome"),
        "chrome" to listOf("com.android.chrome"),
        "tiktok" to listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill"),
        "tik tok" to listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill"),
        "youtube" to listOf("com.google.android.youtube"),
        "instagram" to listOf("com.instagram.android"),
        "facebook" to listOf("com.facebook.katana", "com.facebook.lite"),
        "twitter" to listOf("com.twitter.android"),
        "x" to listOf("com.twitter.android"),
        "telegram" to listOf("org.telegram.messenger", "org.thunderdog.challegram"),
        "snapchat" to listOf("com.snapchat.android"),
        "spotify" to listOf("com.spotify.music"),
        "gmail" to listOf("com.google.android.gm"),
        "maps" to listOf("com.google.android.apps.maps"),
        "google maps" to listOf("com.google.android.apps.maps"),
        "play store" to listOf("com.android.vending"),
        "google play store" to listOf("com.android.vending"),
        "google play" to listOf("com.android.vending"),
        "settings" to listOf("com.android.settings"),
        "calculator" to listOf("com.google.android.calculator", "com.android.calculator2"),
        "camera" to listOf("com.android.camera", "com.google.android.GoogleCamera"),
        "clock" to listOf("com.google.android.deskclock", "com.android.deskclock"),
        "calendar" to listOf("com.google.android.calendar", "com.android.calendar"),
        "messages" to listOf("com.google.android.apps.messaging", "com.android.mms"),
        "phone" to listOf("com.google.android.dialer", "com.android.dialer")
    )

    fun isNetworkConnected(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            false
        }
    }

    fun isDefaultAssistant(context: Context): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val roleManager = context.getSystemService(RoleManager::class.java)
                if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_ASSISTANT)) {
                    return roleManager.isRoleHeld(RoleManager.ROLE_ASSISTANT)
                }
            }
            val currentAssistant = Settings.Secure.getString(context.contentResolver, "assistant") ?: ""
            currentAssistant.contains(context.packageName)
        } catch (_: Exception) {
            false
        }
    }

    fun buildSetDefaultAssistantIntent(context: Context): Intent {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val roleManager = context.getSystemService(RoleManager::class.java)
                if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_ASSISTANT)) {
                    return roleManager.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT)
                }
            } catch (_: Exception) {
            }
        }
        return Intent(Settings.ACTION_VOICE_INPUT_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun getInstalledLaunchableApps(context: Context): List<InstalledAppInfo> {
        return try {
            val pm = context.packageManager
            val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(mainIntent, 0)
            }
            resolved
                .mapNotNull { info ->
                    val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                    if (pkg == context.packageName) return@mapNotNull null
                    val label = info.loadLabel(pm)?.toString()?.trim().orEmpty()
                    if (label.isBlank()) return@mapNotNull null
                    InstalledAppInfo(appName = label, packageName = pkg)
                }
                .distinctBy { it.packageName }
                .sortedBy { it.appName.lowercase(Locale.US) }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun findBestMatchingApp(apps: List<InstalledAppInfo>, rawQuery: String): InstalledAppInfo? {
        val cleanQuery = rawQuery.lowercase(Locale.US)
            .replace(Regex("""\b(app|application|the|on my phone|in my phone|please)\b"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (cleanQuery.isBlank()) return null

        val aliasPackages = knownAppPackageAliases[cleanQuery].orEmpty()
        for (pkg in aliasPackages) {
            apps.firstOrNull { it.packageName.equals(pkg, ignoreCase = true) }?.let { return it }
        }

        // Exact label match
        apps.firstOrNull { it.appName.equals(cleanQuery, ignoreCase = true) }?.let { return it }

        // Normalized alphanumeric match (handles "tik tok" vs "TikTok", "whats app" vs "WhatsApp")
        val compactQuery = cleanQuery.replace(Regex("""[^a-z0-9]"""), "")
        apps.firstOrNull {
            it.appName.lowercase(Locale.US).replace(Regex("""[^a-z0-9]"""), "") == compactQuery
        }?.let { return it }

        // Starts-with or contains match
        return apps.firstOrNull { it.appName.lowercase(Locale.US).startsWith(cleanQuery) }
            ?: apps.firstOrNull { it.appName.lowercase(Locale.US).contains(cleanQuery) }
            ?: apps.firstOrNull {
                val compactLabel = it.appName.lowercase(Locale.US).replace(Regex("""[^a-z0-9]"""), "")
                compactLabel.contains(compactQuery) || (compactLabel.length >= 3 && compactQuery.contains(compactLabel))
            }
    }

    fun parseDeviceActionCommand(rawInput: String): DeviceCommandPlan? {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return null
        val lower = trimmed.lowercase(Locale.US)

        // 1. Show all installed apps
        if (listOf(
                "all apps", "all the apps", "all the app on my phone", "all apps on my phone",
                "show my apps", "list apps", "list my apps", "open app drawer", "installed apps"
            ).any { lower.contains(it) }
        ) {
            return DeviceCommandPlan.ShowAllApps
        }

        // 2. Google Play Store or Apple App Store searches
        val playStoreRegex = Regex(
            """^(?:can you\s+)?(?:please\s+)?(?:open\s+google\s+play(?:\s+store)?\s+(?:and\s+)?search(?:\s+for)?\s+|search(?:\s+for)?\s+(.+?)\s+(?:in|on)\s+(?:google\s+)?play\s+store|find\s+(.+?)\s+(?:in|on)\s+(?:google\s+)?play\s+store)(.+)?$""",
            RegexOption.IGNORE_CASE
        )
        val playMatch = playStoreRegex.find(trimmed)
        if (playMatch != null) {
            val q = (playMatch.groupValues[1].ifBlank { playMatch.groupValues[2] }.ifBlank { playMatch.groupValues[3] })
                .replace(Regex("""^(?:app|for)\s+""", RegexOption.IGNORE_CASE), "")
                .trim()
            if (q.isNotBlank()) return DeviceCommandPlan.SearchPlayStore(q)
        }
        if ((lower.contains("play store") || lower.contains("google play")) &&
            (lower.contains("search") || lower.contains("find") || lower.contains("look for") || lower.contains("download"))
        ) {
            val q = trimmed
                .replace(Regex("""\b(open|search|for|find|look for|download|in|on|google play store|google play|play store|please|app)\b""", RegexOption.IGNORE_CASE), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
            if (q.isNotBlank()) return DeviceCommandPlan.SearchPlayStore(q)
        }

        val appleStoreCheck = (lower.contains("apple store") || lower.contains("app store") || lower.contains("apple app store")) &&
            (lower.contains("search") || lower.contains("find") || lower.contains("check") || lower.contains("open"))
        if (appleStoreCheck) {
            val q = trimmed
                .replace(Regex("""\b(open|search|for|find|check|in|on|apple app store|apple store|app store|please|app)\b""", RegexOption.IGNORE_CASE), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
            if (q.isNotBlank()) return DeviceCommandPlan.SearchAppleStore(q)
        }

        // 3. Open WhatsApp + write/right a letter or say hi to someone
        if (lower.contains("whatsapp")) {
            val sayToRegex = Regex(
                """whatsapp\s+(?:and\s+)?(?:say|send|tell|message|text)\s+(.+?)\s+to\s+([A-Za-z0-9_ .-]+)$""",
                RegexOption.IGNORE_CASE
            )
            val sayMatch = sayToRegex.find(trimmed)
            if (sayMatch != null) {
                val msg = sayMatch.groupValues[1].trim()
                val recipient = sayMatch.groupValues[2].trim()
                return DeviceCommandPlan.OpenWhatsAppMessage(
                    recipientName = recipient,
                    messageOrTask = msg,
                    isWriteRequest = false
                )
            }

            val writeRegex = Regex(
                """whatsapp\s+(?:and\s+)?(?:write|right|draft|compose|send)\s+(.+)$""",
                RegexOption.IGNORE_CASE
            )
            val writeMatch = writeRegex.find(trimmed)
            if (writeMatch != null) {
                val task = writeMatch.groupValues[1].trim()
                val isLetterOrCompose = listOf("letter", "message", "essay", "proposal", "email", "application", "note", "apology")
                    .any { task.lowercase(Locale.US).contains(it) }
                return DeviceCommandPlan.OpenWhatsAppMessage(
                    recipientName = null,
                    messageOrTask = task,
                    isWriteRequest = isLetterOrCompose
                )
            }
        }

        // 4. Open <App> search <Query> (e.g. "open Google app search fireworks", "open tik tok search doctor doom Aura")
        val openAndSearchRegex = Regex(
            """^(?:can you\s+)?(?:please\s+)?(?:open|launch|start)\s+(.+?)\s+(?:and\s+)?search(?:\s+for)?\s+(.+)$""",
            RegexOption.IGNORE_CASE
        )
        val openSearchMatch = openAndSearchRegex.find(trimmed)
        if (openSearchMatch != null) {
            val rawApp = openSearchMatch.groupValues[1]
                .replace(Regex("""\bapp\b""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""\s+"""), " ")
                .trim()
            val query = openSearchMatch.groupValues[2].trim()
            if (rawApp.isNotBlank() && query.isNotBlank()) {
                return DeviceCommandPlan.OpenAppAndSearch(rawApp, query)
            }
        }

        // 5. Search for a website on the internet / open website
        val websiteRegex = Regex(
            """^(?:search(?:\s+for)?\s+(.+?)\s+(?:website|site)\s*(?:on\s+the\s+internet|in\s+the\s+internet|online)?|open\s+(?:website|site)\s+(.+)|search\s+(?:a\s+)?website\s+(?:for\s+)?(.+))$""",
            RegexOption.IGNORE_CASE
        )
        val websiteMatch = websiteRegex.find(trimmed)
        if (websiteMatch != null) {
            val target = (websiteMatch.groupValues[1].ifBlank { websiteMatch.groupValues[2] }.ifBlank { websiteMatch.groupValues[3] }).trim()
            if (target.isNotBlank()) return DeviceCommandPlan.SearchWebsite(target)
        }
        if ((lower.contains("website") && (lower.contains("internet") || lower.contains("search") || lower.contains("open"))) ||
            Regex("""^open\s+(?:https?://)?[a-z0-9.-]+\.[a-z]{2,}(?:/\S*)?$""", RegexOption.IGNORE_CASE).matches(trimmed)
        ) {
            val cleanSite = trimmed
                .replace(Regex("""\b(search|for|a|particular|website|site|on|in|the|internet|open|please|tell me)\b""", RegexOption.IGNORE_CASE), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
            if (cleanSite.isNotBlank()) return DeviceCommandPlan.SearchWebsite(cleanSite)
        }

        // 5B. Google Maps, Nearby Places, and Navigation Directions
        val explicitMapsPhrase = listOf(
            "near me", "nearest ", "closest ", "directions to ", "direction to ",
            "how do i get to ", "how to get to ", "take me to ", "navigate to ",
            "route to ", "drive to ", "walk to ", "open maps", "google maps",
            "my location", "current location", "hospital near", "pharmacy near",
            "bank near", "atm near", "restaurant near", "hotel near", "filling station",
            "petrol station", "police station near", "airport near", "market near"
        ).any { lower.contains(it) }

        if (explicitMapsPhrase && !lower.contains("=")) {
            val isDir = listOf(
                "directions to", "direction to", "how do i get to", "how to get to",
                "take me to", "navigate to", "route to", "drive to", "walk to"
            ).any { lower.contains(it) }

            val cleanedMapQuery = trimmed
                .replace(
                    Regex(
                        """^(?:can you\s+)?(?:please\s+)?(?:give me\s+)?(?:get\s+)?(?:show me\s+)?(?:find\s+|search\s+)?(?:directions?\s+to|how\s+(?:do\s+i\s+|to\s+)?get\s+to|take\s+me\s+to|navigate\s+to|route\s+to|drive\s+to|walk\s+to|open\s+(?:google\s+)?maps\s*(?:for|to|search)?|where\s+is\s+(?:the\s+)?)\s*""",
                        RegexOption.IGNORE_CASE
                    ),
                    ""
                )
                .replace(Regex("""\b(?:on google maps|on maps|in maps|please)\b""", RegexOption.IGNORE_CASE), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
                .trimEnd('?', '.', '!')

            val effectiveQuery = cleanedMapQuery.ifBlank { trimmed.trimEnd('?', '.', '!') }
            return DeviceCommandPlan.SearchMaps(query = effectiveQuery, isDirections = isDir)
        }

        // 6. Simple Offline Open/Launch App ("open WhatsApp", "launch TikTok", "run Calculator")
        val openAppRegex = Regex(
            """^(?:can you\s+)?(?:please\s+)?(?:open|launch|run|start)\s+(?:my\s+|the\s+)?(.+?)(?:\s+app)?$""",
            RegexOption.IGNORE_CASE
        )
        val openAppMatch = openAppRegex.find(trimmed)
        if (openAppMatch != null) {
            val appName = openAppMatch.groupValues[1].trim()
            // Do not hijack math/science questions like "start 2x - 5"
            if (appName.isNotBlank() && !appName.contains("=") && appName.length <= 45) {
                return DeviceCommandPlan.OpenApp(appName)
            }
        }

        return null
    }

    fun launchUriWithFallback(
        context: Context,
        primaryUri: String?,
        fallbackUri: String? = null
    ): Boolean {
        val candidates = listOfNotNull(primaryUri, fallbackUri).filter { it.isNotBlank() }
        for (target in candidates) {
            try {
                if (target.startsWith("pkg:", ignoreCase = true)) {
                    val pkg = target.removePrefix("pkg:").trim()
                    val launchIntent = context.packageManager.getLaunchIntentForPackage(pkg)?.apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    if (launchIntent != null) {
                        context.startActivity(launchIntent)
                        return true
                    }
                } else {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse(target)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                    return true
                }
            } catch (_: Exception) {
            }
        }
        return false
    }

    private fun resolveAppDeepLinkAndFallback(appQuery: String, matched: InstalledAppInfo?): Pair<String, String> {
        val lower = appQuery.lowercase(Locale.US).trim()
        val pkgUri = matched?.let { "pkg:${it.packageName}" }
        return when {
            lower.contains("whatsapp") -> (pkgUri ?: "whatsapp://") to "https://wa.me/"
            lower.contains("tiktok") || lower.contains("tik tok") -> (pkgUri ?: "tiktok://") to "https://www.tiktok.com/"
            lower.contains("youtube") -> (pkgUri ?: "youtube://") to "https://www.youtube.com/"
            lower.contains("instagram") -> (pkgUri ?: "instagram://") to "https://www.instagram.com/"
            lower.contains("facebook") || lower == "fb" -> (pkgUri ?: "fb://") to "https://www.facebook.com/"
            lower.contains("google") -> (pkgUri ?: "google://") to "https://www.google.com/"
            lower.contains("play store") -> (pkgUri ?: "market://details?id=com.android.vending") to "https://play.google.com/store"
            lower.contains("phone") || lower.contains("dialer") -> (pkgUri ?: "tel:") to "tel:"
            lower.contains("camera") -> (pkgUri ?: "camera://") to "camera://"
            else -> (pkgUri ?: "https://www.google.com/search?q=${URLEncoder.encode(appQuery, "UTF-8")}") to
                "https://www.google.com/search?q=${URLEncoder.encode(appQuery, "UTF-8")}"
        }
    }

    fun prepareAppLaunch(context: Context, appQuery: String): ActionExecutionResult {
        val apps = getInstalledLaunchableApps(context)
        val match = findBestMatchingApp(apps, appQuery)
        val displayName = match?.appName ?: appQuery.trim().replaceFirstChar { it.titlecase(Locale.US) }
        val (primaryUri, fallbackUrl) = resolveAppDeepLinkAndFallback(appQuery, match)
        return ActionExecutionResult(
            launched = false,
            summaryText = "Opening $displayName for you...",
            actionUri = primaryUri,
            fallbackUri = fallbackUrl,
            actionLabel = "OPEN ${displayName.uppercase(Locale.US)} NOW",
            displayUrl = if (fallbackUrl.startsWith("http")) fallbackUrl else null,
            matchedApp = match
        )
    }

    fun prepareAppSearch(context: Context, appQuery: String, searchQuery: String): ActionExecutionResult {
        val apps = getInstalledLaunchableApps(context)
        val matched = findBestMatchingApp(apps, appQuery)
        val lowerApp = appQuery.lowercase(Locale.US)
        val encoded = URLEncoder.encode(searchQuery, "UTF-8")

        val (deepLink, webUrl, labelTitle) = when {
            lowerApp.contains("tiktok") || lowerApp.contains("tik tok") ->
                Triple("snssdk1233://search?keyword=$encoded", "https://www.tiktok.com/search?q=$encoded", "TIKTOK")
            lowerApp.contains("youtube") ->
                Triple("youtube://results?search_query=$encoded", "https://www.youtube.com/results?search_query=$encoded", "YOUTUBE")
            lowerApp.contains("instagram") ->
                Triple("instagram://", "https://www.instagram.com/explore/search/keyword/?q=$encoded", "INSTAGRAM")
            lowerApp.contains("facebook") || lowerApp == "fb" ->
                Triple("fb://", "https://www.facebook.com/search/top?q=$encoded", "FACEBOOK")
            lowerApp.contains("twitter") || lowerApp == "x" ->
                Triple("https://x.com/search?q=$encoded", "https://x.com/search?q=$encoded", "X")
            lowerApp.contains("spotify") ->
                Triple("spotify:search:$encoded", "https://open.spotify.com/search/$encoded", "SPOTIFY")
            lowerApp.contains("maps") ->
                Triple("geo:0,0?q=$encoded", "https://www.google.com/maps/search/?api=1&query=$encoded", "MAPS")
            lowerApp.contains("play store") ->
                Triple("market://search?q=$encoded&c=apps", "https://play.google.com/store/search?q=$encoded&c=apps", "PLAY STORE")
            else ->
                Triple("https://www.google.com/search?q=$encoded", "https://www.google.com/search?q=$encoded", "GOOGLE")
        }

        val cleanSearchUpper = searchQuery.trim().uppercase(Locale.US).take(26)
        return ActionExecutionResult(
            launched = false,
            summaryText = "Searching for \"$searchQuery\" on ${matched?.appName ?: labelTitle.lowercase(Locale.US).replaceFirstChar { it.titlecase(Locale.US) }}...",
            actionUri = deepLink,
            fallbackUri = webUrl,
            actionLabel = "OPEN $labelTitle SEARCH $cleanSearchUpper",
            displayUrl = webUrl,
            matchedApp = matched
        )
    }

    fun prepareWhatsAppAction(
        context: Context,
        textToSend: String,
        recipientName: String? = null
    ): ActionExecutionResult {
        val apps = getInstalledLaunchableApps(context)
        val whatsApp = findBestMatchingApp(apps, "whatsapp")
        val encodedText = URLEncoder.encode(textToSend, "UTF-8")
        val deepLink = "whatsapp://send?text=$encodedText"
        val fallbackUrl = "https://wa.me/?text=$encodedText"

        val targetDesc = recipientName?.trim()?.takeIf { it.isNotBlank() } ?: "your contact"
        val btnLabel = if (!recipientName.isNullOrBlank()) {
            "OPEN WHATSAPP TO SEND TO ${recipientName.trim().uppercase(Locale.US)}"
        } else {
            "OPEN WHATSAPP TO SEND"
        }

        return ActionExecutionResult(
            launched = false,
            summaryText = "I have written it. Press the button, choose $targetDesc, paste and send.",
            actionUri = deepLink,
            fallbackUri = fallbackUrl,
            actionLabel = btnLabel,
            displayUrl = fallbackUrl,
            matchedApp = whatsApp
        )
    }

    fun preparePlayStoreSearch(query: String): ActionExecutionResult {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val marketUri = "market://search?q=$encoded&c=apps"
        val webUri = "https://play.google.com/store/search?q=$encoded&c=apps"
        return ActionExecutionResult(
            launched = false,
            summaryText = "Searching Google Play Store for \"$query\"...",
            actionUri = marketUri,
            fallbackUri = webUri,
            actionLabel = "OPEN PLAY STORE SEARCH",
            displayUrl = webUri
        )
    }

    fun prepareAppleStoreSearch(query: String): ActionExecutionResult {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val appleUrl = "https://apps.apple.com/us/search?term=$encoded"
        return ActionExecutionResult(
            launched = false,
            summaryText = "Searching Apple App Store for \"$query\"...",
            actionUri = appleUrl,
            fallbackUri = appleUrl,
            actionLabel = "OPEN APPLE STORE SEARCH",
            displayUrl = appleUrl
        )
    }

    fun prepareWebsiteOpen(urlOrQuery: String): ActionExecutionResult {
        val trimmed = urlOrQuery.trim()
        val looksLikeDomain = Regex("""^(?:https?://)?[a-zA-Z0-9-]+(?:\.[a-zA-Z0-9-]+)+(?:/\S*)?$""").matches(trimmed)
        val targetUrl = when {
            trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            looksLikeDomain -> "https://$trimmed"
            else -> "https://www.google.com/search?q=${URLEncoder.encode(trimmed, "UTF-8")}"
        }
        return ActionExecutionResult(
            launched = false,
            summaryText = "Searching website for \"$trimmed\"...",
            actionUri = targetUrl,
            fallbackUri = targetUrl,
            actionLabel = "OPEN WEBSITE NOW",
            displayUrl = targetUrl
        )
    }

    fun prepareMapsAction(query: String, isDirections: Boolean = false): ActionExecutionResult {
        val clean = query.trim().ifBlank { "Nigeria" }
        val encoded = URLEncoder.encode(clean, "UTF-8")
        return if (isDirections) {
            val navUri = "google.navigation:q=$encoded"
            val webDirUrl = "https://www.google.com/maps/dir/?api=1&destination=$encoded"
            ActionExecutionResult(
                launched = false,
                summaryText = "Getting directions to \"$clean\" on Google Maps...",
                actionUri = navUri,
                fallbackUri = webDirUrl,
                actionLabel = "START DIRECTIONS IN MAPS",
                displayUrl = webDirUrl
            )
        } else {
            val geoUri = "geo:0,0?q=$encoded"
            val webSearchUrl = "https://www.google.com/maps/search/?api=1&query=$encoded"
            ActionExecutionResult(
                launched = false,
                summaryText = "Searching Google Maps for \"$clean\"...",
                actionUri = geoUri,
                fallbackUri = webSearchUrl,
                actionLabel = "OPEN IN GOOGLE MAPS",
                displayUrl = webSearchUrl
            )
        }
    }

    fun executeAppLaunch(context: Context, appQuery: String): ActionExecutionResult {
        val apps = getInstalledLaunchableApps(context)
        val match = findBestMatchingApp(apps, appQuery)
        if (match != null) {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(match.packageName)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (launchIntent != null) {
                return try {
                    context.startActivity(launchIntent)
                    ActionExecutionResult(
                        launched = true,
                        summaryText = "Opening ${match.appName} for you...",
                        actionUri = "pkg:${match.packageName}",
                        actionLabel = "OPEN ${match.appName.uppercase(Locale.US)} NOW",
                        matchedApp = match
                    )
                } catch (e: Exception) {
                    ActionExecutionResult(
                        launched = false,
                        summaryText = "Found ${match.appName}, tap below to launch it.",
                        actionUri = "pkg:${match.packageName}",
                        actionLabel = "OPEN ${match.appName.uppercase(Locale.US)} NOW",
                        matchedApp = match
                    )
                }
            }
        }

        // Direct fallback for system Settings if not returned by launcher query
        if (appQuery.contains("setting", ignoreCase = true)) {
            return try {
                context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                ActionExecutionResult(launched = true, summaryText = "Opening Settings for you...")
            } catch (_: Exception) {
                ActionExecutionResult(launched = false, summaryText = "Could not open Settings.")
            }
        }

        val encoded = URLEncoder.encode(appQuery, "UTF-8")
        val playUrl = "https://play.google.com/store/search?q=$encoded&c=apps"
        return ActionExecutionResult(
            launched = false,
            summaryText = "\"$appQuery\" is not installed on this phone yet. Tap below to search it on Google Play Store.",
            actionUri = "market://search?q=$encoded&c=apps",
            fallbackUri = playUrl,
            actionLabel = "Search $appQuery on Play Store",
            displayUrl = playUrl
        )
    }

    fun executeAppSearch(context: Context, appQuery: String, searchQuery: String): ActionExecutionResult {
        val prepared = prepareAppSearch(context, appQuery, searchQuery)
        val launched = launchUriWithFallback(context, prepared.actionUri, prepared.fallbackUri)
        return prepared.copy(launched = launched)
    }

    private fun buildNativeSearchIntents(
        packageName: String,
        lowerApp: String,
        rawQuery: String,
        encodedQuery: String,
        fallbackWebUrl: String
    ): List<Intent> {
        val list = mutableListOf<Intent>()
        when {
            lowerApp.contains("google") || lowerApp.contains("chrome") -> {
                list.add(Intent(Intent.ACTION_WEB_SEARCH).apply {
                    putExtra(android.app.SearchManager.QUERY, rawQuery)
                    setPackage(packageName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
                list.add(Intent(Intent.ACTION_VIEW, Uri.parse(fallbackWebUrl)).apply {
                    setPackage(packageName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            }
            lowerApp.contains("tiktok") || lowerApp.contains("tik tok") -> {
                list.add(Intent(Intent.ACTION_VIEW, Uri.parse("snssdk1233://search?keyword=$encodedQuery")).apply {
                    setPackage(packageName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
                list.add(Intent(Intent.ACTION_VIEW, Uri.parse(fallbackWebUrl)).apply {
                    setPackage(packageName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            }
            lowerApp.contains("youtube") -> {
                list.add(Intent(Intent.ACTION_SEARCH).apply {
                    putExtra(android.app.SearchManager.QUERY, rawQuery)
                    setPackage(packageName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
                list.add(Intent(Intent.ACTION_VIEW, Uri.parse(fallbackWebUrl)).apply {
                    setPackage(packageName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            }
            lowerApp.contains("maps") -> {
                list.add(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$encodedQuery")).apply {
                    setPackage(packageName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            }
            else -> {
                list.add(Intent(Intent.ACTION_SEARCH).apply {
                    putExtra(android.app.SearchManager.QUERY, rawQuery)
                    setPackage(packageName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
                list.add(Intent(Intent.ACTION_VIEW, Uri.parse(fallbackWebUrl)).apply {
                    setPackage(packageName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            }
        }
        return list
    }

    fun executeWhatsAppAction(
        context: Context,
        textToSend: String,
        recipientName: String? = null
    ): ActionExecutionResult {
        val prepared = prepareWhatsAppAction(context, textToSend, recipientName)
        return prepared
    }

    fun executePlayStoreSearch(context: Context, query: String): ActionExecutionResult {
        val prepared = preparePlayStoreSearch(query)
        val launched = launchUriWithFallback(context, prepared.actionUri, prepared.fallbackUri)
        return prepared.copy(launched = launched)
    }

    fun executeAppleStoreSearch(context: Context, query: String): ActionExecutionResult {
        val prepared = prepareAppleStoreSearch(query)
        val launched = launchUriWithFallback(context, prepared.actionUri, prepared.fallbackUri)
        return prepared.copy(launched = launched)
    }

    fun executeWebsiteOpen(context: Context, urlOrQuery: String): ActionExecutionResult {
        val prepared = prepareWebsiteOpen(urlOrQuery)
        val launched = launchUriWithFallback(context, prepared.actionUri, prepared.fallbackUri)
        return prepared.copy(launched = launched)
    }

    suspend fun fetchAppleAppStoreResults(query: String): List<ResearchSource> = withContext(Dispatchers.IO) {
        return@withContext try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val req = Request.Builder()
                .url("https://itunes.apple.com/search?term=$encoded&entity=software&limit=3")
                .addHeader("User-Agent", "CelestraAI/2.0 (Android)")
                .build()
            val resp = httpClient.newCall(req).execute()
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful || body.isBlank()) return@withContext emptyList()
            val root = JSONObject(body)
            val results = root.optJSONArray("results") ?: return@withContext emptyList()
            val out = mutableListOf<ResearchSource>()
            for (i in 0 until results.length()) {
                val item = results.optJSONObject(i) ?: continue
                val name = item.optString("trackName").trim()
                val seller = item.optString("sellerName").trim()
                val price = item.optString("formattedPrice", "Free")
                val rating = item.optDouble("averageUserRating", 0.0)
                val url = item.optString("trackViewUrl").trim()
                val icon = item.optString("artworkUrl100").trim().ifBlank { null }
                if (name.isNotBlank() && url.isNotBlank()) {
                    val ratingStr = if (rating > 0.0) String.format(Locale.US, "%.1f★", rating) else "No rating"
                    out.add(
                        ResearchSource(
                            title = "Apple App Store: $name",
                            snippet = "Developer: $seller • $price • $ratingStr",
                            url = url,
                            imageUrl = icon
                        )
                    )
                }
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun fetchNominatimPlaces(query: String): List<ResearchSource> = withContext(Dispatchers.IO) {
        return@withContext try {
            val clean = query
                .replace(Regex("""\b(nearest|closest|near me|my location|current location)\b""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""\s+"""), " ")
                .trim()
                .ifBlank { "Lagos Nigeria" }
            val encoded = URLEncoder.encode(clean, "UTF-8")
            val req = Request.Builder()
                .url("https://nominatim.openstreetmap.org/search?format=json&limit=4&q=$encoded")
                .addHeader("User-Agent", "CelestraAI/2.0 (Android)")
                .build()
            val resp = httpClient.newCall(req).execute()
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful || body.isBlank() || !body.trimStart().startsWith("[")) {
                return@withContext emptyList()
            }
            val arr = org.json.JSONArray(body)
            val out = mutableListOf<ResearchSource>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val displayName = obj.optString("display_name").trim()
                val lat = obj.optString("lat").trim()
                val lon = obj.optString("lon").trim()
                val placeType = obj.optString("type").trim()
                if (displayName.isNotBlank() && lat.isNotBlank() && lon.isNotBlank()) {
                    val shortTitle = displayName.substringBefore(",").trim().ifBlank { clean }
                    val mapsUrl = "https://www.google.com/maps/search/?api=1&query=$lat,$lon"
                    val typeLabel = if (placeType.isNotBlank()) " • ${placeType.replace('_', ' ')}" else ""
                    out.add(
                        ResearchSource(
                            title = "Map Pin: $shortTitle",
                            snippet = "$displayName\nCoordinates: $lat, $lon$typeLabel",
                            url = mapsUrl
                        )
                    )
                }
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }
}
