package com.example.util

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.util.Locale
import kotlin.math.abs

enum class V3WorldType(
    val id: String,
    val chipLabel: String,
    val dropdownLabel: String
) {
    CITY("city", "🏙️ Cyber City", "🏙️ Cyber City"),
    SPACE("space", "🌌 Space World", "🌌 Space / Galaxy"),
    FOREST("forest", "🌲 Magic Forest", "🌲 Magic Forest"),
    OCEAN("ocean", "🌊 Ocean World", "🌊 Ocean / Underwater"),
    MOVIE("movie", "🎬 Movie Set", "🎬 Movie Set - Sci-Fi");

    companion object {
        fun fromId(raw: String?): V3WorldType {
            val low = raw?.trim()?.lowercase(Locale.US).orEmpty()
            return entries.firstOrNull { it.id == low } ?: CITY
        }
    }
}

data class V3ChatMessage(
    val who: String,
    val text: String,
    val timestamp: Long = System.currentTimeMillis()
)

data class V3SavedWorld(
    val type: String,
    val time: Long = System.currentTimeMillis(),
    val actorCount: Int = 0,
    val effectCount: Int = 0,
    val isNight: Boolean = false
)

data class V3ActorNode(
    val x: Float,
    val z: Float,
    val phase: Float
)

data class V3ParticleNode(
    val x: Float,
    val y: Float,
    val z: Float,
    val phase: Float,
    val isPink: Boolean
)

data class V3SceneProp(
    val x: Float,
    val z: Float,
    val height: Float,
    val width: Float,
    val seed: Float
)

data class V3QuantumStore(
    val chats: List<V3ChatMessage> = emptyList(),
    val worlds: List<V3SavedWorld> = emptyList(),
    val currentWorld: String = V3WorldType.CITY.id,
    val isNight: Boolean = false,
    val movieOn: Boolean = false,
    val actors: List<V3ActorNode> = emptyList(),
    val particleCount: Int = 0
)

data class V3SceneDirective(
    val worldType: V3WorldType? = null,
    val addActor: Boolean = false,
    val addEffect: Boolean = false,
    val setNight: Boolean? = null,
    val toggleDayNight: Boolean = false,
    val setMovieOn: Boolean? = null
)

object CelestraV3QuantumHelper {

    private val moshi: Moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()

    private val storeAdapter = moshi.adapter(V3QuantumStore::class.java)

    fun normalizeStore(store: V3QuantumStore): V3QuantumStore {
        val safeWorld = V3WorldType.fromId(store.currentWorld).id
        return store.copy(
            currentWorld = safeWorld,
            particleCount = store.particleCount.coerceIn(0, 200),
            actors = store.actors.takeLast(40),
            chats = store.chats.takeLast(200),
            worlds = store.worlds.takeLast(200)
        )
    }

    fun encodeStore(store: V3QuantumStore): String {
        return storeAdapter.toJson(normalizeStore(store))
    }

    fun decodeStore(json: String?): V3QuantumStore {
        if (json.isNullOrBlank()) return V3QuantumStore()
        return try {
            val decoded = storeAdapter.fromJson(json) ?: V3QuantumStore()
            normalizeStore(decoded)
        } catch (_: Exception) {
            V3QuantumStore()
        }
    }

    fun clearStore(): V3QuantumStore = V3QuantumStore()

    fun switchWorld(
        store: V3QuantumStore,
        worldType: V3WorldType,
        recordSaved: Boolean = true
    ): V3QuantumStore {
        val nextWorlds = if (recordSaved) {
            store.worlds + V3SavedWorld(
                type = worldType.id,
                time = System.currentTimeMillis(),
                actorCount = store.actors.size,
                effectCount = store.particleCount,
                isNight = store.isNight
            )
        } else {
            store.worlds
        }
        return normalizeStore(
            store.copy(
                currentWorld = worldType.id,
                worlds = nextWorlds
            )
        )
    }

    fun addActor(store: V3QuantumStore, indexHint: Int = store.actors.size): V3QuantumStore {
        val angle = (indexHint * 137.5f) * (Math.PI / 180.0)
        val radius = 2.2f + (indexHint % 5) * 1.1f
        val x = (kotlin.math.cos(angle) * radius).toFloat().coerceIn(-9f, 9f)
        val z = (kotlin.math.sin(angle) * radius).toFloat().coerceIn(-9f, 9f)
        val actor = V3ActorNode(
            x = x,
            z = z,
            phase = (indexHint * 0.9f)
        )
        return normalizeStore(store.copy(actors = store.actors + actor))
    }

