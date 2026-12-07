package com.example.util

import android.app.ActivityManager
import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import java.net.URI
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

data class EdgeCacheEntry(
    val response: String,
    val timestampMs: Long
)

data class EdgeCacheStats(
    val memoryItems: Int,
    val ttlSeconds: Long,
    val maxItems: Int
)

/**
 * Distributed Edge Neural Cache (Android Kotlin implementation):
 * SHA-256 prompt keys + thread-safe LRU eviction + TTL expiration + SharedPreferences persistence.
 */
class EdgeNeuralCache(
    context: Context? = null,
    private val maxMemoryItems: Int = 500,
    ttlSeconds: Long = 3600L
) {
    private val ttlMs: Long = ttlSeconds.coerceAtLeast(10L) * 1000L
    private val mutex = Mutex()
    private val memoryCache = object : LinkedHashMap<String, EdgeCacheEntry>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, EdgeCacheEntry>?): Boolean {
            return size > maxMemoryItems
        }
    }
    private val prefs: SharedPreferences? =
        context?.getSharedPreferences("celestra_edge_cache", Context.MODE_PRIVATE)
    private val moshi = Moshi.Builder().build()
    private val storeAdapter = moshi.adapter<Map<String, Map<String, Any?>>>(
        Types.newParameterizedType(
            Map::class.java,
            String::class.java,
            Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
        )
    )

    init {
        loadFromStorage()
    }

    fun hashKey(key: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun loadFromStorage() {
        val raw = prefs?.getString("entries", null) ?: return
        runCatching {
            val parsed = storeAdapter.fromJson(raw) ?: return@runCatching
            val now = System.currentTimeMillis()
            parsed.forEach { (hash, entryMap) ->
                val resp = entryMap["response"] as? String ?: return@forEach
                val ts = (entryMap["timestampMs"] as? Number)?.toLong() ?: return@forEach
                if (now - ts < ttlMs) {
                    memoryCache[hash] = EdgeCacheEntry(resp, ts)
                }
            }
        }
    }

    private fun saveToStorageLocked() {
        val p = prefs ?: return
        runCatching {
            val snapshot = memoryCache.entries.toList().takeLast(120).associate { (k, v) ->
                k to mapOf("response" to v.response, "timestampMs" to v.timestampMs)
            }
            p.edit().putString("entries", storeAdapter.toJson(snapshot)).apply()
        }
    }

    suspend fun get(prompt: String): String? = mutex.withLock {
        val keyHash = hashKey(prompt)
        val entry = memoryCache[keyHash] ?: return@withLock null
        val now = System.currentTimeMillis()
        if (now - entry.timestampMs < ttlMs) {
            entry.response
        } else {
            memoryCache.remove(keyHash)
            saveToStorageLocked()
            null
        }
    }

    suspend fun set(prompt: String, response: String) = mutex.withLock {
        val keyHash = hashKey(prompt)
        memoryCache[keyHash] = EdgeCacheEntry(response = response, timestampMs = System.currentTimeMillis())
        saveToStorageLocked()
    }

    suspend fun cleanupExpired(): Int = mutex.withLock {
        val now = System.currentTimeMillis()
        val before = memoryCache.size
        val expiredKeys = memoryCache.entries.filter { now - it.value.timestampMs >= ttlMs }.map { it.key }
        expiredKeys.forEach { memoryCache.remove(it) }
        if (expiredKeys.isNotEmpty()) {
            saveToStorageLocked()
        }
        before - memoryCache.size
    }

    suspend fun clear() = mutex.withLock {
        memoryCache.clear()
        prefs?.edit()?.remove("entries")?.apply()
    }

    suspend fun stats(): EdgeCacheStats = mutex.withLock {
        EdgeCacheStats(
            memoryItems = memoryCache.size,
            ttlSeconds = ttlMs / 1000L,
            maxItems = maxMemoryItems
        )
    }
}

data class DaemonTelemetry(
    val cpuCores: Int,
    val heapUsedMb: Long,
    val heapTotalMb: Long,
    val heapMaxMb: Long,
    val systemRamAvailMb: Long?,
    val systemRamTotalMb: Long?,
    val networkOnline: Boolean,
    val networkTransport: String,
    val batteryPercent: Int?,
    val timestampMs: Long
)

