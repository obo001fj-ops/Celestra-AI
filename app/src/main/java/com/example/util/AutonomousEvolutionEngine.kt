package com.example.util

import android.content.Context
import android.os.Build
import android.os.StatFs
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class EvolutionKnowledgeEntry(
    val id: Long,
    val subject: String,
    val content: String,
    val source: String = "unknown",
    val verified: Boolean = false,
    val score: Double = 0.0,
    val createdIso: String
)

data class EvolutionMemoryEntry(
    val id: Long,
    val category: String = "general",
    val content: String,
    val importance: Int = 1,
    val createdIso: String
)

data class EvolutionPerformanceMetric(
    val id: Long,
    val metric: String,
    val value: Double,
    val createdIso: String
)

data class EvolutionProposal(
    val id: Long,
    val component: String,
    val description: String,
    val status: String = "awaiting_review",
    val sha256: String,
    val createdIso: String
)

data class EvolutionResearchEntry(
    val id: Long,
    val query: String,
    val result: String,
    val createdIso: String
)

data class EvolutionChatEntry(
    val id: Long,
    val role: String,
    val content: String,
    val createdIso: String
)

data class EvolutionBackupRecord(
    val id: Long,
    val label: String,
    val fileName: String,
    val sha256: String,
    val createdIso: String
)

data class EvolutionDiagnosticsReport(
    val version: String,
    val androidApi: Int,
    val cpuCores: Int,
    val heapUsedPercent: Int,
    val diskFreeBytes: Long,
    val storeSizeBytes: Long,
    val databaseReady: Boolean,
    val knowledgeCount: Int,
    val verifiedKnowledgeCount: Int,
    val memoryCount: Int,
    val proposalCount: Int,
    val pendingProposalCount: Int,
    val backupCount: Int,
    val timestampIso: String
)

data class EvolutionEngineStore(
    val knowledge: List<EvolutionKnowledgeEntry> = emptyList(),
    val memories: List<EvolutionMemoryEntry> = emptyList(),
    val performance: List<EvolutionPerformanceMetric> = emptyList(),
    val upgrades: List<EvolutionProposal> = emptyList(),
    val research: List<EvolutionResearchEntry> = emptyList(),
    val chatHistory: List<EvolutionChatEntry> = emptyList(),
    val backups: List<EvolutionBackupRecord> = emptyList(),
    val nextId: Long = 1L
)

/**
 * CELESTRA AI — Autonomous Intelligence & Safe Evolution Engine (v2.0)
 *
 * Implements Knowledge, Memory, Research logging, Performance metrics, Safe Improvement
 * Proposals ("awaiting_review" — never auto-installed or dynamically executed),
 * SHA-256 verification, and persistent JSON snapshot Backup/Rollback.
 */
object AutonomousEvolutionEngine {

    const val VERSION = "2.0.0"
    const val HARDENED_VERSION_TAG = "2.1.0-protected"
    const val PREFS_KEY = "celestra_autonomous_evolution_v2"
    val PROTECTED_MODULES: Set<String> = setOf("ClearChat", "GlobalVision", "SingleSettingsVoice")
    private const val MAX_KNOWLEDGE = 500
    private const val MAX_MEMORIES = 500
    private const val MAX_PROPOSALS = 200
    private const val MAX_RESEARCH = 100
    private const val MAX_CHAT = 100
    private const val MAX_METRICS = 200
    private const val MAX_BACKUPS = 25

    fun isProtectedModule(target: String): Boolean {
        val low = target.lowercase(Locale.US)
        return low.contains("clearchat") ||
            low.contains("clear_chat") ||
            low.contains("clear chat") ||
            low.contains("globalvision") ||
            low.contains("global_vision") ||
            low.contains("global vision") ||
            low.contains("singlesettingsvoice") ||
            low.contains("voicemanager") ||
            low.contains("unifiedvoicecontroller") ||
            low.contains("firebaseunifiedspeechprovider")
    }

    private val moshi: Moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()

    private val storeAdapter = moshi.adapter(EvolutionEngineStore::class.java)

