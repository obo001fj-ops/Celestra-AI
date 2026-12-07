package com.example.util

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.util.Locale
import java.util.UUID

data class V2ProjectMessage(
    val id: String = UUID.randomUUID().toString(),
    val who: String = "ai",
    val text: String = "",
    val imageUri: String = "",
    val time: Long = System.currentTimeMillis()
)

data class V2ProjectData(
    val chats: List<V2ProjectMessage> = emptyList(),
    val canvas: String = ""
)

data class V2WorkspaceStore(
    val projects: Map<String, V2ProjectData> = mapOf(CelestraV2WorkspaceHelper.DEFAULT_PROJECT to V2ProjectData()),
    val current: String = CelestraV2WorkspaceHelper.DEFAULT_PROJECT
)

object CelestraV2WorkspaceHelper {

    const val DEFAULT_PROJECT = "General"
    const val MAX_MESSAGES_PER_PROJECT = 600

    private val moshi: Moshi by lazy {
        Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    }

    private val storeAdapter by lazy {
        moshi.adapter(V2WorkspaceStore::class.java)
    }

    fun normalizeStore(store: V2WorkspaceStore): V2WorkspaceStore {
        val cleanProjects = LinkedHashMap<String, V2ProjectData>()
        store.projects.forEach { (key, data) ->
            val cleanKey = key.trim()
            if (cleanKey.isNotBlank()) {
                cleanProjects[cleanKey] = data.copy(
                    chats = data.chats.takeLast(MAX_MESSAGES_PER_PROJECT)
                )
            }
        }
        if (cleanProjects.isEmpty()) {
            cleanProjects[DEFAULT_PROJECT] = V2ProjectData()
        }
        val activeProject = if (cleanProjects.containsKey(store.current)) {
            store.current
        } else {
            cleanProjects.keys.first()
        }
        return V2WorkspaceStore(
            projects = cleanProjects,
            current = activeProject
        )
    }

    fun encodeStore(store: V2WorkspaceStore): String {
        return storeAdapter.toJson(normalizeStore(store))
    }

    fun decodeStore(json: String?): V2WorkspaceStore {
        if (json.isNullOrBlank()) return V2WorkspaceStore()
        return try {
            val decoded = storeAdapter.fromJson(json) ?: V2WorkspaceStore()
            normalizeStore(decoded)
        } catch (_: Exception) {
            V2WorkspaceStore()
        }
    }

    fun totalSavedMessages(store: V2WorkspaceStore): Int {
        return store.projects.values.sumOf { it.chats.size }
    }

    fun currentProjectData(store: V2WorkspaceStore): V2ProjectData {
        return store.projects[store.current] ?: V2ProjectData()
    }

    fun createProject(store: V2WorkspaceStore, rawName: String): Pair<V2WorkspaceStore, String> {
        val cleanName = rawName.trim().take(60).ifBlank { "New Project" }
        val updatedProjects = LinkedHashMap(store.projects)
        if (!updatedProjects.containsKey(cleanName)) {
            updatedProjects[cleanName] = V2ProjectData()
        }
        val next = normalizeStore(store.copy(projects = updatedProjects, current = cleanName))
        return next to cleanName
    }

    fun switchProject(store: V2WorkspaceStore, projectName: String): V2WorkspaceStore {
        val target = store.projects.keys.firstOrNull { it.equals(projectName.trim(), ignoreCase = true) }
            ?: return store
        return store.copy(current = target)
    }

    fun addMessage(
        store: V2WorkspaceStore,
        who: String,
        text: String,
        imageUri: String = ""
    ): V2WorkspaceStore {
        val curName = store.current
        val curData = store.projects[curName] ?: V2ProjectData()
        val msg = V2ProjectMessage(
            who = who,
            text = text,
            imageUri = imageUri
        )
        val nextChats = (curData.chats + msg).takeLast(MAX_MESSAGES_PER_PROJECT)
        val updatedProjects = LinkedHashMap(store.projects)
        updatedProjects[curName] = curData.copy(chats = nextChats)
        return normalizeStore(store.copy(projects = updatedProjects))
    }