data class DeviceProtocolResult(
    val allowed: Boolean,
    val command: String,
    val message: String
)

/**
 * Real-time System Defense & Telemetry Daemon backed by Android platform APIs.
 */
class SystemDefenseDaemon(
    private val context: Context? = null,
    private val scanIntervalMs: Long = 5000L,
    private val onAlert: ((String) -> Unit)? = null
) {
    private var scanJob: Job? = null
    @Volatile
    var isRunning: Boolean = false
        private set

    @Volatile
    private var lastTelemetry: DaemonTelemetry = captureTelemetry()

    private val recentAlerts = mutableListOf<String>()

    fun start(scope: CoroutineScope) {
        if (isRunning) return
        isRunning = true
        lastTelemetry = runDefenseScan()
        scanJob = scope.launch {
            while (isActive && isRunning) {
                delay(scanIntervalMs)
                runCatching { runDefenseScan() }
            }
        }
    }

    fun stop() {
        isRunning = false
        scanJob?.cancel()
        scanJob = null
    }

    fun runDefenseScan(): DaemonTelemetry {
        val telemetry = captureTelemetry()
        lastTelemetry = telemetry
        if (telemetry.heapMaxMb > 0 && telemetry.heapUsedMb.toDouble() / telemetry.heapMaxMb > 0.90) {
            val alert = "HIGH MEMORY: ${telemetry.heapUsedMb}MB / ${telemetry.heapMaxMb}MB"
            synchronized(recentAlerts) {
                if (recentAlerts.lastOrNull() != alert) {
                    recentAlerts.add(alert)
                    if (recentAlerts.size > 20) recentAlerts.removeAt(0)
                }
            }
            onAlert?.invoke(alert)
        }
        return telemetry
    }

    fun getTelemetry(): DaemonTelemetry = lastTelemetry

    fun getAlerts(): List<String> = synchronized(recentAlerts) { recentAlerts.toList() }

    private fun captureTelemetry(): DaemonTelemetry {
        val runtime = Runtime.getRuntime()
        val heapTotal = (runtime.totalMemory() / (1024L * 1024L)).coerceAtLeast(1L)
        val heapUsed = ((runtime.totalMemory() - runtime.freeMemory()) / (1024L * 1024L)).coerceAtLeast(0L)
        val heapMax = (runtime.maxMemory() / (1024L * 1024L)).coerceAtLeast(heapTotal)

        var sysAvail: Long? = null
        var sysTotal: Long? = null
        var netOnline = false
        var transport = "unknown"
        var batteryPct: Int? = null

        context?.let { ctx ->
            runCatching {
                val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                if (am != null) {
                    val mi = ActivityManager.MemoryInfo()
                    am.getMemoryInfo(mi)
                    sysAvail = mi.availMem / (1024L * 1024L)
                    sysTotal = mi.totalMem / (1024L * 1024L)
                }
            }
            runCatching {
                val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                val net = cm?.activeNetwork
                val caps = if (net != null) cm.getNetworkCapabilities(net) else null
                if (caps != null) {
                    netOnline = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    transport = when {
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
                        else -> "Other"
                    }
                } else {
                    transport = "Offline"
                }
            }
            runCatching {
                val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
                val pct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                if (pct != null && pct in 0..100) {
                    batteryPct = pct
                }
            }
        }

        return DaemonTelemetry(
            cpuCores = runtime.availableProcessors().coerceAtLeast(1),
            heapUsedMb = heapUsed,
            heapTotalMb = heapTotal,
            heapMaxMb = heapMax,
            systemRamAvailMb = sysAvail,
            systemRamTotalMb = sysTotal,
            networkOnline = netOnline,
            networkTransport = transport,
            batteryPercent = batteryPct,
            timestampMs = System.currentTimeMillis()
        )
    }

    suspend fun executeDeviceProtocol(
        command: String,
        payload: Map<String, Any?> = emptyMap(),
        onOpenUrl: ((String) -> Unit)? = null,
        onFlashlight: ((Boolean) -> Result<String>)? = null,
        onNotify: ((String, String) -> Result<String>)? = null,
        onLockDevice: (suspend () -> String)? = null
    ): DeviceProtocolResult {
        val cleanCmd = command.trim().lowercase(Locale.US)
        if (cleanCmd !in ALLOWED_COMMANDS) {
            return DeviceProtocolResult(
                allowed = false,
                command = cleanCmd,
                message = "[SYSTEM API] BLOCKED unknown command '$cleanCmd' — Not in allowlist (${ALLOWED_COMMANDS.joinToString(", ")})."
            )
        }

        return when (cleanCmd) {
            "scan" -> {
                val snap = runDefenseScan()
                DeviceProtocolResult(
                    allowed = true,
                    command = cleanCmd,
                    message = "[SYSTEM API] Executed 'scan': CPU=${snap.cpuCores} cores, Heap=${snap.heapUsedMb}/${snap.heapMaxMb}MB, Net=${snap.networkTransport} (online=${snap.networkOnline})."
                )
            }
            "open_url" -> {
                val rawUrl = (payload["url"] as? String).orEmpty().trim()
                val safeUri = runCatching { URI(rawUrl) }.getOrNull()
                if (safeUri == null || safeUri.scheme?.lowercase(Locale.US) != "https" || safeUri.host.isNullOrBlank()) {
                    DeviceProtocolResult(
                        allowed = false,
                        command = cleanCmd,
                        message = "[SYSTEM API] BLOCKED unsafe open_url '$rawUrl'. Only valid https:// URLs are permitted."
                    )
                } else {
                    onOpenUrl?.invoke(rawUrl)
                    DeviceProtocolResult(
                        allowed = true,
                        command = cleanCmd,
                        message = "[SYSTEM API] Opening verified HTTPS URL: $rawUrl"
                    )
                }
            }
            "flashlight" -> {
                val enable = (payload["on"] as? Boolean) ?: (payload["enabled"] as? Boolean) ?: true
                val res = onFlashlight?.invoke(enable)
                val msg = res?.fold(
                    onSuccess = { "[SYSTEM API] Flashlight: $it" },
                    onFailure = { "[SYSTEM API] Flashlight unavailable: ${it.message}" }
                ) ?: "[SYSTEM API] Flashlight handler not attached."
                DeviceProtocolResult(allowed = true, command = cleanCmd, message = msg)
            }
            "notify" -> {
                val title = (payload["title"] as? String).orEmpty().ifBlank { "CELESTRA" }
                val body = (payload["body"] as? String).orEmpty().ifBlank { "Notification from CELESTRA Core." }
                val res = onNotify?.invoke(title, body)
                val msg = res?.fold(
                    onSuccess = { "[SYSTEM API] $it" },
                    onFailure = { "[SYSTEM API] Notification blocked: ${it.message}" }
                ) ?: "[SYSTEM API] Notification handler not attached."
                DeviceProtocolResult(allowed = true, command = cleanCmd, message = msg)
            }
            "lock" -> {
                val msg = onLockDevice?.invoke()
                    ?: "[SYSTEM API] No paired remote workstation/device available to lock."
                DeviceProtocolResult(allowed = true, command = cleanCmd, message = msg)
            }
            else -> DeviceProtocolResult(allowed = false, command = cleanCmd, message = "Unsupported command")
        }
    }

    companion object {
        val ALLOWED_COMMANDS = setOf("scan", "open_url", "flashlight", "notify", "lock")
    }
}

