package com.example

import com.example.camera.CameraActivationController
import com.example.camera.CameraActivationTrigger
import com.example.camera.CameraIntelligenceManager
import com.example.camera.CameraResourceCoordinator
import com.example.camera.CameraTextCommandHandler
import com.example.camera.CameraVoiceCommandHandler
import com.example.camera.EncryptedIdentityStorage
import com.example.camera.IdentityProvider
import com.example.camera.IdentityVerificationGateway
import com.example.camera.IdentityVerificationRecord
import com.example.camera.IdentityVerificationStatus
import com.example.util.CelestraAutoOrchestrator
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.net.InetSocketAddress

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class CelestraIdentityCameraIntelTest {

    @Before
    fun resetCoordinator() {
        CameraResourceCoordinator.resetAllForTests()
    }

    @Test
    fun manualVoiceAndTextActivationStaySynchronizedOnSingleState() {
        val controller = CameraActivationController()
        val voice = CameraVoiceCommandHandler(controller)
        val text = CameraTextCommandHandler(controller)

        assertFalse(controller.cameraIntelligenceEnabled.value)

        // Voice activates
        assertEquals(true, voice.handleVoiceCommand("Celestra, activate identity intelligence"))
        assertTrue(controller.cameraIntelligenceEnabled.value)
        assertEquals(CameraActivationTrigger.VOICE_COMMAND, controller.lastTrigger.value)

        // Manual switch deactivates
        controller.setEnabled(false, CameraActivationTrigger.MANUAL_SWITCH)
        assertFalse(controller.cameraIntelligenceEnabled.value)
        assertEquals(CameraActivationTrigger.MANUAL_SWITCH, controller.lastTrigger.value)

        // Text reactivates & deactivates
        assertEquals(true, text.handleTextCommand("turn identity intelligence on"))
        assertTrue(controller.cameraIntelligenceEnabled.value)
        assertEquals(CameraActivationTrigger.TEXT_COMMAND, controller.lastTrigger.value)

        assertEquals(false, text.handleTextCommand("deactivate identity intelligence"))
        assertFalse(controller.cameraIntelligenceEnabled.value)

        // AutoOrchestrator routing recognizes same commands
        val autoOn = CelestraAutoOrchestrator.parse("Celestra, activate identity intelligence")
        assertTrue(autoOn != null)
    }

    @Test
    fun cameraCoordinatorNeverInterruptsGlobalVisionOrMainCameraAndDeactivatesCleanly() {
        val ctx = RuntimeEnvironment.getApplication()
        val service = CameraIntelligenceManager.createService(ctx)

        // Simulate Global Vision Camera active
        assertTrue(CameraResourceCoordinator.tryAcquire(CameraResourceCoordinator.OWNER_GLOBAL_VISION_CAMERA))
        val msg = service.setEnabled(true, CameraActivationTrigger.VOICE_COMMAND)
        assertTrue(msg.contains(CameraResourceCoordinator.OWNER_GLOBAL_VISION_CAMERA))
        assertFalse(service.uiState.value.sessionActive)
        // Global Vision still owns the camera!
        assertEquals(CameraResourceCoordinator.OWNER_GLOBAL_VISION_CAMERA, CameraResourceCoordinator.activeOwner.value)

        // Release Global Vision -> Identity Camera can acquire and later deactivate cleanly
        CameraResourceCoordinator.release(CameraResourceCoordinator.OWNER_GLOBAL_VISION_CAMERA)
        service.setEnabled(true, CameraActivationTrigger.MANUAL_SWITCH)
        assertTrue(service.uiState.value.sessionActive)
        assertEquals(CameraResourceCoordinator.OWNER_IDENTITY_CAMERA, CameraResourceCoordinator.activeOwner.value)

        val offMsg = service.setEnabled(false, CameraActivationTrigger.VOICE_COMMAND)
        assertTrue(offMsg.contains("unaffected", ignoreCase = true))
        assertFalse(service.uiState.value.sessionActive)
        assertNull(CameraResourceCoordinator.activeOwner.value)
    }

    @Test
    fun encryptedIdentityStoragePersistsAndDeletesOnConsentWithdrawal() {
        val ctx = RuntimeEnvironment.getApplication()
        val rec = IdentityVerificationRecord(
            consentGranted = true,
            status = IdentityVerificationStatus.VERIFIED,
            provider = IdentityProvider.SMILE_ID,
            verifiedDisplayName = "Fejiro Sample",
            middleNameHash = EncryptedIdentityStorage.hashMiddleName("Ejiro"),
            explanation = "Verified",
            verifiedAtMs = 123456L
        )
        EncryptedIdentityStorage.saveRecord(ctx, rec)
        val loaded = EncryptedIdentityStorage.loadRecord(ctx)
        assertEquals(IdentityVerificationStatus.VERIFIED, loaded.status)
        assertEquals("Fejiro Sample", loaded.verifiedDisplayName)
        assertNotNull(loaded.middleNameHash)

        // Consent withdrawal wipes everything
        val service = CameraIntelligenceManager.createService(ctx)
        service.setConsentGranted(false)
        val wiped = EncryptedIdentityStorage.loadRecord(ctx)
        assertFalse(wiped.consentGranted)
        assertNull(wiped.verifiedDisplayName)
        assertEquals(IdentityVerificationStatus.IDLE, wiped.status)
    }

    @Test
    fun identityGatewayNeverSimulatesWithoutKeysAndHandlesRealHttpResponse() = runBlocking {
        // Without API keys configured -> CREDENTIALS_REQUIRED (never fakes VERIFIED)
        val missingCreds = IdentityVerificationGateway.verifyIdentity(
            provider = IdentityProvider.DOJAH,
            middleNameAnswer = "John",
            faceFrameBase64 = "ZmFrZQ==",
            consentGranted = true,
            apiKeyOverride = "MY_DOJAH_API_KEY"
        )
        assertEquals(IdentityVerificationStatus.CREDENTIALS_REQUIRED, missingCreds.status)
        assertNull(missingCreds.verifiedDisplayName)

        // With live test HTTP gateway returning verified match
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/verify") { ex ->
            val payload = """{"verified": true, "verified_name": "Ejiro Test", "message": "Match confirmed"}""".toByteArray()
            ex.sendResponseHeaders(200, payload.size.toLong())
            ex.responseBody.use { it.write(payload) }
        }
        server.start()
        try {
            val url = "http://127.0.0.1:${server.address.port}/verify"
            val verifiedRes = IdentityVerificationGateway.verifyIdentity(
                provider = IdentityProvider.SMILE_ID,
                middleNameAnswer = "Ejiro",
                faceFrameBase64 = "ZmFrZQ==",
                consentGranted = true,
                endpointOverride = url,
                apiKeyOverride = "test-valid-secret-key"
            )
            assertEquals(IdentityVerificationStatus.VERIFIED, verifiedRes.status)
            assertEquals("Ejiro Test", verifiedRes.verifiedDisplayName)
        } finally {
            server.stop(0)
        }
    }
}