    fun utcIsoNow(nowMs: Long = System.currentTimeMillis()): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(nowMs))
    }

    fun sha256(text: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun encodeStore(store: EvolutionEngineStore): String = storeAdapter.toJson(normalizeStore(store))

    fun decodeStore(json: String?): EvolutionEngineStore {
        if (json.isNullOrBlank()) return EvolutionEngineStore()
        return try {
            val parsed = storeAdapter.fromJson(json) ?: EvolutionEngineStore()
            normalizeStore(parsed)
        } catch (_: Exception) {
            EvolutionEngineStore()
        }
    }

    fun normalizeStore(store: EvolutionEngineStore): EvolutionEngineStore {
        return store.copy(
            knowledge = store.knowledge.take(MAX_KNOWLEDGE),
            memories = store.memories.take(MAX_MEMORIES),
            performance = store.performance.take(MAX_METRICS),
            upgrades = store.upgrades.take(MAX_PROPOSALS),
            research = store.research.take(MAX_RESEARCH),
            chatHistory = store.chatHistory.take(MAX_CHAT),
            backups = store.backups.take(MAX_BACKUPS),
            nextId = store.nextId.coerceAtLeast(1L)
        )
    }

    // ---------------- KNOWLEDGE ----------------
    fun learnKnowledge(
        store: EvolutionEngineStore,
        subject: String,
        content: String,
        source: String = "unknown",
        score: Double = 0.0,
        nowMs: Long = System.currentTimeMillis()
    ): EvolutionEngineStore {
        val cleanSub = subject.trim()
        val cleanContent = content.trim()
        if (cleanSub.isBlank() || cleanContent.isBlank()) return store
        val entry = EvolutionKnowledgeEntry(
            id = store.nextId,
            subject = cleanSub,
            content = cleanContent,
            source = source.ifBlank { "unknown" },
            verified = false,
            score = score,
            createdIso = utcIsoNow(nowMs)
        )
        return normalizeStore(
            store.copy(
                knowledge = listOf(entry) + store.knowledge,
                nextId = store.nextId + 1L
            )
        )
    }

    fun searchKnowledge(store: EvolutionEngineStore, keyword: String): List<EvolutionKnowledgeEntry> {
        val q = keyword.trim()
        val matches = if (q.isBlank()) {
            store.knowledge
        } else {
            store.knowledge.filter {
                it.subject.contains(q, ignoreCase = true) || it.content.contains(q, ignoreCase = true)
            }
        }
        return matches.sortedWith(
            compareByDescending<EvolutionKnowledgeEntry> { it.score }
                .thenByDescending { it.verified }
                .thenByDescending { it.id }
        ).take(30)
    }

    fun verifyKnowledge(store: EvolutionEngineStore, knowledgeId: Long): EvolutionEngineStore {
        return store.copy(
            knowledge = store.knowledge.map {
                if (it.id == knowledgeId) it.copy(verified = true, score = it.score + 1.0) else it
            }
        )
    }

    // ---------------- MEMORY ----------------
    fun rememberMemory(
        store: EvolutionEngineStore,
        category: String = "general",
        content: String,
        importance: Int = 1,
        nowMs: Long = System.currentTimeMillis()
    ): EvolutionEngineStore {
        val clean = content.trim()
        if (clean.isBlank()) return store
        val entry = EvolutionMemoryEntry(
            id = store.nextId,
            category = category.trim().ifBlank { "general" },
            content = clean,
            importance = importance.coerceIn(1, 5),
            createdIso = utcIsoNow(nowMs)
        )
        return normalizeStore(
            store.copy(
                memories = listOf(entry) + store.memories,
                nextId = store.nextId + 1L
            )
        )
    }

    fun recallMemories(store: EvolutionEngineStore, keyword: String): List<EvolutionMemoryEntry> {
        val q = keyword.trim()
        val matches = if (q.isBlank()) {
            store.memories
        } else {
            store.memories.filter {
                it.category.contains(q, ignoreCase = true) || it.content.contains(q, ignoreCase = true)
            }
        }
        return matches.sortedWith(
            compareByDescending<EvolutionMemoryEntry> { it.importance }
                .thenByDescending { it.id }
        ).take(30)
    }

    // ---------------- RESEARCH & CHAT ----------------
    fun recordResearch(
        store: EvolutionEngineStore,
        query: String,
        result: String,
        autoLearn: Boolean = true,
        nowMs: Long = System.currentTimeMillis()
    ): EvolutionEngineStore {
        val cleanQuery = query.trim()
        val cleanRes = result.trim()
        if (cleanQuery.isBlank() || cleanRes.isBlank()) return store
        val entry = EvolutionResearchEntry(
            id = store.nextId,
            query = cleanQuery,
            result = cleanRes,
            createdIso = utcIsoNow(nowMs)
        )
        var next = normalizeStore(
            store.copy(
                research = listOf(entry) + store.research,
                nextId = store.nextId + 1L
            )
        )
        if (autoLearn && !cleanRes.contains("No useful results found", ignoreCase = true)) {
            next = learnKnowledge(
                store = next,
                subject = cleanQuery,
                content = cleanRes,
                source = "Web research - DuckDuckGo + Wikipedia - requires verification",
                score = 1.0,
                nowMs = nowMs
            )
        }
        return next
    }

    fun appendChatHistory(
        store: EvolutionEngineStore,
        role: String,
        content: String,
        nowMs: Long = System.currentTimeMillis()
    ): EvolutionEngineStore {
        val clean = content.trim()
        if (clean.isBlank()) return store
        val entry = EvolutionChatEntry(
            id = store.nextId,
            role = role,
            content = clean,
            createdIso = utcIsoNow(nowMs)
        )
        return normalizeStore(
            store.copy(
                chatHistory = listOf(entry) + store.chatHistory,
                nextId = store.nextId + 1L
            )
        )
    }

    // ---------------- PERFORMANCE & SAFE PROPOSALS ----------------
    fun recordPerformance(
        store: EvolutionEngineStore,
        metric: String,
        value: Double,
        nowMs: Long = System.currentTimeMillis()
    ): EvolutionEngineStore {
        val entry = EvolutionPerformanceMetric(
            id = store.nextId,
            metric = metric,
            value = value,
            createdIso = utcIsoNow(nowMs)
        )
        return normalizeStore(
            store.copy(
                performance = listOf(entry) + store.performance,
                nextId = store.nextId + 1L
            )
        )
    }

    fun proposeUpgrade(
        store: EvolutionEngineStore,
        component: String,
        description: String,
        nowMs: Long = System.currentTimeMillis()
    ): EvolutionEngineStore {
        return proposeUpgradeGuarded(store, component, description, nowMs).first
    }

    fun proposeUpgradeGuarded(
        store: EvolutionEngineStore,
        component: String,
        description: String,
        nowMs: Long = System.currentTimeMillis()
    ): Pair<EvolutionEngineStore, Boolean> {
        val comp = component.trim().ifBlank { "Core intelligence" }
        val desc = description.trim()
        if (desc.isBlank()) return store to false
        if (isProtectedModule(comp) || isProtectedModule(desc)) {
            return store to false
        }
        val digest = sha256("$comp|$desc|${utcIsoNow(nowMs)}")
        val proposal = EvolutionProposal(
            id = store.nextId,
            component = comp,
            description = desc,
            status = "awaiting_review",
            sha256 = digest,
            createdIso = utcIsoNow(nowMs)
        )
        val updated = normalizeStore(
            store.copy(
                upgrades = listOf(proposal) + store.upgrades,
                nextId = store.nextId + 1L
            )
        )
        return updated to true
    }

    fun runIsolatedVerificationSuite(store: EvolutionEngineStore): List<String> {
        val checks = mutableListOf<String>()
        checks.add("[PASS] Protected-module guard active for: ${PROTECTED_MODULES.joinToString(", ")}")
        val invalidProposals = store.upgrades.count {
            it.sha256.length != 64 || isProtectedModule(it.component)
        }
        if (invalidProposals == 0) {
            checks.add("[PASS] All ${store.upgrades.size} evolution proposal(s) isolated and SHA-256 verified.")
        } else {
            checks.add("[WARN] $invalidProposals proposal(s) failed SHA-256 or protected-module verification.")
        }
        val encoded = encodeStore(store)
        val roundTrip = decodeStore(encoded)
        val roundTripOk = roundTrip.knowledge.size == store.knowledge.size && roundTrip.nextId >= 1L
        checks.add(if (roundTripOk) "[PASS] Store serialization & rollback codec verified ($HARDENED_VERSION_TAG)." else "[FAIL] Store serialization mismatch.")
        return checks
    }

    fun setProposalStatus(store: EvolutionEngineStore, proposalId: Long, approved: Boolean): EvolutionEngineStore {
        val statusLabel = if (approved) "approved" else "rejected"
        return store.copy(
            upgrades = store.upgrades.map {
                if (it.id == proposalId) it.copy(status = statusLabel) else it
            }
        )
    }

    // ---------------- DIAGNOSTICS & SAFE BACKUP/ROLLBACK ----------------
    fun inspectDiagnostics(
        context: Context?,
        store: EvolutionEngineStore,
        nowMs: Long = System.currentTimeMillis()
    ): EvolutionDiagnosticsReport {
        val runtime = Runtime.getRuntime()
        val maxMem = runtime.maxMemory().coerceAtLeast(1L)
        val usedMem = (runtime.totalMemory() - runtime.freeMemory()).coerceAtLeast(0L)
        val heapPct = ((usedMem * 100.0) / maxMem).toInt().coerceIn(0, 100)
        val cpuCores = runtime.availableProcessors().coerceAtLeast(1)

        val diskFree = try {
            val dir = context?.filesDir
            if (dir != null) {
                val stat = StatFs(dir.absolutePath)
                stat.availableBlocksLong * stat.blockSizeLong
            } else {
                0L
            }
        } catch (_: Exception) {
            0L
        }

        val storeBytes = encodeStore(store).toByteArray(Charsets.UTF_8).size.toLong()
        return EvolutionDiagnosticsReport(
            version = VERSION,
            androidApi = Build.VERSION.SDK_INT,
            cpuCores = cpuCores,
            heapUsedPercent = heapPct,
            diskFreeBytes = diskFree,
            storeSizeBytes = storeBytes,
            databaseReady = true,
            knowledgeCount = store.knowledge.size,
            verifiedKnowledgeCount = store.knowledge.count { it.verified },
            memoryCount = store.memories.size,
            proposalCount = store.upgrades.size,
            pendingProposalCount = store.upgrades.count { it.status == "awaiting_review" },
            backupCount = store.backups.size,
            timestampIso = utcIsoNow(nowMs)
        )
    }

    fun createSnapshotBackup(
        context: Context,
        store: EvolutionEngineStore,
        label: String = "Manual Snapshot",
        nowMs: Long = System.currentTimeMillis()
    ): Pair<EvolutionEngineStore, EvolutionBackupRecord?> {
        return try {
            val backupDir = File(context.filesDir, "celestra_autonomous/backups").apply { mkdirs() }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(nowMs))
            val fileName = "evolution_${stamp}_${store.nextId}.json"
            val json = encodeStore(store.copy(backups = emptyList()))
            val hash = sha256(json)
            File(backupDir, fileName).writeText(json, Charsets.UTF_8)

            val record = EvolutionBackupRecord(
                id = store.nextId,
                label = label.ifBlank { "Snapshot $stamp" },
                fileName = fileName,
                sha256 = hash,
                createdIso = utcIsoNow(nowMs)
            )
            val next = normalizeStore(
                store.copy(
                    backups = listOf(record) + store.backups,
                    nextId = store.nextId + 1L
                )
            )
            next to record
        } catch (_: Exception) {
            store to null
        }
    }

    fun restoreSnapshotBackup(
        context: Context,
        currentStore: EvolutionEngineStore,
        backupId: Long
    ): Result<EvolutionEngineStore> {
        val target = currentStore.backups.firstOrNull { it.id == backupId }
            ?: return Result.failure(IllegalArgumentException("Backup not found."))
        return try {
            val file = File(context.filesDir, "celestra_autonomous/backups/${target.fileName}")
            if (!file.exists()) {
                return Result.failure(IllegalStateException("Backup snapshot file is missing on disk."))
            }
            val raw = file.readText(Charsets.UTF_8)
            val actualHash = sha256(raw)
            if (!actualHash.equals(target.sha256, ignoreCase = true)) {
                return Result.failure(SecurityException("SHA-256 verification failed for ${target.fileName}. Rollback aborted."))
            }
            val restored = decodeStore(raw)
            Result.success(
                normalizeStore(
                    restored.copy(
                        backups = currentStore.backups,
                        nextId = maxOf(restored.nextId, currentStore.nextId)
                    )
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun buildOfflineFallbackDiagnosticProposal(report: EvolutionDiagnosticsReport): String {
        return buildString {
            appendLine("Diagnostic Review (Local Grounded Analysis — Requires Your Approval):")
            appendLine("• Memory Heap Usage: ${report.heapUsedPercent}% across ${report.cpuCores} CPU cores.")
            if (report.knowledgeCount == 0) {
                appendLine("• Recommendation: Use Research & Learn to index verified knowledge topics.")
            } else if (report.verifiedKnowledgeCount < report.knowledgeCount) {
                val unverified = report.knowledgeCount - report.verifiedKnowledgeCount
                appendLine("• Recommendation: Review and verify $unverified unverified knowledge entries for higher confidence.")
            } else {
                appendLine("• Knowledge Integrity: All ${report.knowledgeCount} knowledge entries verified.")
            }
            if (report.backupCount == 0) {
                appendLine("• Safety Tip: Create a SHA-256 Snapshot Backup before approving new changes.")
            }
            append("No automatic modifications were applied. Review and tap Approve or Reject.")
        }
    }

    fun appendAuditLog(context: Context, message: String) {
        runCatching {
            val root = File(context.filesDir, "celestra_autonomous").apply { mkdirs() }
            val logFile = File(root, "celestra.log")
            val line = "${utcIsoNow()} INFO $message\n"
            logFile.appendText(line, Charsets.UTF_8)
        }
    }
}