enum class AgentTaskStatus {
    PENDING,
    QUEUED,
    RUNNING,
    COMPLETED,
    FAILED
}

data class AgentTask(
    val taskId: String,
    val agentType: String,
    val instruction: String,
    val status: AgentTaskStatus,
    val result: String? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
    val finishedAtMs: Long? = null
)

/**
 * Autonomous Multi-Agent Coroutine Orchestrator with bounded concurrency queue.
 */
class MultiAgentOrchestrator(
    private val maxWorkers: Int = 4
) {
    private val semaphore = Semaphore(maxWorkers.coerceAtLeast(1))
    private val tasks = ConcurrentHashMap<String, AgentTask>()
    private val seq = AtomicLong(0L)
    private val activeJobs = ConcurrentHashMap<String, Job>()

    fun dispatchAgent(
        scope: CoroutineScope,
        agentType: String,
        instruction: String,
        executor: suspend () -> String,
        onComplete: ((AgentTask) -> Unit)? = null
    ): String {
        val cleanType = agentType.trim().lowercase(Locale.US).ifBlank { "general" }
        val taskId = "${cleanType}_${System.currentTimeMillis()}_${seq.incrementAndGet()}"
        val initialStatus = if (semaphore.availablePermits > 0) AgentTaskStatus.PENDING else AgentTaskStatus.QUEUED
        val initialTask = AgentTask(
            taskId = taskId,
            agentType = cleanType,
            instruction = instruction,
            status = initialStatus
        )
        tasks[taskId] = initialTask

        val job = scope.launch {
            semaphore.acquire()
            try {
                tasks[taskId] = tasks[taskId]!!.copy(status = AgentTaskStatus.RUNNING)
                val output = executor()
                val completed = tasks[taskId]!!.copy(
                    status = AgentTaskStatus.COMPLETED,
                    result = output,
                    finishedAtMs = System.currentTimeMillis()
                )
                tasks[taskId] = completed
                onComplete?.invoke(completed)
            } catch (ce: CancellationException) {
                val cancelled = tasks[taskId]!!.copy(
                    status = AgentTaskStatus.FAILED,
                    result = "Cancelled",
                    finishedAtMs = System.currentTimeMillis()
                )
                tasks[taskId] = cancelled
                throw ce
            } catch (e: Exception) {
                val failed = tasks[taskId]!!.copy(
                    status = AgentTaskStatus.FAILED,
                    result = e.message ?: "Execution failed",
                    finishedAtMs = System.currentTimeMillis()
                )
                tasks[taskId] = failed
                onComplete?.invoke(failed)
            } finally {
                activeJobs.remove(taskId)
                semaphore.release()
            }
        }
        activeJobs[taskId] = job
        return taskId
    }

    fun getTask(taskId: String): AgentTask? = tasks[taskId]

    fun listTasks(): List<AgentTask> = tasks.values.sortedByDescending { it.createdAtMs }

    fun shutdown() {
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
    }
}