    fun updateCanvas(store: V2WorkspaceStore, canvasText: String): V2WorkspaceStore {
        val curName = store.current
        val curData = store.projects[curName] ?: V2ProjectData()
        val updatedProjects = LinkedHashMap(store.projects)
        updatedProjects[curName] = curData.copy(canvas = canvasText)
        return normalizeStore(store.copy(projects = updatedProjects))
    }

    fun clearStore(): V2WorkspaceStore = V2WorkspaceStore()

    fun parseCreateProjectCommand(rawInput: String): String? {
        val trimmed = rawInput.trim()
        val regex = Regex("""^create\s+project(?:\s+(.+))?$""", RegexOption.IGNORE_CASE)
        val match = regex.matchEntire(trimmed) ?: return null
        return match.groupValues.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() } ?: "New Project"
    }

    fun isPutInCanvasCommand(rawInput: String): Boolean {
        val low = rawInput.trim().lowercase(Locale.US)
        return low == "put it in canvas" ||
            low == "save to canvas" ||
            low == "send to canvas" ||
            low == "add to canvas" ||
            low.startsWith("put in canvas:")
    }

    fun buildEmptyGreeting(userName: String, isCreatorMode: Boolean): String {
        val safeUser = sanitizeSafeUserName(userName)
        return if (isCreatorMode) {
            "Hello Boss, I am CELESTRA V2. ✨\n\nI now have UNLIMITED MEMORY across all your projects, chats, images, and live canvas.\n\nTell me your project name, or type anything. I will never forget.\n\nTry: \"Create project Movie Script\" or pick a photo."
        } else {
            "Hello $safeUser! ✨ I am CELESTRA V2 Unlimited.\n\nI remember all your projects, chats, images, and live canvas across sessions.\n\nTell me your project name, or type anything.\n\nTry: \"Create project Movie Script\" or pick a photo."
        }
    }

    fun buildQuickV2LocalReply(
        rawInput: String,
        store: V2WorkspaceStore,
        userName: String,
        isCreatorMode: Boolean
    ): String? {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return null
        val low = trimmed.lowercase(Locale.US)
        val safeUser = sanitizeSafeUserName(userName)
        val projectCount = store.projects.size
        val totalMsgs = totalSavedMessages(store)
        val curData = currentProjectData(store)

        if (low.contains("who built you") || low.contains("who created you") || low.contains("your creator") || low.contains("who made you")) {
            return "I was built by Fejiro.\n\nMy creator is always Fejiro."
        }

        if (low.contains("who am i") || low.contains("remember me")) {
            return if (isCreatorMode) {
                "Yes Boss, I remember you. You are my Creator, Sir Fejiro. Current project: ${store.current}. You have $projectCount project(s) and $totalMsgs message(s) saved with me. I will never forget you."
            } else {
                "I remember you, $safeUser! ✨ Current project: ${store.current}. You have $projectCount project(s) and $totalMsgs saved message(s) in CELESTRA V2."
            }
        }

        if (low.contains("what did we") || low.contains("last time") || low == "what do you remember" || low == "remember") {
            val past = curData.chats.takeLast(5).joinToString("\n") { m ->
                val speaker = if (m.who == "me") safeUser else "CELESTRA"
                "$speaker: ${m.text.take(70)}"
            }.ifBlank { "No saved messages in ${store.current} yet." }
            val leader = if (isCreatorMode) "Boss" else safeUser
            return "$leader, here is what I remember from project \"${store.current}\":\n\n$past\n\nEverything is saved. Tell me where to continue!"
        }

        if (low in setOf("hi", "hello", "hey")) {
            return if (isCreatorMode) {
                "Hello Boss! ✨ I am CELESTRA V2 - Unlimited Memory ON. Current project: ${store.current}. Type \"Create project Movie Script\" to start a new workspace, or pick a photo."
            } else {
                "Hello $safeUser! ✨ I am CELESTRA V2 - Unlimited Memory ON. Current project: ${store.current}. Ask anything, open 🎨 Canvas, or type \"Create project Movie Script\"."
            }
        }

        return null
    }

    private fun sanitizeSafeUserName(userName: String): String {
        val clean = userName.trim()
        if (clean.isBlank() || clean.equals("fejiro", ignoreCase = true) || clean.equals("boss", ignoreCase = true)) {
            return "Friend"
        }
        return clean
    }
}