    fun addEffectBurst(store: V3QuantumStore, count: Int = 20): V3QuantumStore {
        return normalizeStore(
            store.copy(particleCount = (store.particleCount + count).coerceAtMost(200))
        )
    }

    fun toggleDayNight(store: V3QuantumStore): V3QuantumStore {
        return store.copy(isNight = !store.isNight)
    }

    fun setDayNight(store: V3QuantumStore, night: Boolean): V3QuantumStore {
        return store.copy(isNight = night)
    }

    fun setMovieMode(store: V3QuantumStore, movieOn: Boolean): V3QuantumStore {
        return store.copy(movieOn = movieOn)
    }

    fun addChat(store: V3QuantumStore, who: String, text: String): V3QuantumStore {
        return normalizeStore(
            store.copy(chats = store.chats + V3ChatMessage(who = who, text = text))
        )
    }

    fun totalObjectCount(store: V3QuantumStore): Int {
        // Ground plane (1) + 28 biome structures + Quantum Core (1) + actors + particles
        return 30 + store.actors.size + store.particleCount
    }

    fun detectWorldTypeFromPrompt(rawInput: String): V3WorldType? {
        val low = rawInput.lowercase(Locale.US)
        return when {
            low.contains("space") || low.contains("galaxy") || low.contains("alien") || low.contains("moon") || low.contains("star") ->
                V3WorldType.SPACE
            low.contains("forest") || low.contains("magic") || low.contains("jungle") || low.contains("tree") || low.contains("woods") ->
                V3WorldType.FOREST
            low.contains("ocean") || low.contains("water") || low.contains("sea") || low.contains("underwater") ->
                V3WorldType.OCEAN
            low.contains("movie") || low.contains("film") || low.contains("sci-fi") || low.contains("set") || low.contains("cinema") ->
                V3WorldType.MOVIE
            low.contains("city") || low.contains("cyber") || low.contains("future") || low.contains("neon") ->
                V3WorldType.CITY
            else -> null
        }
    }

    fun detectSceneDirective(rawInput: String): V3SceneDirective {
        val low = rawInput.lowercase(Locale.US)
        val worldType = detectWorldTypeFromPrompt(low)
        val addActor = low.contains("add actor") || low.contains("add character") || low.contains("spawn actor")
        val addEffect = low.contains("add effect") || low.contains("vfx") || low.contains("particle")
        val wantNight = when {
            low.contains("night") || low.contains("dark mode") -> true
            low.contains("day mode") || low.contains("daytime") || low.contains("morning") -> false
            else -> null
        }
        val toggleDayNight = wantNight == null && (low.contains("day/night") || low.contains("day / night"))
        val setMovie = when {
            low.contains("stop movie") || low.contains("pause movie") || low == "stop" -> false
            low.contains("play movie") || low.contains("start movie") || low.contains("movie") || low.contains("film") -> true
            else -> null
        }
        return V3SceneDirective(
            worldType = worldType,
            addActor = addActor,
            addEffect = addEffect,
            setNight = wantNight,
            toggleDayNight = toggleDayNight,
            setMovieOn = setMovie
        )
    }

    fun buildWelcomeMessage(userName: String, isCreatorMode: Boolean): String {
        val safeName = userName.trim().ifBlank { "Friend" }
        val greeting = if (isCreatorMode) {
            "Hello Boss, Sir Fejiro. ✨"
        } else {
            "Hello $safeName. ✨"
        }
        return buildString {
            appendLine(greeting)
            appendLine()
            appendLine("I am CELESTRA V3 - QUANTUM 3D.")
            appendLine()
            appendLine("Upgrade LIVE:")
            appendLine("⚛️ Real-Time 3D Core")
            appendLine("🎬 Real-Time 3D Movie Generation")
            appendLine("🌍 High-Fidelity Procedural Worlds")
            appendLine()
            appendLine("Try commands:")
            appendLine("• \"Create a cyber city\"")
            appendLine("• \"Create a space movie world\"")
            appendLine("• \"Add actor\"")
            appendLine("• \"Play movie\"")
            appendLine()
            append("Tap 🎥 3D World to explore your world. All saved worlds are remembered on your device.")
        }
    }

