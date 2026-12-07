package com.example

import com.example.util.AutonomousBrainConfig
import com.example.util.CelestraAutonomousBrain
import com.example.util.CelestraLiveTypingEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CelestraIntelligenceSystem2Test {

    @Test
    fun liveTypingEngineTracksDraftWordsCharsAndPauseDebounce() = runBlocking {
        val engine = CelestraLiveTypingEngine(scope = this, pauseDebounceMs = 60L)
        assertTrue(engine.initialize())

        val seenEvents = mutableListOf<Pair<String, Boolean>>()
        val unsubscribe = engine.onDraftChange { draft ->
            seenEvents.add(draft.text to draft.typingPaused)
        }

        engine.onTextChanged("Hello Celestra AI")
        val immediate = engine.draftState.value
        assertEquals("Hello Celestra AI", engine.getDraft())
        assertEquals(17, immediate.characters)
        assertEquals(3, immediate.words)
        assertFalse(immediate.isEmpty)
        assertFalse(immediate.typingPaused)

        delay(120L)
        assertTrue(engine.draftState.value.typingPaused)
        assertTrue(seenEvents.any { it.first == "Hello Celestra AI" && it.second })

        engine.clearDraft()
        assertEquals("", engine.getDraft())
        assertTrue(engine.draftState.value.isEmpty)

        unsubscribe()
        engine.destroy()
    }

    @Test
    fun safeMathEngineSolvesArithmeticWithoutEval() = runBlocking {
        val brain = CelestraAutonomousBrain()

        val res1 = brain.think("what is (12 + 8) * 3 - 4^2?")
        assertEquals("math", res1.source)
        assertEquals("The answer is 44", res1.answer)
        assertTrue(res1.independent)

        val res2 = brain.think("calculate 25 % 7 + -2")
        assertEquals("math", res2.source)
        assertEquals("The answer is 2", res2.answer)

        // Division by zero does not crash; falls through cleanly
        val divZero = brain.solveMath("10 / 0")
        assertFalse(divZero.handled)
    }

    @Test
    fun autonomousBrainPrecedenceMemoryAndHonestOfflineFallback() = runBlocking {
        val localBrain = CelestraAutonomousBrain(
            config = AutonomousBrainConfig(maxHistory = 4),
            localAiHandler = { msgs, _ ->
                "Local response to: ${msgs.last().content}"
            },
            cloudAiHandler = { _, _ ->
                "Cloud response"
            }
        )

        val localRes = localBrain.think("Explain gravity simply")
        assertEquals("local-ai", localRes.source)
        assertTrue(localRes.answer.contains("Local response"))
        assertTrue(localBrain.getStatus().localAvailable)

        // Cloud fallback when local fails
        val cloudFallbackBrain = CelestraAutonomousBrain(
            localAiHandler = { _, _ -> throw RuntimeException("Local offline") },
            cloudAiHandler = { msgs, _ ->
                assertEquals("system", msgs.first().role)
                "Cloud enhanced answer"
            }
        )
        val cloudRes = cloudFallbackBrain.think("Summarize quantum computing")
        assertEquals("cloud-ai", cloudRes.source)
        assertEquals("Cloud enhanced answer", cloudRes.answer)
        assertFalse(cloudRes.independent)
        assertTrue(cloudFallbackBrain.getStatus().cloudAvailable)

        // Offline fallback when both local and cloud unavailable
        val offlineBrain = CelestraAutonomousBrain()
        val hello = offlineBrain.think("Hello Celestra")
        assertEquals("offline-core", hello.source)
        assertTrue(hello.answer.contains("CELESTRA"))

        val programming = offlineBrain.think("Help me debug javascript code")
        assertEquals("offline-core", programming.source)
        assertTrue(programming.answer.contains("offline core remains operational"))

        offlineBrain.clearMemory()
        assertEquals(0, offlineBrain.getHistory().size)
    }
}
