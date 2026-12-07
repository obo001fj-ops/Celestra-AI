package com.example

import com.example.data.remote.CelestraSpeechEngineService
import com.example.data.remote.SpeechEngineRequest
import com.example.data.remote.SpeechRhythmProfile
import com.example.util.CelestraLanguageEngine
import com.example.util.VoiceSettingsState
import com.example.voice.CELESTRA_VOICE
import com.example.voice.Delivery
import com.example.voice.Emotion
import com.example.voice.SpeechProviderTransientException
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetSocketAddress

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class CelestraSpeechEngineServiceTest {

    private fun buildMinimalWavBytes(): ByteArray {
        val pcm = byteArrayOf(0x01, 0x00, 0x02, 0x00)
        val totalDataLen = pcm.size + 36
        val byteRate = 24000 * 1 * 2
        val header = byteArrayOf(
            'R'.code.toByte(), 'I'.code.toByte(), 'F'.code.toByte(), 'F'.code.toByte(),
            (totalDataLen and 0xFF).toByte(), ((totalDataLen shr 8) and 0xFF).toByte(), 0, 0,
            'W'.code.toByte(), 'A'.code.toByte(), 'V'.code.toByte(), 'E'.code.toByte(),
            'f'.code.toByte(), 'm'.code.toByte(), 't'.code.toByte(), ' '.code.toByte(),
            16, 0, 0, 0,
            1, 0,
            1, 0,
            (24000 and 0xFF).toByte(), ((24000 shr 8) and 0xFF).toByte(), 0, 0,
            (byteRate and 0xFF).toByte(), ((byteRate shr 8) and 0xFF).toByte(), ((byteRate shr 16) and 0xFF).toByte(), 0,
            2, 0,
            16, 0,
            'd'.code.toByte(), 'a'.code.toByte(), 't'.code.toByte(), 'a'.code.toByte(),
            pcm.size.toByte(), 0, 0, 0
        )
        return header + pcm
    }

    @Test
    fun testUrlConfigurationValidationAndPlaceholderFiltering() {
        assertFalse(CelestraSpeechEngineService(baseUrlProvider = { "" }).isConfigured())
        assertFalse(CelestraSpeechEngineService(baseUrlProvider = { "MY_CELESTRA_SPEECH_ENGINE_URL" }).isConfigured())
        assertFalse(CelestraSpeechEngineService(baseUrlProvider = { "ftp://invalid-scheme" }).isConfigured())
        assertNull(CelestraSpeechEngineService(baseUrlProvider = { "MY_CELESTRA_SPEECH_ENGINE_URL" }).getConfiguredBaseUrl())

        val configured = CelestraSpeechEngineService(baseUrlProvider = { "http://127.0.0.1:8000/" })
        assertTrue(configured.isConfigured())
        assertEquals("http://127.0.0.1:8000", configured.getConfiguredBaseUrl())
    }

    @Test
    fun testRhythmResolutionForNigerianLanguagesVsAmericanMelt() {
        val pidgin = CelestraLanguageEngine.detectLanguageAndDialect("Abeg wetin dey happen?")
        val urhobo = CelestraLanguageEngine.detectLanguageAndDialect("Migwo! Mavo?")
        val english = CelestraLanguageEngine.detectLanguageAndDialect("Did you eat today?")

        assertEquals(
            SpeechRhythmProfile.NAIJA_SLOW_STRETCH,
            CelestraSpeechEngineService.resolveRhythmProfile(
                pidgin.resolvedForResponse,
                VoiceSettingsState(),
                Delivery.CONVERSATIONAL
            )
        )
        assertEquals(
            SpeechRhythmProfile.NAIJA_SLOW_STRETCH,
            CelestraSpeechEngineService.resolveRhythmProfile(
                urhobo.resolvedForResponse,
                VoiceSettingsState(),
                Delivery.CONVERSATIONAL
            )
        )
        assertEquals(
            SpeechRhythmProfile.AMERICAN_FAST_MELT,
            CelestraSpeechEngineService.resolveRhythmProfile(
                english.resolvedForResponse,
                VoiceSettingsState(speed = 1.0f),
                Delivery.CONVERSATIONAL
            )
        )
    }

    @Test
    fun testExternalSpeakEndpointIsPermanentlyDisconnectedInFavorOfSettingsVoice() = runBlocking {
        var speakCalled = false
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/api/voice/speak") { exchange ->
            speakCalled = true
            exchange.sendResponseHeaders(200, 0)
            exchange.responseBody.close()
        }
        server.start()

        try {
            val service = CelestraSpeechEngineService(baseUrlProvider = { "http://127.0.0.1:${server.address.port}" })
            try {
                service.synthesizeSpeech(SpeechEngineRequest(text = "Abeg how far?"))
                fail("Expected SpeechProviderTransientException because external TTS endpoint is disconnected")
            } catch (expected: SpeechProviderTransientException) {
                assertTrue(expected.message.contains("permanently disconnected", ignoreCase = true))
                assertTrue(expected.message.contains("Settings voice", ignoreCase = true))
            }
            assertFalse("External /api/voice/speak must never be called", speakCalled)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun testStatusTeachAndLatencyEndpointsAndHealthThresholds() = runBlocking {
        var taughtWord = ""
        var taughtPron = ""

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/api/voice/status") { exchange ->
            val resp = JSONObject().apply {
                put("ready", true)
                put("engine", "CELESTRA v11")
                put("mode", "CPU ONLY")
                put("identity", CELESTRA_VOICE.identity)
                put("memory_entries", 4)
                put("active_calls", 1)
            }.toString().toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, resp.size.toLong())
            exchange.responseBody.use { it.write(resp) }
        }
        server.createContext("/api/voice/teach") { exchange ->
            val body = JSONObject(exchange.requestBody.readBytes().toString(Charsets.UTF_8))
            taughtWord = body.getString("word")
            taughtPron = body.getString("pronunciation")
            val resp = JSONObject().apply { put("success", true) }.toString().toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, resp.size.toLong())
            exchange.responseBody.use { it.write(resp) }
        }
        server.createContext("/api/metrics/latency") { exchange ->
            val body = JSONObject().apply {
                put("stt_ms", 125.0)
                put("llm_ms", 210.0)
                put("tts_ms", 88.0)
                put("total_ms", 423.0)
                put("engine", "celestra-v12-cpu")
                put("status", "optimal")
            }.toString().toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()

        try {
            val port = server.address.port
            val service = CelestraSpeechEngineService(baseUrlProvider = { "http://127.0.0.1:$port" })

            val status = service.checkStatus().getOrThrow()
            assertTrue(status.ready)
            assertEquals(4, status.memoryEntries)
            assertEquals(1, status.activeCalls)

            val taught = service.teachPronunciation("urhobo", "oo-roh-boh").getOrThrow()
            assertTrue(taught)
            assertEquals("urhobo", taughtWord)
            assertEquals("oo-roh-boh", taughtPron)

            val polled = service.fetchLatencyMetrics().getOrThrow()
            assertEquals(125L, polled.sttMs)
            assertEquals(210L, polled.llmMs)
            assertEquals(88L, polled.ttsMs)
            assertEquals(423L, polled.totalMs)
            assertEquals("optimal", polled.status)

            val readyState = com.example.voice.VoicePipelineLatencyState()
            assertEquals(com.example.voice.LatencyHealthStatus.READY, readyState.healthStatus)

            val optimalState = com.example.voice.VoicePipelineLatencyState(
                sttLatencyMs = polled.sttMs,
                llmLatencyMs = polled.llmMs,
                ttsLatencyMs = polled.ttsMs
            )
            assertEquals(com.example.voice.LatencyHealthStatus.OPTIMAL, optimalState.healthStatus)

            val fairState = optimalState.copy(llmLatencyMs = 800L)
            assertEquals(com.example.voice.LatencyHealthStatus.FAIR, fairState.healthStatus)

            val slowState = optimalState.copy(llmLatencyMs = 1500L)
            assertEquals(com.example.voice.LatencyHealthStatus.SLOW, slowState.healthStatus)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun testV14EternalChatFeedbackMemoryEvolutionAndTranscribeEndpoints() = runBlocking {
        var capturedFeedbackScore = 0
        var capturedMemoryContent = ""
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)

        server.createContext("/api/chat") { exchange ->
            val req = JSONObject(exchange.requestBody.readBytes().toString(Charsets.UTF_8))
            assertEquals("What is Pidgin?", req.getString("question"))
            val body = JSONObject().apply {
                put("id", "conv-14")
                put("answer", "Pidgin is a full expressive language.")
                put("quality_score", 0.95)
                put("model_count", 2)
                put("model_failures", 0)
                put("agreement_indicator", 0.88)
                put("latency_seconds", 0.42)
                put("version", "14.0 ETERNAL")
            }.toString().toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.createContext("/api/feedback") { exchange ->
            val req = JSONObject(exchange.requestBody.readBytes().toString(Charsets.UTF_8))
            capturedFeedbackScore = req.getInt("score")
            val body = """{"success":true}""".toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.createContext("/api/memory") { exchange ->
            val req = JSONObject(exchange.requestBody.readBytes().toString(Charsets.UTF_8))
            capturedMemoryContent = req.getString("content")
            val body = """{"success":true}""".toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.createContext("/api/memory/user_1") { exchange ->
            val body = """{"memories":[{"content":"Speaks Yoruba","category":"language","importance":0.8}]}""".toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.createContext("/api/evolution/status") { exchange ->
            val body = """{"engine":"ETERNAL","version":"14.0 ETERNAL","statistics":{"conversations":3,"memories":2,"feedback_entries":1,"learned_lessons":1,"experiments":1}}""".toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.createContext("/api/voice/transcribe") { exchange ->
            val rawUpload = exchange.requestBody.readBytes()
            assertTrue(rawUpload.isNotEmpty())
            val body = """{"text":"Abeg how far?"}""".toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()

        try {
            val service = CelestraSpeechEngineService(baseUrlProvider = { "http://127.0.0.1:${server.address.port}" })

            val chat = service.chatEternal("What is Pidgin?", userId = "user_1", history = listOf("user" to "Hi")).getOrThrow()
            assertEquals("conv-14", chat.id)
            assertEquals(2, chat.modelCount)
            assertEquals(0.88, chat.agreementIndicator, 0.001)

            assertTrue(service.submitEternalFeedback("conv-14", score = 9, comment = "Great").getOrThrow())
            assertEquals(5, capturedFeedbackScore)

            assertTrue(service.saveEternalMemory("user_1", "Speaks Yoruba", "language").getOrThrow())
            assertEquals("Speaks Yoruba", capturedMemoryContent)

            val memories = service.fetchEternalMemories("user_1").getOrThrow()
            assertEquals(1, memories.size)
            assertEquals("Speaks Yoruba", memories[0].content)

            val evo = service.fetchEvolutionStatus().getOrThrow()
            assertEquals("ETERNAL", evo.engine)
            assertEquals(3, evo.conversations)
            assertEquals(1, evo.learnedLessons)

            val transcript = service.transcribeAudio(buildMinimalWavBytes(), "clip.wav").getOrThrow()
            assertEquals("Abeg how far?", transcript)
        } finally {
            server.stop(0)
        }
    }
}