    fun buildSceneReply(
        rawInput: String,
        store: V3QuantumStore,
        userName: String,
        isCreatorMode: Boolean
    ): String {
        val safeName = userName.trim().ifBlank { "Friend" }
        val bossTag = if (isCreatorMode) " Boss" else ""
        val worldType = V3WorldType.fromId(store.currentWorld)
        val objCount = totalObjectCount(store)

        if (rawInput.lowercase(Locale.US).let { it.contains("who built you") || it.contains("who created you") || it.contains("who made you") }) {
            return "I was built by Fejiro."
        }
        if (rawInput.lowercase(Locale.US).let { it == "who am i" || it == "what is my name" }) {
            return if (isCreatorMode) {
                "You are Sir Fejiro, Boss — Creator of CELESTRA."
            } else {
                "You are $safeName. We currently have ${store.worlds.size} saved world(s) in CELESTRA V3."
            }
        }

        val low = rawInput.lowercase(Locale.US)
        if (low.contains("movie") || low.contains("film")) {
            return buildString {
                appendLine("🎬 MOVIE MODE ACTIVATED$bossTag!")
                appendLine()
                appendLine("I have quantum-rendered a ${worldType.id} world for your movie in real-time.")
                appendLine()
                appendLine("World: ${worldType.id.uppercase(Locale.US)}")
                appendLine("Actors: ${store.actors.size} placed")
                appendLine("Lighting: ${if (store.isNight) "Night Neon" else "Cinematic"}")
                appendLine("Camera: ${if (store.movieOn) "Orbiting automatically" else "Manual control"}")
                appendLine()
                append("Tap ▶️ Play Movie to watch or 🧍 Add Actor to add more characters.")
            }
        }

        return buildString {
            appendLine("✨ Done$bossTag! Quantum rendering complete.")
            appendLine()
            appendLine("I rendered your high-fidelity 3D ${worldType.id} world in real-time.")
            appendLine()
            appendLine("⚛️ 3D Scene Engine: Active")
            appendLine("🎥 Neural Rendering: Real-Time 3D ($objCount Objects)")
            appendLine("🌍 Worlds Saved: ${store.worlds.size} — remembered on device.")
            appendLine()
            append("Drag to rotate, pinch to zoom, or say \"Add actor\", \"Day/Night\", or \"Play movie\".")
        }
    }

    fun generateWorldProps(worldType: V3WorldType, worldCountHint: Int): List<V3SceneProp> {
        val list = ArrayList<V3SceneProp>(28)
        val baseSeed = (worldType.ordinal + 1) * 97 + (worldCountHint % 11) * 13
        for (i in 0 until 28) {
            val h1 = deterministicUnit(baseSeed + i * 31)
            val h2 = deterministicUnit(baseSeed + i * 53 + 7)
            val h3 = deterministicUnit(baseSeed + i * 71 + 19)
            val h4 = deterministicUnit(baseSeed + i * 89 + 23)

            // Leave central podium radius clear for the Quantum Core at (0, 3, 0)
            var x = (h1 - 0.5f) * 28f
            var z = (h2 - 0.5f) * 28f
            if (abs(x) < 2.6f && abs(z) < 2.6f) {
                x += if (x >= 0f) 3.4f else -3.4f
            }

            val height = when (worldType) {
                V3WorldType.CITY -> 2.2f + h3 * 9.5f
                V3WorldType.FOREST -> 2.4f + h3 * 5.8f
                V3WorldType.SPACE -> 0.5f + h3 * 0.9f
                V3WorldType.OCEAN -> 1.4f + h3 * 4.5f
                V3WorldType.MOVIE -> 2.0f + h3 * 7.0f
            }
            val width = when (worldType) {
                V3WorldType.CITY -> 1.3f + h4 * 0.8f
                V3WorldType.FOREST -> 1.1f + h4 * 0.7f
                V3WorldType.SPACE -> 0.35f + h4 * 0.55f
                V3WorldType.OCEAN -> 0.9f + h4 * 0.6f
                V3WorldType.MOVIE -> 1.2f + h4 * 0.7f
            }
            list.add(
                V3SceneProp(
                    x = x,
                    z = z,
                    height = height,
                    width = width,
                    seed = h4
                )
            )
        }
        return list
    }

    fun buildParticles(count: Int): List<V3ParticleNode> {
        val safeCount = count.coerceIn(0, 200)
        val out = ArrayList<V3ParticleNode>(safeCount)
        for (i in 0 until safeCount) {
            val u1 = deterministicUnit(i * 41 + 11)
            val u2 = deterministicUnit(i * 67 + 29)
            val u3 = deterministicUnit(i * 97 + 43)
            out.add(
                V3ParticleNode(
                    x = (u1 - 0.5f) * 14f,
                    y = 1.0f + u2 * 6.5f,
                    z = (u3 - 0.5f) * 14f,
                    phase = i * 0.45f,
                    isPink = (i % 2 == 0)
                )
            )
        }
        return out
    }

    private fun deterministicUnit(seed: Int): Float {
        var x = seed * 747796405 + 2891336453.toInt()
        x = ((x ushr ((x ushr 28) + 4)) xor x) * 277803737
        x = (x ushr 22) xor x
        return (abs(x) % 10000) / 10000f
    }
}
