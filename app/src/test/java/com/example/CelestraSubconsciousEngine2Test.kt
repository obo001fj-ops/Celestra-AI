package com.example

import com.example.util.SubconsciousCore
import com.example.util.SubconsciousStorage
import com.example.util.getCelestraIntuition
import com.example.util.runCelestraChat
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CelestraSubconsciousEngine2Test {

    private class InMemorySubconsciousStorage : SubconsciousStorage {
        private val data = mutableMapOf<String, String>()
        override fun readStateJson(key: String): String? = data[key]
        override fun writeStateJson(key: String, value: String) {
            data[key] = value
        }
        override fun removeState(key: String) {
            data.remove(key)
        }
    }

    @Test
    fun observesInteractionsDetectsMoodsAndReinforcesPatterns() {
        var fakeNow = 1_000_000_000L
        val storage = InMemorySubconsciousStorage()
        val core = SubconsciousCore(
            autoConsolidateMs = 15_000L,
            storage = storage,
            nowProvider = { fakeNow }
        )

        core.observe("Abeg help me fix this kotlin compiler error fast", "Let's inspect the stack trace.")
        core.observe("Why does kotlin coroutine compiler error happen again?", "Here is the breakdown.")
        core.observe("Explain kotlin flows again so I understand", "Flows emit values asynchronously.")

        val pulse = core.getPulse()
        assertEquals(3, core.getRecentTraces().size)
        assertTrue(pulse.recentTopics.contains("kotlin"))
        assertTrue(pulse.activePatterns.any { it.key == "kotlin" && it.weight >= 0.35 })
        assertTrue(pulse.proactiveHints.any { it.contains("kotlin") })
        assertEquals(0.3, pulse.confidence, 0.001)

        assertEquals("urgent", core.inferLatentMood("Abeg hurry up sharp"))
        assertEquals("frustrated", core.inferLatentMood("The app is broken again"))
        assertEquals("happy", core.inferLatentMood("Haha this is awesome lol"))
        assertEquals("curious", core.inferLatentMood("Why and how does this work?"))
        assertEquals("concerned", core.inferLatentMood("I feel tired and confused"))
        assertEquals("neutral", core.inferLatentMood("Check the schedule for tomorrow"))

        core.destroy()
    }

    @Test
    fun associativeSearchDecayConsolidationAndPersistenceRoundTrip() {
        var fakeNow = 1_700_000_000_000L
        val storage = InMemorySubconsciousStorage()
        val core = SubconsciousCore(
            autoConsolidateMs = 15_000L,
            storage = storage,
            nowProvider = { fakeNow }
        )

        repeat(4) {
            core.observe("Quantum physics gravity orbital mechanics", "Discussed quantum orbital mechanics.")
        }
        core.observe("Cooking jollof rice recipe spice", "Shared recipe steps.")

        val searchResults = core.searchMemory("Explain orbital quantum physics")
        assertTrue(searchResults.isNotEmpty())
        assertTrue(searchResults.first().topics.contains("quantum"))

        core.consolidate()

        // Hydrate into a fresh instance from persisted storage
        val restored = SubconsciousCore(
            autoConsolidateMs = 15_000L,
            storage = storage,
            nowProvider = { fakeNow }
        )
        assertEquals(core.getPatternCount(), restored.getPatternCount())
        assertTrue(restored.getRecentTraces().any { it.userInput.contains("Quantum") })

        // Advance time 96 hours: 0.25 * 0.96^96 < 0.1 so weak unreinforced pattern ("rice") is pruned
        fakeNow += 96L * 3_600_000L
        restored.consolidate()
        val remainingKeys = restored.exportMemory().patterns.map { it.key }
        assertFalse("Weak unreinforced pattern should prune after 96 hours", remainingKeys.contains("rice"))

        restored.clearMemory()
        assertEquals(0, restored.getPatternCount())
        assertEquals(0, restored.getRecentTraces().size)
        restored.destroy()
    }

    @Test
    fun runCelestraChatInjectsPreResponseIntuitionAndObservesPostResponse() = runBlocking {
        val storage = InMemorySubconsciousStorage()
        val core = SubconsciousCore(autoConsolidateMs = 15_000L, storage = storage)
        core.observe("I am frustrated, login endpoint is broken and failing", "Let's check auth.")

        var capturedSystemPrompt = ""
        val reply = runCelestraChat(
            systemPrompt = "You are CELESTRA.",
            userMessage = "How do I repair the login flow?",
            core = core
        ) { enhancedSystemPrompt, userMsg ->
            capturedSystemPrompt = enhancedSystemPrompt
            "Start by checking token verification for: $userMsg"
        }

        assertTrue(capturedSystemPrompt.contains("You are CELESTRA."))
        assertTrue(capturedSystemPrompt.contains("CELESTRA SUBCONSCIOUS CONTEXT:"))
        assertTrue(capturedSystemPrompt.contains("Dominant conversational tone: frustrated"))
        assertTrue(capturedSystemPrompt.contains("Give direct, practical answers without unnecessary explanations."))
        assertTrue(capturedSystemPrompt.contains("Current user instructions always take priority."))
        assertTrue(reply.contains("token verification"))

        val traces = core.getRecentTraces()
        assertEquals(2, traces.size)
        assertEquals("How do I repair the login flow?", traces.last().userInput)
        assertTrue(traces.last().aiResponse.contains("token verification"))

        val intuition = getCelestraIntuition(core)
        assertTrue(intuition.contains("Relevant topics:"))

        core.destroy()
    }
}