sealed interface CoreCommand {
    data object Status : CoreCommand
    data object ListTasks : CoreCommand
    data class InspectTask(val taskId: String) : CoreCommand
    data class CodeAgent(val instruction: String) : CoreCommand
    data class MediaAgent(val prompt: String) : CoreCommand
    data class SecurityAgent(val target: String = "") : CoreCommand
    data class DeviceProtocol(val command: String, val payload: Map<String, Any?>) : CoreCommand
    data class CacheControl(val clear: Boolean) : CoreCommand
}

/**
 * Unified CELESTRA Core Controller combining EdgeNeuralCache, SystemDefenseDaemon,
 * and MultiAgentOrchestrator.
 */
class CelestraCore(
    context: Context? = null,
    onAlert: ((String) -> Unit)? = null
) {
    val cache = EdgeNeuralCache(context = context)
    val daemon = SystemDefenseDaemon(context = context, onAlert = onAlert)
    val orchestrator = MultiAgentOrchestrator(maxWorkers = 4)

    @Volatile
    var booted: Boolean = false
        private set

    @Volatile
    var gameMode: String? = null // null = normal, "yesno" = Yes/No game
        private set

    @Volatile
    var lastQuestion: String = ""
        private set

    @Volatile
    var lastAnswer: String = ""
        private set

    private val _gameHistory = mutableListOf<YesNoHistoryEntry>()
    val gameHistory: List<YesNoHistoryEntry>
        get() = synchronized(_gameHistory) { _gameHistory.toList() }

    private val moshi = Moshi.Builder().build()
    private val jsonMapAdapter = moshi.adapter<Map<String, Any?>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )

    fun boot(scope: CoroutineScope) {
        if (booted) return
        daemon.start(scope)
        booted = true
    }

    fun shutdown() {
        daemon.stop()
        orchestrator.shutdown()
        booted = false
    }

    fun enterYesNoGameMode() {
        gameMode = "yesno"
        lastQuestion = ""
        lastAnswer = ""
        synchronized(_gameHistory) { _gameHistory.clear() }
    }

    fun exitGameMode() {
        gameMode = null
        lastQuestion = ""
        lastAnswer = ""
        synchronized(_gameHistory) { _gameHistory.clear() }
    }

    fun isGameStartCommand(text: String): Boolean {
        val lock = StickToCommandHelper.detectNewCommand(text.lowercase(Locale.US))
        return lock?.type == CommandLockType.YES_OR_NO_ONLY
    }

    fun isGameOverCommand(text: String): Boolean {
        val lockType = if (gameMode == "yesno") CommandLockType.YES_OR_NO_ONLY else CommandLockType.FREE
        return StickToCommandHelper.isStopCommand(text.lowercase(Locale.US), lockType)
    }

    /**
     * Unified input processor matching CELESTRA Core v3 Game Mode rules:
     * 1. Check Game Over FIRST (before cache, before Yes/No lock).
     * 2. Check Game Start -> enter "yesno" mode.
     * 3. While in "yesno" mode -> BYPASS EdgeNeuralCache completely, answer Yes/No, store history.
     * 4. Normal mode -> use EdgeNeuralCache + normal processor.
     */
    suspend fun processInput(
        userInput: String,
        userName: String = "Friend",
        isCreatorMode: Boolean = false,
        onExplainGameAnswer: (suspend (question: String, answer: String) -> String)? = null,
        onNormalProcess: (suspend (String) -> String)? = null
    ): String {
        val trimmed = userInput.trim()
        if (trimmed.isBlank()) return "Empty input."

        // PRIORITY 1: GAME OVER / EXPLAIN - MUST CHECK FIRST, BEFORE CACHE, BEFORE YES/NO
        if (isGameOverCommand(trimmed)) {
            val prevHistory = gameHistory
            val prevQ = lastQuestion
            val prevA = lastAnswer
            val wasInGame = gameMode == "yesno"
            exitGameMode()

            val recap = StickToCommandHelper.buildGameExitContext(
                lastQuestion = prevQ,
                lastAnswer = prevA,
                userName = userName,
                isCreatorMode = isCreatorMode,
                history = prevHistory
            )
            if (prevQ.isNotBlank() && prevA.isNotBlank()) {
                val customExplain = onExplainGameAnswer?.invoke(prevQ, prevA)?.trim()
                return if (!customExplain.isNullOrBlank()) {
                    "$recap\n\n$customExplain"
                } else {
                    recap
                }
            }
            return if (wasInGame) recap else "Normal mode is active."
        }

        // PRIORITY 2: START YES/NO GAME
        if (isGameStartCommand(trimmed)) {
            enterYesNoGameMode()
            return StickToCommandHelper.buildGameStartConfirmation()
        }

        // PRIORITY 3: IN YES/NO GAME - BYPASS CACHE COMPLETELY!
        if (gameMode == "yesno") {
            val rawAnswer = onNormalProcess?.invoke(trimmed).orEmpty()
            val strictYesNo = StickToCommandHelper.enforceCommandOutput(
                rawOutput = rawAnswer,
                originalQuery = trimmed,
                command = CommandLockState(type = CommandLockType.YES_OR_NO_ONLY, detail = "YES OR NO ONLY"),
                userName = userName,
                isCreatorMode = isCreatorMode
            )
            lastQuestion = trimmed
            lastAnswer = strictYesNo
            synchronized(_gameHistory) {
                _gameHistory.add(YesNoHistoryEntry(question = trimmed, answer = strictYesNo))
                if (_gameHistory.size > 30) _gameHistory.removeAt(0)
            }
            return strictYesNo
        }

        // PRIORITY 4: NORMAL MODE WITH EDGE NEURAL CACHE
        val cached = cache.get(trimmed)
        if (!cached.isNullOrBlank()) {
            return cached
        }

        val computed = onNormalProcess?.invoke(trimmed) ?: formatStatusReport()
        if (computed.isNotBlank()) {
            cache.set(trimmed, computed)
        }
        return computed
    }

    fun parseCoreCommand(rawInput: String): CoreCommand? {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return null
        val low = trimmed.lowercase(Locale.US)

        return when {
            low == "/status" || low == "core status" -> CoreCommand.Status
            low == "/tasks" -> CoreCommand.ListTasks
            low.startsWith("/task ") -> {
                val tid = trimmed.substringAfter(' ').trim()
                if (tid.isNotBlank()) CoreCommand.InspectTask(tid) else null
            }
            low.startsWith("/code ") -> {
                val instr = trimmed.substringAfter(' ').trim()
                if (instr.isNotBlank()) CoreCommand.CodeAgent(instr) else null
            }
            low.startsWith("/media ") -> {
                val p = trimmed.substringAfter(' ').trim()
                if (p.isNotBlank()) CoreCommand.MediaAgent(p) else null
            }
            low == "/scan" || low.startsWith("/scan ") -> {
                CoreCommand.SecurityAgent(trimmed.removePrefix("/scan").trim())
            }
            low.startsWith("/device ") -> {
                val rest = trimmed.substringAfter(' ').trim()
                val firstSpace = rest.indexOf(' ')
                val cmd = if (firstSpace == -1) rest else rest.substring(0, firstSpace)
                val payloadRaw = if (firstSpace == -1) "" else rest.substring(firstSpace + 1).trim()
                val payloadMap = if (payloadRaw.startsWith("{")) {
                    runCatching { jsonMapAdapter.fromJson(payloadRaw) }.getOrNull().orEmpty()
                } else if (payloadRaw.startsWith("https://")) {
                    mapOf("url" to payloadRaw)
                } else {
                    emptyMap()
                }
                if (cmd.isNotBlank()) CoreCommand.DeviceProtocol(cmd, payloadMap) else null
            }
            low == "/cache" || low == "/cache stats" -> CoreCommand.CacheControl(clear = false)
            low == "/cache clear" -> CoreCommand.CacheControl(clear = true)
            else -> null
        }
    }

    suspend fun formatStatusReport(): String {
        val t = daemon.runDefenseScan()
        val c = cache.stats()
        val tasks = orchestrator.listTasks()
        val running = tasks.count { it.status == AgentTaskStatus.RUNNING || it.status == AgentTaskStatus.QUEUED }
        val completed = tasks.count { it.status == AgentTaskStatus.COMPLETED }
        return buildString {
            appendLine("CELESTRA CORE STATUS")
            appendLine("- Daemon: ${if (daemon.isRunning) "ONLINE" else "STANDBY"} | CPU Cores: ${t.cpuCores}")
            appendLine("- Heap Memory: ${t.heapUsedMb}MB / ${t.heapMaxMb}MB")
            if (t.systemRamAvailMb != null && t.systemRamTotalMb != null) {
                appendLine("- Device RAM Free: ${t.systemRamAvailMb}MB / ${t.systemRamTotalMb}MB")
            }
            appendLine("- Network: ${t.networkTransport} (online=${t.networkOnline})")
            if (t.batteryPercent != null) {
                appendLine("- Battery: ${t.batteryPercent}%")
            }
            appendLine("- Edge Cache: ${c.memoryItems}/${c.maxItems} items (TTL ${c.ttlSeconds}s)")
            append("- Multi-Agent Pool: ${tasks.size} total ($running active, $completed completed)")
        }.trim()
    }

    fun formatTasksList(): String {
        val list = orchestrator.listTasks()
        if (list.isEmpty()) return "No background Multi-Agent tasks yet. Try `/code ...`, `/media ...`, or `/scan`."
        return buildString {
            appendLine("MULTI-AGENT TASKS (${list.size}):")
            list.take(12).forEach { t ->
                val preview = t.result?.replace("\n", " ")?.take(70) ?: "..."
                appendLine("• [${t.status}] ${t.taskId} (${t.agentType}): $preview")
            }
        }.trim()
    }

    fun formatTaskDetail(taskId: String): String {
        val t = orchestrator.getTask(taskId) ?: return "Task `$taskId` not found."
        return buildString {
            appendLine("Task ID: ${t.taskId}")
            appendLine("Agent: ${t.agentType} | Status: ${t.status}")
            appendLine("Instruction: ${t.instruction}")
            if (!t.result.isNullOrBlank()) {
                appendLine("Result:")
                append(t.result)
            }
        }.trim()
    }
}
